package com.finnuen.lemonary.util

import com.finnuen.lemonary.data.DuplicateGrouper
import com.finnuen.lemonary.data.LibraryMediaSeparation
import com.finnuen.lemonary.data.LibrarySort
import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.data.SeriesGroup

/** Pure ordering for Library groups: title, recently updated/read, unread count. */
object LibraryOrder {
  private class Row(
    val group: SeriesGroup,
    val media: Int,
    val metric: Long,
    val unread: Int,
    val normalizedTitle: String,
    val lowerTitle: String,
    val id: Long,
  )

  fun sort(
    groups: List<SeriesGroup>,
    sort: LibrarySort,
    descending: Boolean = sort.defaultDescending,
    separation: LibraryMediaSeparation = LibraryMediaSeparation.OFF,
  ): List<SeriesGroup> {
    if (groups.isEmpty()) return groups
    // Decorate once so the comparator never recomputes normalize() or scans a
    // group's entries during the O(n log n) comparisons.
    val rows = groups.map { group ->
      val primary = group.primary
      val media = when (separation) {
        LibraryMediaSeparation.OFF -> 0
        LibraryMediaSeparation.MANGA_FIRST -> when (primary.mediaType) {
          MediaType.MANGA -> 0
          MediaType.ANIME -> 1
          MediaType.NOVEL -> 2
        }
        LibraryMediaSeparation.ANIME_FIRST -> when (primary.mediaType) {
          MediaType.ANIME -> 0
          MediaType.MANGA -> 1
          MediaType.NOVEL -> 2
        }
      }
      val metric = when (sort) {
        LibrarySort.UPDATED -> group.entries.maxOf { it.progressChangedAt }
        LibrarySort.READ -> group.entries.maxOf { it.lastReadAt ?: 0L }
        else -> 0L
      }
      val unread = if (sort == LibrarySort.UNREAD) {
        group.entries.maxOfOrNull { ChapterText.remaining(it.subtitle) ?: 0 } ?: 0
      } else {
        0
      }
      Row(
        group = group,
        media = media,
        metric = metric,
        unread = unread,
        normalizedTitle = DuplicateGrouper.normalize(primary.title),
        lowerTitle = primary.title.lowercase(),
        id = primary.id,
      )
    }
    val comparator = Comparator<Row> { a, b ->
      var c = a.media.compareTo(b.media)
      if (c != 0) return@Comparator c
      if (sort != LibrarySort.TITLE) {
        c = if (sort == LibrarySort.UNREAD) a.unread.compareTo(b.unread) else a.metric.compareTo(b.metric)
        if (c != 0) return@Comparator if (descending) -c else c
      }
      c = a.normalizedTitle.compareTo(b.normalizedTitle)
      if (c != 0) return@Comparator if (descending) -c else c
      c = a.lowerTitle.compareTo(b.lowerTitle)
      if (c != 0) return@Comparator if (descending) -c else c
      c = a.id.compareTo(b.id)
      if (descending) -c else c
    }
    return rows.sortedWith(comparator).map { it.group }
  }
}
