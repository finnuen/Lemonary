package com.finnuen.lemonary.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.finnuen.lemonary.util.ChapterText
import com.finnuen.lemonary.util.DerivedFeeds
import com.finnuen.lemonary.util.HistoryProgress
import com.finnuen.lemonary.util.TimeText
import com.finnuen.lemonary.util.UrlTools

/**
 * The single door to local state. Everything is stored in SQLite on the
 * device; nothing here talks to the network.
 */
class AppRepository(private val db: LemonaryDatabase) {

  // ---------------------------------------------------------------- reading

  private var savedLoginCache: List<SavedLoginSummary>? = null

  private fun invalidateLoginCache() {
    savedLoginCache = null
  }

  private fun savedLoginSummaries(readable: SQLiteDatabase): List<SavedLoginSummary> {
    savedLoginCache?.let { return it }
    val list = readable.rawQuery(
      "SELECT source_id, username_enc, updated_at FROM source_credentials ORDER BY source_id",
      null,
    ).use { c ->
      buildList {
        while (c.moveToNext()) {
          val username = CredentialCrypto.decrypt(c.getString(1)) ?: continue
          add(SavedLoginSummary(sourceId = c.getLong(0), username = username, updatedAt = c.getLong(2)))
        }
      }
    }
    savedLoginCache = list
    return list
  }

  fun snapshot(): AppSnapshot {
    val readable = db.readableDatabase
    val sources = readable.rawQuery(
      "SELECT id, name, home_url, library_url, updates_url, history_url, pinned, created_at, " +
        "last_sync_at, needs_login, last_error, last_info, icon_url, is_video, is_novel, updates_skipped FROM sources " +
        "ORDER BY pinned DESC, name COLLATE NOCASE ASC",
      null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.toSource()) } }
    val rawLibrary = readable.rawQuery(
      "SELECT li.id, li.source_id, li.item_key, li.title, li.url, li.cover, li.subtitle, li.meta, " +
        "li.first_seen_at, li.last_seen_at, s.name, s.pinned, s.icon_url, s.is_video, s.is_novel, li.progress_changed_at " +
        "FROM library_items li JOIN sources s ON s.id = li.source_id ORDER BY li.title COLLATE NOCASE ASC",
      null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.toLibraryItem()) } }
    val updates = readable.rawQuery(
      "SELECT ui.id, ui.source_id, ui.item_key, ui.title, ui.url, ui.cover, ui.subtitle, ui.meta, " +
        "ui.first_seen_at, ui.seen_at, s.name, s.is_video, s.is_novel FROM update_items ui " +
        "JOIN sources s ON s.id = ui.source_id ORDER BY ui.first_seen_at DESC, ui.id DESC LIMIT 500",
      null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.toUpdateItem()) } }
    // All history rows (including hidden) feed the Library progress fallback and
    // "Recently read" sort; hidden rows still stay out of the History tab.
    val allHistory = readable.rawQuery(
      "SELECT hi.id, hi.source_id, hi.item_key, hi.title, hi.url, hi.cover, hi.subtitle, hi.meta, " +
        "hi.occurred_at, hi.last_seen_at, hi.hidden, s.name, s.is_video, s.is_novel FROM history_items hi " +
        "JOIN sources s ON s.id = hi.source_id ORDER BY hi.occurred_at DESC, hi.id DESC LIMIT 2000",
      null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.toHistoryItem()) } }
    val history = allHistory.filter { !it.hidden }.take(500)
    val syncLog = readable.rawQuery(
      "SELECT id, source_id, source_name, feed, outcome, message, at FROM sync_log " +
        "ORDER BY at DESC, id DESC LIMIT 300",
      null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.toSyncLogEntry()) } }
    val libraryGroups = readable.rawQuery(
      "SELECT id, name FROM library_groups ORDER BY name COLLATE NOCASE ASC, id ASC",
      null,
    ).use { c ->
      buildList { while (c.moveToNext()) add(LibraryGroup(id = c.getLong(0), name = c.getString(1))) }
    }
    val libraryGroupItems = readable.rawQuery(
      "SELECT gi.group_id, gi.source_id, gi.item_key FROM library_group_items gi " +
        "JOIN library_items li ON li.source_id = gi.source_id AND li.item_key = gi.item_key",
      null,
    ).use { c ->
      buildList {
        while (c.moveToNext()) {
          add(LibraryGroupItem(groupId = c.getLong(0), sourceId = c.getLong(1), itemKey = c.getString(2)))
        }
      }
    }
    val savedLogins = savedLoginSummaries(readable)
    return AppSnapshot(
      sources = sources,
      library = HistoryProgress.apply(rawLibrary, allHistory),
      updates = updates,
      history = history,
      ignoredPairs = readable.rawQuery("SELECT pair_key FROM ignored_pairs", null).use { c ->
        buildSet { while (c.moveToNext()) add(c.getString(0)) }
      },
      syncLog = syncLog,
      libraryGroups = libraryGroups,
      libraryGroupItems = libraryGroupItems,
      savedLogins = savedLogins,
    )
  }

  // ---------------------------------------------------------------- sources

  fun addSource(draft: SourceDraft, now: Long = System.currentTimeMillis()): Long {
    val values = db.contentValuesOf(
      "name" to draft.name.trim(),
      "home_url" to draft.homeUrl.trim(),
      "library_url" to draft.libraryUrl?.trim()?.takeIf { it.isNotEmpty() },
      "updates_url" to draft.updatesUrl?.trim()?.takeIf { it.isNotEmpty() },
      "history_url" to draft.historyUrl?.trim()?.takeIf { it.isNotEmpty() },
      "is_video" to draft.isAnime,
      "is_novel" to draft.isNovel,
      "updates_skipped" to draft.updatesSkipped,
      "created_at" to now,
    )
    val id = db.writableDatabase.insertOrThrow("sources", null, values)
    DataRefresh.notifyChanged()
    return id
  }

  fun updateSource(id: Long, draft: SourceDraft, clearIcon: Boolean = false) {
    val write = db.writableDatabase
    val old = write.rawQuery(
      "SELECT updates_url, history_url FROM sources WHERE id = ?",
      arrayOf(id.toString()),
    ).use { c ->
      if (c.moveToFirst()) (c.getString(0).orEmpty() to c.getString(1).orEmpty()) else ("" to "")
    }
    val newUpdates = draft.updatesUrl?.trim()?.takeIf { it.isNotEmpty() }
    val newHistory = draft.historyUrl?.trim()?.takeIf { it.isNotEmpty() }
    val values = db.contentValuesOf(
      "name" to draft.name.trim(),
      "home_url" to draft.homeUrl.trim(),
      "library_url" to draft.libraryUrl?.trim()?.takeIf { it.isNotEmpty() },
      "updates_url" to newUpdates,
      "history_url" to newHistory,
      "is_video" to draft.isAnime,
      "is_novel" to draft.isNovel,
      "updates_skipped" to draft.updatesSkipped,
    )
    if (clearIcon) values.putNull("icon_url")
    write.beginTransaction()
    try {
      write.update("sources", values, "id = ?", arrayOf(id.toString()))
      // A real list page replaces library-derived rows from then on.
      if (old.first.isBlank() && newUpdates != null) clearDerived(write, "update_items", id)
      if (old.second.isBlank() && newHistory != null) clearDerived(write, "history_items", id)
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    DataRefresh.notifyChanged()
  }

  private fun clearDerived(write: SQLiteDatabase, table: String, sourceId: Long) {
    write.delete(table, "source_id = ? AND item_key LIKE 'derived|%'", arrayOf(sourceId.toString()))
  }

  /** Sources that have not had an icon URL stored yet. */
  fun sourcesMissingIcons(): List<Pair<Long, String>> =
    db.readableDatabase.rawQuery(
      "SELECT id, home_url FROM sources WHERE icon_url IS NULL OR TRIM(icon_url) = ''",
      null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getString(1)) } }

  /** Stores a discovered icon only if the source still points at the same home page. */
  fun setIconUrlIfHomeUnchanged(id: Long, homeUrl: String, iconUrl: String): Boolean {
    val values = db.contentValuesOf("icon_url" to iconUrl)
    val rows = db.writableDatabase.update(
      "sources",
      values,
      "id = ? AND home_url = ?",
      arrayOf(id.toString(), homeUrl),
    )
    if (rows > 0) DataRefresh.notifyChanged()
    return rows > 0
  }

  fun deleteSource(id: Long) = deleteSources(listOf(id))

  fun deleteSources(ids: Collection<Long>) {
    if (ids.isEmpty()) return
    val write = db.writableDatabase
    write.beginTransaction()
    try {
      for (id in ids) {
        for (table in listOf("library_items", "update_items", "history_items")) {
          write.delete(table, "source_id = ?", arrayOf(id.toString()))
        }
        write.delete("library_group_items", "source_id = ?", arrayOf(id.toString()))
        write.delete("source_credentials", "source_id = ?", arrayOf(id.toString()))
        write.delete("sources", "id = ?", arrayOf(id.toString()))
      }
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    invalidateLoginCache()
    DataRefresh.notifyChanged()
  }

  fun setPinned(id: Long, pinned: Boolean) {
    db.writableDatabase.update(
      "sources",
      db.contentValuesOf("pinned" to pinned),
      "id = ?",
      arrayOf(id.toString()),
    )
    DataRefresh.notifyChanged()
  }

  /**
   * Empties only the locally stored Updates entries for one source. Library,
   * History, links, icon and the signed-in session stay untouched; the next
   * Updates sync (or next Library progress change) repopulates the tab.
   */
  fun clearUpdatesList(sourceId: Long) {
    db.writableDatabase.delete("update_items", "source_id = ?", arrayOf(sourceId.toString()))
    DataRefresh.notifyChanged()
  }

  /**
   * Records the outcome of syncing one source. A successful sync clears the
   * sign-in flag and error; [info] carries harmless notes such as "Updates
   * page showed no entries" without making the source look broken. A failed
   * feed never removes already stored items.
   */
  fun finishSync(id: Long, needsLogin: Boolean, error: String?, info: String?, syncedAt: Long?) {
    val values = ContentValues()
    values.put("needs_login", if (needsLogin) 1 else 0)
    if (error.isNullOrBlank()) values.putNull("last_error") else values.put("last_error", error)
    if (info.isNullOrBlank()) values.putNull("last_info") else values.put("last_info", info)
    if (syncedAt != null) values.put("last_sync_at", syncedAt)
    db.writableDatabase.update("sources", values, "id = ?", arrayOf(id.toString()))
    DataRefresh.notifyChanged()
  }

  // ------------------------------------------------------------------ feeds

  /**
   * Applies a Library extraction and returns rows whose stored chapter/episode
   * label advanced (for Library-based Updates and History derivation).
   */
  fun applyLibrary(sourceId: Long, items: List<ExtractedItem>, now: Long, prune: Boolean): List<ProgressChange> {
    val write = db.writableDatabase
    val changes = mutableListOf<ProgressChange>()
    write.beginTransaction()
    try {
      val previous = HashMap<String, String>()
      val existingRows = mutableListOf<ExistingLibraryRow>()
      write.rawQuery(
        "SELECT id, item_key, subtitle, url, title FROM library_items WHERE source_id = ?",
        arrayOf(sourceId.toString()),
      ).use { c ->
        while (c.moveToNext()) {
          previous[c.getString(1)] = c.getString(2).orEmpty()
          existingRows += ExistingLibraryRow(c.getLong(0), c.getString(1), c.getString(3).orEmpty(), c.getString(4).orEmpty())
        }
      }
      val prepared = prepare(items, FeedKind.LIBRARY, now)
      for (item in prepared) {
        val old = previous[item.key]
        if (old != null && old != item.subtitle && DerivedFeeds.isAdvance(old, item.subtitle)) {
          changes += ProgressChange(item.title, item.url, item.cover, item.subtitle)
        }
        write.execSQL(
          "INSERT INTO library_items (source_id, item_key, title, url, cover, subtitle, meta, first_seen_at, last_seen_at, progress_changed_at) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
            "ON CONFLICT(source_id, item_key) DO UPDATE SET title = excluded.title, url = excluded.url, " +
            "cover = excluded.cover, subtitle = excluded.subtitle, meta = excluded.meta, last_seen_at = excluded.last_seen_at, " +
            "progress_changed_at = CASE WHEN library_items.subtitle <> excluded.subtitle THEN excluded.last_seen_at ELSE library_items.progress_changed_at END",
          arrayOf(sourceId, item.key, item.title, item.url, item.cover, item.subtitle, item.meta, now, now, now),
        )
      }
      val keep = prepared.map { it.key }.toSet()
      for (old in existingRows) {
        if (old.key in keep) continue
        val keptCandidate = prepared.firstOrNull { candidate ->
          sameLibrarySeries(old.title, old.url, candidate.title, candidate.url)
        }
        if (keptCandidate != null && keptCandidate.key != old.key) {
          // Keep visual group memberships attached when a same-series row merges
          // into the series URL's item key.
          write.execSQL(
            "INSERT OR IGNORE INTO library_group_items (group_id, source_id, item_key) " +
              "SELECT group_id, source_id, ? FROM library_group_items WHERE source_id = ? AND item_key = ?",
            arrayOf(keptCandidate.key, sourceId, old.key),
          )
          write.delete(
            "library_group_items",
            "source_id = ? AND item_key = ?",
            arrayOf(sourceId.toString(), old.key),
          )
        }
        if ((prune) || keptCandidate != null) {
          write.delete("library_items", "id = ?", arrayOf(old.id.toString()))
        }
      }
      pruneOrphanedGroupItems(write)
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    return changes
  }

  /** Adds a Library-derived Updates row; returns true when it was inserted. */
  fun insertDerivedUpdate(sourceId: Long, change: ProgressChange, now: Long, seen: Boolean): Boolean {
    val subtitle = change.subtitle.trim().take(160)
    val key = "derived|" + itemKey(FeedKind.UPDATES, change.title, change.url, subtitle)
    val values = db.contentValuesOf(
      "source_id" to sourceId,
      "item_key" to key,
      "title" to change.title.trim().take(300),
      "url" to change.url.trim().take(1200),
      "cover" to change.cover.trim().take(1200),
      "subtitle" to subtitle,
      "meta" to "",
      "first_seen_at" to now,
      "seen_at" to if (seen) now else null,
    )
    val row = db.writableDatabase.insertWithOnConflict("update_items", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    return row != -1L
  }

  /** Adds a Library-derived History row at [now]. */
  fun insertDerivedHistory(sourceId: Long, change: ProgressChange, now: Long) {
    val subtitle = change.subtitle.trim().take(160)
    val key = "derived|" + itemKey(FeedKind.HISTORY, change.title, change.url, subtitle)
    db.writableDatabase.execSQL(
      "INSERT INTO history_items (source_id, item_key, title, url, cover, subtitle, meta, occurred_at, last_seen_at, hidden) " +
        "VALUES (?, ?, ?, ?, ?, ?, '', ?, ?, 0) " +
        "ON CONFLICT(source_id, item_key) DO UPDATE SET last_seen_at = excluded.last_seen_at",
      arrayOf(
        sourceId,
        key,
        change.title.trim().take(300),
        change.url.trim().take(1200),
        change.cover.trim().take(1200),
        subtitle,
        now,
        now,
      ),
    )
  }

  fun applyUpdates(sourceId: Long, items: List<ExtractedItem>, now: Long) {
    val write = db.writableDatabase
    write.beginTransaction()
    try {
      for (item in prepare(items, FeedKind.UPDATES, now)) {
        write.execSQL(
          "INSERT INTO update_items (source_id, item_key, title, url, cover, subtitle, meta, first_seen_at) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?) " +
            "ON CONFLICT(source_id, item_key) DO UPDATE SET title = excluded.title, url = excluded.url, " +
            "cover = excluded.cover, subtitle = excluded.subtitle, meta = excluded.meta",
          arrayOf(sourceId, item.key, item.title, item.url, item.cover, item.subtitle, item.meta, now),
        )
      }
      write.execSQL(
        "DELETE FROM update_items WHERE source_id = ? AND id NOT IN (" +
          "SELECT id FROM update_items WHERE source_id = ? ORDER BY first_seen_at DESC, id DESC LIMIT 300)",
        arrayOf(sourceId.toString(), sourceId.toString()),
      )
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
  }

  fun applyHistory(sourceId: Long, items: List<ExtractedItem>, now: Long) {
    val write = db.writableDatabase
    write.beginTransaction()
    try {
      for (item in prepare(items, FeedKind.HISTORY, now)) {
        val occurredAt = TimeText.parseWhen(item.meta, now)
          ?: TimeText.parseWhen(item.subtitle, now)
          ?: now
        write.execSQL(
          "INSERT INTO history_items (source_id, item_key, title, url, cover, subtitle, meta, occurred_at, last_seen_at) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) " +
            "ON CONFLICT(source_id, item_key) DO UPDATE SET title = excluded.title, url = excluded.url, " +
            "cover = excluded.cover, subtitle = excluded.subtitle, meta = excluded.meta, " +
            "occurred_at = MAX(history_items.occurred_at, excluded.occurred_at), last_seen_at = excluded.last_seen_at",
          arrayOf(sourceId, item.key, item.title, item.url, item.cover, item.subtitle, item.meta, occurredAt, now),
        )
      }
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
  }

  private data class ExistingLibraryRow(val id: Long, val key: String, val url: String, val title: String)

  private data class PreparedItem(
    val key: String,
    val title: String,
    val url: String,
    val cover: String,
    val subtitle: String,
    val meta: String,
  )

  private fun prepare(items: List<ExtractedItem>, feed: FeedKind, now: Long): List<PreparedItem> {
    val byKey = LinkedHashMap<String, PreparedItem>()
    for (raw in items) {
      val title = raw.title.trim().take(300)
      if (title.isEmpty()) continue
      val url = raw.url.trim().take(1200)
      val cover = raw.cover.trim().take(1200)
      var subtitle = raw.subtitle.trim().take(160)
      var meta = raw.lines.drop(1).joinToString(" · ").trim().take(200)
      // "Ch. 1 / 176 · 6 min ago" is a chapter plus a time. Move the time into
      // meta so the item key is based on the chapter alone: a relative time
      // changes on every sync and would otherwise create a fresh history row
      // each time.
      if (meta.isBlank()) {
        val split = splitTimeSuffix(subtitle, now)
        if (split != null) {
          subtitle = split.first.take(160)
          meta = split.second.take(200)
        }
      }
      // Store the raw chapter/episode wording and format it at display time
      // from the source's media type. Keys stay on the raw label, so switching
      // Anime website on/off relabels entries without re-syncing or duplicating.
      val key = itemKey(feed, title, url, subtitle)
      byKey[key] = PreparedItem(key, title, url, cover, subtitle, meta)
    }
    val prepared = byKey.values.toList()
    return if (feed == FeedKind.LIBRARY) mergeSameSeries(prepared) else prepared
  }

  /**
   * One Library page can show the same series twice: a "continue reading"
   * card linking a chapter URL and the series card linking the title URL.
   * Merge same-series entries even when the cards' titles differ (a chapter
   * link may carry a "Chapter N/A - Title" prefix), keeping the shorter series
   * URL and the richer progress/meta lines. Generic: no site-specific rules.
   */
  private fun mergeSameSeries(items: List<PreparedItem>): List<PreparedItem> {
    if (items.size < 2) return items
    val used = BooleanArray(items.size)
    val out = mutableListOf<PreparedItem>()
    for (i in items.indices) {
      if (used[i]) continue
      used[i] = true
      val group = mutableListOf(items[i])
      for (j in i + 1 until items.size) {
        if (used[j]) continue
        if (group.none { sameLibrarySeries(it.title, it.url, items[j].title, items[j].url) }) continue
        used[j] = true
        group += items[j]
      }
      if (group.size == 1) {
        out += group[0]
        continue
      }
      val canonical = group.minByOrNull { UrlTools.canonical(it.url).length } ?: group[0]
      val titleKeys = group.flatMap {
        listOf(DuplicateGrouper.normalize(it.title), DuplicateGrouper.titleKey(it.title))
      }.filter { it.isNotEmpty() }.toSet()
      val subtitleCandidates = group.map { it.subtitle }.filter {
        it.isNotBlank() &&
          DuplicateGrouper.normalize(it) !in titleKeys &&
          DuplicateGrouper.titleKey(it) !in titleKeys
      }
      val subtitle = subtitleCandidates.firstOrNull { ChapterText.progressCurrent(it) != null }
        ?: subtitleCandidates.maxByOrNull { it.length }.orEmpty()
      val meta = group.map { it.meta }
        .firstOrNull { it.isNotBlank() && ChapterText.progressCurrent(it) == null }
        ?: group.map { it.meta }.firstOrNull { it.isNotBlank() }.orEmpty()
      val title = DuplicateGrouper.stripProgressPrefix(canonical.title).trim().take(300)
        .ifEmpty { canonical.title.ifBlank { group.first().title } }
      val cover = group.map { it.cover }.firstOrNull { it.isNotBlank() }.orEmpty()
      val url = canonical.url
      out += PreparedItem(itemKey(FeedKind.LIBRARY, title, url, subtitle), title, url, cover, subtitle, meta)
    }
    return out
  }

  /**
   * A strict URL path relation is enough to merge two cards; otherwise only
   * accept the shared-token reader-link fallback when the titles also match.
   */
  private fun sameLibrarySeries(titleA: String, urlA: String, titleB: String, urlB: String): Boolean {
    if (!UrlTools.sameSeries(urlA, urlB)) return false
    if (UrlTools.sameSeriesStrict(urlA, urlB)) return true
    return DuplicateGrouper.titlesMatch(titleA, titleB)
  }

  /** Splits "Ch. 1 / 176 · 6 min ago" (or similar) into chapter and time text. */
  private fun splitTimeSuffix(subtitle: String, now: Long): Pair<String, String>? {
    if (subtitle.isBlank()) return null
    for (separator in listOf(" · ", " • ", " | ", " – ", " — ", " - ")) {
      val index = subtitle.lastIndexOf(separator)
      if (index <= 0) continue
      val suffix = subtitle.substring(index + separator.length).trim()
      if (suffix.isEmpty()) continue
      if (TimeText.parseWhen(suffix, now) != null) {
        val prefix = subtitle.substring(0, index).trim()
        if (prefix.isNotEmpty()) return prefix to suffix
      }
    }
    return null
  }

  /** Stable identity of an extracted row for dedupe on later syncs. */
  fun itemKey(feed: FeedKind, title: String, url: String, subtitle: String): String {
    val canonical = UrlTools.canonical(url)
    val titleKey = DuplicateGrouper.normalize(title)
    val subKey = DuplicateGrouper.normalize(subtitle)
    return when {
      feed == FeedKind.LIBRARY && canonical.isNotBlank() -> canonical
      canonical.isNotBlank() -> "$canonical|$titleKey|$subKey"
      else -> "$titleKey|$subKey"
    }
  }

  // --------------------------------------------------------------- reactions

  fun markUpdateSeen(id: Long, now: Long = System.currentTimeMillis()) {
    db.writableDatabase.update(
      "update_items",
      db.contentValuesOf("seen_at" to now),
      "id = ? AND seen_at IS NULL",
      arrayOf(id.toString()),
    )
    DataRefresh.notifyChanged()
  }

  fun markUpdatesSeen(ids: Collection<Long>, now: Long = System.currentTimeMillis()) {
    if (ids.isEmpty()) return
    val placeholders = ids.joinToString(",") { "?" }
    val args = (listOf(now.toString()) + ids.map { it.toString() }).toTypedArray()
    db.writableDatabase.execSQL(
      "UPDATE update_items SET seen_at = ? WHERE seen_at IS NULL AND id IN ($placeholders)",
      args,
    )
    DataRefresh.notifyChanged()
  }

  fun markAllUpdatesSeen(now: Long = System.currentTimeMillis()) {
    db.writableDatabase.update(
      "update_items",
      db.contentValuesOf("seen_at" to now),
      "seen_at IS NULL",
      null,
    )
    DataRefresh.notifyChanged()
  }

  fun hideHistory(id: Long) = hideHistoryItems(listOf(id))

  fun hideHistoryItems(ids: Collection<Long>) {
    if (ids.isEmpty()) return
    val placeholders = ids.joinToString(",") { "?" }
    val args = ids.map { it.toString() }.toTypedArray()
    db.writableDatabase.execSQL(
      "UPDATE history_items SET hidden = 1 WHERE id IN ($placeholders)",
      args,
    )
    DataRefresh.notifyChanged()
  }

  /** Highest update_items id; used to detect updates created by a background run. */
  fun maxUpdateId(): Long = db.readableDatabase.rawQuery(
    "SELECT COALESCE(MAX(id), 0) FROM update_items",
    null,
  ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

  /** Unseen updates inserted after [afterId], newest first (for notifications). */
  fun unreadUpdatesAfter(afterId: Long, limit: Int = 5): List<String> = db.readableDatabase.rawQuery(
    "SELECT title FROM update_items WHERE id > ? AND seen_at IS NULL ORDER BY id DESC LIMIT ?",
    arrayOf(afterId.toString(), limit.toString()),
  ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

  fun ignorePairs(pairKeys: Collection<String>) {
    val write = db.writableDatabase
    write.beginTransaction()
    try {
      for (key in pairKeys) {
        write.insertWithOnConflict("ignored_pairs", null, db.contentValuesOf("pair_key" to key), SQLiteDatabase.CONFLICT_IGNORE)
      }
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    DataRefresh.notifyChanged()
  }

  // --------------------------------------------------------------- sync log

  fun appendSyncLog(sourceId: Long, sourceName: String, feed: String, outcome: String, message: String, at: Long) {
    val write = db.writableDatabase
    write.insert(
      "sync_log",
      null,
      db.contentValuesOf(
        "source_id" to sourceId,
        "source_name" to sourceName.take(120),
        "feed" to feed,
        "outcome" to outcome,
        "message" to message.take(300),
        "at" to at,
      ),
    )
    write.execSQL(
      "DELETE FROM sync_log WHERE id NOT IN (" +
        "SELECT id FROM sync_log ORDER BY at DESC, id DESC LIMIT 400)",
    )
  }

  // --------------------------------------------------------- library groups

  fun createLibraryGroup(name: String, now: Long = System.currentTimeMillis()): Long {
    val trimmed = name.trim().take(60)
    if (trimmed.isEmpty()) return -1L
    val id = db.writableDatabase.insertOrThrow(
      "library_groups",
      null,
      db.contentValuesOf("name" to trimmed, "created_at" to now),
    )
    DataRefresh.notifyChanged()
    return id
  }

  fun renameLibraryGroup(id: Long, name: String) {
    val trimmed = name.trim().take(60)
    if (trimmed.isEmpty()) return
    db.writableDatabase.update(
      "library_groups",
      db.contentValuesOf("name" to trimmed),
      "id = ?",
      arrayOf(id.toString()),
    )
    DataRefresh.notifyChanged()
  }

  fun deleteLibraryGroup(id: Long) {
    val write = db.writableDatabase
    write.beginTransaction()
    try {
      write.delete("library_group_items", "group_id = ?", arrayOf(id.toString()))
      write.delete("library_groups", "id = ?", arrayOf(id.toString()))
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    DataRefresh.notifyChanged()
  }

  fun addToLibraryGroup(groupId: Long, entries: Collection<Pair<Long, String>>) {
    addToLibraryGroups(listOf(groupId), entries)
  }

  fun addToLibraryGroups(groupIds: Collection<Long>, entries: Collection<Pair<Long, String>>) {
    if (groupIds.isEmpty() || entries.isEmpty()) return
    val write = db.writableDatabase
    write.beginTransaction()
    try {
      for (groupId in groupIds) {
        for ((sourceId, itemKey) in entries) {
          write.insertWithOnConflict(
            "library_group_items",
            null,
            db.contentValuesOf("group_id" to groupId, "source_id" to sourceId, "item_key" to itemKey),
            SQLiteDatabase.CONFLICT_IGNORE,
          )
        }
      }
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    DataRefresh.notifyChanged()
  }

  private fun pruneOrphanedGroupItems(write: SQLiteDatabase) {
    write.execSQL(
      "DELETE FROM library_group_items WHERE NOT EXISTS (" +
        "SELECT 1 FROM library_items li WHERE li.source_id = library_group_items.source_id " +
        "AND li.item_key = library_group_items.item_key)",
    )
  }

  fun removeFromLibraryGroup(groupId: Long, entries: Collection<Pair<Long, String>>) {
    if (entries.isEmpty()) return
    val write = db.writableDatabase
    write.beginTransaction()
    try {
      for ((sourceId, itemKey) in entries) {
        write.delete(
          "library_group_items",
          "group_id = ? AND source_id = ? AND item_key = ?",
          arrayOf(groupId.toString(), sourceId.toString(), itemKey),
        )
      }
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    DataRefresh.notifyChanged()
  }

  // ------------------------------------------------------------ saved logins

  fun saveLogin(sourceId: Long, username: String, password: String, now: Long = System.currentTimeMillis()) {
    val userEnc = CredentialCrypto.encrypt(username.trim()) ?: return
    val passEnc = CredentialCrypto.encrypt(password) ?: return
    db.writableDatabase.insertWithOnConflict(
      "source_credentials",
      null,
      db.contentValuesOf(
        "source_id" to sourceId,
        "username_enc" to userEnc,
        "password_enc" to passEnc,
        "updated_at" to now,
      ),
      SQLiteDatabase.CONFLICT_REPLACE,
    )
    invalidateLoginCache()
    DataRefresh.notifyChanged()
  }

  fun deleteLogin(sourceId: Long) {
    db.writableDatabase.delete("source_credentials", "source_id = ?", arrayOf(sourceId.toString()))
    invalidateLoginCache()
    DataRefresh.notifyChanged()
  }

  fun getSavedLogin(sourceId: Long): SavedLogin? = db.readableDatabase.rawQuery(
    "SELECT source_id, username_enc, password_enc, updated_at FROM source_credentials WHERE source_id = ?",
    arrayOf(sourceId.toString()),
  ).use { c ->
    if (!c.moveToFirst()) return null
    val username = CredentialCrypto.decrypt(c.getString(1)) ?: return null
    val password = CredentialCrypto.decrypt(c.getString(2)) ?: return null
    SavedLogin(sourceId = c.getLong(0), username = username, password = password, updatedAt = c.getLong(3))
  }

  fun exportSavedLogins(): List<BackupSavedLogin> = db.readableDatabase.rawQuery(
    "SELECT source_id, username_enc, password_enc, updated_at FROM source_credentials ORDER BY source_id",
    null,
  ).use { c ->
    buildList {
      while (c.moveToNext()) {
        val username = CredentialCrypto.decrypt(c.getString(1)) ?: continue
        val password = CredentialCrypto.decrypt(c.getString(2)) ?: continue
        add(BackupSavedLogin(c.getLong(0), username, password, c.getLong(3)))
      }
    }
  }

  // ---------------------------------------------------------------- backup

  fun exportSources(): List<BackupSource> = db.readableDatabase.rawQuery(
    "SELECT id, name, home_url, library_url, updates_url, history_url, pinned, created_at, " +
      "last_sync_at, needs_login, last_error, last_info, icon_url, is_video, is_novel, updates_skipped " +
      "FROM sources ORDER BY id",
    null,
  ).use { c ->
    buildList {
      while (c.moveToNext()) {
        add(
          BackupSource(
            id = c.getLong(0),
            name = c.getString(1),
            homeUrl = c.getString(2),
            libraryUrl = c.getStringOrNull(3),
            updatesUrl = c.getStringOrNull(4),
            historyUrl = c.getStringOrNull(5),
            pinned = c.getInt(6) != 0,
            createdAt = c.getLong(7),
            lastSyncAt = c.getLongOrNull(8),
            needsLogin = c.getInt(9) != 0,
            lastError = c.getStringOrNull(10),
            lastInfo = c.getStringOrNull(11),
            iconUrl = c.getStringOrNull(12),
            isVideo = c.getInt(13) != 0,
            isNovel = c.getInt(14) != 0,
            updatesSkipped = c.getInt(15) != 0,
          ),
        )
      }
    }
  }

  fun exportLibrary(): List<BackupLibraryItem> = db.readableDatabase.rawQuery(
    "SELECT id, source_id, item_key, title, url, cover, subtitle, meta, first_seen_at, last_seen_at, progress_changed_at " +
      "FROM library_items ORDER BY id",
    null,
  ).use { c ->
    buildList {
      while (c.moveToNext()) {
        add(
          BackupLibraryItem(
            id = c.getLong(0),
            sourceId = c.getLong(1),
            itemKey = c.getString(2),
            title = c.getString(3),
            url = c.getString(4),
            cover = c.getString(5),
            subtitle = c.getString(6),
            meta = c.getString(7),
            firstSeenAt = c.getLong(8),
            lastSeenAt = c.getLong(9),
            progressChangedAt = c.getLong(10),
          ),
        )
      }
    }
  }

  fun exportUpdates(): List<BackupUpdateItem> = db.readableDatabase.rawQuery(
    "SELECT id, source_id, item_key, title, url, cover, subtitle, meta, first_seen_at, seen_at " +
      "FROM update_items ORDER BY id",
    null,
  ).use { c ->
    buildList {
      while (c.moveToNext()) {
        add(
          BackupUpdateItem(
            id = c.getLong(0),
            sourceId = c.getLong(1),
            itemKey = c.getString(2),
            title = c.getString(3),
            url = c.getString(4),
            cover = c.getString(5),
            subtitle = c.getString(6),
            meta = c.getString(7),
            firstSeenAt = c.getLong(8),
            seenAt = c.getLongOrNull(9),
          ),
        )
      }
    }
  }

  fun exportHistory(): List<BackupHistoryItem> = db.readableDatabase.rawQuery(
    "SELECT id, source_id, item_key, title, url, cover, subtitle, meta, occurred_at, last_seen_at, hidden " +
      "FROM history_items ORDER BY id",
    null,
  ).use { c ->
    buildList {
      while (c.moveToNext()) {
        add(
          BackupHistoryItem(
            id = c.getLong(0),
            sourceId = c.getLong(1),
            itemKey = c.getString(2),
            title = c.getString(3),
            url = c.getString(4),
            cover = c.getString(5),
            subtitle = c.getString(6),
            meta = c.getString(7),
            occurredAt = c.getLong(8),
            lastSeenAt = c.getLong(9),
            hidden = c.getInt(10) != 0,
          ),
        )
      }
    }
  }

  fun exportLibraryGroups(): List<BackupLibraryGroup> = db.readableDatabase.rawQuery(
    "SELECT id, name, created_at FROM library_groups ORDER BY id",
    null,
  ).use { c ->
    buildList {
      while (c.moveToNext()) {
        add(BackupLibraryGroup(id = c.getLong(0), name = c.getString(1), createdAt = c.getLong(2)))
      }
    }
  }

  fun exportLibraryGroupItems(): List<BackupLibraryGroupItem> = db.readableDatabase.rawQuery(
    "SELECT group_id, source_id, item_key FROM library_group_items ORDER BY group_id, source_id, item_key",
    null,
  ).use { c ->
    buildList {
      while (c.moveToNext()) {
        add(BackupLibraryGroupItem(groupId = c.getLong(0), sourceId = c.getLong(1), itemKey = c.getString(2)))
      }
    }
  }

  fun exportIgnoredPairs(): List<String> = db.readableDatabase.rawQuery(
    "SELECT pair_key FROM ignored_pairs ORDER BY pair_key",
    null,
  ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

  fun exportSyncLog(): List<BackupSyncLog> = db.readableDatabase.rawQuery(
    "SELECT source_id, source_name, feed, outcome, message, at FROM sync_log ORDER BY at DESC, id DESC LIMIT 400",
    null,
  ).use { c ->
    buildList {
      while (c.moveToNext()) {
        add(
          BackupSyncLog(
            sourceId = c.getLong(0),
            sourceName = c.getString(1),
            feed = c.getString(2),
            outcome = c.getString(3),
            message = c.getString(4),
            at = c.getLong(5),
          ),
        )
      }
    }
  }

  /**
   * Replaces every local table with the backup contents in one transaction.
   * IDs are preserved so library/update/history rows keep pointing at their
   * source. Sign-in cookies and the downloaded blocklist are not part of this.
   */
  fun replaceAll(file: BackupFile) {
    val write = db.writableDatabase
    val replaceBrowserData = file.settings.includeBrowserData
    write.beginTransaction()
    try {
      for (table in listOf(
        "library_items", "update_items", "history_items", "sources", "ignored_pairs", "sync_log",
        "library_group_items", "library_groups",
      )) {
        write.delete(table, null, null)
      }
      if (replaceBrowserData) write.delete("source_credentials", null, null)
      for (s in file.sources) {
        write.insertOrThrow(
          "sources",
          null,
          db.contentValuesOf(
            "id" to s.id,
            "name" to s.name,
            "home_url" to s.homeUrl,
            "library_url" to s.libraryUrl,
            "updates_url" to s.updatesUrl,
            "history_url" to s.historyUrl,
            "pinned" to s.pinned,
            "created_at" to s.createdAt,
            "last_sync_at" to s.lastSyncAt,
            "needs_login" to s.needsLogin,
            "last_error" to s.lastError,
            "last_info" to s.lastInfo,
            "icon_url" to s.iconUrl,
            "is_video" to s.isVideo,
            "is_novel" to s.isNovel,
            "updates_skipped" to s.updatesSkipped,
          ),
        )
      }
      for (l in file.library) {
        write.insertOrThrow(
          "library_items",
          null,
          db.contentValuesOf(
            "id" to l.id,
            "source_id" to l.sourceId,
            "item_key" to l.itemKey,
            "title" to l.title,
            "url" to l.url,
            "cover" to l.cover,
            "subtitle" to l.subtitle,
            "meta" to l.meta,
            "first_seen_at" to l.firstSeenAt,
            "last_seen_at" to l.lastSeenAt,
            "progress_changed_at" to l.progressChangedAt,
          ),
        )
      }
      for (u in file.updates) {
        write.insertOrThrow(
          "update_items",
          null,
          db.contentValuesOf(
            "id" to u.id,
            "source_id" to u.sourceId,
            "item_key" to u.itemKey,
            "title" to u.title,
            "url" to u.url,
            "cover" to u.cover,
            "subtitle" to u.subtitle,
            "meta" to u.meta,
            "first_seen_at" to u.firstSeenAt,
            "seen_at" to u.seenAt,
          ),
        )
      }
      for (h in file.history) {
        write.insertOrThrow(
          "history_items",
          null,
          db.contentValuesOf(
            "id" to h.id,
            "source_id" to h.sourceId,
            "item_key" to h.itemKey,
            "title" to h.title,
            "url" to h.url,
            "cover" to h.cover,
            "subtitle" to h.subtitle,
            "meta" to h.meta,
            "occurred_at" to h.occurredAt,
            "last_seen_at" to h.lastSeenAt,
            "hidden" to h.hidden,
          ),
        )
      }
      for (key in file.ignoredPairs) {
        write.insertWithOnConflict("ignored_pairs", null, db.contentValuesOf("pair_key" to key), SQLiteDatabase.CONFLICT_IGNORE)
      }
      for (entry in file.syncLog.sortedBy { it.at }) {
        write.insert(
          "sync_log",
          null,
          db.contentValuesOf(
            "source_id" to entry.sourceId,
            "source_name" to entry.sourceName,
            "feed" to entry.feed,
            "outcome" to entry.outcome,
            "message" to entry.message,
            "at" to entry.at,
          ),
        )
      }
      for (group in file.libraryGroups) {
        write.insertOrThrow(
          "library_groups",
          null,
          db.contentValuesOf("id" to group.id, "name" to group.name, "created_at" to group.createdAt),
        )
      }
      val sourceMedia = file.sources.associate { it.id to MediaType.of(it.isVideo, it.isNovel) }
      val entriesByTitleKey = file.library.groupBy { item ->
        LibraryGrouping.titleKey(item.title, sourceMedia[item.sourceId] ?: MediaType.MANGA)
      }.mapValues { (_, items) -> items.map { it.sourceId to it.itemKey } }
      for (item in file.libraryGroupItems) {
        val pairs = if (item.titleKey.isNotBlank()) {
          entriesByTitleKey[item.titleKey].orEmpty()
        } else if (item.itemKey.isNotBlank()) {
          listOf(item.sourceId to item.itemKey)
        } else {
          emptyList()
        }
        for ((sourceId, itemKey) in pairs) {
          write.insertWithOnConflict(
            "library_group_items",
            null,
            db.contentValuesOf("group_id" to item.groupId, "source_id" to sourceId, "item_key" to itemKey),
            SQLiteDatabase.CONFLICT_IGNORE,
          )
        }
      }
      if (replaceBrowserData) {
        for (login in file.savedLogins) {
          val userEnc = CredentialCrypto.encrypt(login.username) ?: continue
          val passEnc = CredentialCrypto.encrypt(login.password) ?: continue
          write.insertWithOnConflict(
            "source_credentials",
            null,
            db.contentValuesOf(
              "source_id" to login.sourceId,
              "username_enc" to userEnc,
              "password_enc" to passEnc,
              "updated_at" to login.updatedAt,
            ),
            SQLiteDatabase.CONFLICT_REPLACE,
          )
        }
      }
      pruneOrphanedGroupItems(write)
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    invalidateLoginCache()
    DataRefresh.notifyChanged()
  }

  /**
   * Merges backup contents into local data without deleting current rows or
   * changing local settings. Sources match by home URL; list rows merge on
   * their unique (source_id, item_key) keys; groups match by name.
   */
  fun mergeAll(file: BackupFile) {
    val write = db.writableDatabase
    write.beginTransaction()
    try {
      val sourceMap = HashMap<Long, Long>()
      val existingByHome = HashMap<String, Long>()
      write.rawQuery("SELECT id, home_url FROM sources", null).use { c ->
        while (c.moveToNext()) existingByHome[c.getString(1).trim().lowercase()] = c.getLong(0)
      }
      for (s in file.sources) {
        val homeKey = s.homeUrl.trim().lowercase()
        val existingId = existingByHome[homeKey]
        if (existingId != null) {
          sourceMap[s.id] = existingId
          val localSynced = write.rawQuery(
            "SELECT last_sync_at FROM sources WHERE id = ?",
            arrayOf(existingId.toString()),
          ).use { c -> c.moveToFirst() && !c.isNull(0) }
          write.update(
            "sources",
            db.contentValuesOf(
              "name" to s.name,
              "library_url" to s.libraryUrl,
              "updates_url" to s.updatesUrl,
              "history_url" to s.historyUrl,
              "is_video" to s.isVideo,
              "is_novel" to s.isNovel,
              "updates_skipped" to s.updatesSkipped,
            ),
            "id = ?",
            arrayOf(existingId.toString()),
          )
          if (s.pinned) write.execSQL("UPDATE sources SET pinned = 1 WHERE id = ?", arrayOf(existingId))
          if (!s.iconUrl.isNullOrBlank()) {
            write.execSQL(
              "UPDATE sources SET icon_url = COALESCE(NULLIF(icon_url, ''), ?) WHERE id = ?",
              arrayOf(s.iconUrl, existingId),
            )
          }
          if (!localSynced) {
            write.execSQL(
              "UPDATE sources SET last_sync_at = ?, needs_login = ?, last_error = ?, last_info = ? WHERE id = ?",
              arrayOf<Any?>(s.lastSyncAt, if (s.needsLogin) 1 else 0, s.lastError, s.lastInfo, existingId),
            )
          }
        } else {
          val values = db.contentValuesOf(
            "name" to s.name,
            "home_url" to s.homeUrl,
            "library_url" to s.libraryUrl,
            "updates_url" to s.updatesUrl,
            "history_url" to s.historyUrl,
            "pinned" to s.pinned,
            "created_at" to s.createdAt,
            "last_sync_at" to s.lastSyncAt,
            "needs_login" to s.needsLogin,
            "last_error" to s.lastError,
            "last_info" to s.lastInfo,
            "icon_url" to s.iconUrl,
            "is_video" to s.isVideo,
            "is_novel" to s.isNovel,
            "updates_skipped" to s.updatesSkipped,
          )
          val idUsed = write.rawQuery(
            "SELECT 1 FROM sources WHERE id = ?",
            arrayOf(s.id.toString()),
          ).use { it.moveToFirst() }
          val newId = if (!idUsed) {
            values.put("id", s.id)
            write.insertOrThrow("sources", null, values)
            s.id
          } else {
            write.insertOrThrow("sources", null, values)
          }
          sourceMap[s.id] = newId
          existingByHome[homeKey] = newId
        }
      }

      for (l in file.library) {
        val sid = sourceMap[l.sourceId] ?: continue
        val existing = write.rawQuery(
          "SELECT id, last_seen_at FROM library_items WHERE source_id = ? AND item_key = ?",
          arrayOf(sid.toString(), l.itemKey),
        ).use { c -> if (c.moveToFirst()) c.getLong(0) to c.getLong(1) else null }
        if (existing == null) {
          write.insertOrThrow(
            "library_items",
            null,
            db.contentValuesOf(
              "source_id" to sid,
              "item_key" to l.itemKey,
              "title" to l.title,
              "url" to l.url,
              "cover" to l.cover,
              "subtitle" to l.subtitle,
              "meta" to l.meta,
              "first_seen_at" to l.firstSeenAt,
              "last_seen_at" to l.lastSeenAt,
              "progress_changed_at" to l.progressChangedAt,
            ),
          )
        } else {
          if (l.lastSeenAt >= existing.second) {
            write.update(
              "library_items",
              db.contentValuesOf(
                "title" to l.title,
                "url" to l.url,
                "cover" to l.cover,
                "subtitle" to l.subtitle,
                "meta" to l.meta,
              ),
              "id = ?",
              arrayOf(existing.first.toString()),
            )
          }
          write.execSQL(
            "UPDATE library_items SET first_seen_at = MIN(first_seen_at, ?), " +
              "last_seen_at = MAX(last_seen_at, ?), progress_changed_at = MAX(progress_changed_at, ?) WHERE id = ?",
            arrayOf(l.firstSeenAt, l.lastSeenAt, l.progressChangedAt, existing.first),
          )
        }
      }

      for (u in file.updates) {
        val sid = sourceMap[u.sourceId] ?: continue
        val existingId = write.rawQuery(
          "SELECT id FROM update_items WHERE source_id = ? AND item_key = ?",
          arrayOf(sid.toString(), u.itemKey),
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
        if (existingId == null) {
          write.insertOrThrow(
            "update_items",
            null,
            db.contentValuesOf(
              "source_id" to sid,
              "item_key" to u.itemKey,
              "title" to u.title,
              "url" to u.url,
              "cover" to u.cover,
              "subtitle" to u.subtitle,
              "meta" to u.meta,
              "first_seen_at" to u.firstSeenAt,
              "seen_at" to u.seenAt,
            ),
          )
        } else {
          write.execSQL(
            "UPDATE update_items SET title = ?, url = ?, cover = ?, subtitle = ?, meta = ?, " +
              "first_seen_at = MIN(first_seen_at, ?), seen_at = COALESCE(seen_at, ?) WHERE id = ?",
            arrayOf<Any?>(u.title, u.url, u.cover, u.subtitle, u.meta, u.firstSeenAt, u.seenAt, existingId),
          )
        }
      }

      for (h in file.history) {
        val sid = sourceMap[h.sourceId] ?: continue
        val existingId = write.rawQuery(
          "SELECT id FROM history_items WHERE source_id = ? AND item_key = ?",
          arrayOf(sid.toString(), h.itemKey),
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
        if (existingId == null) {
          write.insertOrThrow(
            "history_items",
            null,
            db.contentValuesOf(
              "source_id" to sid,
              "item_key" to h.itemKey,
              "title" to h.title,
              "url" to h.url,
              "cover" to h.cover,
              "subtitle" to h.subtitle,
              "meta" to h.meta,
              "occurred_at" to h.occurredAt,
              "last_seen_at" to h.lastSeenAt,
              "hidden" to h.hidden,
            ),
          )
        } else {
          write.execSQL(
            "UPDATE history_items SET title = ?, url = ?, cover = ?, subtitle = ?, meta = ?, " +
              "occurred_at = MAX(occurred_at, ?), last_seen_at = MAX(last_seen_at, ?), hidden = MIN(hidden, ?) WHERE id = ?",
            arrayOf<Any?>(
              h.title, h.url, h.cover, h.subtitle, h.meta,
              h.occurredAt, h.lastSeenAt, if (h.hidden) 1 else 0, existingId,
            ),
          )
        }
      }

      for (key in file.ignoredPairs) {
        write.insertWithOnConflict("ignored_pairs", null, db.contentValuesOf("pair_key" to key), SQLiteDatabase.CONFLICT_IGNORE)
      }

      for (entry in file.syncLog.sortedBy { it.at }) {
        val exists = write.rawQuery(
          "SELECT 1 FROM sync_log WHERE source_id = ? AND source_name = ? AND feed = ? AND outcome = ? AND message = ? AND at = ? LIMIT 1",
          arrayOf(
            entry.sourceId.toString(), entry.sourceName, entry.feed, entry.outcome,
            entry.message, entry.at.toString(),
          ),
        ).use { it.moveToFirst() }
        if (!exists) {
          write.insert(
            "sync_log",
            null,
            db.contentValuesOf(
              "source_id" to entry.sourceId,
              "source_name" to entry.sourceName,
              "feed" to entry.feed,
              "outcome" to entry.outcome,
              "message" to entry.message,
              "at" to entry.at,
            ),
          )
        }
      }
      write.execSQL(
        "DELETE FROM sync_log WHERE id NOT IN (" +
          "SELECT id FROM sync_log ORDER BY at DESC, id DESC LIMIT 400)",
      )

      val groupMap = HashMap<Long, Long>()
      val existingGroups = HashMap<String, Long>()
      write.rawQuery("SELECT id, name FROM library_groups", null).use { c ->
        while (c.moveToNext()) existingGroups[c.getString(1).trim().lowercase()] = c.getLong(0)
      }
      for (group in file.libraryGroups) {
        val nameKey = group.name.trim().lowercase()
        val existingId = existingGroups[nameKey]
        if (existingId != null) {
          groupMap[group.id] = existingId
        } else {
          val newId = write.insertOrThrow(
            "library_groups",
            null,
            db.contentValuesOf("name" to group.name.trim(), "created_at" to group.createdAt),
          )
          groupMap[group.id] = newId
          existingGroups[nameKey] = newId
        }
      }
      val sourceMedia = file.sources.associate { it.id to MediaType.of(it.isVideo, it.isNovel) }
      val entriesByTitleKey = file.library.groupBy { item ->
        LibraryGrouping.titleKey(item.title, sourceMedia[item.sourceId] ?: MediaType.MANGA)
      }.mapValues { (_, items) -> items.map { it.sourceId to it.itemKey } }
      for (item in file.libraryGroupItems) {
        val gid = groupMap[item.groupId] ?: continue
        val pairs = if (item.titleKey.isNotBlank()) {
          entriesByTitleKey[item.titleKey].orEmpty()
        } else if (item.itemKey.isNotBlank()) {
          listOf(item.sourceId to item.itemKey)
        } else {
          emptyList()
        }
        for ((originalSourceId, itemKey) in pairs) {
          val sid = sourceMap[originalSourceId] ?: continue
          write.insertWithOnConflict(
            "library_group_items",
            null,
            db.contentValuesOf("group_id" to gid, "source_id" to sid, "item_key" to itemKey),
            SQLiteDatabase.CONFLICT_IGNORE,
          )
        }
      }
      if (file.settings.includeBrowserData) {
        for (login in file.savedLogins) {
          val sid = sourceMap[login.sourceId] ?: continue
          val existingUpdated = write.rawQuery(
            "SELECT updated_at FROM source_credentials WHERE source_id = ?",
            arrayOf(sid.toString()),
          ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
          if (existingUpdated != null && existingUpdated > login.updatedAt) continue
          val userEnc = CredentialCrypto.encrypt(login.username) ?: continue
          val passEnc = CredentialCrypto.encrypt(login.password) ?: continue
          write.insertWithOnConflict(
            "source_credentials",
            null,
            db.contentValuesOf(
              "source_id" to sid,
              "username_enc" to userEnc,
              "password_enc" to passEnc,
              "updated_at" to login.updatedAt,
            ),
            SQLiteDatabase.CONFLICT_REPLACE,
          )
        }
      }
      pruneOrphanedGroupItems(write)
      write.setTransactionSuccessful()
    } finally {
      write.endTransaction()
    }
    invalidateLoginCache()
    DataRefresh.notifyChanged()
  }

  // ----------------------------------------------------------------- cursor

  private fun Cursor.toSource(): Source = Source(
    id = getLong(0),
    name = getString(1),
    homeUrl = getString(2),
    libraryUrl = getStringOrNull(3),
    updatesUrl = getStringOrNull(4),
    historyUrl = getStringOrNull(5),
    pinned = getInt(6) != 0,
    createdAt = getLong(7),
    lastSyncAt = getLongOrNull(8),
    needsLogin = getInt(9) != 0,
    lastError = getStringOrNull(10),
    lastInfo = getStringOrNull(11),
    iconUrl = getStringOrNull(12),
    isAnime = getInt(13) != 0,
    isNovel = getInt(14) != 0,
    updatesSkipped = getInt(15) != 0,
  )

  private fun Cursor.toLibraryItem(): LibraryItem {
    val isAnime = getInt(13) != 0
    val isNovel = getInt(14) != 0
    return LibraryItem(
      id = getLong(0),
      sourceId = getLong(1),
      itemKey = getString(2),
      title = getString(3),
      url = getString(4),
      cover = getString(5),
      subtitle = ChapterText.formatProgress(getString(6), isAnime),
      meta = getString(7),
      firstSeenAt = getLong(8),
      lastSeenAt = getLong(9),
      sourceName = getString(10),
      sourcePinned = getInt(11) != 0,
      sourceIconUrl = getStringOrNull(12).orEmpty(),
      sourceIsAnime = isAnime,
      sourceIsNovel = isNovel,
      progressChangedAt = getLong(15),
    )
  }

  private fun Cursor.toUpdateItem(): UpdateItem {
    // Updates columns: ... seen_at(9), s.name(10), s.is_video(11), s.is_novel(12).
    val isAnime = getInt(11) != 0
    val isNovel = getInt(12) != 0
    return UpdateItem(
      id = getLong(0),
      sourceId = getLong(1),
      itemKey = getString(2),
      title = getString(3),
      url = getString(4),
      cover = getString(5),
      subtitle = ChapterText.formatProgress(getString(6), isAnime),
      meta = getString(7),
      firstSeenAt = getLong(8),
      seenAt = getLongOrNull(9),
      sourceName = getString(10),
      sourceIsAnime = isAnime,
      sourceIsNovel = isNovel,
    )
  }

  private fun Cursor.toHistoryItem(): HistoryItem {
    val isAnime = getInt(12) != 0
    val isNovel = getInt(13) != 0
    return HistoryItem(
      id = getLong(0),
      sourceId = getLong(1),
      itemKey = getString(2),
      title = getString(3),
      url = getString(4),
      cover = getString(5),
      subtitle = ChapterText.formatProgress(getString(6), isAnime),
      meta = getString(7),
      occurredAt = getLong(8),
      lastSeenAt = getLong(9),
      hidden = getInt(10) != 0,
      sourceName = getString(11),
      sourceIsAnime = isAnime,
      sourceIsNovel = isNovel,
    )
  }

  private fun Cursor.toSyncLogEntry(): SyncLogEntry = SyncLogEntry(
    id = getLong(0),
    sourceId = getLong(1),
    sourceName = getString(2),
    feed = getString(3),
    outcome = getString(4),
    message = getString(5),
    at = getLong(6),
  )

  private fun Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)
  private fun Cursor.getLongOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)
}
