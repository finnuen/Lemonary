package com.finnuen.lemonary

import com.finnuen.lemonary.data.SearchResultItem
import com.finnuen.lemonary.util.SearchResults
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchResultsTest {
  private fun item(id: Int, anime: Boolean, novel: Boolean = false) = SearchResultItem(
    sourceId = if (anime) 2 else if (novel) 3 else 1,
    sourceName = if (anime) "Example Anime" else if (novel) "Example Novel" else "Example Manga",
    sourceIsAnime = anime,
    sourceIsNovel = novel,
    title = "Title $id",
    url = "https://example.org/title/$id",
  )

  @Test
  fun splitsMangaThenAnimeThenNovel() {
    val items = listOf(item(1, true), item(2, false), item(3, true), item(4, false), item(5, false, novel = true))
    val sections = SearchResults.splitByMedia(items)
    assertEquals(listOf("Title 2", "Title 4"), sections.manga.map { it.title })
    assertEquals(listOf("Title 1", "Title 3"), sections.anime.map { it.title })
    assertEquals(listOf("Title 5"), sections.novel.map { it.title })
  }

  @Test
  fun collapsedLimitIsThreeRowsAtLibraryColumns() {
    assertEquals(6, SearchResults.collapsedLimit(2))
    assertEquals(9, SearchResults.collapsedLimit(3))
    assertEquals(12, SearchResults.collapsedLimit(4))
    assertEquals(6, SearchResults.visibleCount(total = 20, columns = 2, expanded = false))
    assertEquals(20, SearchResults.visibleCount(total = 20, columns = 2, expanded = true))
  }

  @Test
  fun dedupesBySourceUrlAndTitle() {
    val a = item(1, false)
    val duplicate = a.copy()
    val other = item(2, false)
    assertEquals(listOf(a, other), SearchResults.dedupe(listOf(a, duplicate, other)))
  }

  private fun sourceItem(sourceId: Long, n: Int, anime: Boolean = false) = SearchResultItem(
    sourceId = sourceId,
    sourceName = "Source $sourceId",
    sourceIsAnime = anime,
    title = "S$sourceId-$n",
    url = "https://example.org/s$sourceId/$n",
  )

  @Test
  fun blendsSourcesRoundRobin() {
    val items = listOf(
      sourceItem(1, 1), sourceItem(1, 2), sourceItem(1, 3),
      sourceItem(2, 1), sourceItem(2, 2), sourceItem(2, 3),
      sourceItem(3, 1), sourceItem(3, 2), sourceItem(3, 3),
    )
    assertEquals(
      listOf("S1-1", "S2-1", "S3-1", "S1-2", "S2-2", "S3-2", "S1-3", "S2-3", "S3-3"),
      SearchResults.blendBySource(items).map { it.title },
    )
  }

  @Test
  fun blendHandlesUnevenSourceLengths() {
    val items = listOf(
      sourceItem(1, 1), sourceItem(1, 2), sourceItem(1, 3),
      sourceItem(2, 1),
      sourceItem(3, 1), sourceItem(3, 2),
    )
    assertEquals(
      listOf("S1-1", "S2-1", "S3-1", "S1-2", "S3-2", "S1-3"),
      SearchResults.blendBySource(items).map { it.title },
    )
  }
}
