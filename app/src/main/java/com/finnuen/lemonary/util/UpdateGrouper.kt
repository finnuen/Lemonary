package com.finnuen.lemonary.util

import com.finnuen.lemonary.data.DuplicateGrouper
import com.finnuen.lemonary.data.UpdateItem

/** One Updates row: duplicates from different sites folded together. */
data class UpdateGroup(
  val key: String,
  val entries: List<UpdateItem>,
) {
  val primary: UpdateItem get() = entries.first()
  val sourceLabel: String
    get() = entries.map { it.sourceName }.distinct().sortedBy { it.lowercase() }.joinToString(" · ")
  val hasUnread: Boolean get() = entries.any { it.seenAt == null }
}

/**
 * Folds duplicate Updates entries: same normalized series title, same media
 * type and the same chapter/episode label from different sites. The row's
 * source line shows every matched source joined with " · ".
 */
object UpdateGrouper {
  fun group(items: List<UpdateItem>): List<UpdateGroup> {
    if (items.isEmpty()) return emptyList()
    val map = LinkedHashMap<String, MutableList<UpdateItem>>()
    for (item in items) {
      map.getOrPut(keyOf(item)) { mutableListOf() }.add(item)
    }
    return map.entries
      .map { (key, list) ->
        val sorted = list.sortedWith(
          compareByDescending<UpdateItem> { it.firstSeenAt }.thenByDescending { it.id },
        )
        UpdateGroup(key, sorted)
      }
      .sortedWith(
        compareByDescending<UpdateGroup> { it.primary.firstSeenAt }.thenByDescending { it.primary.id },
      )
  }

  fun keyOf(item: UpdateItem): String {
    val title = DuplicateGrouper.normalize(item.title)
    val progress = DuplicateGrouper.normalize(ChapterText.formatProgress(item.subtitle, item.sourceIsAnime))
    return "$title|${item.sourceIsAnime}|$progress"
  }
}
