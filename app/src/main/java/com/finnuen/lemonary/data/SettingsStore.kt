package com.finnuen.lemonary.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LibrarySort(val key: String, val label: String) {
  TITLE("title", "Title"),
  UPDATED("updated", "Recently updated"),
  READ("read", "Recently read"),
  UNREAD("unread", "Unread count");

  val defaultDescending: Boolean get() = this != TITLE

  companion object {
    fun fromKey(key: String?): LibrarySort = entries.firstOrNull { it.key == key } ?: TITLE
  }
}

enum class LibraryDisplayMode(val key: String, val label: String) {
  STANDARD("standard", "Standard"),
  COMPACT("compact", "Compact"),
  THUMBNAIL("thumbnail", "Thumbnail only"),
  DETAILED("detailed", "List view");

  companion object {
    fun fromKey(key: String?): LibraryDisplayMode = entries.firstOrNull { it.key == key } ?: STANDARD
  }
}

enum class LibraryMediaFilter(val key: String, val label: String) {
  ALL("all", "All"),
  MANGA("manga", "Manga"),
  ANIME("anime", "Anime"),
  NOVEL("novel", "Novel");

  companion object {
    fun fromKey(key: String?): LibraryMediaFilter = entries.firstOrNull { it.key == key } ?: ALL
  }
}

enum class LibraryMediaSeparation(val key: String, val label: String) {
  OFF("off", "Off"),
  MANGA_FIRST("manga", "Manga first"),
  ANIME_FIRST("anime", "Anime first");

  companion object {
    fun fromKey(key: String?): LibraryMediaSeparation = entries.firstOrNull { it.key == key } ?: OFF
  }
}

data class AppSettings(
  val groupDuplicates: Boolean = true,
  val libraryColumns: Int = 3,
  val librarySort: LibrarySort = LibrarySort.TITLE,
  val librarySortDescending: Boolean = false,
  val libraryMediaSeparation: LibraryMediaSeparation = LibraryMediaSeparation.OFF,
  val libraryDisplayMode: LibraryDisplayMode = LibraryDisplayMode.STANDARD,
  val libraryGroupFilter: LibraryGroupFilter = LibraryGroupFilter.All,
  val hideThumbnailIndicator: Boolean = false,
  val detailedRunningTitle: Boolean = true,
  val detailedTitleOnly: Boolean = false,
  val libraryFilter: LibraryMediaFilter = LibraryMediaFilter.ALL,
  val hideFinished: Boolean = false,
  val excludedAllSites: Set<Long> = emptySet(),
  val excludedAnimeSites: Set<Long> = emptySet(),
  val excludedMangaSites: Set<Long> = emptySet(),
  val excludedNovelSites: Set<Long> = emptySet(),
  val adBlockEnabled: Boolean = true,
  val dnsProvider: String = DnsSettings.SYSTEM,
  val customDnsServers: List<String> = emptyList(),
  val backgroundSyncEnabled: Boolean = true,
  val backgroundSyncMinutes: Int = 12 * 60,
  val notifyUpdates: Boolean = true,
  val autoRetryEnabled: Boolean = true,
  val onboardingDone: Boolean = false,
  val autoBackupEnabled: Boolean = false,
  val autoBackupTreeUri: String? = null,
  val autoBackupFileName: String? = null,
  val includeBrowserData: Boolean = true,
  val ignoredUpdate: String = "",
  val blocklistUpdatedAt: Long? = null,
  val blocklistHostCount: Int = 0,
  val lastAutoBackupAt: Long? = null,
  val lastAutoBackupError: String? = null,
  val lastBackgroundSyncAt: Long? = null,
  val lastBackgroundSyncError: String? = null,
)

/**
 * The single door to user preferences, stored in one SharedPreferences file.
 * Existing keys (`group_duplicates`, `last_update_check`) are kept compatible.
 */
class SettingsStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
  private val _settings = MutableStateFlow(read())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  // Strong reference: SharedPreferences keeps listeners weakly, and a
  // background worker writing prefs must refresh the foreground screen too.
  private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
    _settings.value = read()
  }

  init {
    prefs.registerOnSharedPreferenceChangeListener(listener)
  }

  private fun read(): AppSettings {
    val bgSync = prefs.getBoolean(KEY_BG_SYNC, true)
    return AppSettings(
    groupDuplicates = prefs.getBoolean(KEY_GROUP, true),
    libraryColumns = prefs.getInt(KEY_COLUMNS, 3).coerceIn(2, 4),
    librarySort = LibrarySort.fromKey(prefs.getString(KEY_SORT, null)),
    librarySortDescending = prefs.getBoolean(KEY_SORT_DESC, false),
    libraryMediaSeparation = LibraryMediaSeparation.fromKey(prefs.getString(KEY_SEPARATE_MEDIA, null)),
    libraryDisplayMode = LibraryDisplayMode.fromKey(prefs.getString(KEY_DISPLAY_MODE, null)),
    libraryGroupFilter = LibraryGroupFilter.fromKey(prefs.getString(KEY_GROUP_FILTER, null)),
    hideThumbnailIndicator = prefs.getBoolean(KEY_HIDE_INDICATOR, false),
    detailedRunningTitle = prefs.getBoolean(KEY_DETAILED_RUNNING, true),
    detailedTitleOnly = prefs.getBoolean(KEY_DETAILED_TITLE_ONLY, false),
    libraryFilter = LibraryMediaFilter.fromKey(prefs.getString(KEY_FILTER, null)),
    hideFinished = prefs.getBoolean(KEY_HIDE_FINISHED, false),
    excludedAllSites = readIds(KEY_EXCLUDED_ALL),
    excludedAnimeSites = readIds(KEY_EXCLUDED_ANIME),
    excludedMangaSites = readIds(KEY_EXCLUDED_MANGA),
    excludedNovelSites = readIds(KEY_EXCLUDED_NOVEL),
    adBlockEnabled = prefs.getBoolean(KEY_ADBLOCK, true),
    dnsProvider = prefs.getString(KEY_DNS_PROVIDER, DnsSettings.SYSTEM)
      ?.takeIf { it.isNotBlank() } ?: DnsSettings.SYSTEM,
    customDnsServers = prefs.getString(KEY_DNS_CUSTOM, "")
      .orEmpty()
      .split('\n')
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .distinct(),
    backgroundSyncEnabled = bgSync,
    backgroundSyncMinutes = prefs.getInt(KEY_BG_MINUTES, 12 * 60).coerceAtLeast(60),
    notifyUpdates = bgSync,
    autoRetryEnabled = prefs.getBoolean(KEY_RETRY, true),
    onboardingDone = prefs.getBoolean(KEY_ONBOARDING, false),
    autoBackupEnabled = prefs.getBoolean(KEY_AUTO_BACKUP, false),
    autoBackupTreeUri = prefs.getString(KEY_BACKUP_TREE, null)?.takeIf { it.isNotBlank() },
    autoBackupFileName = prefs.getString(KEY_BACKUP_FILE, null)?.takeIf { it.isNotBlank() },
    includeBrowserData = prefs.getBoolean(KEY_INCLUDE_BROWSER, true),
    ignoredUpdate = prefs.getString(KEY_IGNORED_UPDATE, "").orEmpty(),
    blocklistUpdatedAt = prefs.getLong(KEY_BLOCKLIST_AT, 0L).takeIf { it > 0L },
    blocklistHostCount = prefs.getInt(KEY_BLOCKLIST_COUNT, 0),
    lastAutoBackupAt = prefs.getLong(KEY_LAST_BACKUP_AT, 0L).takeIf { it > 0L },
    lastAutoBackupError = prefs.getString(KEY_LAST_BACKUP_ERROR, null)?.takeIf { it.isNotBlank() },
    lastBackgroundSyncAt = prefs.getLong(KEY_LAST_BG_AT, 0L).takeIf { it > 0L },
    lastBackgroundSyncError = prefs.getString(KEY_LAST_BG_ERROR, null)?.takeIf { it.isNotBlank() },
    )
  }

  /** Applies [transform] and persists every field. */
  fun update(sync: Boolean = false, transform: (AppSettings) -> AppSettings) {
    synchronized(this) {
      val transformed = transform(_settings.value)
      val next = transformed.copy(notifyUpdates = transformed.backgroundSyncEnabled)
      val editor = prefs.edit()
        .putBoolean(KEY_GROUP, next.groupDuplicates)
        .putInt(KEY_COLUMNS, next.libraryColumns.coerceIn(2, 4))
        .putString(KEY_SORT, next.librarySort.key)
        .putBoolean(KEY_SORT_DESC, next.librarySortDescending)
        .putString(KEY_SEPARATE_MEDIA, next.libraryMediaSeparation.key)
        .putString(KEY_DISPLAY_MODE, next.libraryDisplayMode.key)
        .putString(KEY_GROUP_FILTER, next.libraryGroupFilter.storageKey)
        .putBoolean(KEY_HIDE_INDICATOR, next.hideThumbnailIndicator)
        .putBoolean(KEY_DETAILED_RUNNING, next.detailedRunningTitle)
        .putBoolean(KEY_DETAILED_TITLE_ONLY, next.detailedTitleOnly)
        .putString(KEY_FILTER, next.libraryFilter.key)
        .putBoolean(KEY_HIDE_FINISHED, next.hideFinished)
        .putStringSet(KEY_EXCLUDED_ALL, next.excludedAllSites.map { it.toString() }.toSet())
        .putStringSet(KEY_EXCLUDED_ANIME, next.excludedAnimeSites.map { it.toString() }.toSet())
        .putStringSet(KEY_EXCLUDED_MANGA, next.excludedMangaSites.map { it.toString() }.toSet())
        .putStringSet(KEY_EXCLUDED_NOVEL, next.excludedNovelSites.map { it.toString() }.toSet())
        .putBoolean(KEY_ADBLOCK, next.adBlockEnabled)
        .putString(KEY_DNS_PROVIDER, next.dnsProvider)
        .putString(KEY_DNS_CUSTOM, next.customDnsServers.joinToString("\n"))
        .putBoolean(KEY_BG_SYNC, next.backgroundSyncEnabled)
        .putInt(KEY_BG_MINUTES, next.backgroundSyncMinutes.coerceAtLeast(60))
        .putBoolean(KEY_NOTIFY_UPDATES, next.notifyUpdates)
        .putBoolean(KEY_RETRY, next.autoRetryEnabled)
        .putBoolean(KEY_ONBOARDING, next.onboardingDone)
        .putBoolean(KEY_AUTO_BACKUP, next.autoBackupEnabled)
        .putString(KEY_BACKUP_TREE, next.autoBackupTreeUri)
        .putString(KEY_BACKUP_FILE, next.autoBackupFileName)
        .putBoolean(KEY_INCLUDE_BROWSER, next.includeBrowserData)
        .putString(KEY_IGNORED_UPDATE, next.ignoredUpdate)
        .putLong(KEY_BLOCKLIST_AT, next.blocklistUpdatedAt ?: 0L)
        .putInt(KEY_BLOCKLIST_COUNT, next.blocklistHostCount)
        .putLong(KEY_LAST_BACKUP_AT, next.lastAutoBackupAt ?: 0L)
        .putString(KEY_LAST_BACKUP_ERROR, next.lastAutoBackupError)
        .putLong(KEY_LAST_BG_AT, next.lastBackgroundSyncAt ?: 0L)
        .putString(KEY_LAST_BG_ERROR, next.lastBackgroundSyncError)
      if (sync) editor.commit() else editor.apply()
      _settings.value = next
    }
  }

  private fun readIds(key: String): Set<Long> =
    prefs.getStringSet(key, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

  fun lastUpdateCheck(): Long = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
  fun setLastUpdateCheck(time: Long) {
    prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, time).apply()
  }

  companion object {
    private const val PREFS_FILE = "lemonary_settings"
    private const val KEY_GROUP = "group_duplicates"
    private const val KEY_LAST_UPDATE_CHECK = "last_update_check"
    private const val KEY_IGNORED_UPDATE = "ignored_update"
    private const val KEY_COLUMNS = "library_columns"
    private const val KEY_SORT = "library_sort"
    private const val KEY_SORT_DESC = "library_sort_descending"
    private const val KEY_SEPARATE_MEDIA = "library_separate_media"
    private const val KEY_DISPLAY_MODE = "library_display_mode"
    private const val KEY_GROUP_FILTER = "library_group_filter"
    private const val KEY_HIDE_INDICATOR = "library_hide_indicator"
    private const val KEY_DETAILED_RUNNING = "library_detailed_running_title"
    private const val KEY_DETAILED_TITLE_ONLY = "library_detailed_title_only"
    private const val KEY_FILTER = "library_filter"
    private const val KEY_HIDE_FINISHED = "library_hide_finished"
    private const val KEY_EXCLUDED_ALL = "library_excluded_all"
    private const val KEY_EXCLUDED_ANIME = "library_excluded_anime"
    private const val KEY_EXCLUDED_MANGA = "library_excluded_manga"
    private const val KEY_EXCLUDED_NOVEL = "library_excluded_novel"
    private const val KEY_ADBLOCK = "adblock_enabled"
    private const val KEY_DNS_PROVIDER = "dns_provider"
    private const val KEY_DNS_CUSTOM = "dns_custom_servers"
    private const val KEY_BG_SYNC = "background_sync_enabled"
    private const val KEY_BG_MINUTES = "background_sync_minutes"
    private const val KEY_NOTIFY_UPDATES = "notify_updates"
    private const val KEY_RETRY = "auto_retry_enabled"
    private const val KEY_ONBOARDING = "onboarding_done"
    private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
    private const val KEY_BACKUP_TREE = "auto_backup_tree_uri"
    private const val KEY_BACKUP_FILE = "auto_backup_file_name"
    private const val KEY_INCLUDE_BROWSER = "include_browser_data_in_backups"
    private const val KEY_BLOCKLIST_AT = "blocklist_updated_at"
    private const val KEY_BLOCKLIST_COUNT = "blocklist_host_count"
    private const val KEY_LAST_BACKUP_AT = "last_auto_backup_at"
    private const val KEY_LAST_BACKUP_ERROR = "last_auto_backup_error"
    private const val KEY_LAST_BG_AT = "last_background_sync_at"
    private const val KEY_LAST_BG_ERROR = "last_background_sync_error"
  }
}
