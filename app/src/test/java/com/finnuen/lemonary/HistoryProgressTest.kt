package com.finnuen.lemonary

import com.finnuen.lemonary.data.HistoryItem
import com.finnuen.lemonary.data.LibraryItem
import com.finnuen.lemonary.util.HistoryProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryProgressTest {
  private fun lib(source: Long, title: String, url: String, subtitle: String) = LibraryItem(
    id = 1,
    sourceId = source,
    title = title,
    url = url,
    subtitle = subtitle,
  )

  private fun hist(source: Long, title: String, url: String, subtitle: String, occurredAt: Long = 1) = HistoryItem(
    id = 1,
    sourceId = source,
    title = title,
    url = url,
    subtitle = subtitle,
    occurredAt = occurredAt,
  )

  @Test
  fun borrowsProgressFromHistoryWhenLibraryOnlyHasATotal() {
    val library = listOf(lib(3, "Example Series", "https://example.org/watch/abc/show", "12"))
    val history = listOf(
      hist(3, "Example Series", "https://example.org/watch/abc/show?ep=2", "Episode 2/12"),
    )
    val merged = HistoryProgress.apply(library, history)
    assertEquals("Episode 2/12", merged.single().subtitle)
  }

  @Test
  fun keepsLibraryLabelWhenItAlreadyHasAProgressPair() {
    val library = listOf(lib(1, "Title", "https://example.org/title/a", "Chapter 1 / 177"))
    val history = listOf(hist(1, "Title", "https://example.org/title/a", "Chapter 1 / 176"))
    assertEquals("Chapter 1 / 177", HistoryProgress.apply(library, history).single().subtitle)
  }

  @Test
  fun skipsNewerHistoryRowsWithoutAPair() {
    val library = listOf(lib(3, "Title", "https://example.org/watch/abc/x", "12"))
    val history = listOf(
      hist(3, "Title", "https://example.org/watch/abc/x", "12", occurredAt = 20),
      hist(3, "Title", "https://example.org/watch/abc/x?ep=2", "Episode 2/12", occurredAt = 10),
    )
    assertEquals("Episode 2/12", HistoryProgress.apply(library, history).single().subtitle)
  }

  @Test
  fun matchesByTitleWithinSameSourceWhenPathsDiffer() {
    val library = listOf(lib(3, "Same Title", "https://example.org/library/one", "12"))
    val history = listOf(hist(3, " same  title ", "https://example.org/history/two", "Episode 3/12"))
    assertEquals("Episode 3/12", HistoryProgress.apply(library, history).single().subtitle)
  }

  @Test
  fun neverBorrowsFromAnotherSource() {
    val library = listOf(lib(3, "Same Title", "https://example.org/library/one", "12"))
    val history = listOf(hist(9, "Same Title", "https://example.org/watch/abc", "Episode 3/12"))
    assertEquals("12", HistoryProgress.apply(library, history).single().subtitle)
  }

  @Test
  fun hiddenHistoryRowsStillSupplyLibraryProgress() {
    val library = listOf(lib(3, "Example Series", "https://example.org/watch/abc/show", "12"))
    val history = listOf(
      hist(3, "Example Series", "https://example.org/watch/abc/show?ep=2", "Episode 2/12", occurredAt = 50).copy(hidden = true),
    )
    val merged = HistoryProgress.apply(library, history).single()
    assertEquals("Episode 2/12", merged.subtitle)
    assertEquals(50L, merged.lastReadAt)
  }

  @Test
  fun lastReadAtUsesNewestMatchingHistoryRowEvenWithOwnProgress() {
    val library = listOf(lib(4, "Title", "https://example.org/title/a", "Ch. 11 / 273"))
    val history = listOf(
      hist(4, "Title", "https://example.org/title/a", "Ch. 11 / 273", occurredAt = 200),
      hist(4, "Title", "https://example.org/title/a", "Ch. 9 / 273", occurredAt = 100),
    )
    val item = HistoryProgress.apply(library, history).single()
    assertEquals("Ch. 11 / 273", item.subtitle)
    assertEquals(200L, item.lastReadAt)
  }

  @Test
  fun progressPairsAreReadFromRawLabelsBeforeDisplayFormatting() {
    val library = listOf(
      lib(1, "Title", "https://example.org/title/a", "Progress: Chapter 4 / 378 (1.06%)"),
      lib(2, "Other", "https://example.org/title/b", "Ep. 2 / 13"),
    )
    val merged = HistoryProgress.apply(library, emptyList())
    assertEquals("Progress: Chapter 4 / 378 (1.06%)", merged[0].subtitle)
    assertEquals("Ep. 2 / 13", merged[1].subtitle)
  }
}
