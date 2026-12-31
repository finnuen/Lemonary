package com.finnuen.lemonary.util

import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.data.SearchResultItem

/** Pure shaping for unified search results shown in Browse. */
object SearchResults {
  fun dedupe(items: List<SearchResultItem>): List<SearchResultItem> {
    val seen = HashSet<String>()
    val out = ArrayList<SearchResultItem>(items.size)
    for (item in items) {
      val key = "${item.sourceId}|${item.url}|${item.title}"
      if (seen.add(key)) out.add(item)
    }
    return out
  }

  /** One list per media section, in Browse order: Manga, Anime, Novel. */
  data class MediaSections(
    val manga: List<SearchResultItem>,
    val anime: List<SearchResultItem>,
    val novel: List<SearchResultItem>,
  )

  /** Split results into Manga, Anime and Novel sections for Browse. */
  fun splitByMedia(items: List<SearchResultItem>): MediaSections {
    val manga = ArrayList<SearchResultItem>()
    val anime = ArrayList<SearchResultItem>()
    val novel = ArrayList<SearchResultItem>()
    for (item in items) {
      when (item.mediaType) {
        MediaType.MANGA -> manga.add(item)
        MediaType.ANIME -> anime.add(item)
        MediaType.NOVEL -> novel.add(item)
      }
    }
    return MediaSections(manga, anime, novel)
  }

  /**
   * Round-robin interleave results by source so cards read A B C A B C instead
   * of AAABBBCCC. Source groups keep their first-seen order and each source's
   * own result order; shorter lists simply drop out of later rounds.
   */
  fun blendBySource(items: List<SearchResultItem>): List<SearchResultItem> {
    if (items.size <= 1) return items
    val groups = LinkedHashMap<Long, MutableList<SearchResultItem>>()
    for (item in items) {
      groups.getOrPut(item.sourceId) { ArrayList() }.add(item)
    }
    if (groups.size <= 1) return items
    val lists = groups.values.toList()
    val out = ArrayList<SearchResultItem>(items.size)
    var round = 0
    while (out.size < items.size) {
      var added = false
      for (list in lists) {
        if (round < list.size) {
          out.add(list[round])
          added = true
        }
      }
      if (!added) break
      round++
    }
    return out
  }

  /** Three grid rows at the current Library column count (2, 3 or 4 columns). */
  fun collapsedLimit(columns: Int): Int = columns.coerceIn(2, 4) * 3

  fun visibleCount(total: Int, columns: Int, expanded: Boolean): Int =
    if (expanded) total else minOf(total, collapsedLimit(columns))
}
