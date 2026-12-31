package com.finnuen.lemonary.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class LemonaryDatabase(
  context: Context,
  dbName: String = "lemonary.db",
) : SQLiteOpenHelper(
  context.applicationContext,
  dbName,
  null,
  12,
) {
  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE sources (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL,
        home_url TEXT NOT NULL,
        library_url TEXT,
        updates_url TEXT,
        history_url TEXT,
        pinned INTEGER NOT NULL DEFAULT 0,
        created_at INTEGER NOT NULL,
        last_sync_at INTEGER,
        needs_login INTEGER NOT NULL DEFAULT 0,
        last_error TEXT,
        last_info TEXT,
        icon_url TEXT,
        is_video INTEGER NOT NULL DEFAULT 0,
        is_novel INTEGER NOT NULL DEFAULT 0,
        updates_skipped INTEGER NOT NULL DEFAULT 0
      )
      """.trimIndent(),
    )
    db.execSQL(
      """
      CREATE TABLE library_items (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        source_id INTEGER NOT NULL,
        item_key TEXT NOT NULL,
        title TEXT NOT NULL,
        url TEXT NOT NULL DEFAULT '',
        cover TEXT NOT NULL DEFAULT '',
        subtitle TEXT NOT NULL DEFAULT '',
        meta TEXT NOT NULL DEFAULT '',
        first_seen_at INTEGER NOT NULL,
        last_seen_at INTEGER NOT NULL,
        progress_changed_at INTEGER NOT NULL DEFAULT 0,
        UNIQUE(source_id, item_key)
      )
      """.trimIndent(),
    )
    db.execSQL(
      """
      CREATE TABLE update_items (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        source_id INTEGER NOT NULL,
        item_key TEXT NOT NULL,
        title TEXT NOT NULL,
        url TEXT NOT NULL DEFAULT '',
        cover TEXT NOT NULL DEFAULT '',
        subtitle TEXT NOT NULL DEFAULT '',
        meta TEXT NOT NULL DEFAULT '',
        first_seen_at INTEGER NOT NULL,
        seen_at INTEGER,
        UNIQUE(source_id, item_key)
      )
      """.trimIndent(),
    )
    db.execSQL(
      """
      CREATE TABLE history_items (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        source_id INTEGER NOT NULL,
        item_key TEXT NOT NULL,
        title TEXT NOT NULL,
        url TEXT NOT NULL DEFAULT '',
        cover TEXT NOT NULL DEFAULT '',
        subtitle TEXT NOT NULL DEFAULT '',
        meta TEXT NOT NULL DEFAULT '',
        occurred_at INTEGER NOT NULL,
        last_seen_at INTEGER NOT NULL,
        hidden INTEGER NOT NULL DEFAULT 0,
        UNIQUE(source_id, item_key)
      )
      """.trimIndent(),
    )
    db.execSQL("CREATE TABLE ignored_pairs (pair_key TEXT PRIMARY KEY NOT NULL)")
    db.execSQL(
      """
      CREATE TABLE sync_log (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        source_id INTEGER NOT NULL,
        source_name TEXT NOT NULL,
        feed TEXT NOT NULL,
        outcome TEXT NOT NULL,
        message TEXT NOT NULL,
        at INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    db.execSQL(
      """
      CREATE TABLE library_groups (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL,
        created_at INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    db.execSQL(
      """
      CREATE TABLE library_group_items (
        group_id INTEGER NOT NULL,
        source_id INTEGER NOT NULL,
        item_key TEXT NOT NULL,
        PRIMARY KEY(group_id, source_id, item_key)
      )
      """.trimIndent(),
    )
    db.execSQL(
      """
      CREATE TABLE source_credentials (
        source_id INTEGER PRIMARY KEY NOT NULL,
        username_enc TEXT NOT NULL,
        password_enc TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    db.execSQL("CREATE INDEX idx_library_source ON library_items(source_id)")
    db.execSQL("CREATE INDEX idx_updates_seen ON update_items(first_seen_at)")
    db.execSQL("CREATE INDEX idx_history_time ON history_items(occurred_at)")
    db.execSQL("CREATE INDEX idx_sync_log_at ON sync_log(at)")
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    if (oldVersion < 2) {
      // Adds the non-error note shown when a list page is simply empty.
      db.execSQL("ALTER TABLE sources ADD COLUMN last_info TEXT")
    }
    if (oldVersion < 3) {
      // Adds the site icon discovered from the home page's icon links.
      db.execSQL("ALTER TABLE sources ADD COLUMN icon_url TEXT")
    }
    if (oldVersion < 4) {
      // Marks a source as an anime site (Episode wording, play icon, anime filter).
      db.execSQL("ALTER TABLE sources ADD COLUMN is_video INTEGER NOT NULL DEFAULT 0")
    }
    if (oldVersion < 5) {
      // Explicitly records that a site has no updates page to link. Existing
      // synced sources that already had Library + History but no Updates are
      // treated as skipped so the mandatory setup flow does not strand them.
      db.execSQL("ALTER TABLE sources ADD COLUMN updates_skipped INTEGER NOT NULL DEFAULT 0")
      db.execSQL(
        "UPDATE sources SET updates_skipped = 1 " +
          "WHERE library_url IS NOT NULL AND TRIM(library_url) <> '' " +
          "AND history_url IS NOT NULL AND TRIM(history_url) <> '' " +
          "AND (updates_url IS NULL OR TRIM(updates_url) = '') " +
          "AND last_sync_at IS NOT NULL",
      )
    }
    if (oldVersion < 6) {
      // Records when a library row's chapter/episode label last changed (for
      // "Recently updated" sorting) and adds the readable sync activity log.
      db.execSQL("ALTER TABLE library_items ADD COLUMN progress_changed_at INTEGER NOT NULL DEFAULT 0")
      db.execSQL("UPDATE library_items SET progress_changed_at = last_seen_at WHERE progress_changed_at = 0")
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS sync_log (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          source_id INTEGER NOT NULL,
          source_name TEXT NOT NULL,
          feed TEXT NOT NULL,
          outcome TEXT NOT NULL,
          message TEXT NOT NULL,
          at INTEGER NOT NULL
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS idx_sync_log_at ON sync_log(at)")
    }
    if (oldVersion < 7) {
      // Client-side visual Library groups and their card memberships.
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS library_groups (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          name TEXT NOT NULL,
          created_at INTEGER NOT NULL
        )
        """.trimIndent(),
      )
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS library_group_items (
          group_id INTEGER NOT NULL,
          source_id INTEGER NOT NULL,
          item_key TEXT NOT NULL,
          PRIMARY KEY(group_id, source_id, item_key)
        )
        """.trimIndent(),
      )
    }
    if (oldVersion < 8) {
      // Drop visual group memberships whose Library card no longer exists.
      db.execSQL(
        "DELETE FROM library_group_items WHERE NOT EXISTS (" +
          "SELECT 1 FROM library_items li WHERE li.source_id = library_group_items.source_id " +
          "AND li.item_key = library_group_items.item_key)",
      )
    }
    if (oldVersion < 9) {
      // Optional saved site logins, encrypted with Android Keystore.
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS source_credentials (
          source_id INTEGER PRIMARY KEY NOT NULL,
          username_enc TEXT NOT NULL,
          password_enc TEXT NOT NULL,
          updated_at INTEGER NOT NULL
        )
        """.trimIndent(),
      )
    }
    if (oldVersion < 11) {
      // v10 briefly stored one group per title key. Return to entry-keyed
      // memberships (a title can be in several groups); map v10 title rows
      // back to every matching Library entry before dropping that table.
      // Databases older than v10 still have library_group_items untouched.
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS library_group_items (
          group_id INTEGER NOT NULL,
          source_id INTEGER NOT NULL,
          item_key TEXT NOT NULL,
          PRIMARY KEY(group_id, source_id, item_key)
        )
        """.trimIndent(),
      )
      val groupsByTitleKey = LinkedHashMap<String, MutableList<Long>>()
      runCatching {
        db.rawQuery(
          "SELECT group_id, title_key FROM library_group_titles ORDER BY group_id ASC, title_key ASC",
          null,
        ).use { c ->
          while (c.moveToNext()) {
            val key = c.getString(1)
            if (key.isNotBlank()) groupsByTitleKey.getOrPut(key) { mutableListOf() } += c.getLong(0)
          }
        }
      }
      if (groupsByTitleKey.isNotEmpty()) {
        runCatching {
          db.rawQuery(
            "SELECT li.source_id, li.item_key, li.title, s.is_video FROM library_items li " +
              "JOIN sources s ON s.id = li.source_id",
            null,
          ).use { c ->
            val rows = mutableListOf<Triple<Long, Long, String>>()
            while (c.moveToNext()) {
              val key = LibraryGrouping.titleKey(c.getString(2), c.getInt(3) != 0)
              val groups = groupsByTitleKey[key] ?: continue
              for (groupId in groups) rows += Triple(groupId, c.getLong(0), c.getString(1))
            }
            for ((groupId, sourceId, itemKey) in rows) {
              db.insertWithOnConflict(
                "library_group_items",
                null,
                contentValuesOf("group_id" to groupId, "source_id" to sourceId, "item_key" to itemKey),
                SQLiteDatabase.CONFLICT_IGNORE,
              )
            }
          }
        }
      }
      db.execSQL("DROP TABLE IF EXISTS library_group_titles")
    }
    if (oldVersion < 12) {
      // A site is Manga by default, Anime when is_video is set, or Novel when
      // is_novel is set. Existing sources keep their anime/manga category.
      db.execSQL("ALTER TABLE sources ADD COLUMN is_novel INTEGER NOT NULL DEFAULT 0")
    }
  }

  fun contentValuesOf(vararg pairs: Pair<String, Any?>): ContentValues = ContentValues().apply {
    for ((key, value) in pairs) {
      when (value) {
        null -> putNull(key)
        is String -> put(key, value)
        is Long -> put(key, value)
        is Int -> put(key, value)
        is Boolean -> put(key, if (value) 1 else 0)
        else -> put(key, value.toString())
      }
    }
  }
}
