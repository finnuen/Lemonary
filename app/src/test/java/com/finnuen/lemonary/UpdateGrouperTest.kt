package com.finnuen.lemonary

import com.finnuen.lemonary.data.UpdateItem
import com.finnuen.lemonary.util.UpdateGrouper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateGrouperTest {
  private fun item(
    id: Long,
    sourceId: Long,
    sourceName: String,
    title: String,
    subtitle: String,
    at: Long = id,
    anime: Boolean = false,
    novel: Boolean = false,
  ) = UpdateItem(
    id = id,
    sourceId = sourceId,
    title = title,
    subtitle = subtitle,
    firstSeenAt = at,
    sourceName = sourceName,
    sourceIsAnime = anime,
    sourceIsNovel = novel,
  )

  @Test
  fun mergesSameTitleAndChapterFromDifferentSitesAndJoinsSourceNames() {
    val groups = UpdateGrouper.group(
      listOf(
        item(1, 1, "Site B", "Example Series", "Chapter 5", at = 10),
        item(2, 2, "Site A", "Example Series", "Chapter 5", at = 20),
      ),
    )
    assertEquals(1, groups.size)
    val group = groups.single()
    assertEquals(2, group.entries.size)
    assertEquals("Site A · Site B", group.sourceLabel)
    assertEquals(2L, group.primary.id)
    assertTrue(group.hasUnread)
  }

  @Test
  fun keepsDifferentChaptersSeparate() {
    val groups = UpdateGrouper.group(
      listOf(
        item(1, 1, "Site A", "Example Series", "Chapter 5"),
        item(2, 1, "Site A", "Example Series", "Chapter 6"),
      ),
    )
    assertEquals(2, groups.size)
  }

  @Test
  fun neverMergesAnimeAndMangaOrNovelUpdates() {
    val groups = UpdateGrouper.group(
      listOf(
        item(1, 1, "A", "Example Series", "Chapter 5", anime = false),
        item(2, 2, "B", "Example Series", "Chapter 5", anime = true),
        item(3, 3, "C", "Example Series", "Chapter 5", novel = true),
      ),
    )
    assertEquals(3, groups.size)
  }

  @Test
  fun normalizesChapterAbbreviations() {
    val groups = UpdateGrouper.group(
      listOf(
        item(1, 1, "A", "Example Series", "Ch. 10"),
        item(2, 2, "B", "Example Series", "Chapter 10"),
      ),
    )
    assertEquals(1, groups.size)
    assertEquals("A · B", groups.single().sourceLabel)
  }
}
