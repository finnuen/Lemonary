package com.finnuen.lemonary.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.finnuen.lemonary.BuildConfig
import com.finnuen.lemonary.LemonaryViewModel
import com.finnuen.lemonary.UiEvent
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.data.SourceDraft
import com.finnuen.lemonary.ui.theme.ErrorRed
import com.finnuen.lemonary.ui.theme.Ink
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.util.AdBlocker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

private enum class MainTab(val label: String, val icon: ImageVector) {
  LIBRARY("Library", Icons.Rounded.AutoStories),
  UPDATES("Updates", Icons.Rounded.NotificationsActive),
  HISTORY("History", Icons.Rounded.History),
  BROWSE("Browse", Icons.Rounded.Explore),
  MORE("Settings", Icons.Rounded.Settings),
}

private data class EditorTarget(val editing: Source?)

@Composable
fun LemonaryApp(viewModel: LemonaryViewModel, initialTab: String? = null) {
  val ui by viewModel.uiState.collectAsStateWithLifecycle()
  val sync by viewModel.syncState.collectAsStateWithLifecycle()
  val search by viewModel.searchState.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val updateState by viewModel.updateState.collectAsStateWithLifecycle()
  val showTour by viewModel.showTour.collectAsStateWithLifecycle()
  val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
  val loginPrompt by viewModel.loginPrompt.collectAsStateWithLifecycle()
  val pendingImportLegacy by viewModel.pendingImportLegacy.collectAsStateWithLifecycle()
  val importPasswordPrompt by viewModel.importPasswordPrompt.collectAsStateWithLifecycle()
  val importError by viewModel.importError.collectAsStateWithLifecycle()
  val clearBrowsingRequest by viewModel.clearBrowsingRequest.collectAsStateWithLifecycle()
  val clearCacheRequest by viewModel.clearCacheRequest.collectAsStateWithLifecycle()
  val backupBusy by viewModel.backupBusy.collectAsStateWithLifecycle()
  val blocklistUpdating by viewModel.blocklistUpdating.collectAsStateWithLifecycle()
  val blocklistCount by viewModel.blocklistCount.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var tabName by rememberSaveable { mutableStateOf(initialTab ?: MainTab.LIBRARY.name) }
  val tab = MainTab.entries.firstOrNull { it.name == tabName } ?: MainTab.LIBRARY
  var browser by remember { mutableStateOf<BrowserRequest?>(null) }
  var editor by remember { mutableStateOf<EditorTarget?>(null) }
  var duplicatesOpen by remember { mutableStateOf(false) }
  var syncLogOpen by remember { mutableStateOf(false) }
  var pendingDelete by remember { mutableStateOf<Source?>(null) }
  var pendingClearLists by remember { mutableStateOf<Source?>(null) }
  var returnToSheetFor by remember { mutableStateOf<Long?>(null) }
  var librarySheetRequest by remember { mutableIntStateOf(0) }
  var importPassword by remember { mutableStateOf("") }

  LaunchedEffect(importPasswordPrompt) {
    if (importPasswordPrompt) importPassword = ""
  }

  val hookSource = remember {
    context.assets.open("capture_hook.js").bufferedReader().use { it.readText() }
  }

  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      if (event is UiEvent.Message) {
        scope.launch {
          snackbarHostState.currentSnackbarData?.dismiss()
          snackbarHostState.showSnackbar(event.text)
        }
      }
    }
  }

  // After "Add as library link" in the setup flow, reopen the site sheet with
  // the saved Library URL and the dimmed library-based Updates/History fields.
  LaunchedEffect(ui.sources, returnToSheetFor) {
    val id = returnToSheetFor ?: return@LaunchedEffect
    val updated = ui.sources.firstOrNull { it.id == id }
    if (updated != null && updated.hasFeed(FeedKind.LIBRARY)) {
      returnToSheetFor = null
      editor = EditorTarget(updated)
    }
  }

  fun openEntry(sourceId: Long, url: String) {
    val source = ui.sources.firstOrNull { it.id == sourceId } ?: return
    val target = url.trim().takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: source.homeUrl
    browser = BrowserRequest(sourceId = source.id, sourceName = source.name, url = target)
  }

  fun openSource(source: Source) {
    browser = BrowserRequest(sourceId = source.id, sourceName = source.name, url = source.homeUrl)
  }

  fun closeBrowser() {
    val request = browser
    browser = null
    if (request != null) viewModel.onBrowserClosed(request.sourceId)
  }

  fun handleSave(draft: SourceDraft) {
    val target = editor ?: return
    editor = null
    scope.launch {
      if (target.editing == null) {
        val id = viewModel.addSource(draft)
        browser = BrowserRequest(sourceId = id, sourceName = draft.name, url = draft.homeUrl)
      } else {
        viewModel.updateSource(target.editing.id, draft)
        if (draft.libraryUrl != null) viewModel.syncSource(target.editing.id, announce = true)
      }
    }
  }

  fun requestDelete(source: Source) {
    editor = null
    pendingDelete = source
  }

  val browserSource = browser?.sourceId?.let { id -> ui.sources.firstOrNull { it.id == id } }
  val unseenUpdates by remember(ui.updates) { derivedStateOf { ui.updates.count { it.seenAt == null } } }
  val pullRefresh: () -> Unit = { viewModel.pullRefresh() }

  Box(Modifier.fillMaxSize().background(Ink)) {
    // The browser WebView is created once here (just after the first frame)
    // and stays warm behind the app while no request is open. zIndex brings it
    // above the Scaffold and sheets only while a request is active.
    BrowserScreen(
      request = browser,
      source = browserSource,
      onAddSourceLink = { kind, url ->
        val sourceId = browser?.sourceId
        if (sourceId != null) {
          val sourceBefore = ui.sources.firstOrNull { it.id == sourceId }
          viewModel.addSourceLink(sourceId, kind, url)
          if (kind == FeedKind.LIBRARY && sourceBefore != null && !sourceBefore.hasFeed(FeedKind.LIBRARY)) {
            // Return to the add-site sheet with the just-added values; the
            // sheet's Save changes queues the full sync.
            returnToSheetFor = sourceId
            browser = null
          }
        }
      },
      onClose = { closeBrowser() },
      onLoginCaptured = { sourceId, username, password ->
        viewModel.onLoginCaptured(sourceId, username, password)
      },
      onLoadSavedLogin = { sourceId, onLoaded -> viewModel.loadSavedLogin(sourceId, onLoaded) },
      clearBrowsingRequest = clearBrowsingRequest,
      clearCacheRequest = clearCacheRequest,
      modifier = Modifier
        .fillMaxSize()
        .zIndex(if (browser != null) 2f else 0f),
    )

    // Hidden WebView pool that renders the linked pages after the user has
    // signed in. It sits under the opaque app surface and consumes stray touches.
    SyncWebViewPool(
      viewModel = viewModel,
      hookSource = hookSource,
      paused = browser != null && !sync.isSyncing,
      modifier = Modifier.align(Alignment.TopStart),
    )

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = Ink,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      snackbarHost = {
        SnackbarHost(snackbarHostState) { data ->
          Snackbar(
            snackbarData = data,
            containerColor = InkRaised,
            contentColor = TextMain,
            actionColor = Lavender,
            shape = RoundedCornerShape(14.dp),
          )
        }
      },
      bottomBar = {
        Column {
          HorizontalDivider(color = InkOutline.copy(alpha = 0.55f), thickness = 1.dp)
          NavigationBar(
            containerColor = Color(0xFF121218),
            tonalElevation = 0.dp,
          ) {
            MainTab.entries.forEach { item ->
              NavigationBarItem(
                selected = tab == item,
                onClick = {
                  duplicatesOpen = false
                  syncLogOpen = false
                  if (item == MainTab.LIBRARY && tab == MainTab.LIBRARY) {
                    librarySheetRequest++
                  } else {
                    tabName = item.name
                  }
                },
                icon = {
                  if (item == MainTab.UPDATES && unseenUpdates > 0) {
                    BadgedBox(
                      badge = {
                        Badge(containerColor = Lavender, contentColor = OnLavender) {
                          Text(
                            text = if (unseenUpdates > 99) "99+" else unseenUpdates.toString(),
                            color = OnLavender,
                            fontWeight = FontWeight.SemiBold,
                          )
                        }
                      },
                    ) {
                      Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(23.dp))
                    }
                  } else {
                    Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(23.dp))
                  }
                },
                label = { Text(item.label, fontWeight = if (tab == item) FontWeight.SemiBold else FontWeight.Medium) },
                colors = NavigationBarItemDefaults.colors(
                  selectedIconColor = Lavender,
                  selectedTextColor = Lavender,
                  indicatorColor = Color(0xFF34305A),
                  unselectedIconColor = TextMuted,
                  unselectedTextColor = TextMuted,
                ),
              )
            }
          }
        }
      },
    ) { inner ->
      Box(Modifier.fillMaxSize().padding(inner)) {
        when (tab) {
          MainTab.LIBRARY -> LibraryScreen(
            state = ui,
            syncState = sync,
            settings = settings,
            openSheetRequest = librarySheetRequest,
            onOpenSheetHandled = { librarySheetRequest = 0 },
            onOpenEntry = { sourceId, url -> openEntry(sourceId, url) },
            onOpenSite = { openSource(it) },
            onAddSite = { editor = EditorTarget(null) },
            onGoBrowse = { tabName = MainTab.BROWSE.name },
            onSync = { viewModel.syncAll(announce = true) },
            onRefresh = pullRefresh,
            onSetColumns = { viewModel.setLibraryColumns(it) },
            onSetSort = { viewModel.setLibrarySort(it) },
            onSetSortDirection = { viewModel.setLibrarySortDirection(it) },
            onSetMediaSeparation = { viewModel.setLibraryMediaSeparation(it) },
            onSetDisplayMode = { viewModel.setLibraryDisplayMode(it) },
            onSetHideIndicator = { viewModel.setHideThumbnailIndicator(it) },
            onSetDetailedRunningTitle = { viewModel.setDetailedRunningTitle(it) },
            onSetDetailedTitleOnly = { viewModel.setDetailedTitleOnly(it) },
            onSetFilter = { viewModel.setLibraryFilter(it) },
            onToggleExcludedSite = { filter, siteId -> viewModel.toggleExcludedSite(filter, siteId) },
            onSetHideFinished = { viewModel.setHideFinished(it) },
            onSetGroupFilter = { viewModel.setLibraryGroupFilter(it) },
            onCreateGroup = { name, entries -> viewModel.createLibraryGroup(name, entries) },
            onAddToGroup = { groupId, entries -> viewModel.addToLibraryGroup(groupId, entries) },
            onAddToGroups = { groupIds, entries -> viewModel.addToLibraryGroups(groupIds, entries) },
            onRemoveFromGroup = { groupId, entries -> viewModel.removeFromLibraryGroup(groupId, entries) },
            onRenameGroup = { groupId, name -> viewModel.renameLibraryGroup(groupId, name) },
            onDeleteGroup = { groupId -> viewModel.deleteLibraryGroup(groupId) },
          )
          MainTab.UPDATES -> UpdatesScreen(
            state = ui,
            syncState = sync,
            onOpenUpdate = { item -> openEntry(item.sourceId, item.url) },
            onMarkUpdatesRead = { items -> viewModel.markUpdatesSeen(items.map { it.id }) },
            onSync = { viewModel.syncAll(announce = true) },
            onRefresh = pullRefresh,
            onMarkAllRead = { viewModel.markAllUpdatesSeen() },
            onAddSite = { editor = EditorTarget(null) },
            onGoBrowse = { tabName = MainTab.BROWSE.name },
          )
          MainTab.HISTORY -> HistoryScreen(
            state = ui,
            syncState = sync,
            onOpenHistory = { item -> openEntry(item.sourceId, item.url) },
            onHideHistory = { item -> viewModel.hideHistory(item.id) },
            onHideHistorySelected = { ids -> viewModel.hideHistorySelected(ids) },
            onSync = { viewModel.syncAll(announce = true) },
            onRefresh = pullRefresh,
            onAddSite = { editor = EditorTarget(null) },
            onGoBrowse = { tabName = MainTab.BROWSE.name },
          )
          MainTab.BROWSE -> BrowseScreen(
            state = ui,
            syncState = sync,
            settings = settings,
            searchState = search,
            onSearch = { viewModel.searchAll(it) },
            onClearSearch = { viewModel.clearSearch() },
            onOpenSearchResult = { sourceId, url -> openEntry(sourceId, url) },
            onOpenSearchFallback = { sourceId ->
              ui.sources.firstOrNull { it.id == sourceId }?.let { openSource(it) }
            },
            onAddSite = { editor = EditorTarget(null) },
            onOpenSource = { openSource(it) },
            onSyncSource = { viewModel.syncSource(it.id, announce = true) },
            onSyncAll = { viewModel.syncAll(announce = true) },
            onRefresh = pullRefresh,
            onRetryFeed = { id, kind -> viewModel.retryFeed(id, kind) },
            onEditSource = { editor = EditorTarget(it) },
            onTogglePin = { viewModel.setPinned(it.id, !it.pinned) },
            onDeleteSource = { pendingDelete = it },
            onClearLists = { pendingClearLists = it },
            onSyncSelected = { ids -> viewModel.syncSources(ids) },
            onDeleteSelected = { ids -> viewModel.deleteSources(ids) },
          )
          MainTab.MORE -> SettingsScreen(
            state = ui,
            syncState = sync,
            settings = settings,
            versionName = BuildConfig.VERSION_NAME,
            checkingUpdates = updateState.checking,
            blocklistUpdating = blocklistUpdating,
            blocklistCount = blocklistCount,
            backupBusy = backupBusy,
            onOpenDuplicates = { duplicatesOpen = true },
            onOpenSyncLog = { syncLogOpen = true },
            onSyncAll = { viewModel.syncAll(announce = true) },
            onCheckUpdates = { viewModel.checkForUpdates() },
            onSetBackgroundSync = { viewModel.setBackgroundSyncEnabled(it) },
            onSetBackgroundMinutes = { viewModel.setBackgroundSyncMinutes(it) },
            onSetAutoRetry = { viewModel.setAutoRetryEnabled(it) },
            onSetAdBlock = { viewModel.setAdBlockEnabled(it) },
            onUpdateBlocklist = { viewModel.updateBlocklist() },
            onSetDnsProvider = { viewModel.setDnsProvider(it) },
            onAddCustomDns = { viewModel.addCustomDns(it) },
            onClearBrowsingData = { viewModel.clearBrowsingData() },
            onClearBrowsingCache = { viewModel.clearBrowsingCache() },
            onSetGrouping = { viewModel.setGroupDuplicates(it) },
            onExportBackup = { uri, password, includeBrowserData -> viewModel.exportBackup(uri, password, includeBrowserData) },
            onImportBackup = { viewModel.prepareImport(it) },
            onSetAutoBackup = { viewModel.setAutoBackupEnabled(it) },
            onAutoBackupFolder = { viewModel.setAutoBackupFolder(it) },
            onSetIncludeBrowserData = { viewModel.setIncludeBrowserData(it) },
            onShowTourAgain = { viewModel.showTourAgain() },
          )
        }
      }
    }

    if (duplicatesOpen) {
      BackHandler(enabled = browser == null) { duplicatesOpen = false }
      Surface(
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        color = Ink,
      ) {
        DuplicateReviewScreen(
          state = ui,
          onBack = { duplicatesOpen = false },
          onIgnoreGroup = { viewModel.ignoreDuplicateGroup(it) },
          onOpenEntry = { sourceId, url -> openEntry(sourceId, url) },
        )
      }
    }

    if (syncLogOpen) {
      BackHandler(enabled = browser == null) { syncLogOpen = false }
      Surface(
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        color = Ink,
      ) {
        SyncLogScreen(state = ui, onBack = { syncLogOpen = false })
      }
    }

    editor?.let { target ->
      SourceEditorSheet(
        editing = target.editing,
        onDismiss = { editor = null },
        onSave = { handleSave(it) },
        onDelete = { source -> requestDelete(source) },
        savedLogin = target.editing?.let { src -> ui.savedLogins.firstOrNull { it.sourceId == src.id } },
        onClearSavedLogin = {
          target.editing?.let { src -> viewModel.clearSavedLogin(src.id) }
        },
      )
    }

    pendingDelete?.let { source ->
      ConfirmDialog(
        title = "Remove ${source.name}?",
        text = "Its synced library, updates and history entries disappear from Lemonary. Your account and lists on the site are not changed.",
        confirmLabel = "Remove site",
        onConfirm = {
          pendingDelete = null
          scope.launch { viewModel.deleteSource(source.id) }
        },
        onDismiss = { pendingDelete = null },
      )
    }

    pendingClearLists?.let { source ->
      ConfirmDialog(
        title = "Clear updates list for ${source.name}?",
        text = "Updates entries from this site disappear from Lemonary. Its Library, History, links and site account stay. Sync again to rebuild the Updates tab.",
        confirmLabel = "Clear list",
        onConfirm = {
          pendingClearLists = null
          scope.launch { viewModel.clearUpdatesList(source.id) }
        },
        onDismiss = { pendingClearLists = null },
      )
    }

    loginPrompt?.let { prompt ->
      AlertDialog(
        onDismissRequest = { viewModel.dismissLoginPrompt() },
        containerColor = InkRaised,
        titleContentColor = TextMain,
        textContentColor = TextMuted,
        title = { Text("Save login for ${prompt.sourceName}?") },
        text = {
          Column {
            Text("Username / email: ${prompt.username}")
            Spacer(Modifier.height(4.dp))
            Text("Password: " + "•".repeat(prompt.password.length.coerceIn(6, 14)))
            Spacer(Modifier.height(8.dp))
            Text(
              "Saved logins are encrypted on this phone and included in encrypted backups when Include browser data in backups is on.",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
          }
        },
        confirmButton = {
          TextButton(onClick = { viewModel.savePendingLogin() }) {
            Text("Save", color = Lavender, fontWeight = FontWeight.SemiBold)
          }
        },
        dismissButton = {
          TextButton(onClick = { viewModel.dismissLoginPrompt() }) { Text("Not now", color = TextMuted) }
        },
      )
    }

    if (importPasswordPrompt) {
      AlertDialog(
        onDismissRequest = { viewModel.cancelImportPassword() },
        containerColor = InkRaised,
        titleContentColor = TextMain,
        textContentColor = TextMuted,
        title = { Text("Backup password") },
        text = {
          Column {
            Text("Enter the password for this encrypted backup file.")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
              value = importPassword,
              onValueChange = {
                importPassword = it
                viewModel.clearImportError()
              },
              modifier = Modifier.fillMaxWidth(),
              singleLine = true,
              label = { Text("Password") },
              visualTransformation = PasswordVisualTransformation(),
              isError = importError != null,
              shape = RoundedCornerShape(12.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = InkCard,
                unfocusedContainerColor = InkCard,
                focusedBorderColor = Lavender,
                unfocusedBorderColor = InkOutline,
                cursorColor = Lavender,
                focusedLabelColor = Lavender,
                unfocusedLabelColor = TextMuted,
                focusedTextColor = TextMain,
                unfocusedTextColor = TextMain,
              ),
            )
            if (importError != null) {
              Spacer(Modifier.height(6.dp))
              Text(importError ?: "", style = MaterialTheme.typography.labelSmall, color = ErrorRed)
            }
          }
        },
        confirmButton = {
          TextButton(
            enabled = importPassword.isNotEmpty(),
            onClick = { viewModel.submitImportPassword(importPassword) },
          ) { Text("Unlock", color = if (importPassword.isNotEmpty()) Lavender else TextMuted, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
          TextButton(onClick = { viewModel.cancelImportPassword() }) { Text("Cancel", color = TextMuted) }
        },
      )
    }

    pendingImport?.let { file ->
      AlertDialog(
        onDismissRequest = { viewModel.cancelImport() },
        containerColor = InkRaised,
        titleContentColor = TextMain,
        textContentColor = TextMuted,
        title = { Text("Import backup") },
        text = {
          Text(
            "This backup has ${file.sources.size} sites, ${file.library.size} Library entries, " +
              "${file.updates.size} Updates and ${file.history.size} History entries" +
              (if (pendingImportLegacy) " (legacy plaintext file)." else ".") +
              " Merge keeps your current data and settings and adds missing items. " +
              "Replace overwrites all current sources, lists, groups, settings and sessions with the backup. " +
              "Sign-in sessions included in the backup are restored.",
          )
        },
        confirmButton = {
          Row {
            TextButton(onClick = { viewModel.confirmImport(merge = false) }) {
              Text("Replace", color = ErrorRed, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = { viewModel.confirmImport(merge = true) }) {
              Text("Merge", color = Lavender, fontWeight = FontWeight.SemiBold)
            }
          }
        },
        dismissButton = {
          TextButton(onClick = { viewModel.cancelImport() }) { Text("Cancel", color = TextMuted) }
        },
      )
    }

    val availableUpdate = updateState.available
    if (availableUpdate != null && browser == null) {
      UpdatePrompt(
        update = updateState,
        currentVersion = BuildConfig.VERSION_NAME,
        onIgnore = { viewModel.ignoreUpdate() },
        onOpenPage = {
          runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(availableUpdate.downloadUrl)))
          }
        },
        onInstall = { viewModel.downloadAndInstallUpdate() },
        onLater = { viewModel.dismissUpdate() },
      )
    }

    if (showTour) {
      BackHandler { viewModel.dismissTour() }
      Box(Modifier.fillMaxSize().zIndex(10f)) {
        WelcomeTour(onDone = { viewModel.dismissTour() })
      }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SyncWebViewPool(
  viewModel: LemonaryViewModel,
  hookSource: String,
  paused: Boolean,
  modifier: Modifier = Modifier,
) {
  // Creating three WebViews is one of the most expensive parts of cold start.
  // Let the first frame draw first, then build them one at a time on later
  // frames so opening a site right after launch is not competing with three
  // Chromium initializations at once. While the visible browser is open, wait
  // before building more workers; auto-sync starts once all workers exist.
  val pausedState = rememberUpdatedState(paused)
  var builtCount by remember { mutableIntStateOf(0) }
  LaunchedEffect(Unit) {
    withFrameNanos { }
    repeat(LemonaryViewModel.SYNC_WORKERS) {
      while (pausedState.value) delay(60L)
      builtCount++
      withFrameNanos { }
      delay(120L)
    }
    viewModel.onSyncWebViewReady()
  }
  // While the visible browser is open, pause hidden workers' timers and resume
  // them after closing so Chromium is not rendering four pages at once.
  LaunchedEffect(paused) {
    if (builtCount <= 0) return@LaunchedEffect
    for (index in 0 until builtCount) {
      val web = viewModel.syncWebViewAt(index) ?: continue
      runCatching { if (paused) web.onPause() else web.onResume() }
    }
  }
  if (builtCount <= 0) return
  Box(modifier) {
    repeat(minOf(builtCount, LemonaryViewModel.SYNC_WORKERS)) { index ->
      key(index) {
        val pageUrlRef = remember { AtomicReference<String?>(null) }
        AndroidView(
          modifier = Modifier.size(360.dp, 640.dp).align(Alignment.TopStart),
          factory = { ctx ->
            WebView(ctx).apply {
              // Without explicit MATCH_PARENT params Compose's AndroidView leaves the
              // WebView on WRAP_CONTENT, which makes Chromium compute CSS viewport
              // units (vh/dvh) against a zero-height viewport. See BrowserScreen too.
              layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
              setBackgroundColor(AndroidColor.TRANSPARENT)
              setOnTouchListener { _, _ -> true }
              isFocusable = false
              isFocusableInTouchMode = false
              importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
              settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = false
                displayZoomControls = false
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = WebSettings.LOAD_DEFAULT
                // The hidden reader only needs DOM/JSON text. Skipping cover images,
                // fonts and media cuts the network and rendering work substantially.
                blockNetworkImage = true
                loadsImagesAutomatically = false
              }
              CookieManager.getInstance().setAcceptCookie(true)
              CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
              WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
              try {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                  WebViewCompat.addDocumentStartJavaScript(this, hookSource, setOf("*"))
                }
              } catch (_: Exception) {
                // The extractor still works from the rendered page without capture hooks.
              }
              webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                  AdBlocker.intercept(ctx, request, pageUrlRef.get())?.let { return it }
                  return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                  val uri = request?.url ?: return false
                  val scheme = uri.scheme?.lowercase()
                  if (scheme != "http" && scheme != "https") return true
                  val target = uri.host.orEmpty()
                  if (!viewModel.isSyncHostAllowed(index, target)) {
                    viewModel.onSyncPageError(index, "Page tried to leave the site")
                    return true
                  }
                  return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                  super.onPageStarted(view, url, favicon)
                  if (!url.isNullOrBlank()) pageUrlRef.set(url)
                  viewModel.onSyncPageStarted(index, url)
                }

                override fun onReceivedError(
                  view: WebView?,
                  request: WebResourceRequest?,
                  error: android.webkit.WebResourceError?,
                ) {
                  super.onReceivedError(view, request, error)
                  if (request?.isForMainFrame == true) {
                    viewModel.onSyncPageError(index, error?.description?.toString())
                  }
                }
              }
              viewModel.attachSyncWebView(index, this)
            }
          },
          onRelease = { view ->
            viewModel.detachSyncWebView(index, view)
            runCatching { CookieManager.getInstance().flush() }
            runCatching { view.stopLoading() }
            runCatching { view.destroy() }
          },
        )
      }
    }
  }
}
