package com.finnuen.lemonary

import com.finnuen.lemonary.data.BackupCodec
import com.finnuen.lemonary.data.BackupFile
import com.finnuen.lemonary.data.BackupFileEntry
import com.finnuen.lemonary.data.BackupLibraryGroup
import com.finnuen.lemonary.data.BackupLibraryGroupItem
import com.finnuen.lemonary.data.BackupLibraryItem
import com.finnuen.lemonary.data.BackupSavedLogin
import com.finnuen.lemonary.data.BackupSession
import com.finnuen.lemonary.data.BackupSettings
import com.finnuen.lemonary.data.BackupSource
import com.finnuen.lemonary.data.LibraryDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupCodecTest {
  @Test
  fun roundTripsSourcesListsAndSettings() {
    val file = BackupFile(
      schema = BackupCodec.CURRENT_SCHEMA,
      appVersion = "0.11",
      exportedAt = 1234L,
      sources = listOf(
        BackupSource(
          id = 7,
          name = "Site",
          homeUrl = "https://example.org/",
          libraryUrl = "https://example.org/library",
          isVideo = true,
        ),
      ),
      library = listOf(
        BackupLibraryItem(
          id = 3,
          sourceId = 7,
          itemKey = "https://example.org/title/a",
          title = "Title",
          subtitle = "Ch. 2 / 10",
          progressChangedAt = 999L,
        ),
      ),
      ignoredPairs = listOf("1:a|2:b"),
    )
    val text = BackupCodec.encode(file)
    val decoded = BackupCodec.decode(text)
    assertEquals(file, decoded)
    assertEquals("Ch. 2 / 10", decoded?.library?.single()?.subtitle)
  }

  @Test
  fun roundTripsHideFinishedSetting() {
    val file = BackupFile(settings = BackupSettings(hideFinished = true, libraryDisplayMode = "compact"))
    val decoded = BackupCodec.decode(BackupCodec.encode(file))
    assertEquals(true, decoded?.settings?.hideFinished)
    assertEquals("compact", decoded?.settings?.libraryDisplayMode)
  }

  @Test
  fun detailedDisplayModeKeyResolves() {
    assertEquals(LibraryDisplayMode.DETAILED, LibraryDisplayMode.fromKey("detailed"))
  }

  @Test
  fun roundTripsDetailedDisplayOptions() {
    val file = BackupFile(
      settings = BackupSettings(
        libraryDisplayMode = "detailed",
        detailedRunningTitle = false,
        detailedTitleOnly = true,
      ),
    )
    val decoded = BackupCodec.decode(BackupCodec.encode(file))
    assertEquals("detailed", decoded?.settings?.libraryDisplayMode)
    assertEquals(false, decoded?.settings?.detailedRunningTitle)
    assertEquals(true, decoded?.settings?.detailedTitleOnly)
  }

  @Test
  fun roundTripsLibraryGroups() {
    val file = BackupFile(
      libraryGroups = listOf(BackupLibraryGroup(id = 3, name = "Favorites", createdAt = 99)),
      libraryGroupItems = listOf(BackupLibraryGroupItem(groupId = 3, sourceId = 1, itemKey = "https://example.org/title/a")),
    )
    val decoded = BackupCodec.decode(BackupCodec.encode(file))
    assertEquals("Favorites", decoded?.libraryGroups?.single()?.name)
    assertEquals("https://example.org/title/a", decoded?.libraryGroupItems?.single()?.itemKey)
  }

  @Test
  fun roundTripsSessionsBlocklistAndNotifySetting() {
    val file = BackupFile(
      settings = BackupSettings(notifyUpdates = false),
      sessions = listOf(BackupSession("https://example.org/", "sid=abc; path=/")),
      blocklistFiles = listOf(BackupFileEntry("adblock_hosts.txt", "ads.example.org\n")),
    )
    val decoded = BackupCodec.decode(BackupCodec.encode(file))
    assertEquals(false, decoded?.settings?.notifyUpdates)
    assertEquals("sid=abc; path=/", decoded?.sessions?.single()?.cookie)
    assertEquals("ads.example.org\n", decoded?.blocklistFiles?.single()?.content)
  }

  @Test
  fun roundTripsMediaSeparationAndSavedLogins() {
    val file = BackupFile(
      settings = BackupSettings(includeBrowserData = false, libraryMediaSeparation = "anime"),
      savedLogins = listOf(BackupSavedLogin(sourceId = 2, username = "user@example.org", password = "secret", updatedAt = 99)),
    )
    val decoded = BackupCodec.decode(BackupCodec.encode(file))
    assertEquals(false, decoded?.settings?.includeBrowserData)
    assertEquals("anime", decoded?.settings?.libraryMediaSeparation)
    assertEquals("secret", decoded?.savedLogins?.single()?.password)
    assertEquals("user@example.org", decoded?.savedLogins?.single()?.username)
  }

  @Test
  fun rejectsMalformedOrFutureSchema() {
    assertNull(BackupCodec.decode("not json"))
    assertNull(BackupCodec.decode("""{"schema":99,"sources":[]}"""))
  }
}
