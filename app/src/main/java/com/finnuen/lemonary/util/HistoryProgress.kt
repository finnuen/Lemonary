package com.finnuen.lemonary.util

import com.finnuen.lemonary.data.HistoryItem
import com.finnuen.lemonary.data.LibraryItem
import java.net.URI
import java.util.Locale

/**
 * Display-only fallback for library cards whose own label carries no current/
 * total pair (for example a watchlist card that only says "12"). Such a card
 * borrows the subtitle of the newest matching history row from the same source
 * that does carry a pair ("Episode 2/12"), so the card can show its remaining
 * count badge. Stored library rows and item keys are never changed.
 *
 * Also attaches [LibraryItem.lastReadAt] from the newest matching history row
 * (hidden or visible; hiding only removes a row from the History tab) for the
 * "Recently read" sort.
 */
object HistoryProgress {
  fun apply(library: List<LibraryItem>, history: List<HistoryItem>): List<LibraryItem> {
    if (library.isEmpty() || history.isEmpty()) return library
    val progressByPath = HashMap<String, String>()
    val progressByTitle = HashMap<String, String>()
    val readByPath = HashMap<String, Long>()
    val readByTitle = HashMap<String, Long>()
    // History arrives newest first; keep the first (newest) usable label.
    for (item in history) {
      val path = pathKey(item.sourceId, item.url)
      val title = titleKey(item.sourceId, item.title)
      if (path != null) readByPath.putIfAbsent(path, item.occurredAt)
      readByTitle.putIfAbsent(title, item.occurredAt)
      if (!ChapterText.hasProgress(item.subtitle)) continue
      if (path != null) progressByPath.putIfAbsent(path, item.subtitle)
      progressByTitle.putIfAbsent(title, item.subtitle)
    }
    return library.map { entry ->
      val path = pathKey(entry.sourceId, entry.url)
      val title = titleKey(entry.sourceId, entry.title)
      val readAt = path?.let { readByPath[it] } ?: readByTitle[title]
      val subtitle = if (ChapterText.hasProgress(entry.subtitle)) {
        entry.subtitle
      } else {
        val match = path?.let { progressByPath[it] } ?: progressByTitle[title]
        match ?: entry.subtitle
      }
      if (subtitle == entry.subtitle && readAt == null) entry
      else entry.copy(subtitle = subtitle, lastReadAt = readAt ?: entry.lastReadAt)
    }
  }

  private fun pathKey(sourceId: Long, url: String): String? {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
    val path = (uri.path ?: "").trimEnd('/')
    if (host.isEmpty() || path.isEmpty()) return null
    return "$sourceId|$host$path"
  }

  private fun titleKey(sourceId: Long, title: String): String {
    val normalized = title.trim().lowercase(Locale.ROOT).replace(whitespace, " ")
    return "$sourceId|$normalized"
  }

  private val whitespace = Regex("""\s+""")
}
