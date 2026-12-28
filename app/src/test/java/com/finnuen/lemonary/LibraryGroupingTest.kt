package com.finnuen.lemonary

import com.finnuen.lemonary.data.LibraryGroupFilter
import com.finnuen.lemonary.data.LibraryGroupTitle
import com.finnuen.lemonary.data.LibraryGrouping
import com.finnuen.lemonary.data.LibraryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryGroupingTest {
  private fun item(title: String, sourceId: Long, anime: Boolean = false): LibraryItem =
    LibraryItem(
      id = sourceId,
      sourceId = sourceId,
      itemKey = "key-$sourceId",
      title = title,
      sourceName = "Site $sourceId",
      sourceIsAnime = anime,
    )

  @Test
  fun copiesOfTheSameTitleShareOneKeyAcrossSources() {
    val a = item("Title A", 1)
    val b = item("  title a (Official) ", 2)
    assertEquals(LibraryGrouping.titleKey(a), LibraryGrouping.titleKey(b))
  }

  @Test
  fun mangaAndAnimeCopiesStaySeparate() {
    val manga = item("Same Name", 1, anime = false)
    val anime = item("Same Name", 2, anime = true)
    assertNotEquals(LibraryGrouping.titleKey(manga), LibraryGrouping.titleKey(anime))
  }

  @Test
  fun titleCanBelongToOnlyOneGroupByKey() {
    val copyA = item("Title A", 1)
    val copyB = item("Title A", 2)
    val key = LibraryGrouping.titleKey(copyA)
    val memberships = listOf(LibraryGroupTitle(groupId = 7, titleKey = key))
    assertEquals(7L, LibraryGrouping.groupIdOf(listOf(copyA), memberships))
    assertEquals(7L, LibraryGrouping.groupIdOf(listOf(copyB), memberships))
    assertTrue(LibraryGrouping.isGrouped(listOf(copyA), memberships))
  }

  @Test
  fun groupSelectionFilterRoundTrips() {
    assertEquals(LibraryGroupFilter.All, LibraryGroupFilter.fromKey(LibraryGroupFilter.All.storageKey))
    assertEquals(LibraryGroupFilter.Ungrouped, LibraryGroupFilter.fromKey("ungrouped"))
    assertEquals(LibraryGroupFilter.Custom(42), LibraryGroupFilter.fromKey("group:42"))
    assertEquals(LibraryGroupFilter.All, LibraryGroupFilter.fromKey("bad"))
  }
}
