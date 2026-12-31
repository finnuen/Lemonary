package com.finnuen.lemonary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.finnuen.lemonary.LemonaryUiState
import com.finnuen.lemonary.SyncUiState
import com.finnuen.lemonary.data.AppSettings
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.LibraryDisplayMode
import com.finnuen.lemonary.data.LibraryItem
import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.data.SearchFailure
import com.finnuen.lemonary.data.SearchResultItem
import com.finnuen.lemonary.data.SeriesGroup
import com.finnuen.lemonary.data.SiteSearchUiState
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.data.SyncLogEntry
import com.finnuen.lemonary.ui.theme.ErrorRed
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.ui.theme.WarningAmber
import com.finnuen.lemonary.util.SearchResults
import com.finnuen.lemonary.util.TimeText
import kotlinx.coroutines.isActive

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowseScreen(
  state: LemonaryUiState,
  syncState: SyncUiState,
  settings: AppSettings,
  searchState: SiteSearchUiState,
  onSearch: (String) -> Unit,
  onClearSearch: () -> Unit,
  onOpenSearchResult: (Long, String) -> Unit,
  onOpenSearchFallback: (Long) -> Unit,
  onAddSite: () -> Unit,
  onOpenSource: (Source) -> Unit,
  onSyncSource: (Source) -> Unit,
  onSyncAll: () -> Unit,
  onRefresh: () -> Unit,
  onRetryFeed: (Long, FeedKind) -> Unit,
  onEditSource: (Source) -> Unit,
  onTogglePin: (Source) -> Unit,
  onDeleteSource: (Source) -> Unit,
  onClearLists: (Source) -> Unit,
  onSyncSelected: (List<Long>) -> Unit,
  onDeleteSelected: (List<Long>) -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var selectMode by remember { mutableStateOf(false) }
  var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
  var confirmRemove by remember { mutableStateOf(false) }
  val dragState = remember { DragSelectState<Long>() }
  val haptics = LocalHapticFeedback.current
  val density = LocalDensity.current
    val libraryCounts = remember(state.library) { state.library.groupingBy { it.sourceId }.eachCount() }
  val updateCounts = remember(state.updates) { state.updates.groupingBy { it.sourceId }.eachCount() }
  val historyCounts = remember(state.history) { state.history.groupingBy { it.sourceId }.eachCount() }
  val listState = rememberLazyListState()
  val latestOutcomes = remember(state.syncLog) {
    val map = HashMap<Long, MutableMap<FeedKind, SyncLogEntry>>()
    for (entry in state.syncLog) {
      val kind = FeedKind.entries.firstOrNull { it.key == entry.feed } ?: continue
      map.getOrPut(entry.sourceId) { mutableMapOf() }.putIfAbsent(kind, entry)
    }
    map
  }
  val filteredSources = remember(state.sources, query) {
    val q = query.trim()
    if (q.isEmpty()) state.sources else state.sources.filter { source ->
      source.name.contains(q, ignoreCase = true) ||
        source.homeUrl.contains(q, ignoreCase = true) ||
        source.libraryUrl.orEmpty().contains(q, ignoreCase = true)
    }
  }
  val manga = remember(filteredSources) { filteredSources.filter { it.mediaType == MediaType.MANGA } }
  val anime = remember(filteredSources) { filteredSources.filter { it.mediaType == MediaType.ANIME } }
  val novel = remember(filteredSources) { filteredSources.filter { it.mediaType == MediaType.NOVEL } }
  val orderedSources = remember(manga, anime, novel) { manga + anime + novel }
  val lazyToRow = remember(manga, anime, novel) {
    HashMap<Int, Int>().apply {
      var lazyIndex = 0
      var row = 0
      if (manga.isNotEmpty()) {
        lazyIndex++
        for (source in manga) put(lazyIndex++, row++)
      }
      if (anime.isNotEmpty()) {
        lazyIndex++
        for (source in anime) put(lazyIndex++, row++)
      }
      if (novel.isNotEmpty()) {
        lazyIndex++
        for (source in novel) put(lazyIndex++, row++)
      }
    }
  }
  fun exitSelect() {
    selectMode = false
    selectedIds = emptySet()
  }
  val onDragSelection: (Set<Long>) -> Unit = { next ->
    selectedIds = next
    selectMode = true
  }

  val searchActive = searchState.active && searchState.query == query.trim()
  fun submitSearch() {
    val q = query.trim()
    if (q.isEmpty()) return
    if (selectMode) exitSelect()
    onSearch(q)
  }
  val imeVisible = WindowInsets.isImeVisible
  BackHandler(enabled = selectMode) { exitSelect() }
  // While the keyboard is open, let system Back hide it instead of clearing
  // the search. Once the keyboard is down, Back clears the search as before.
  BackHandler(enabled = searchActive && !selectMode && !imeVisible) {
    query = ""
    onClearSearch()
  }

  // Keep the selection range growing above the floating select bar.
  LaunchedEffect(dragState.active) {
    if (!dragState.active) return@LaunchedEffect
    val edge = with(density) { 72.dp.toPx() }
    val maxSpeed = with(density) { 18.dp.toPx() }
    while (isActive) {
      if (dragState.moved) {
        val viewport = listState.layoutInfo.viewportSize.height.toFloat()
        val clearance = with(density) { 130.dp.toPx() }
        val bottomEdge = (viewport - clearance).coerceAtLeast(edge)
        val y = dragState.pointer.y
        val delta = when {
          y < edge -> -maxSpeed * ((edge - y) / edge).coerceIn(0f, 1f)
          y > bottomEdge - edge -> maxSpeed * ((y - (bottomEdge - edge)) / edge).coerceIn(0f, 1f)
          else -> 0f
        }
        if (delta != 0f) {
          listState.dispatchRawDelta(delta)
          val idx = indexAtListClamped(listState, dragState.pointer) { lazyToRow[it] ?: -1 }
          if (idx >= 0) dragState.extendTo(idx, onDragSelection)
        }
      }
      withFrameNanos { }
    }
  }

  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      TopHeader(title = "Browse", syncDescription = syncState.pillDescription) {
        HeaderAction(Icons.Rounded.Add, "Add site") { onAddSite() }
        HeaderAction(
          icon = Icons.Rounded.Refresh,
          contentDescription = "Sync all sites",
          enabled = !syncState.isSyncing && state.sources.any { it.hasAnyFeed && it.isSetupComplete },
          tint = if (syncState.isSyncing) TextMuted else TextMain,
        ) { onSyncAll() }
      }
      SearchField(
        value = query,
        onValueChange = { next ->
          query = next
          if (searchState.active) onClearSearch()
        },
        placeholder = "Search sites or titles",
        onSearch = { submitSearch() },
        onClose = if (query.isNotEmpty() || searchState.active) {
          {
            query = ""
            onClearSearch()
          }
        } else {
          null
        },
      )
      if (searchState.running) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Lavender, strokeWidth = 2.dp)
          Spacer(Modifier.width(8.dp))
          Text("Searching sites…", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
      }
      if (searchActive) {
        BrowseSearchResults(
          searchState = searchState,
          columns = settings.libraryColumns,
          displayMode = settings.libraryDisplayMode,
          hideIndicator = settings.hideThumbnailIndicator,
          onOpenResult = onOpenSearchResult,
          onOpenFallback = onOpenSearchFallback,
          modifier = Modifier.weight(1f),
        )
      } else {
      StrictPullRefresh(
        isRefreshing = syncState.isSyncing,
        enabled = !syncState.isSyncing && !selectMode,
        onRefresh = onRefresh,
        modifier = Modifier.weight(1f),
      ) {
        if (state.loaded && state.sources.isEmpty()) {
          EmptyState(
            icon = Icons.Rounded.Explore,
            title = "Add your first site",
            body = "Enter the site's name and main page. Lemonary opens the site; after you sign in and open your Library page, tap Add as library link. Updates and History are built from that Library automatically.",
            buttonLabel = "Add a site",
            onButton = onAddSite,
          )
        } else if (state.loaded && filteredSources.isEmpty()) {
          EmptyState(
            icon = Icons.Rounded.Search,
            title = "No matches",
            body = "No sites match that search.",
          )
        } else {
          LazyColumn(
            state = listState,
            modifier = Modifier
              .fillMaxSize()
              .dragSelect(
                dragState = dragState,
                selectedIds = { selectedIds },
                ids = { orderedSources.map { it.id } },
                onSelectionChange = onDragSelection,
                onTap = { index ->
                  orderedSources.getOrNull(index)?.let { source ->
                    if (selectMode) {
                      selectedIds = if (source.id in selectedIds) selectedIds - source.id else selectedIds + source.id
                    } else {
                      onOpenSource(source)
                    }
                  }
                },
                haptics = haptics,
                indexAt = { pos -> indexAtList(listState, pos) { lazyToRow[it] ?: -1 } },
                indexAtDrag = { pos -> indexAtListClamped(listState, pos) { lazyToRow[it] ?: -1 } },
              ),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = if (selectMode) 170.dp else 28.dp),
          ) {
            if (manga.isNotEmpty()) {
              item(key = "header-manga") { BrowseSectionHeader("Manga") }
              items(manga, key = { "m-${it.id}" }) { source ->
                SourceRow(
                  source = source,
                  libraryCount = libraryCounts[source.id] ?: 0,
                  updateCount = updateCounts[source.id] ?: 0,
                  historyCount = historyCounts[source.id] ?: 0,
                  feedOutcomes = latestOutcomes[source.id].orEmpty(),
                  onOpen = { onOpenSource(source) },
                  onSync = { onSyncSource(source) },
                  onRetryFeed = { kind -> onRetryFeed(source.id, kind) },
                  onEdit = { onEditSource(source) },
                  onTogglePin = { onTogglePin(source) },
                  onDelete = { onDeleteSource(source) },
                  onClearLists = { onClearLists(source) },
                  syncEnabled = !syncState.isSyncing,
                  selectMode = selectMode,
                  selected = source.id in selectedIds,
                )
              }
            }
            if (anime.isNotEmpty()) {
              item(key = "header-anime") { BrowseSectionHeader("Anime") }
              items(anime, key = { "a-${it.id}" }) { source ->
                SourceRow(
                  source = source,
                  libraryCount = libraryCounts[source.id] ?: 0,
                  updateCount = updateCounts[source.id] ?: 0,
                  historyCount = historyCounts[source.id] ?: 0,
                  feedOutcomes = latestOutcomes[source.id].orEmpty(),
                  onOpen = { onOpenSource(source) },
                  onSync = { onSyncSource(source) },
                  onRetryFeed = { kind -> onRetryFeed(source.id, kind) },
                  onEdit = { onEditSource(source) },
                  onTogglePin = { onTogglePin(source) },
                  onDelete = { onDeleteSource(source) },
                  onClearLists = { onClearLists(source) },
                  syncEnabled = !syncState.isSyncing,
                  selectMode = selectMode,
                  selected = source.id in selectedIds,
                )
              }
            }
            if (novel.isNotEmpty()) {
              item(key = "header-novel") { BrowseSectionHeader("Novel") }
              items(novel, key = { "n-${it.id}" }) { source ->
                SourceRow(
                  source = source,
                  libraryCount = libraryCounts[source.id] ?: 0,
                  updateCount = updateCounts[source.id] ?: 0,
                  historyCount = historyCounts[source.id] ?: 0,
                  feedOutcomes = latestOutcomes[source.id].orEmpty(),
                  onOpen = { onOpenSource(source) },
                  onSync = { onSyncSource(source) },
                  onRetryFeed = { kind -> onRetryFeed(source.id, kind) },
                  onEdit = { onEditSource(source) },
                  onTogglePin = { onTogglePin(source) },
                  onDelete = { onDeleteSource(source) },
                  onClearLists = { onClearLists(source) },
                  syncEnabled = !syncState.isSyncing,
                  selectMode = selectMode,
                  selected = source.id in selectedIds,
                )
              }
            }
            item(key = "browse-hint") {
              Text(
                text = "Tap a site to open it in Lemonary's browser and sign in on its own page. A site marked Needs library link just needs its Library page added. The menu lets you sync, edit links, clear the Updates list or remove the site; failed feeds show a Retry button here.",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
              )
            }
          }
        }
      }
      }
    }

    if (selectMode) {
      Surface(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        shape = RoundedCornerShape(18.dp),
        color = InkRaised,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
      ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${selectedIds.size} selected", style = MaterialTheme.typography.titleSmall, color = TextMain)
            Spacer(Modifier.weight(1f))
            TextButton(
              onClick = {
                selectedIds = if (selectedIds.isNotEmpty()) emptySet() else orderedSources.map { it.id }.toSet()
              },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
              Text(if (selectedIds.isNotEmpty()) "Deselect all" else "Select all", color = Lavender)
            }
            TextButton(
              onClick = { exitSelect() },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
              Text("Cancel", color = TextMuted)
            }
          }
          Spacer(Modifier.height(4.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedButton(
              onClick = {
                onSyncSelected(selectedIds.toList())
                exitSelect()
              },
              enabled = selectedIds.isNotEmpty(),
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, Lavender),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Text("Sync selected", fontWeight = FontWeight.SemiBold, color = Lavender)
            }
            Button(
              onClick = { confirmRemove = true },
              enabled = selectedIds.isNotEmpty(),
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = OnLavender),
            ) {
              Text("Remove selected", fontWeight = FontWeight.SemiBold, color = OnLavender)
            }
          }
        }
      }
    }
  }

  if (confirmRemove) {
    val count = selectedIds.size
    ConfirmDialog(
      title = if (count == 1) "Remove site?" else "Remove $count sites?",
      text = "Their synced Library, Updates, History and group memberships disappear from Lemonary. Site accounts and lists on the websites are not changed.",
      confirmLabel = if (count == 1) "Remove site" else "Remove sites",
      onConfirm = {
        val ids = selectedIds.toList()
        confirmRemove = false
        exitSelect()
        onDeleteSelected(ids)
      },
      onDismiss = { confirmRemove = false },
    )
  }
}

@Composable
private fun BrowseSearchResults(
  searchState: SiteSearchUiState,
  columns: Int,
  displayMode: LibraryDisplayMode,
  hideIndicator: Boolean,
  onOpenResult: (Long, String) -> Unit,
  onOpenFallback: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val cols = columns.coerceIn(2, 4)
  val gridState = rememberLazyGridState()
  val horizontalSpacing = if (cols >= 4) 8.dp else 10.dp
  val verticalSpacing = horizontalSpacing
  val mediaSections = remember(searchState.results) { SearchResults.splitByMedia(searchState.results) }
  val manga = remember(mediaSections.manga) { SearchResults.blendBySource(mediaSections.manga) }
  val anime = remember(mediaSections.anime) { SearchResults.blendBySource(mediaSections.anime) }
  val novel = remember(mediaSections.novel) { SearchResults.blendBySource(mediaSections.novel) }
  var mangaExpanded by remember(searchState.query) { mutableStateOf(false) }
  var animeExpanded by remember(searchState.query) { mutableStateOf(false) }
  var novelExpanded by remember(searchState.query) { mutableStateOf(false) }

  if (searchState.results.isEmpty() && searchState.failures.isEmpty() && !searchState.running) {
    EmptyState(
      icon = Icons.Rounded.Search,
      title = "No results",
      body = "No titles found for \"${searchState.query}\".",
      modifier = modifier,
    )
    return
  }
  if (searchState.results.isEmpty() && searchState.failures.isEmpty() && searchState.running) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("Searching sites…", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
    }
    return
  }

  // Results stream in source by source. Keep the grid at the top so when the
  // Manga section arrives after Anime it is visible instead of being inserted
  // above the viewport.
  LaunchedEffect(searchState.query) { gridState.scrollToItem(0) }
  LaunchedEffect(searchState.results.size, searchState.running) {
    if (searchState.results.isNotEmpty()) gridState.scrollToItem(0)
  }

  LazyVerticalGrid(
    columns = GridCells.Fixed(cols),
    state = gridState,
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
    verticalArrangement = Arrangement.spacedBy(verticalSpacing),
  ) {
    if (manga.isNotEmpty()) {
      item(key = "search-manga-header", span = { GridItemSpan(maxLineSpan) }) {
        BrowseSectionHeader("Manga")
      }
      val shown = SearchResults.visibleCount(manga.size, cols, mangaExpanded)
      gridItems(manga.take(shown), key = { "sm-${it.sourceId}-${it.url}-${it.title}" }) { result ->
        SearchResultCard(result, cols, displayMode, hideIndicator) {
          onOpenResult(result.sourceId, result.url)
        }
      }
      if (manga.size > shown) {
        item(key = "search-manga-more", span = { GridItemSpan(maxLineSpan) }) {
          MoreResultsButton { mangaExpanded = true }
        }
      }
    }
    if (anime.isNotEmpty()) {
      item(key = "search-anime-header", span = { GridItemSpan(maxLineSpan) }) {
        BrowseSectionHeader("Anime")
      }
      val shown = SearchResults.visibleCount(anime.size, cols, animeExpanded)
      gridItems(anime.take(shown), key = { "sa-${it.sourceId}-${it.url}-${it.title}" }) { result ->
        SearchResultCard(result, cols, displayMode, hideIndicator) {
          onOpenResult(result.sourceId, result.url)
        }
      }
      if (anime.size > shown) {
        item(key = "search-anime-more", span = { GridItemSpan(maxLineSpan) }) {
          MoreResultsButton { animeExpanded = true }
        }
      }
    }
    if (novel.isNotEmpty()) {
      item(key = "search-novel-header", span = { GridItemSpan(maxLineSpan) }) {
        BrowseSectionHeader("Novel")
      }
      val shown = SearchResults.visibleCount(novel.size, cols, novelExpanded)
      gridItems(novel.take(shown), key = { "sn-${it.sourceId}-${it.url}-${it.title}" }) { result ->
        SearchResultCard(result, cols, displayMode, hideIndicator) {
          onOpenResult(result.sourceId, result.url)
        }
      }
      if (novel.size > shown) {
        item(key = "search-novel-more", span = { GridItemSpan(maxLineSpan) }) {
          MoreResultsButton { novelExpanded = true }
        }
      }
    }
    if (searchState.failures.isNotEmpty()) {
      item(key = "search-failures-header", span = { GridItemSpan(maxLineSpan) }) {
        BrowseSectionHeader("Couldn't search")
      }
      searchState.failures.forEach { failure ->
        item(key = "search-failure-${failure.sourceId}", span = { GridItemSpan(maxLineSpan) }) {
          SearchFailureRow(failure) { onOpenFallback(failure.sourceId) }
        }
      }
    }
  }
}

@Composable
private fun SearchResultCard(
  result: SearchResultItem,
  columns: Int,
  displayMode: LibraryDisplayMode,
  hideIndicator: Boolean,
  onClick: () -> Unit,
) {
  val item = LibraryItem(
    sourceId = result.sourceId,
    itemKey = result.url,
    title = result.title,
    url = result.url,
    cover = result.cover,
    subtitle = result.subtitle,
    sourceName = result.sourceName,
    sourceIconUrl = result.sourceIconUrl.orEmpty(),
    sourceIsAnime = result.sourceIsAnime,
    sourceIsNovel = result.sourceIsNovel,
  )
  val group = SeriesGroup("search-${result.sourceId}-${result.url}-${result.title}", listOf(item))
  Box(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
    LibraryCard(
      group = group,
      stacked = false,
      compact = columns >= 4,
      displayMode = if (displayMode == LibraryDisplayMode.DETAILED) LibraryDisplayMode.STANDARD else displayMode,
      hideIndicator = hideIndicator,
      selected = false,
      selectMode = false,
      siteBadge = true,
    )
  }
}

@Composable
private fun MoreResultsButton(onClick: () -> Unit) {
  Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
    TextButton(onClick = onClick) {
      Text("More...", color = Lavender, fontWeight = FontWeight.SemiBold)
    }
  }
}

@Composable
private fun SearchFailureRow(failure: SearchFailure, onOpenBrowser: () -> Unit) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = InkCard,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f)) {
        Text(failure.sourceName, style = MaterialTheme.typography.bodyMedium, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (failure.message.isNotBlank()) {
          Text(failure.message, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
      TextButton(onClick = onOpenBrowser) {
        Text("Open in browser", color = Lavender, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@Composable
private fun BrowseSectionHeader(text: String) {
  Text(
    text = text,
    modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 6.dp),
    style = MaterialTheme.typography.labelMedium,
    color = TextMuted,
    fontWeight = FontWeight.SemiBold,
  )
}

@Composable
private fun SourceRow(
  source: Source,
  libraryCount: Int,
  updateCount: Int,
  historyCount: Int,
  feedOutcomes: Map<FeedKind, SyncLogEntry>,
  onOpen: () -> Unit,
  onSync: () -> Unit,
  onRetryFeed: (FeedKind) -> Unit,
  onEdit: () -> Unit,
  onTogglePin: () -> Unit,
  onDelete: () -> Unit,
  onClearLists: () -> Unit,
  syncEnabled: Boolean,
  selectMode: Boolean,
  selected: Boolean,
) {
  var menuOpen by remember { mutableStateOf(false) }
  val complete = source.isSetupComplete
  val failedFeeds = feedOutcomes.filter { (_, entry) -> entry.outcome == "error" }.keys.toList()
  val (statusText, statusColor) = when {
    !complete -> "Needs library link · tap to continue" to WarningAmber
    source.needsLogin -> "Sign in to sync" to WarningAmber
    !source.lastError.isNullOrBlank() -> source.lastError to WarningAmber
    !source.hasAnyFeed -> "Browser only" to TextMuted
    source.lastSyncAt == null -> "Not synced yet" to TextMuted
    !source.lastInfo.isNullOrBlank() -> "Synced ${TimeText.relative(source.lastSyncAt ?: 0L)} · ${source.lastInfo}" to TextMuted
    else -> "Synced ${TimeText.relative(source.lastSyncAt ?: 0L)}" to TextMuted
  }
  val feeds = buildList {
    if (source.hasFeed(FeedKind.LIBRARY)) add("Library $libraryCount")
    if (source.hasFeed(FeedKind.UPDATES)) add("Updates $updateCount")
    if (source.hasFeed(FeedKind.HISTORY)) add("History $historyCount")
  }
  val shape = RoundedCornerShape(16.dp)

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(if (selectMode && selected) Lavender.copy(alpha = 0.20f) else Color.Transparent)
      .then(if (selectMode && selected) Modifier.border(2.dp, Lavender, shape) else Modifier)
      .padding(start = 8.dp, end = 2.dp, top = 9.dp, bottom = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SourceIcon(name = source.name, iconUrl = source.iconUrl, size = 46.dp)
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(
        text = source.name,
        style = MaterialTheme.typography.titleMedium,
        color = TextMain,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = source.homeUrl,
        style = MaterialTheme.typography.bodySmall,
        color = TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(3.dp))
      Text(
        text = statusText,
        style = MaterialTheme.typography.labelSmall,
        color = statusColor,
        fontWeight = if (!complete || source.needsLogin || statusColor == WarningAmber) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (feeds.isNotEmpty()) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = feeds.joinToString(" · "),
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (failedFeeds.isNotEmpty() && !selectMode) {
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          failedFeeds.forEach { kind ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = InkCard,
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = syncEnabled && complete) { onRetryFeed(kind) },
            ) {
              Text(
                text = "Retry ${kind.label}",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = if (syncEnabled) Lavender else TextMuted,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }
    if (!selectMode) {
      IconButton(onClick = onTogglePin, modifier = Modifier.size(40.dp)) {
        Icon(
          imageVector = if (source.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
          contentDescription = if (source.pinned) "Unpin ${source.name}" else "Pin ${source.name}",
          tint = if (source.pinned) Lavender else TextMuted,
          modifier = Modifier.size(20.dp),
        )
      }
      Box {
        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(40.dp)) {
          Icon(Icons.Rounded.MoreVert, contentDescription = "${source.name} menu", tint = TextMuted, modifier = Modifier.size(22.dp))
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = InkRaised) {
          DropdownMenuItem(
            text = { Text("Open site", color = TextMain) },
            leadingIcon = { Icon(Icons.Rounded.OpenInNew, null, tint = TextMuted) },
            onClick = { menuOpen = false; onOpen() },
          )
          DropdownMenuItem(
            text = { Text("Sync now", color = if (syncEnabled && complete) TextMain else TextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Sync, null, tint = TextMuted) },
            enabled = complete && source.hasAnyFeed && syncEnabled,
            onClick = { menuOpen = false; onSync() },
          )
          DropdownMenuItem(
            text = { Text("Edit links", color = TextMain) },
            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = TextMuted) },
            onClick = { menuOpen = false; onEdit() },
          )
          DropdownMenuItem(
            text = { Text("Clear list", color = TextMain) },
            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, tint = TextMuted) },
            onClick = { menuOpen = false; onClearLists() },
          )
          DropdownMenuItem(
            text = { Text("Remove site", color = ErrorRed) },
            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = ErrorRed) },
            onClick = { menuOpen = false; onDelete() },
          )
        }
      }
    }
  }
}
