package com.finnuen.lemonary

import com.finnuen.lemonary.data.LibraryItem
import com.finnuen.lemonary.data.LibraryMediaSeparation
import com.finnuen.lemonary.data.LibrarySort
import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.data.SeriesGroup
import com.finnuen.lemonary.util.LibraryOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryOrderTest {
  private fun group(id: Long, title: String, changed: Long = 0, read: Long? = null): SeriesGroup {
    val item = LibraryItem(
      id = id,
      sourceId = 1,
      title = title,
      progressChangedAt = changed,
      lastReadAt = read,
    )
    return SeriesGroup("g$id", listOf(item))
  }

  @Test
  fun sortsByTitleAlphabetically() {
    val groups = listOf(group(1, "Zeta"), group(2, "alpha"), group(3, "Beta"))
    assertEquals(listOf("alpha", "Beta", "Zeta"), LibraryOrder.sort(groups, LibrarySort.TITLE).map { it.primary.title })
  }

  @Test
  fun sortsRecentlyUpdatedFirst() {
    val groups = listOf(group(1, "A", changed = 10), group(2, "B", changed = 30), group(3, "C", changed = 20))
    assertEquals(listOf("B", "C", "A"), LibraryOrder.sort(groups, LibrarySort.UPDATED).map { it.primary.title })
  }

  @Test
  fun sortsRecentlyReadFirstWithUnreadLast() {
    val groups = listOf(group(1, "A", read = null), group(2, "B", read = 100), group(3, "C", read = 300))
    assertEquals(listOf("C", "B", "A"), LibraryOrder.sort(groups, LibrarySort.READ).map { it.primary.title })
  }

  @Test
  fun supportsDescendingDirection() {
    val groups = listOf(group(1, "A"), group(2, "B"), group(3, "C"))
    assertEquals(listOf("C", "B", "A"), LibraryOrder.sort(groups, LibrarySort.TITLE, descending = true).map { it.primary.title })
  }

  @Test
  fun separatesMangaFirstOrAnimeFirstAlongsideActiveSort() {
    fun withMedia(id: Long, title: String, media: MediaType, subtitle: String): SeriesGroup {
      val item = LibraryItem(
        id = id,
        sourceId = 1,
        title = title,
        sourceIsAnime = media == MediaType.ANIME,
        sourceIsNovel = media == MediaType.NOVEL,
        subtitle = subtitle,
      )
      return SeriesGroup("g$id", listOf(item))
    }
    val groups = listOf(
      withMedia(1, "Manga A", MediaType.MANGA, "Chapter 1 / 5"),
      withMedia(2, "Anime A", MediaType.ANIME, "Episode 1 / 10"),
      withMedia(3, "Manga B", MediaType.MANGA, "Chapter 1 / 2"),
      withMedia(4, "Anime B", MediaType.ANIME, "Episode 1 / 3"),
      withMedia(5, "Novel A", MediaType.NOVEL, "Chapter 1 / 20"),
    )
    val mangaFirst = LibraryOrder.sort(groups, LibrarySort.UNREAD, descending = true, separation = LibraryMediaSeparation.MANGA_FIRST)
    assertEquals(listOf("Manga A", "Manga B", "Anime A", "Anime B", "Novel A"), mangaFirst.map { it.primary.title })
    val animeFirst = LibraryOrder.sort(groups, LibrarySort.UNREAD, descending = true, separation = LibraryMediaSeparation.ANIME_FIRST)
    assertEquals(listOf("Anime A", "Anime B", "Manga A", "Manga B", "Novel A"), animeFirst.map { it.primary.title })
    val off = LibraryOrder.sort(groups, LibrarySort.UNREAD, descending = true, separation = LibraryMediaSeparation.OFF)
    assertEquals(listOf("Novel A", "Anime A", "Manga A", "Anime B", "Manga B"), off.map { it.primary.title })
  }

  @Test
  fun unreadCountSortUsesRemainingChapters() {
    fun withSub(id: Long, title: String, subtitle: String): SeriesGroup {
      val item = LibraryItem(id = id, sourceId = 1, title = title, subtitle = subtitle)
      return SeriesGroup("g$id", listOf(item))
    }
    val groups = listOf(
      withSub(1, "A", "Chapter 1 / 10"),
      withSub(2, "B", "Chapter 1 / 3"),
      withSub(3, "C", "12"),
    )
    assertEquals(listOf("A", "B", "C"), LibraryOrder.sort(groups, LibrarySort.UNREAD, descending = true).map { it.primary.title })
    assertEquals(listOf("C", "B", "A"), LibraryOrder.sort(groups, LibrarySort.UNREAD, descending = false).map { it.primary.title })
  }
}
