package com.finnuen.lemonary

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.finnuen.lemonary.data.AppRepository
import com.finnuen.lemonary.data.BackupFile
import com.finnuen.lemonary.data.BackupLibraryGroup
import com.finnuen.lemonary.data.BackupLibraryGroupItem
import com.finnuen.lemonary.data.BackupLibraryItem
import com.finnuen.lemonary.data.BackupSource
import com.finnuen.lemonary.data.ExtractedItem
import com.finnuen.lemonary.data.LemonaryDatabase
import com.finnuen.lemonary.data.LibraryGrouping
import com.finnuen.lemonary.data.SourceDraft
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppRepositoryInstrumentedTest {
  private lateinit var context: Context
  private lateinit var dbName: String
  private lateinit var db: LemonaryDatabase
  private lateinit var repo: AppRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    dbName = "lemonary_test_${System.nanoTime()}.db"
    db = LemonaryDatabase(context, dbName)
    repo = AppRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun mergeAllAddsMissingRowsAndIsIdempotent() {
    val localId = repo.addSource(SourceDraft(name = "Local", homeUrl = "https://local.example/", libraryUrl = null, updatesUrl = null, historyUrl = null))
    repo.applyLibrary(
      localId,
      listOf(ExtractedItem("Local Title", "https://local.example/title", "", listOf("Ch. 1 / 5"))),
      1000L,
      prune = true,
    )
    val backup = BackupFile(
      sources = listOf(
        BackupSource(id = 50, name = "Local", homeUrl = "https://local.example/", libraryUrl = "https://local.example/library"),
        BackupSource(id = 51, name = "Extra", homeUrl = "https://extra.example/"),
      ),
      library = listOf(
        BackupLibraryItem(
          id = 70,
          sourceId = 50,
          itemKey = "https://local.example/title",
          title = "Local Title",
          subtitle = "Ch. 2 / 5",
          lastSeenAt = 2000,
        ),
        BackupLibraryItem(
          id = 71,
          sourceId = 51,
          itemKey = "https://extra.example/title",
          title = "Extra Title",
          subtitle = "Ep. 1 / 3",
          lastSeenAt = 2000,
        ),
      ),
      libraryGroups = listOf(BackupLibraryGroup(id = 9, name = "Favorites")),
      libraryGroupItems = listOf(
        BackupLibraryGroupItem(groupId = 9, sourceId = 50, itemKey = "https://local.example/title"),
        BackupLibraryGroupItem(groupId = 9, sourceId = 51, itemKey = "https://extra.example/title"),
      ),
    )
    repo.mergeAll(backup)
    val first = repo.snapshot()
    assertEquals(2, first.sources.size)
    assertEquals(2, first.library.size)
    assertEquals("Chapter 2 / 5", first.library.first { it.sourceId == localId }.subtitle)
    assertEquals(1, first.libraryGroups.size)
    assertEquals(2, first.libraryGroupTitles.size)
    // Merge again: unique title keys should not duplicate rows or memberships.
    repo.mergeAll(backup)
    val second = repo.snapshot()
    assertEquals(2, second.sources.size)
    assertEquals(2, second.library.size)
    assertEquals(1, second.libraryGroups.size)
    assertEquals(2, second.libraryGroupTitles.size)
  }

  @Test
  fun movingATitleReplacesItsPreviousGroup() {
    val sourceId = repo.addSource(SourceDraft(name = "Site", homeUrl = "https://site.example/", libraryUrl = null, updatesUrl = null, historyUrl = null))
    repo.applyLibrary(
      sourceId,
      listOf(ExtractedItem("Title", "https://site.example/title", "", listOf("Ch. 1 / 2"))),
      1000L,
      prune = true,
    )
    val item = repo.snapshot().library.single()
    val key = LibraryGrouping.titleKey(item)
    val g1 = repo.createLibraryGroup("One")
    val g2 = repo.createLibraryGroup("Two")
    repo.moveToLibraryGroup(g1, listOf(key))
    repo.moveToLibraryGroup(g2, listOf(key))
    val afterMove = repo.snapshot().libraryGroupTitles
    assertEquals(1, afterMove.size)
    assertEquals(g2, afterMove.single().groupId)
    repo.ungroupLibraryTitles(listOf(key))
    assertEquals(0, repo.snapshot().libraryGroupTitles.size)
  }

  @Test
  fun sameSeriesMergeKeepsGroupMembershipAndPrunesOrphans() {
    val sourceId = repo.addSource(SourceDraft(name = "Site", homeUrl = "https://site.example/", libraryUrl = null, updatesUrl = null, historyUrl = null))
    val chapter = ExtractedItem(
      "Series",
      "https://site.example/series/1/chapter-1",
      "",
      listOf("Ch. 1 / 10"),
    )
    repo.applyLibrary(sourceId, listOf(chapter), 1000L, prune = true)
    val oldItem = repo.snapshot().library.single()
    val groupId = repo.createLibraryGroup("Keep", listOf(LibraryGrouping.titleKey(oldItem)))
    val series = ExtractedItem(
      "Series",
      "https://site.example/series/1",
      "",
      listOf("Ch. 2 / 10"),
    )
    repo.applyLibrary(sourceId, listOf(series), 2000L, prune = true)
    val snap = repo.snapshot()
    assertEquals(1, snap.library.size)
    val newKey = snap.library.single().itemKey
    assertTrue(newKey != oldItem.itemKey)
    assertEquals(1, snap.libraryGroupTitles.size)
    assertEquals(groupId, snap.libraryGroupTitles.single().groupId)
  }

  @Test
  fun hideHistoryItemsHidesOnlyChosenRows() {
    val sourceId = repo.addSource(SourceDraft(name = "Site", homeUrl = "https://site.example/", libraryUrl = null, updatesUrl = null, historyUrl = null))
    repo.applyHistory(
      sourceId,
      listOf(
        ExtractedItem("A", "https://site.example/a", "", listOf("Ch. 1", "2 hours ago")),
        ExtractedItem("B", "https://site.example/b", "", listOf("Ch. 2", "3 hours ago")),
      ),
      1000L,
    )
    val all = repo.snapshot().history
    assertEquals(2, all.size)
    repo.hideHistoryItems(listOf(all.first().id))
    val remaining = repo.snapshot().history
    assertEquals(1, remaining.size)
    assertFalse(remaining.single().id == all.first().id)
  }
}
