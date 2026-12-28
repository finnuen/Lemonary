package com.finnuen.lemonary

import com.finnuen.lemonary.data.LibraryGroupFilter
import com.finnuen.lemonary.data.LibraryGroupItem
import com.finnuen.lemonary.data.LibraryGrouping
import com.finnuen.lemonary.data.LibraryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryGroupingTest {
  private fun item(title: String, sourceId: Long): LibraryItem =
    LibraryItem(
      id = sourceId,
      sourceId = sourceId,
      itemKey = "key-$sourceId",
      title = title,
      sourceName = "Site $sourceId",
    )

  @Test
  fun cardIsUngroupedWhenNoEntryHasAnyMembership() {
    val entry = item("Title A", 1)
    assertTrue(LibraryGrouping.isUngrouped(listOf(entry), emptyList()))
    val membership = LibraryGroupItem(groupId = 7, sourceId = 1, itemKey = "key-1")
    assertFalse(LibraryGrouping.isUngrouped(listOf(entry), listOf(membership)))
  }

  @Test
  fun titleCanBelongToMultipleGroupsWithoutBecomingUngrouped() {
    val entry = item("Title A", 1)
    val memberships = listOf(
      LibraryGroupItem(groupId = 7, sourceId = 1, itemKey = "key-1"),
      LibraryGroupItem(groupId = 8, sourceId = 1, itemKey = "key-1"),
    )
    assertFalse(LibraryGrouping.isUngrouped(listOf(entry), memberships))
    assertEquals(setOf(7L, 8L), memberships.map { it.groupId }.toSet())
  }

  @Test
  fun groupSelectionFilterRoundTrips() {
    assertEquals(LibraryGroupFilter.All, LibraryGroupFilter.fromKey(LibraryGroupFilter.All.storageKey))
    assertEquals(LibraryGroupFilter.Ungrouped, LibraryGroupFilter.fromKey("ungrouped"))
    assertEquals(LibraryGroupFilter.Custom(42), LibraryGroupFilter.fromKey("group:42"))
    assertEquals(LibraryGroupFilter.All, LibraryGroupFilter.fromKey("bad"))
  }
}
