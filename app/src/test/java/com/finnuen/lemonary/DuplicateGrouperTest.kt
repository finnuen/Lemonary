package com.finnuen.lemonary

import com.finnuen.lemonary.data.DuplicateGrouper
import com.finnuen.lemonary.data.LibraryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateGrouperTest {
  private fun item(id: Long, source: Long, title: String, key: String = "k$id", anime: Boolean = false) = LibraryItem(
    id = id,
    sourceId = source,
    itemKey = key,
    title = title,
    sourceName = "S$source",
    sourceIsAnime = anime,
  )

  @Test
  fun animeAndMangaCopiesOfTheSameTitleNeverGroup() {
    val entries = listOf(
      item(1, 1, "Shared Title", anime = false),
      item(2, 2, "Shared Title", anime = true),
      item(3, 3, "Shared Title", anime = true),
      item(4, 4, "Shared Title", anime = false),
    )
    val groups = DuplicateGrouper.group(entries)
    assertEquals(2, groups.size)
    assertTrue(groups.all { g -> g.entries.map { it.sourceIsAnime }.distinct().size == 1 })
    assertFalse(DuplicateGrouper.looksSame(entries[0], entries[1]))
    assertTrue(DuplicateGrouper.looksSame(entries[1], entries[2]))
  }

  @Test
  fun groupsSameTitleAcrossSourcesOnly() {
    val entries = listOf(
      item(1, 1, "The Free Life of the Forlorn Lady"),
      item(2, 2, "Free Life of the Forlorn Lady!"),
      item(3, 2, "Free Life of the Forlorn Lady"),
      item(4, 3, "A Completely Different Story"),
    )
    val groups = DuplicateGrouper.group(entries)
    assertEquals(3, groups.size)
    val merged = groups.first { it.entries.any { e -> e.id == 1L } }
    assertEquals(setOf(1L, 2L), merged.entries.map { it.id }.toSet())
    // Two entries from source 2 must never land in one group.
    assertTrue(groups.all { g -> g.entries.map { it.sourceId }.distinct().size == g.entries.size })
  }

  @Test
  fun doesNotGroupSequels() {
    assertFalse(
      DuplicateGrouper.looksSame(
        item(1, 1, "Example Series"),
        item(2, 2, "Example Series: Ragnarok"),
      ),
    )
    assertFalse(
      DuplicateGrouper.looksSame(
        item(1, 1, "Overlord"),
        item(2, 2, "Overlord of the Deep"),
      ),
    )
  }

  @Test
  fun groupsCaseAndPunctuationDifferences() {
    assertTrue(
      DuplicateGrouper.looksSame(
        item(1, 1, "Tensei Youjo wa Oudei Cheat de 1-nin Mae!"),
        item(2, 2, "Tensei Youjo wa Oudei Cheat de 1-nin Mae"),
      ),
    )
    assertTrue(
      DuplicateGrouper.looksSame(
        item(1, 1, "Kaguya-sama: Love Is War"),
        item(2, 2, "Kaguya-sama - Love is War"),
      ),
    )
  }

  @Test
  fun bracketTextIsIgnoredForBaseTitleMatch() {
    assertTrue(
      DuplicateGrouper.looksSame(
        item(1, 1, "The Villainess Lives Twice (Official)"),
        item(2, 2, "The Villainess Lives Twice"),
      ),
    )
  }

  @Test
  fun ignoredPairSplitsGroup() {
    val a = item(1, 1, "Shared Title")
    val b = item(2, 2, "Shared Title")
    val key = DuplicateGrouper.pairKey(a, b)
    val groups = DuplicateGrouper.group(listOf(a, b), ignoredPairs = setOf(key))
    assertEquals(2, groups.size)
  }

  @Test
  fun groupingCanBeDisabled() {
    val entries = listOf(item(1, 1, "Same"), item(2, 2, "Same"))
    assertEquals(1, DuplicateGrouper.group(entries, enabled = true).size)
    assertEquals(2, DuplicateGrouper.group(entries, enabled = false).size)
  }

  @Test
  fun progressCardPrefixStillMatchesTheSeriesTitle() {
    val prefixed = "Chapter N/A - Investing in My Harem"
    val plain = "Investing in My Harem"
    assertEquals(plain, DuplicateGrouper.stripProgressPrefix(prefixed))
    assertTrue(DuplicateGrouper.titlesMatch(prefixed, plain))
    assertTrue(DuplicateGrouper.titlesMatch("Ch. 12: Second Genesis", "Second Genesis"))
    val entries = listOf(
      item(1, 1, prefixed),
      item(2, 2, plain),
    )
    assertTrue(DuplicateGrouper.looksSame(entries[0], entries[1]))
    assertEquals(1, DuplicateGrouper.group(entries).size)
  }

  @Test
  fun progressPrefixDoesNotCollapseDistinctSequels() {
    assertFalse(DuplicateGrouper.titlesMatch("Example Series", "Example Series 2"))
    assertFalse(
      DuplicateGrouper.looksSame(
        item(1, 1, "Chapter N/A - Example Series"),
        item(2, 2, "Example Series 2"),
      ),
    )
  }

  @Test
  fun chainGroupDoesNotMergeTwoEntriesFromSameSource() {
    val entries = listOf(
      item(1, 1, "Alpha Story"),
      item(2, 2, "Alpha Story"),
      item(3, 3, "Alpha Story"),
      item(4, 1, "Alpha Story"),
    )
    val groups = DuplicateGrouper.group(entries)
    // Source 1 has two separate entries; greedy grouping must keep them apart.
    assertTrue(groups.all { g -> g.entries.map { it.sourceId }.distinct().size == g.entries.size })
    assertEquals(2, groups.size)
  }
}
