package com.finnuen.lemonary.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupFile(
  val schema: Int = 1,
  val appVersion: String = "",
  val exportedAt: Long = 0,
  val settings: BackupSettings = BackupSettings(),
  val sources: List<BackupSource> = emptyList(),
  val library: List<BackupLibraryItem> = emptyList(),
  val updates: List<BackupUpdateItem> = emptyList(),
  val history: List<BackupHistoryItem> = emptyList(),
  val ignoredPairs: List<String> = emptyList(),
  val syncLog: List<BackupSyncLog> = emptyList(),
  val libraryGroups: List<BackupLibraryGroup> = emptyList(),
  val libraryGroupItems: List<BackupLibraryGroupItem> = emptyList(),
  val sessions: List<BackupSession> = emptyList(),
  val blocklistFiles: List<BackupFileEntry> = emptyList(),
  val savedLogins: List<BackupSavedLogin> = emptyList(),
)

@Serializable
data class BackupSavedLogin(
  val sourceId: Long,
  val username: String,
  val password: String,
  val updatedAt: Long = 0,
)

@Serializable
data class BackupSession(
  val url: String,
  val cookie: String,
)

@Serializable
data class BackupFileEntry(
  val name: String,
  val content: String,
)

@Serializable
data class BackupSettings(
  val groupDuplicates: Boolean = true,
  val libraryColumns: Int = 3,
  val librarySort: String = LibrarySort.TITLE.key,
  val librarySortDescending: Boolean? = null,
  val libraryMediaSeparation: String = LibraryMediaSeparation.OFF.key,
  val libraryDisplayMode: String = LibraryDisplayMode.STANDARD.key,
  val hideThumbnailIndicator: Boolean = false,
  val detailedRunningTitle: Boolean = true,
  val detailedTitleOnly: Boolean = false,
  val libraryFilter: String = LibraryMediaFilter.ALL.key,
  val hideFinished: Boolean = false,
  val excludedAllSites: List<Long> = emptyList(),
  val excludedAnimeSites: List<Long> = emptyList(),
  val excludedMangaSites: List<Long> = emptyList(),
  val excludedNovelSites: List<Long> = emptyList(),
  val adBlockEnabled: Boolean = true,
  val backgroundSyncEnabled: Boolean = true,
  val backgroundSyncMinutes: Int = 720,
  val notifyUpdates: Boolean = true,
  val autoRetryEnabled: Boolean = true,
  val onboardingDone: Boolean = false,
  val autoBackupEnabled: Boolean = false,
  val autoBackupTreeUri: String? = null,
  val includeBrowserData: Boolean = true,
  val ignoredUpdate: String = "",
  val lastUpdateCheck: Long = 0,
)

@Serializable
data class BackupSource(
  val id: Long,
  val name: String,
  val homeUrl: String,
  val libraryUrl: String? = null,
  val updatesUrl: String? = null,
  val historyUrl: String? = null,
  val pinned: Boolean = false,
  val createdAt: Long = 0,
  val lastSyncAt: Long? = null,
  val needsLogin: Boolean = false,
  val lastError: String? = null,
  val lastInfo: String? = null,
  val iconUrl: String? = null,
  val isVideo: Boolean = false,
  val isNovel: Boolean = false,
  val updatesSkipped: Boolean = false,
)

@Serializable
data class BackupLibraryItem(
  val id: Long,
  val sourceId: Long,
  val itemKey: String,
  val title: String,
  val url: String = "",
  val cover: String = "",
  val subtitle: String = "",
  val meta: String = "",
  val firstSeenAt: Long = 0,
  val lastSeenAt: Long = 0,
  val progressChangedAt: Long = 0,
)

@Serializable
data class BackupUpdateItem(
  val id: Long,
  val sourceId: Long,
  val itemKey: String,
  val title: String,
  val url: String = "",
  val cover: String = "",
  val subtitle: String = "",
  val meta: String = "",
  val firstSeenAt: Long = 0,
  val seenAt: Long? = null,
)

@Serializable
data class BackupHistoryItem(
  val id: Long,
  val sourceId: Long,
  val itemKey: String,
  val title: String,
  val url: String = "",
  val cover: String = "",
  val subtitle: String = "",
  val meta: String = "",
  val occurredAt: Long = 0,
  val lastSeenAt: Long = 0,
  val hidden: Boolean = false,
)

@Serializable
data class BackupLibraryGroup(
  val id: Long,
  val name: String,
  val createdAt: Long = 0,
)

@Serializable
data class BackupLibraryGroupItem(
  val groupId: Long,
  val sourceId: Long = 0,
  val itemKey: String = "",
  // 1.11 backups used title-keyed memberships; still imported for compatibility.
  val titleKey: String = "",
)

@Serializable
data class BackupSyncLog(
  val sourceId: Long,
  val sourceName: String,
  val feed: String,
  val outcome: String,
  val message: String,
  val at: Long,
)

/** Pure JSON codec for backups, kept free of Android types for unit tests. */
object BackupCodec {
  const val CURRENT_SCHEMA = 1

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
  }

  fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

  fun decode(text: String): BackupFile? {
    val file = runCatching { json.decodeFromString(BackupFile.serializer(), text) }.getOrNull() ?: return null
    if (file.schema != CURRENT_SCHEMA) return null
    return file
  }
}
