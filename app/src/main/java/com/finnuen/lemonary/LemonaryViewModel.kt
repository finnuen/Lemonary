package com.finnuen.lemonary

import android.app.Application
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.finnuen.lemonary.data.ApkInstaller
import com.finnuen.lemonary.data.AppRepository
import com.finnuen.lemonary.data.AppSettings
import com.finnuen.lemonary.data.BackupCodec
import com.finnuen.lemonary.data.BackupCrypto
import com.finnuen.lemonary.data.BackupFile
import com.finnuen.lemonary.data.BackupKeyStore
import com.finnuen.lemonary.data.BackupManager
import com.finnuen.lemonary.data.DataRefresh
import com.finnuen.lemonary.data.DnsSettings
import com.finnuen.lemonary.data.DuplicateGrouper
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.LemonaryDatabase
import com.finnuen.lemonary.data.LibraryDisplayMode
import com.finnuen.lemonary.data.LibraryGroupFilter
import com.finnuen.lemonary.data.LibraryMediaFilter
import com.finnuen.lemonary.data.LibraryMediaSeparation
import com.finnuen.lemonary.data.LibrarySort
import com.finnuen.lemonary.data.SeriesGroup
import com.finnuen.lemonary.data.SettingsStore
import com.finnuen.lemonary.data.SearchFailure
import com.finnuen.lemonary.data.SearchResultItem
import com.finnuen.lemonary.data.SiteSearchUiState
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.data.SourceDraft
import com.finnuen.lemonary.data.UpdateDownloader
import com.finnuen.lemonary.util.ChapterText
import com.finnuen.lemonary.util.SearchResults
import com.finnuen.lemonary.sync.BackgroundSyncScheduler
import com.finnuen.lemonary.sync.FeedSyncer
import com.finnuen.lemonary.sync.PagePool
import com.finnuen.lemonary.sync.PageReader
import com.finnuen.lemonary.sync.SourceSyncOutcome
import com.finnuen.lemonary.sync.UpdateChecker
import com.finnuen.lemonary.sync.UpdateResult
import com.finnuen.lemonary.util.AdBlocker
import com.finnuen.lemonary.util.BlocklistUpdater
import com.finnuen.lemonary.util.FaviconFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LemonaryUiState(
  val loaded: Boolean = false,
  val sources: List<Source> = emptyList(),
  val library: List<com.finnuen.lemonary.data.LibraryItem> = emptyList(),
  val groups: List<SeriesGroup> = emptyList(),
  val duplicateGroups: List<SeriesGroup> = emptyList(),
  val updates: List<com.finnuen.lemonary.data.UpdateItem> = emptyList(),
  val history: List<com.finnuen.lemonary.data.HistoryItem> = emptyList(),
  val syncLog: List<com.finnuen.lemonary.data.SyncLogEntry> = emptyList(),
  val libraryGroups: List<com.finnuen.lemonary.data.LibraryGroup> = emptyList(),
  val libraryGroupItems: List<com.finnuen.lemonary.data.LibraryGroupItem> = emptyList(),
  val savedLogins: List<com.finnuen.lemonary.data.SavedLoginSummary> = emptyList(),
  val groupDuplicates: Boolean = true,
) {
  val lastSyncAt: Long? get() = sources.mapNotNull { it.lastSyncAt }.maxOrNull()
}

data class SyncUiState(
  val isSyncing: Boolean = false,
  val title: String = "",
  val detail: String = "",
) {
  /** Accessibility text for the header pill; the visible pill only says "Syncing". */
  val pillDescription: String?
    get() = if (!isSyncing) null else listOf("Syncing", title, detail).filter { it.isNotBlank() }.joinToString(" ")
}

data class LemonaryUpdateState(
  val checking: Boolean = false,
  val available: UpdateResult.Available? = null,
  /** 0..1 while the update APK downloads, null otherwise. */
  val downloadProgress: Float? = null,
  /** The APK for [available] is already in cache, complete. */
  val downloaded: Boolean = false,
  /** A download failure or the install-permission line, under the buttons. */
  val notice: String? = null,
)

sealed interface UiEvent {
  data class Message(val text: String) : UiEvent
}

/**
 * Owns local state, the sync queue and settings. The WebView page reader lives
 * in the activity's composition (AndroidView) and is attached to [pool]; the
 * same page-reading and sync code also runs from the background worker.
 */
@OptIn(FlowPreview::class)
class LemonaryViewModel(app: Application) : AndroidViewModel(app) {
  private val db = LemonaryDatabase(app)
  private val repo = AppRepository(db)
  private val settingsStore = SettingsStore(app)
  val settings: StateFlow<AppSettings> = settingsStore.settings

  private val _uiState = MutableStateFlow(LemonaryUiState(groupDuplicates = settingsStore.settings.value.groupDuplicates))
  val uiState: StateFlow<LemonaryUiState> = _uiState.asStateFlow()

  private val _syncState = MutableStateFlow(SyncUiState())
  val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

  private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
  val events: SharedFlow<UiEvent> = _events.asSharedFlow()

  private val _updateState = MutableStateFlow(LemonaryUpdateState())
  val updateState: StateFlow<LemonaryUpdateState> = _updateState.asStateFlow()
  private var updateInstallJob: Job? = null

  private val _showTour = MutableStateFlow(false)
  val showTour: StateFlow<Boolean> = _showTour.asStateFlow()

  private val _pendingImport = MutableStateFlow<BackupFile?>(null)
  val pendingImport: StateFlow<BackupFile?> = _pendingImport.asStateFlow()

  data class LoginPrompt(
    val sourceId: Long,
    val sourceName: String,
    val username: String,
    val password: String,
  )

  private val _loginPrompt = MutableStateFlow<LoginPrompt?>(null)
  val loginPrompt: StateFlow<LoginPrompt?> = _loginPrompt.asStateFlow()

  private val _pendingImportLegacy = MutableStateFlow(false)
  val pendingImportLegacy: StateFlow<Boolean> = _pendingImportLegacy.asStateFlow()

  private val _importPasswordPrompt = MutableStateFlow(false)
  val importPasswordPrompt: StateFlow<Boolean> = _importPasswordPrompt.asStateFlow()

  private val _importError = MutableStateFlow<String?>(null)
  val importError: StateFlow<String?> = _importError.asStateFlow()

  private var pendingImportBytes: ByteArray? = null

  private val _clearBrowsingRequest = MutableStateFlow(0)
  val clearBrowsingRequest: StateFlow<Int> = _clearBrowsingRequest.asStateFlow()

  private val _clearCacheRequest = MutableStateFlow(0)
  val clearCacheRequest: StateFlow<Int> = _clearCacheRequest.asStateFlow()

  private val _backupBusy = MutableStateFlow(false)
  val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

  private val _blocklistUpdating = MutableStateFlow(false)
  val blocklistUpdating: StateFlow<Boolean> = _blocklistUpdating.asStateFlow()

  private val _blocklistCount = MutableStateFlow(0)
  val blocklistCount: StateFlow<Int> = _blocklistCount.asStateFlow()

  private val _searchState = MutableStateFlow(SiteSearchUiState())
  val searchState: StateFlow<SiteSearchUiState> = _searchState.asStateFlow()
  private var searchJob: Job? = null
  private val searchScript: String by lazy {
    getApplication<Application>().assets.open("search_watch.js").bufferedReader().use { it.readText() }
  }

  private val pool = PagePool(SYNC_WORKERS)

  private val extractorSource: String by lazy {
    getApplication<Application>().assets.open("feed_extractor.js").bufferedReader().use { it.readText() }
  }

  private val iconFetchAttempted = mutableSetOf<Long>()

  private data class SyncRequest(
    val sourceId: Long?,
    val announce: Boolean,
    val auto: Boolean,
    /** When set, only these feeds are refreshed (quick refresh / per-feed retry). */
    val kinds: Set<FeedKind>? = null,
    /** Post-browser refresh: a Library progress bump is likely the user's own reading. */
    val markDerivedUpdatesSeen: Boolean = false,
  )

  private val queue = ArrayDeque<SyncRequest>()
  private var queueRunning = false
  private var autoSyncQueued = false
  private var updateCheckStarted = false
  private var loadedDataVersion = -1L
  private var blocklistAutoAttempted = false

  init {
    AdBlocker.setBlockingEnabled(settingsStore.settings.value.adBlockEnabled)
    if (settingsStore.settings.value.autoBackupEnabled && !BackupKeyStore.hasAutoBackupKey(app)) {
      // Upgraded from a plaintext-backup build: require a backup password before enabling.
      settingsStore.update { it.copy(autoBackupEnabled = false, autoBackupFileName = null, lastAutoBackupError = null) }
    }
    viewModelScope.launch {
      reloadNow()
      scheduleIconFetches()
      maybeShowTour()
    }
    // Load/compile the adblock rules on IO immediately, independent of the
    // update-check network call and the first UI frame.
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        AdBlocker.preload(getApplication())
        _blocklistCount.value = AdBlocker.hostCount(getApplication())
      }
      if (!blocklistAutoAttempted && settingsStore.settings.value.adBlockEnabled &&
        !AdBlocker.usingDownloaded(getApplication())
      ) {
        blocklistAutoAttempted = true
        updateBlocklist(silent = true)
      }
    }
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        UpdateDownloader.cleanupInstalled(UpdateDownloader.updatesDir(app), BuildConfig.VERSION_NAME)
      }
      maybeAutoCheckForUpdates()
    }
    viewModelScope.launch {
      var scheduled: Pair<Boolean, Int>? = null
      settingsStore.settings.collect { s ->
        AdBlocker.setBlockingEnabled(s.adBlockEnabled)
        val key = s.backgroundSyncEnabled to s.backgroundSyncMinutes
        if (key != scheduled) {
          scheduled = key
          BackgroundSyncScheduler.schedule(getApplication(), s.backgroundSyncEnabled, s.backgroundSyncMinutes)
        }
        val groupingChanged = s.groupDuplicates != _uiState.value.groupDuplicates
        _uiState.update { it.copy(groupDuplicates = s.groupDuplicates) }
        if (groupingChanged) reloadNow(force = true)
      }
    }
    viewModelScope.launch {
      // Foreground actions reload explicitly right after their write; this
      // listener covers background/worker changes and coalesces bursts.
      DataRefresh.version.drop(1).debounce(80L).collect { reloadNow() }
    }
    viewModelScope.launch {
      DataRefresh.version.drop(1).debounce(15_000L).collect {
        val s = settingsStore.settings.value
        if (s.autoBackupEnabled) runAutoBackup()
      }
    }
  }

  // ------------------------------------------------------------- local state

  private suspend fun reloadNow(force: Boolean = false) {
    val version = DataRefresh.version.value
    if (!force && _uiState.value.loaded && version == loadedDataVersion) return
    loadedDataVersion = version
    val groupDuplicates = settingsStore.settings.value.groupDuplicates
    val (snap, displayed, duplicates) = withContext(Dispatchers.IO) {
      val snapshot = repo.snapshot()
      val allGroups = DuplicateGrouper.group(snapshot.library, snapshot.ignoredPairs, true)
      val groups = if (groupDuplicates) allGroups else snapshot.library.map { SeriesGroup("g${it.id}", listOf(it)) }
      val duplicates = allGroups.filter { it.isGrouped }
      Triple(snapshot, groups, duplicates)
    }
    _uiState.update {
      it.copy(
        loaded = true,
        sources = snap.sources,
        library = snap.library,
        groups = displayed,
        duplicateGroups = duplicates,
        updates = snap.updates,
        history = snap.history,
        syncLog = snap.syncLog,
        libraryGroups = snap.libraryGroups,
        libraryGroupItems = snap.libraryGroupItems,
        savedLogins = snap.savedLogins,
        groupDuplicates = groupDuplicates,
      )
    }
  }

  private fun reload() {
    viewModelScope.launch { reloadNow() }
  }

  fun refreshFromStore() {
    reload()
  }

  private fun message(text: String) {
    _events.tryEmit(UiEvent.Message(text))
  }

  private fun maybeShowTour() {
    val done = settingsStore.settings.value.onboardingDone
    if (done) return
    if (_uiState.value.sources.isEmpty()) {
      _showTour.value = true
    } else {
      settingsStore.update { it.copy(onboardingDone = true) }
    }
  }

  fun dismissTour() {
    settingsStore.update { it.copy(onboardingDone = true) }
    _showTour.value = false
  }

  fun showTourAgain() {
    _showTour.value = true
  }

  // ---------------------------------------------------------------- settings

  fun setGroupDuplicates(enabled: Boolean) {
    settingsStore.update { it.copy(groupDuplicates = enabled) }
  }

  fun setLibraryColumns(columns: Int) {
    settingsStore.update { it.copy(libraryColumns = columns.coerceIn(2, 4)) }
  }

  fun setLibrarySort(sort: LibrarySort) {
    settingsStore.update {
      it.copy(
        librarySort = sort,
        librarySortDescending = if (sort == it.librarySort) it.librarySortDescending else sort.defaultDescending,
      )
    }
  }

  fun setLibrarySortDirection(descending: Boolean) {
    settingsStore.update { it.copy(librarySortDescending = descending) }
  }

  fun setLibraryMediaSeparation(separation: LibraryMediaSeparation) {
    settingsStore.update { it.copy(libraryMediaSeparation = separation) }
  }

  fun setLibraryDisplayMode(mode: LibraryDisplayMode) {
    settingsStore.update { it.copy(libraryDisplayMode = mode) }
  }

  fun setHideThumbnailIndicator(hide: Boolean) {
    settingsStore.update { it.copy(hideThumbnailIndicator = hide) }
  }

  fun setDetailedRunningTitle(enabled: Boolean) {
    settingsStore.update { it.copy(detailedRunningTitle = enabled) }
  }

  fun setDetailedTitleOnly(enabled: Boolean) {
    settingsStore.update { it.copy(detailedTitleOnly = enabled) }
  }

  fun setLibraryFilter(filter: LibraryMediaFilter) {
    settingsStore.update { it.copy(libraryFilter = filter) }
  }

  fun setHideFinished(hide: Boolean) {
    settingsStore.update { it.copy(hideFinished = hide) }
  }

  fun toggleExcludedSite(filter: LibraryMediaFilter, sourceId: Long) {
    settingsStore.update { s ->
      fun toggle(set: Set<Long>): Set<Long> = if (sourceId in set) set - sourceId else set + sourceId
      when (filter) {
        LibraryMediaFilter.ALL -> s.copy(excludedAllSites = toggle(s.excludedAllSites))
        LibraryMediaFilter.MANGA -> s.copy(excludedMangaSites = toggle(s.excludedMangaSites))
        LibraryMediaFilter.ANIME -> s.copy(excludedAnimeSites = toggle(s.excludedAnimeSites))
        LibraryMediaFilter.NOVEL -> s.copy(excludedNovelSites = toggle(s.excludedNovelSites))
      }
    }
  }

  fun setBackgroundSyncEnabled(enabled: Boolean) {
    // Notifications are part of background sync now: on means both are on.
    settingsStore.update { it.copy(backgroundSyncEnabled = enabled, notifyUpdates = enabled) }
  }

  fun setBackgroundSyncMinutes(minutes: Int) {
    if (minutes < 60) return
    settingsStore.update { it.copy(backgroundSyncMinutes = minutes) }
  }

  fun setAutoRetryEnabled(enabled: Boolean) {
    settingsStore.update { it.copy(autoRetryEnabled = enabled) }
  }

  fun setIncludeBrowserData(enabled: Boolean) {
    settingsStore.update { it.copy(includeBrowserData = enabled) }
  }

  fun setAdBlockEnabled(enabled: Boolean) {
    settingsStore.update { it.copy(adBlockEnabled = enabled) }
  }

  fun setDnsProvider(selection: String) {
    settingsStore.update(sync = true) { it.copy(dnsProvider = selection) }
  }

  fun addCustomDns(server: String) {
    val normalized = DnsSettings.normalizeCustom(server)
    if (normalized.isEmpty()) return
    settingsStore.update(sync = true) { current ->
      if (current.customDnsServers.any { DnsSettings.sameServer(it, normalized) }) current
      else current.copy(customDnsServers = current.customDnsServers + normalized)
    }
  }

  // ----------------------------------------------------------------- sources

  suspend fun addSource(draft: SourceDraft): Long {
    val id = withContext(Dispatchers.IO) { repo.addSource(draft) }
    reloadNow()
    scheduleIconFetches()
    return id
  }

  suspend fun updateSource(id: Long, draft: SourceDraft) {
    val oldHome = _uiState.value.sources.firstOrNull { it.id == id }?.homeUrl
    val homeChanged = oldHome != draft.homeUrl
    withContext(Dispatchers.IO) { repo.updateSource(id, draft, clearIcon = homeChanged) }
    reloadNow()
    if (homeChanged) {
      iconFetchAttempted.remove(id)
      scheduleIconFetches()
    }
  }

  /** Saves the browser's current page as one of the source's list links. */
  fun addSourceLink(sourceId: Long, kind: FeedKind, url: String) {
    val source = _uiState.value.sources.firstOrNull { it.id == sourceId } ?: return
    val replacing = !source.urlFor(kind).isNullOrBlank()
    val draft = SourceDraft(
      name = source.name,
      homeUrl = source.homeUrl,
      libraryUrl = if (kind == FeedKind.LIBRARY) url else source.libraryUrl,
      updatesUrl = if (kind == FeedKind.UPDATES) url else source.updatesUrl,
      historyUrl = if (kind == FeedKind.HISTORY) url else source.historyUrl,
      isAnime = source.isAnime,
      isNovel = source.isNovel,
      updatesSkipped = if (kind == FeedKind.UPDATES) false else source.updatesSkipped,
    )
    val complete = !draft.libraryUrl.isNullOrBlank()
    val newlyComplete = complete && !source.isSetupComplete
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.updateSource(sourceId, draft) }
      reloadNow()
      val base = if (replacing) "${kind.label} link updated." else "${kind.label} link added."
      message(if (newlyComplete) "$base Library linked — review and save." else base)
      if (complete) syncSource(sourceId, announce = false)
    }
  }

  /** Clears only the stored Updates entries for one source. */
  fun clearUpdatesList(sourceId: Long) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.clearUpdatesList(sourceId) }
      reloadNow()
      message("Updates list cleared.")
    }
  }

  suspend fun deleteSource(id: Long) {
    withContext(Dispatchers.IO) { repo.deleteSource(id) }
    iconFetchAttempted.remove(id)
    reloadNow()
    message("Site removed.")
  }

  fun deleteSources(ids: Collection<Long>) {
    if (ids.isEmpty()) return
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.deleteSources(ids) }
      ids.forEach { iconFetchAttempted.remove(it) }
      reloadNow()
      message(if (ids.size == 1) "Site removed." else "Removed ${ids.size} sites.")
    }
  }

  fun syncSources(ids: Collection<Long>) {
    if (ids.isEmpty()) return
    ids.forEach { id -> enqueue(SyncRequest(sourceId = id, announce = false, auto = false)) }
    message(if (ids.size == 1) "Syncing site…" else "Syncing ${ids.size} sites…")
  }

  /**
   * Discovers and stores the site-owned icon for sources that have none yet,
   * one at a time in the background. Each source is tried once per process.
   */
  private fun scheduleIconFetches() {
    viewModelScope.launch {
      val missing = withContext(Dispatchers.IO) { repo.sourcesMissingIcons() }
        .filter { iconFetchAttempted.add(it.first) }
      for ((id, homeUrl) in missing) {
        val icon = withContext(Dispatchers.IO) { FaviconFinder.find(homeUrl) } ?: continue
        val stored = withContext(Dispatchers.IO) { repo.setIconUrlIfHomeUnchanged(id, homeUrl, icon) }
        if (stored) reloadNow()
      }
    }
  }

  fun setPinned(id: Long, pinned: Boolean) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.setPinned(id, pinned) }
      reloadNow()
    }
  }

  fun markUpdatesSeen(ids: Collection<Long>) {
    if (ids.isEmpty()) return
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.markUpdatesSeen(ids) }
      reloadNow()
    }
  }

  fun markUpdateSeen(id: Long) = markUpdatesSeen(listOf(id))

  fun markAllUpdatesSeen() {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.markAllUpdatesSeen() }
      reloadNow()
      message("All updates marked as read.")
    }
  }

  fun hideHistory(id: Long) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.hideHistory(id) }
      reloadNow()
    }
  }

  fun hideHistorySelected(ids: Collection<Long>) {
    if (ids.isEmpty()) return
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.hideHistoryItems(ids) }
      reloadNow()
      message("Removed ${ids.size} from history.")
    }
  }

  fun ignoreDuplicateGroup(group: SeriesGroup) {
    val keys = mutableListOf<String>()
    for (i in group.entries.indices) {
      for (j in i + 1 until group.entries.size) {
        keys += DuplicateGrouper.pairKey(group.entries[i], group.entries[j])
      }
    }
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.ignorePairs(keys) }
      reloadNow()
      message("Kept as separate series.")
    }
  }

  // --------------------------------------------------------- library groups

  fun createLibraryGroup(name: String, entries: List<Pair<Long, String>>) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        val id = repo.createLibraryGroup(name)
        if (id > 0) repo.addToLibraryGroup(id, entries)
      }
      reloadNow()
      message("Group created.")
    }
  }

  fun addToLibraryGroup(groupId: Long, entries: List<Pair<Long, String>>) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.addToLibraryGroup(groupId, entries) }
      reloadNow()
      message("Added to group.")
    }
  }

  fun addToLibraryGroups(groupIds: List<Long>, entries: List<Pair<Long, String>>) {
    if (groupIds.isEmpty() || entries.isEmpty()) return
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.addToLibraryGroups(groupIds, entries) }
      reloadNow()
      message(if (groupIds.size == 1) "Added to group." else "Added to ${groupIds.size} groups.")
    }
  }

  fun removeFromLibraryGroup(groupId: Long, entries: List<Pair<Long, String>>) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.removeFromLibraryGroup(groupId, entries) }
      reloadNow()
      message("Removed from group.")
    }
  }

  fun renameLibraryGroup(id: Long, name: String) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.renameLibraryGroup(id, name) }
      reloadNow()
    }
  }

  fun deleteLibraryGroup(id: Long) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.deleteLibraryGroup(id) }
      if (settingsStore.settings.value.libraryGroupFilter == LibraryGroupFilter.Custom(id)) {
        settingsStore.update { it.copy(libraryGroupFilter = LibraryGroupFilter.All) }
      }
      reloadNow()
      message("Group deleted.")
    }
  }

  fun setLibraryGroupFilter(filter: LibraryGroupFilter) {
    settingsStore.update { it.copy(libraryGroupFilter = filter) }
  }

  // ------------------------------------------------------------- page bridge

  fun attachSyncWebView(index: Int, view: WebView) {
    if (index !in 0 until SYNC_WORKERS) return
    pool.attach(index, PageReader(view, extractorSource))
  }

  fun syncWebViewAt(index: Int): WebView? = pool.readerAt(index)?.webView

  fun detachSyncWebView(index: Int, view: WebView) {
    val reader = pool.readerAt(index) ?: return
    if (reader.webView === view) pool.detach(index, reader)
  }

  /** Called once after the hidden WebView pool exists in the composition. */
  fun onSyncWebViewReady() {
    if (autoSyncQueued) return
    autoSyncQueued = true
    viewModelScope.launch {
      while (!_uiState.value.loaded) delay(20)
      val due = _uiState.value.sources.any { src ->
        src.hasAnyFeed && src.isSetupComplete && !src.needsLogin &&
          (src.lastSyncAt == null || System.currentTimeMillis() - src.lastSyncAt > AUTO_SYNC_AGE_MS)
      }
      if (due) enqueue(SyncRequest(sourceId = null, announce = false, auto = true))
      maybeAutoCheckForUpdates()
    }
  }

  /** Main-frame navigation started in a pool worker: the new document is committing. */
  fun onSyncPageStarted(index: Int, url: String?) {
    pool.readerAt(index)?.onPageStarted(url)
  }

  fun onSyncPageError(index: Int, description: String?) {
    pool.readerAt(index)?.onPageError(description)
  }

  /**
   * The hidden reader only ever navigates inside the site it was asked to
   * read. Pop-ups, ad redirects and off-site login hops are stopped and
   * reported as a failed page instead of being rendered.
   */
  fun isSyncHostAllowed(index: Int, targetHost: String): Boolean {
    return pool.readerAt(index)?.isHostAllowed(targetHost) ?: true
  }

  // -------------------------------------------------------------- sync queue

  fun syncAll(announce: Boolean = true) {
    enqueue(SyncRequest(sourceId = null, announce = announce, auto = false))
  }

  fun syncSource(sourceId: Long, announce: Boolean = false) {
    enqueue(SyncRequest(sourceId = sourceId, announce = announce, auto = false))
  }

  fun retryFeed(sourceId: Long, kind: FeedKind) {
    message("Retrying ${kind.label}…")
    enqueue(SyncRequest(sourceId = sourceId, announce = false, auto = false, kinds = setOf(kind)))
  }

  /** Pull-down refresh: reload local data immediately and sync all sites. */
  fun pullRefresh() {
    viewModelScope.launch {
      reloadNow()
      enqueue(SyncRequest(sourceId = null, announce = false, auto = false))
    }
  }

  /**
   * Called when the in-app browser closes.
   *
   * After a normal reading session only this source's Library and History feeds
   * are refreshed, so the title just left shows its new read progress and
   * history immediately instead of waiting for a global sync. A source that
   * still needs a sign-in, has never synced or has an unresolved error gets a
   * full sync instead. Library-derived Updates from this immediate refresh are
   * stored as already read so your own reading does not look like a new release.
   */
  fun onBrowserClosed(sourceId: Long?) {
    if (sourceId == null) return
    val source = _uiState.value.sources.firstOrNull { it.id == sourceId } ?: return
    if (!source.hasAnyFeed || !source.isSetupComplete) return
    val needsFullSync = source.needsLogin || source.lastSyncAt == null || !source.lastError.isNullOrBlank()
    if (needsFullSync) {
      enqueue(SyncRequest(sourceId, announce = false, auto = false, markDerivedUpdatesSeen = true))
      return
    }
    val quickKinds = setOf(FeedKind.LIBRARY, FeedKind.HISTORY).filterTo(LinkedHashSet()) { source.hasFeed(it) }
    if (quickKinds.isNotEmpty()) {
      enqueue(
        SyncRequest(
          sourceId,
          announce = false,
          auto = false,
          kinds = quickKinds,
          markDerivedUpdatesSeen = true,
        ),
      )
    }
  }

  private fun enqueue(request: SyncRequest) {
    if (!pool.hasAnyReader()) return
    if (request.auto && queue.any { it.sourceId == null }) return
    if (request.sourceId != null && queue.any { it.sourceId == null || it.sourceId == request.sourceId }) return
    if (!request.auto && queue.any { it.sourceId == request.sourceId }) return
    queue.addLast(request)
    if (queueRunning) return
    queueRunning = true
    viewModelScope.launch {
      try {
        while (queue.isNotEmpty()) {
          val next = queue.removeFirst()
          runSync(next)
        }
      } finally {
        queueRunning = false
        _syncState.value = SyncUiState()
      }
    }
  }

  private suspend fun runSync(request: SyncRequest) {
    val sources = withContext(Dispatchers.IO) { repo.snapshot().sources }
    val all = sources.filter { it.hasAnyFeed && it.isSetupComplete }
    val now = System.currentTimeMillis()
    val targets = when {
      request.sourceId != null -> all.filter { it.id == request.sourceId }
      request.auto -> all.filter { src ->
        !src.needsLogin && (src.lastSyncAt == null || now - src.lastSyncAt > AUTO_SYNC_AGE_MS)
      }
      else -> all
    }
    if (targets.isEmpty()) {
      if (!request.auto) {
        val hasBrowserOnly = sources.any { !it.hasAnyFeed }
        if (hasBrowserOnly && request.sourceId == null) message("No library links yet.")
      }
      return
    }

    val syncer = FeedSyncer(repo, pool, retryEnabled = { settingsStore.settings.value.autoRetryEnabled })
    var okSources = 0
    var warnedSources = 0
    for ((index, source) in targets.withIndex()) {
      _syncState.value = SyncUiState(
        isSyncing = true,
        title = source.name,
        detail = if (targets.size > 1) "${index + 1} of ${targets.size}" else "",
      )
      val raw = runCatching {
        syncer.syncSource(
          source = source,
          now = now,
          kinds = request.kinds,
          markDerivedUpdatesSeen = request.markDerivedUpdatesSeen,
        )
      }.getOrNull()
      val result = raw ?: SourceSyncOutcome(loginNeeded = false, hadWarning = true)
      if (result.loginNeeded || result.hadWarning) warnedSources++ else okSources++
    }
    reloadNow()

    if (request.announce) {
      when {
        warnedSources > 0 && okSources > 0 -> message("Sync finished. Some pages need attention.")
        warnedSources > 0 -> message("Sync needs attention. Check Browse or Settings › Sync activity.")
        else -> message("Sites are up to date.")
      }
    }
  }

  // --------------------------------------------------------------- unified search

  fun searchAll(rawQuery: String) {
    val q = rawQuery.trim()
    if (q.isEmpty()) {
      clearSearch()
      return
    }
    searchJob?.cancel()
    val sources = _uiState.value.sources.filter { it.homeUrl.isNotBlank() }
    if (sources.isEmpty() || !pool.hasAnyReader()) {
      _searchState.value = SiteSearchUiState(
        query = q,
        running = false,
        failures = sources.map { SearchFailure(it.id, it.name, it.homeUrl, "Search unavailable") },
      )
      return
    }
    _searchState.value = SiteSearchUiState(query = q, running = true)
    searchJob = viewModelScope.launch {
      try {
        coroutineScope {
          for (source in sources) {
            launch {
              val extraction = pool.search(source.homeUrl, q, searchScript)
              if (_searchState.value.query != q) return@launch
              if (extraction == null || extraction.loginRequired) {
                _searchState.update { state ->
                  if (state.query != q) state
                  else state.copy(
                    failures = state.failures + SearchFailure(
                      sourceId = source.id,
                      sourceName = source.name,
                      homeUrl = source.homeUrl,
                      message = "Couldn't read search results",
                    ),
                  )
                }
              } else {
                val mapped = SearchResults.dedupe(
                  extraction.items.map { item ->
                    val rawLine = item.lines.firstOrNull().orEmpty().trim()
                    val subtitle = if (rawLine.isEmpty()) "" else ChapterText.formatProgress(rawLine, source.isAnime)
                    SearchResultItem(
                      sourceId = source.id,
                      sourceName = source.name,
                      sourceIconUrl = source.iconUrl,
                      sourceIsAnime = source.isAnime,
                      sourceIsNovel = source.isNovel,
                      title = item.title,
                      url = item.url.ifBlank { source.homeUrl },
                      cover = item.cover,
                      subtitle = subtitle,
                    )
                  },
                )
                _searchState.update { state ->
                  if (state.query != q) state else state.copy(results = state.results + mapped)
                }
              }
            }
          }
        }
      } finally {
        _searchState.update { state ->
          if (state.query == q) state.copy(running = false) else state
        }
      }
    }
  }

  fun clearSearch() {
    searchJob?.cancel()
    searchJob = null
    _searchState.value = SiteSearchUiState()
  }

  // --------------------------------------------------------------- blocklist

  fun updateBlocklist(silent: Boolean = false) {
    if (_blocklistUpdating.value) return
    _blocklistUpdating.value = true
    viewModelScope.launch {
      try {
        val result = withContext(Dispatchers.IO) { BlocklistUpdater.update(getApplication()) }
        if (result != null) {
          _blocklistCount.value = result.hostCount
          settingsStore.update {
            it.copy(blocklistUpdatedAt = System.currentTimeMillis(), blocklistHostCount = result.hostCount)
          }
          if (!silent) message("Blocklist updated: ${result.hostCount} hosts.")
        } else if (!silent) {
          message("Couldn't update the blocklist. The current list is unchanged.")
        }
      } finally {
        _blocklistUpdating.value = false
      }
    }
  }

  // ------------------------------------------------------------------ backup

  fun exportBackup(uri: Uri, password: String, includeBrowserData: Boolean) {
    if (_backupBusy.value) return
    _backupBusy.value = true
    viewModelScope.launch {
      try {
        val ok = withContext(Dispatchers.IO) {
          val app = getApplication<Application>()
          val file = BackupManager.build(
            repo = repo,
            settingsStore = settingsStore,
            versionName = BuildConfig.VERSION_NAME,
            sessions = if (includeBrowserData) BackupManager.collectSessions(repo) else emptyList(),
            blocklistFiles = BackupManager.collectBlocklistFiles(app),
            savedLogins = if (includeBrowserData) repo.exportSavedLogins() else emptyList(),
            includeBrowserData = includeBrowserData,
          )
          val bytes = BackupCrypto.encrypt(BackupManager.encode(file), password)
          BackupManager.writeBytes(app, uri, bytes)
        }
        message(if (ok) "Backup exported." else "Couldn't write the backup file.")
      } finally {
        _backupBusy.value = false
      }
    }
  }

  fun prepareImport(uri: Uri) {
    if (_backupBusy.value) return
    _backupBusy.value = true
    viewModelScope.launch {
      try {
        val bytes = withContext(Dispatchers.IO) { BackupManager.readBytes(getApplication(), uri) }
        if (bytes == null || bytes.isEmpty()) {
          message("That file isn't a valid Lemonary backup.")
          return@launch
        }
        if (BackupCrypto.isEncrypted(bytes)) {
          pendingImportBytes = bytes
          _importError.value = null
          _importPasswordPrompt.value = true
        } else {
          // Legacy plaintext JSON backup.
          val text = withContext(Dispatchers.IO) { String(bytes, Charsets.UTF_8) }
          val file = BackupManager.decode(text)
          if (file == null) {
            message("That file isn't a valid Lemonary backup.")
          } else {
            _pendingImportLegacy.value = true
            _pendingImport.value = file
          }
        }
      } finally {
        _backupBusy.value = false
      }
    }
  }

  fun submitImportPassword(password: String) {
    val bytes = pendingImportBytes ?: return
    viewModelScope.launch {
      val text = withContext(Dispatchers.IO) { BackupCrypto.decrypt(bytes, password) }
      val file = text?.let { BackupManager.decode(it) }
      if (file == null) {
        _importError.value = "Wrong password or damaged backup."
        message("Wrong password or damaged backup.")
      } else {
        pendingImportBytes = null
        _importPasswordPrompt.value = false
        _importError.value = null
        _pendingImportLegacy.value = false
        _pendingImport.value = file
      }
    }
  }

  fun clearImportError() {
    _importError.value = null
  }

  fun cancelImportPassword() {
    pendingImportBytes = null
    _importPasswordPrompt.value = false
    _importError.value = null
  }

  fun cancelImport() {
    pendingImportBytes = null
    _importPasswordPrompt.value = false
    _importError.value = null
    _pendingImportLegacy.value = false
    _pendingImport.value = null
  }

  fun confirmImport(merge: Boolean) {
    val file = _pendingImport.value ?: return
    _pendingImport.value = null
    _pendingImportLegacy.value = false
    viewModelScope.launch {
      _backupBusy.value = true
      try {
        val app = getApplication<Application>()
        withContext(Dispatchers.IO) {
          if (merge) BackupManager.merge(app, repo, file)
          else BackupManager.restore(app, repo, settingsStore, file)
        }
        if (!merge && settingsStore.settings.value.autoBackupEnabled && !BackupKeyStore.hasAutoBackupKey(app)) {
          settingsStore.update { it.copy(autoBackupEnabled = false) }
        }
        AdBlocker.reload()
        reloadNow()
        message(if (merge) "Backup merged: ${file.sources.size} sites." else "Backup restored: ${file.sources.size} sites.")
      } catch (e: Exception) {
        message("Couldn't import the backup: ${e.message ?: "unknown error"}")
      } finally {
        _backupBusy.value = false
      }
    }
  }

  // ------------------------------------------------------------ saved logins

  fun onLoginCaptured(sourceId: Long, username: String, password: String) {
    if (username.isBlank() || password.isBlank()) return
    viewModelScope.launch {
      val existing = withContext(Dispatchers.IO) { repo.getSavedLogin(sourceId) }
      if (existing != null && existing.username == username.trim() && existing.password == password) return@launch
      val sourceName = _uiState.value.sources.firstOrNull { it.id == sourceId }?.name ?: "this site"
      _loginPrompt.value = LoginPrompt(sourceId, sourceName, username.trim(), password)
    }
  }

  fun savePendingLogin() {
    val prompt = _loginPrompt.value ?: return
    _loginPrompt.value = null
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.saveLogin(prompt.sourceId, prompt.username, prompt.password) }
      reloadNow()
      message("Login saved.")
    }
  }

  fun dismissLoginPrompt() {
    _loginPrompt.value = null
  }

  fun clearSavedLogin(sourceId: Long) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { repo.deleteLogin(sourceId) }
      reloadNow()
      message("Saved login removed.")
    }
  }

  fun loadSavedLogin(sourceId: Long, onLoaded: (com.finnuen.lemonary.data.SavedLogin?) -> Unit) {
    viewModelScope.launch {
      val login = withContext(Dispatchers.IO) { repo.getSavedLogin(sourceId) }
      onLoaded(login)
    }
  }

  // --------------------------------------------------------- browsing data

  fun clearBrowsingData() {
    viewModelScope.launch {
      withContext(Dispatchers.Main) {
        runCatching {
          val app = getApplication<Application>()
          val cookies = CookieManager.getInstance()
          cookies.removeAllCookies(null)
          cookies.flush()
          WebStorage.getInstance().deleteAllData()
          val db = WebViewDatabase.getInstance(app)
          db.clearFormData()
          db.clearUsernamePassword()
          db.clearHttpAuthUsernamePassword()
          for (i in 0 until SYNC_WORKERS) {
            runCatching { pool.readerAt(i)?.webView?.clearCache(true) }
          }
        }
      }
      _clearBrowsingRequest.update { it + 1 }
      message("Browsing data cleared. Sign in again on your sites.")
    }
  }

  fun clearBrowsingCache() {
    viewModelScope.launch {
      withContext(Dispatchers.Main) {
        runCatching {
          for (i in 0 until SYNC_WORKERS) {
            runCatching { pool.readerAt(i)?.webView?.clearCache(true) }
          }
        }
      }
      _clearCacheRequest.update { it + 1 }
      message("Browsing cache cleared.")
    }
  }

  fun setAutoBackupEnabled(enabled: Boolean) {
    if (enabled) {
      settingsStore.update { it.copy(autoBackupEnabled = true, autoBackupFileName = null) }
      viewModelScope.launch { runAutoBackup() }
    } else {
      settingsStore.update { it.copy(autoBackupEnabled = false, autoBackupFileName = null) }
    }
  }

  fun setAutoBackupFolder(uri: Uri) {
    val persisted = BackupManager.persistFolderPermission(getApplication(), uri)
    val hasKey = BackupKeyStore.hasAutoBackupKey(getApplication())
    settingsStore.update {
      it.copy(
        autoBackupEnabled = hasKey,
        autoBackupTreeUri = uri.toString(),
        autoBackupFileName = null,
        lastAutoBackupError = when {
          !persisted -> "Folder permission couldn't be saved."
          !hasKey -> "Set a backup password to enable auto-backup."
          else -> null
        },
      )
    }
    if (hasKey) viewModelScope.launch { runAutoBackup() }
  }

  private suspend fun runAutoBackup() {
    withContext(Dispatchers.IO) {
      BackupManager.autoBackup(getApplication(), repo, settingsStore, BuildConfig.VERSION_NAME)
    }
  }

  // ---------------------------------------------------------- update checks

  fun checkForUpdates() {
    viewModelScope.launch { runUpdateCheck(manual = true) }
  }

  private suspend fun maybeAutoCheckForUpdates() {
    if (updateCheckStarted) return
    updateCheckStarted = true
    val last = settingsStore.lastUpdateCheck()
    if (System.currentTimeMillis() - last < UPDATE_CHECK_INTERVAL_MS) return
    runUpdateCheck(manual = false)
  }

  private suspend fun runUpdateCheck(manual: Boolean) {
    if (_updateState.value.checking) return
    _updateState.update { it.copy(checking = true) }
    try {
      val app = getApplication<Application>()
      val result = withContext(Dispatchers.IO) {
        UpdateDownloader.cleanupInstalled(UpdateDownloader.updatesDir(app), BuildConfig.VERSION_NAME)
        UpdateChecker.check(BuildConfig.VERSION_NAME)
      }
      if (result !is UpdateResult.Failed) settingsStore.setLastUpdateCheck(System.currentTimeMillis())
      when (result) {
        is UpdateResult.Available -> {
          if (!manual && settingsStore.settings.value.ignoredUpdate == result.latest) {
            _updateState.value = LemonaryUpdateState()
          } else {
            val dir = UpdateDownloader.updatesDir(app)
            val complete = UpdateDownloader.complete(dir, result.latest, result.assetSize)
            _updateState.value = LemonaryUpdateState(
              available = result,
              downloaded = complete != null,
            )
          }
        }
        UpdateResult.Current -> {
          _updateState.value = LemonaryUpdateState()
          if (manual) message("You're on the latest version (${BuildConfig.VERSION_NAME}).")
        }
        UpdateResult.Failed -> {
          _updateState.value = LemonaryUpdateState()
          if (manual) message("Couldn't check for updates right now.")
        }
      }
    } finally {
      _updateState.update { it.copy(checking = false) }
    }
  }

  /** "Ignore this update": this tag stays quiet on launch until a newer one is out. */
  fun ignoreUpdate() {
    val latest = _updateState.value.available?.latest ?: return
    updateInstallJob?.cancel()
    updateInstallJob = null
    settingsStore.update { it.copy(ignoredUpdate = latest) }
    _updateState.value = LemonaryUpdateState()
  }

  /** "Remind me later": closes this prompt; a partial download stays for resume. */
  fun dismissUpdate() {
    updateInstallJob?.cancel()
    updateInstallJob = null
    _updateState.value = LemonaryUpdateState()
  }

  /**
   * Downloads the release APK into app-private cache (resumable), then hands
   * it to Android's installer. The installer is the user's confirmation step;
   * the app never replaces itself quietly. "Install unknown apps" has to be
   * allowed for Lemonary first, so that check opens the system page.
   */
  fun downloadAndInstallUpdate() {
    val available = _updateState.value.available ?: return
    val app = getApplication<Application>()
    val dir = UpdateDownloader.updatesDir(app)
    val existing = UpdateDownloader.complete(dir, available.latest, available.assetSize)
    if (existing != null) {
      _updateState.update { it.copy(downloaded = true, notice = null) }
      if (!ApkInstaller.canInstall(app)) {
        _updateState.update {
          it.copy(notice = "Allow Lemonary to install apps, then tap Install now again.")
        }
        ApkInstaller.openInstallPermission(app)
        return
      }
      if (!ApkInstaller.install(app, existing)) {
        _updateState.update { it.copy(notice = "No app could open the installer. Tap Install now to try again.") }
      }
      return
    }
    if (updateInstallJob?.isActive == true) return
    if (!ApkInstaller.canInstall(app)) {
      _updateState.update {
        it.copy(notice = "Allow Lemonary to install apps, then tap Download and install now again.")
      }
      ApkInstaller.openInstallPermission(app)
      return
    }
    updateInstallJob = viewModelScope.launch {
      try {
        _updateState.update { it.copy(downloadProgress = 0f, notice = null) }
        val file = runCatching {
          withContext(Dispatchers.IO) {
            UpdateDownloader.download(
              dir = dir,
              version = available.latest,
              url = available.assetUrl.ifBlank { UpdateChecker.APK_URL },
              expected = available.assetSize,
            ) { fraction ->
              _updateState.update { it.copy(downloadProgress = fraction) }
            }
          }
        }.getOrElse { error ->
          if (error is kotlinx.coroutines.CancellationException) throw error
          _updateState.update {
            it.copy(
              downloadProgress = null,
              notice = "Download paused: ${error.message ?: "check the connection"}. " +
                "Tap Download and install now to resume.",
            )
          }
          return@launch
        }
        _updateState.update { it.copy(downloadProgress = null, downloaded = true) }
        if (!ApkInstaller.canInstall(app)) {
          _updateState.update {
            it.copy(notice = "Allow Lemonary to install apps, then tap Install now again.")
          }
          ApkInstaller.openInstallPermission(app)
          return@launch
        }
        if (!ApkInstaller.install(app, file)) {
          _updateState.update { it.copy(notice = "The update is downloaded; tap Install now.") }
        }
      } finally {
        updateInstallJob = null
      }
    }
  }

  override fun onCleared() {
    updateInstallJob?.cancel()
    searchJob?.cancel()
    pool.close()
    db.close()
    super.onCleared()
  }

  companion object {
    private const val AUTO_SYNC_AGE_MS = 15 * 60 * 1000L
    private const val UPDATE_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
    const val SYNC_WORKERS = 3
  }
}
