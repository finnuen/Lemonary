package com.finnuen.lemonary.util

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

  /** Manga first, then anime, matching the Browse site sections. */
  fun splitByMedia(items: List<SearchResultItem>): Pair<List<SearchResultItem>, List<SearchResultItem>> {
    val manga = ArrayList<SearchResultItem>()
    val anime = ArrayList<SearchResultItem>()
    for (item in items) {
      if (item.sourceIsAnime) anime.add(item) else manga.add(item)
    }
    return manga to anime
  }

  /** Three grid rows at the current Library column count (2, 3 or 4 columns). */
  fun collapsedLimit(columns: Int): Int = columns.coerceIn(2, 4) * 3

  fun visibleCount(total: Int, columns: Int, expanded: Boolean): Int =
    if (expanded) total else minOf(total, collapsedLimit(columns))
}
