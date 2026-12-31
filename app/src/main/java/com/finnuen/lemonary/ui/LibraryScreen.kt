package com.finnuen.lemonary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.isActive
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finnuen.lemonary.LemonaryUiState
import com.finnuen.lemonary.SyncUiState
import com.finnuen.lemonary.data.AppSettings
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.LibraryDisplayMode
import com.finnuen.lemonary.data.LibraryGroup
import com.finnuen.lemonary.data.LibraryGroupFilter
import com.finnuen.lemonary.data.LibraryGrouping
import com.finnuen.lemonary.data.LibraryMediaFilter
import com.finnuen.lemonary.data.LibraryMediaSeparation
import com.finnuen.lemonary.data.LibrarySort
import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.data.SeriesGroup
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.ui.theme.Ink
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.InkHigh
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.LavenderSoft
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.ui.theme.WarningAmber as WarningAmberColor
import com.finnuen.lemonary.util.ChapterText
import com.finnuen.lemonary.util.CoverIndicator
import com.finnuen.lemonary.util.LibraryBadge
import com.finnuen.lemonary.util.LibraryOrder
import kotlinx.coroutines.delay

@Composable
private fun DisplayCheckRow(label: String, checked: Boolean, onToggle: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onToggle)
      .padding(horizontal = 4.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(
      checked = checked,
      onCheckedChange = null,
      colors = CheckboxDefaults.colors(
        checkedColor = Lavender,
        checkmarkColor = OnLavender,
        uncheckedColor = TextMuted,
      ),
    )
    Spacer(Modifier.width(8.dp))
    Text(label, style = MaterialTheme.typography.bodyMedium, color = TextMain)
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
  state: LemonaryUiState,
  syncState: SyncUiState,
  settings: AppSettings,
  openSheetRequest: Int,
  onOpenSheetHandled: () -> Unit,
  onOpenEntry: (sourceId: Long, url: String) -> Unit,
  onOpenSite: (Source) -> Unit,
  onAddSite: () -> Unit,
  onGoBrowse: () -> Unit,
  onSync: () -> Unit,
  onRefresh: () -> Unit,
  onSetColumns: (Int) -> Unit,
  onSetSort: (LibrarySort) -> Unit,
  onSetSortDirection: (Boolean) -> Unit,
  onSetMediaSeparation: (LibraryMediaSeparation) -> Unit,
  onSetDisplayMode: (LibraryDisplayMode) -> Unit,
  onSetHideIndicator: (Boolean) -> Unit,
  onSetDetailedRunningTitle: (Boolean) -> Unit,
  onSetDetailedTitleOnly: (Boolean) -> Unit,
  onSetFilter: (LibraryMediaFilter) -> Unit,
  onToggleExcludedSite: (LibraryMediaFilter, Long) -> Unit,
  onSetHideFinished: (Boolean) -> Unit,
  onSetGroupFilter: (LibraryGroupFilter) -> Unit,
  onCreateGroup: (String, List<Pair<Long, String>>) -> Unit,
  onAddToGroup: (Long, List<Pair<Long, String>>) -> Unit,
  onAddToGroups: (List<Long>, List<Pair<Long, String>>) -> Unit,
  onRemoveFromGroup: (Long, List<Pair<Long, String>>) -> Unit,
  onRenameGroup: (Long, String) -> Unit,
  onDeleteGroup: (Long) -> Unit,
) {
  var searchOpen by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  var sheetOpen by remember { mutableStateOf(false) }
  var sheetTab by remember { mutableIntStateOf(0) }
  var openGroup by remember { mutableStateOf<SeriesGroup?>(null) }
  var siteMenuFor by remember { mutableStateOf<LibraryMediaFilter?>(null) }
  val gridState = rememberLazyGridState()
  val listState = rememberLazyListState()
  val detailedMode = settings.libraryDisplayMode == LibraryDisplayMode.DETAILED
  val dragState = remember { DragSelectState<String>() }
  val haptics = LocalHapticFeedback.current
  val density = LocalDensity.current

  var groupMenuFor by remember { mutableStateOf<Long?>(null) }
  var renameGroupTarget by remember { mutableStateOf<LibraryGroup?>(null) }
  var renameGroupText by remember { mutableStateOf("") }
  var deleteGroupTarget by remember { mutableStateOf<LibraryGroup?>(null) }

  var selectMode by remember { mutableStateOf(false) }
  var selectedCards by remember { mutableStateOf(emptySet<String>()) }
  var addToGroupOpen by remember { mutableStateOf(false) }
  var ungroupOpen by remember { mutableStateOf(false) }
  var checkedGroups by remember { mutableStateOf(emptySet<Long>()) }
  var newGroupDialog by remember { mutableStateOf(false) }
  var newGroupName by remember { mutableStateOf("") }
  val newGroupFocus = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current

  LaunchedEffect(newGroupDialog) {
    if (newGroupDialog) {
      delay(180)
      runCatching { newGroupFocus.requestFocus() }
      keyboard?.show()
    }
  }

  LaunchedEffect(openSheetRequest) {
    if (openSheetRequest > 0) {
      sheetOpen = true
      onOpenSheetHandled()
    }
  }
  LaunchedEffect(state.libraryGroups, state.loaded) {
    if (!state.loaded) return@LaunchedEffect
    val filter = settings.libraryGroupFilter
    if (filter is LibraryGroupFilter.Custom && state.libraryGroups.none { it.id == filter.groupId }) {
      onSetGroupFilter(LibraryGroupFilter.All)
    }
  }
  BackHandler(enabled = selectMode) {
    selectMode = false
    selectedCards = emptySet()
  }

  val availableSources = state.sources.filter { it.hasFeed(FeedKind.LIBRARY) }
  val activeFilter = settings.libraryFilter
  val excludedSites = when (activeFilter) {
    LibraryMediaFilter.ALL -> settings.excludedAllSites
    LibraryMediaFilter.MANGA -> settings.excludedMangaSites
    LibraryMediaFilter.ANIME -> settings.excludedAnimeSites
    LibraryMediaFilter.NOVEL -> settings.excludedNovelSites
  }
  val activeGroupFilter = settings.libraryGroupFilter
  val groupItems = state.libraryGroupItems
  val memberships = remember(groupItems) {
    val map = HashMap<Long, MutableSet<Pair<Long, String>>>()
    for (item in groupItems) {
      map.getOrPut(item.groupId) { HashSet() }.add(item.sourceId to item.itemKey)
    }
    map
  }
  val memberPairs = remember(groupItems) {
    groupItems.mapTo(HashSet()) { it.sourceId to it.itemKey }
  }
  val hasAnyLibraryFeed = availableSources.isNotEmpty()
  val visible = remember(
    state.groups,
    query,
    activeFilter,
    settings.excludedAllSites,
    settings.excludedAnimeSites,
    settings.excludedMangaSites,
    settings.excludedNovelSites,
    settings.librarySort,
    settings.librarySortDescending,
    settings.libraryMediaSeparation,
    settings.hideFinished,
    activeGroupFilter,
    groupItems,
  ) {
    val q = query.trim()
    val excluded = excludedSites
    fun allowed(entry: com.finnuen.lemonary.data.LibraryItem): Boolean {
      if (entry.sourceId in excluded) return false
      return when (activeFilter) {
        LibraryMediaFilter.ALL -> true
        LibraryMediaFilter.MANGA -> entry.mediaType == MediaType.MANGA
        LibraryMediaFilter.ANIME -> entry.mediaType == MediaType.ANIME
        LibraryMediaFilter.NOVEL -> entry.mediaType == MediaType.NOVEL
      }
    }
    val filtered = state.groups.filter { group ->
      val filterOk = group.entries.any { allowed(it) }
      if (!filterOk) return@filter false
      val queryOk = q.isEmpty() || group.entries.any { it.title.contains(q, ignoreCase = true) }
      if (!queryOk) return@filter false
      val finishedOk = !settings.hideFinished || group.entries.any { !ChapterText.isFinished(it.subtitle) }
      if (!finishedOk) return@filter false
      when (activeGroupFilter) {
        LibraryGroupFilter.All -> true
        LibraryGroupFilter.Ungrouped -> group.entries.none { (it.sourceId to it.itemKey) in memberPairs }
        is LibraryGroupFilter.Custom -> {
          val set = memberships[activeGroupFilter.groupId].orEmpty()
          group.entries.any { (it.sourceId to it.itemKey) in set }
        }
      }
    }
    LibraryOrder.sort(filtered, settings.librarySort, settings.librarySortDescending, settings.libraryMediaSeparation)
  }

  fun selectedEntries(): List<Pair<Long, String>> =
    state.groups.filter { it.key in selectedCards }
      .flatMap { group -> group.entries.map { it.sourceId to it.itemKey } }
      .distinct()

  fun exitSelectMode() {
    selectMode = false
    selectedCards = emptySet()
  }

  val onDragSelection: (Set<String>) -> Unit = { next ->
    selectedCards = next
    selectMode = true
  }

  val onGroupTap: (Int) -> Unit = { index ->
    visible.getOrNull(index)?.let { group ->
      if (selectMode) {
        selectedCards = if (group.key in selectedCards) selectedCards - group.key else selectedCards + group.key
      } else if (group.entries.size == 1) {
        val entry = group.primary
        onOpenEntry(entry.sourceId, entry.url)
      } else {
        openGroup = group
      }
    }
  }

  // Keep the selection range growing while the finger rests near an edge.
  LaunchedEffect(dragState.active, detailedMode) {
    if (!dragState.active) return@LaunchedEffect
    val edge = with(density) { 72.dp.toPx() }
    val maxSpeed = with(density) { 18.dp.toPx() }
    while (isActive) {
      if (dragState.moved) {
        val viewport = if (detailedMode) {
          listState.layoutInfo.viewportSize.height.toFloat()
        } else {
          gridState.layoutInfo.viewportSize.height.toFloat()
        }
        val clearance = with(density) { 130.dp.toPx() }
        val bottomEdge = (viewport - clearance).coerceAtLeast(edge)
        val y = dragState.pointer.y
        val delta = when {
          y < edge -> -maxSpeed * ((edge - y) / edge).coerceIn(0f, 1f)
          y > bottomEdge - edge -> maxSpeed * ((y - (bottomEdge - edge)) / edge).coerceIn(0f, 1f)
          else -> 0f
        }
        if (delta != 0f) {
          if (detailedMode) {
            listState.dispatchRawDelta(delta)
            dragState.extendTo(
              indexAtListClamped(listState, dragState.pointer) { it }.coerceAtLeast(0),
              onDragSelection,
            )
          } else {
            gridState.dispatchRawDelta(delta)
            dragState.extendTo(
              indexAtGridClamped(gridState, dragState.pointer).coerceAtLeast(0),
              onDragSelection,
            )
          }
        }
      }
      withFrameNanos { }
    }
  }

  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      TopHeader(title = "Library", count = visible.size, syncDescription = syncState.pillDescription) {
        HeaderAction(Icons.Rounded.Search, "Search library") {
          if (searchOpen) query = ""
          searchOpen = !searchOpen
        }
        HeaderAction(Icons.Rounded.FilterList, "Filter, sort and layout") { sheetOpen = true }
      }

      StrictPullRefresh(
        isRefreshing = syncState.isSyncing,
        enabled = !syncState.isSyncing && !selectMode,
        onRefresh = onRefresh,
        modifier = Modifier.weight(1f),
      ) {
        Column(Modifier.fillMaxSize()) {
          if (searchOpen || query.isNotEmpty()) {
            SearchField(
              value = query,
              onValueChange = { query = it },
              placeholder = "Search library",
              onClose = {
                query = ""
                searchOpen = false
              },
            )
          }

          when {
            state.loaded && state.sources.isEmpty() -> {
              EmptyState(
                icon = Icons.Rounded.AutoStories,
                title = "Your library is blank",
                body = "Add a site, sign in on its own page, and link its library/followed page. Lemonary builds Updates and History from that Library automatically.",
                buttonLabel = "Add a site",
                onButton = onAddSite,
              )
            }
            state.loaded && visible.isEmpty() -> {
              val hasQuery = query.isNotBlank() || activeFilter != LibraryMediaFilter.ALL ||
                excludedSites.isNotEmpty() || settings.hideFinished || activeGroupFilter != LibraryGroupFilter.All
              if (!hasAnyLibraryFeed) {
                EmptyState(
                  icon = Icons.Rounded.AutoStories,
                  title = "No library page linked",
                  body = "Open Browse, edit your site, and add the link to its library or followed-titles page. Until then the site still opens in the browser.",
                  buttonLabel = "Open Browse",
                  onButton = onGoBrowse,
                )
              } else {
                EmptyState(
                  icon = Icons.Rounded.AutoStories,
                  title = if (hasQuery) "No matches" else "No library entries yet",
                  body = if (hasQuery) {
                    "Nothing in the synced library matches that search or filter."
                  } else {
                    "Open your site, sign in, then come back. If you are already signed in, give the library page a moment and sync again."
                  },
                  buttonLabel = if (hasQuery) null else "Sync now",
                  onButton = if (hasQuery) null else onSync,
                )
              }
            }
            else -> {
              if (detailedMode) {
                LazyColumn(
                  state = listState,
                  modifier = Modifier
                    .fillMaxSize()
                    .dragSelect(
                      dragState = dragState,
                      selectedIds = { selectedCards },
                      ids = { visible.map { it.key } },
                      onSelectionChange = onDragSelection,
                      onTap = onGroupTap,
                      haptics = haptics,
                      indexAt = { pos -> indexAtList(listState, pos) { it } },
                      indexAtDrag = { pos -> indexAtListClamped(listState, pos) { it } },
                    ),
                  contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = if (selectMode) 170.dp else 24.dp),
                ) {
                  itemsIndexed(visible, key = { _, group -> group.key }) { index, group ->
                    LibraryDetailedRow(
                      group = group,
                      selected = group.key in selectedCards,
                      selectMode = selectMode,
                      runningTitle = settings.detailedRunningTitle,
                      titleOnly = settings.detailedTitleOnly,
                    )
                    if (index < visible.lastIndex) {
                      Box(
                        modifier = Modifier
                          .fillMaxWidth()
                          .padding(horizontal = 4.dp)
                          .height(1.dp)
                          .background(InkOutline.copy(alpha = 0.55f)),
                      )
                    }
                  }
                }
              } else {
                val grouped = state.groupDuplicates
                val columns = settings.libraryColumns.coerceIn(2, 4)
                val horizontalSpacing = if (columns >= 4) 8.dp else 10.dp
                val verticalSpacing = horizontalSpacing
                LazyVerticalGrid(
                  columns = GridCells.Fixed(columns),
                  state = gridState,
                  modifier = Modifier
                    .fillMaxSize()
                    .dragSelect(
                      dragState = dragState,
                      selectedIds = { selectedCards },
                      ids = { visible.map { it.key } },
                      onSelectionChange = onDragSelection,
                      onTap = onGroupTap,
                      haptics = haptics,
                      indexAt = { pos -> indexAtGrid(gridState, pos) },
                      indexAtDrag = { pos -> indexAtGridClamped(gridState, pos) },
                    ),
                  contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = if (selectMode) 170.dp else 24.dp),
                  horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                  verticalArrangement = Arrangement.spacedBy(verticalSpacing),
                ) {
                  items(visible, key = { it.key }) { group ->
                    val isSelected = group.key in selectedCards
                    LibraryCard(
                      group = group,
                      stacked = grouped && group.isGrouped,
                      compact = columns >= 4,
                      displayMode = settings.libraryDisplayMode,
                      hideIndicator = settings.hideThumbnailIndicator,
                      selected = isSelected,
                      selectMode = selectMode,
                    )
                  }
                }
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
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${selectedCards.size} selected",
              style = MaterialTheme.typography.titleSmall,
              color = TextMain,
            )
            Spacer(Modifier.weight(1f))
            TextButton(
              onClick = {
                selectedCards = if (selectedCards.isNotEmpty()) emptySet() else visible.map { it.key }.toSet()
              },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
              Text(if (selectedCards.isNotEmpty()) "Deselect all" else "Select all", color = Lavender)
            }
            TextButton(
              onClick = { exitSelectMode() },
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
                val filter = activeGroupFilter
                if (filter is LibraryGroupFilter.Custom) {
                  onRemoveFromGroup(filter.groupId, selectedEntries())
                  exitSelectMode()
                } else {
                  ungroupOpen = true
                }
              },
              enabled = selectedCards.isNotEmpty(),
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, Lavender),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Text("Ungroup", fontWeight = FontWeight.SemiBold, color = Lavender)
            }
            Button(
              onClick = {
                checkedGroups = emptySet()
                addToGroupOpen = true
              },
              enabled = selectedCards.isNotEmpty(),
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = Lavender,
                contentColor = OnLavender,
              ),
            ) {
              Text("Add to a group", fontWeight = FontWeight.SemiBold, color = OnLavender)
            }
          }
        }
      }
    }
  }

  if (sheetOpen) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { sheetOpen = false; siteMenuFor = null; groupMenuFor = null },
      sheetState = sheetState,
      containerColor = InkRaised,
      dragHandle = { SheetHandle() },
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 640.dp)
          .padding(bottom = 20.dp),
      ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
          listOf("Filter", "Sort", "Display").forEachIndexed { index, label ->
            Column(
              modifier = Modifier
                .weight(1f)
                .clickable { sheetTab = index }
                .padding(vertical = 10.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (sheetTab == index) Lavender else TextMuted,
                fontWeight = if (sheetTab == index) FontWeight.SemiBold else FontWeight.Normal,
              )
              Spacer(Modifier.height(6.dp))
              Box(
                modifier = Modifier
                  .width(32.dp)
                  .height(2.dp)
                  .background(if (sheetTab == index) Lavender else Color.Transparent),
              )
            }
          }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(InkOutline.copy(alpha = 0.5f)))

        when (sheetTab) {
          0 -> Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 20.dp, vertical = 14.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSetHideFinished(!settings.hideFinished) }
                .padding(horizontal = 4.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = settings.hideFinished,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                  checkedColor = Lavender,
                  checkmarkColor = OnLavender,
                  uncheckedColor = TextMuted,
                ),
              )
              Spacer(Modifier.width(8.dp))
              Text("Hide finished title", style = MaterialTheme.typography.bodyMedium, color = TextMain)
            }
            Spacer(Modifier.height(6.dp))
            Text(
              "Tap and hold pill button to show more option.",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              LibraryMediaFilter.entries.forEach { filter ->
                val selected = settings.libraryFilter == filter
                val sites = when (filter) {
                  LibraryMediaFilter.ALL -> availableSources
                  LibraryMediaFilter.MANGA -> availableSources.filter { it.mediaType == MediaType.MANGA }
                  LibraryMediaFilter.ANIME -> availableSources.filter { it.mediaType == MediaType.ANIME }
                  LibraryMediaFilter.NOVEL -> availableSources.filter { it.mediaType == MediaType.NOVEL }
                }
                val excluded = when (filter) {
                  LibraryMediaFilter.ALL -> settings.excludedAllSites
                  LibraryMediaFilter.MANGA -> settings.excludedMangaSites
                  LibraryMediaFilter.ANIME -> settings.excludedAnimeSites
                  LibraryMediaFilter.NOVEL -> settings.excludedNovelSites
                }
                Box(Modifier.weight(1f)) {
                  Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) LavenderSoft else InkCard,
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(50))
                      .combinedClickable(
                        onClick = { onSetFilter(filter) },
                        onLongClick = { siteMenuFor = filter },
                      ),
                  ) {
                    Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                      Text(
                        text = filter.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Lavender else TextMain,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                      )
                    }
                  }
                  DropdownMenu(
                    expanded = siteMenuFor == filter,
                    onDismissRequest = { siteMenuFor = null },
                    containerColor = InkRaised,
                  ) {
                    if (sites.isEmpty()) {
                      DropdownMenuItem(
                        text = { Text("No sites in this group", color = TextMuted) },
                        onClick = { siteMenuFor = null },
                      )
                    }
                    sites.forEach { source ->
                      val checked = source.id !in excluded
                      DropdownMenuItem(
                        text = {
                          Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                              checked = checked,
                              onCheckedChange = null,
                              colors = CheckboxDefaults.colors(
                                checkedColor = Lavender,
                                checkmarkColor = OnLavender,
                                uncheckedColor = TextMuted,
                              ),
                            )
                            Spacer(Modifier.width(6.dp))
                            SourceIcon(source.name, source.iconUrl, size = 22.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(source.name, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                          }
                        },
                        onClick = { onToggleExcludedSite(filter, source.id) },
                      )
                    }
                  }
                }
              }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(
                LibraryGroupFilter.All to "All",
                LibraryGroupFilter.Ungrouped to "Ungrouped",
              ).forEach { (filter, label) ->
                val selected = activeGroupFilter == filter
                Surface(
                  shape = RoundedCornerShape(50),
                  color = if (selected) LavenderSoft else InkCard,
                  modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onSetGroupFilter(filter) },
                ) {
                  Text(
                    text = label,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Lavender else TextMain,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                  )
                }
              }
              state.libraryGroups.forEach { group ->
                val selected = activeGroupFilter == LibraryGroupFilter.Custom(group.id)
                Box {
                  Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) LavenderSoft else InkCard,
                    modifier = Modifier
                      .clip(RoundedCornerShape(50))
                      .combinedClickable(
                        onClick = {
                          onSetGroupFilter(
                            if (selected) LibraryGroupFilter.All else LibraryGroupFilter.Custom(group.id),
                          )
                        },
                        onLongClick = { groupMenuFor = group.id },
                      ),
                  ) {
                    Text(
                      text = group.name,
                      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                      style = MaterialTheme.typography.labelMedium,
                      color = if (selected) Lavender else TextMain,
                      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                  }
                  DropdownMenu(
                    expanded = groupMenuFor == group.id,
                    onDismissRequest = { groupMenuFor = null },
                    containerColor = InkRaised,
                  ) {
                    DropdownMenuItem(
                      text = { Text("Rename", color = TextMain) },
                      onClick = {
                        groupMenuFor = null
                        renameGroupTarget = group
                        renameGroupText = group.name
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("Delete", color = com.finnuen.lemonary.ui.theme.ErrorRed) },
                      onClick = {
                        groupMenuFor = null
                        deleteGroupTarget = group
                      },
                    )
                  }
                }
              }
            }
          }
          1 -> Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            val separation = settings.libraryMediaSeparation
            val separationActive = separation != LibraryMediaSeparation.OFF
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  val next = when (separation) {
                    LibraryMediaSeparation.OFF -> LibraryMediaSeparation.MANGA_FIRST
                    LibraryMediaSeparation.MANGA_FIRST -> LibraryMediaSeparation.ANIME_FIRST
                    LibraryMediaSeparation.ANIME_FIRST -> LibraryMediaSeparation.OFF
                  }
                  onSetMediaSeparation(next)
                }
                .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                when (separation) {
                  LibraryMediaSeparation.OFF -> Text(
                    text = "=",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, lineHeight = 20.sp),
                    color = TextMuted,
                    fontWeight = FontWeight.SemiBold,
                  )
                  LibraryMediaSeparation.MANGA_FIRST -> Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = "Manga first",
                    tint = Lavender,
                    modifier = Modifier.size(21.dp),
                  )
                  LibraryMediaSeparation.ANIME_FIRST -> Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = "Anime first",
                    tint = Lavender,
                    modifier = Modifier.size(21.dp),
                  )
                }
              }
              Spacer(Modifier.width(8.dp))
              Text(
                text = "Separate Manga, Anime and Novel",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = if (separationActive) Lavender else TextMain,
                fontWeight = if (separationActive) FontWeight.SemiBold else FontWeight.Normal,
              )
              if (separationActive) {
                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender, modifier = Modifier.size(19.dp))
              }
            }
            LibrarySort.entries.forEach { sort ->
              val selected = settings.librarySort == sort
              val descending = if (selected) settings.librarySortDescending else sort.defaultDescending
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    if (selected) onSetSortDirection(!settings.librarySortDescending) else onSetSort(sort)
                  }
                  .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (descending) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                    contentDescription = if (descending) "Descending" else "Ascending",
                    tint = if (selected) Lavender else TextMuted,
                    modifier = Modifier.size(21.dp),
                  )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                  text = sort.label,
                  modifier = Modifier.weight(1f),
                  style = MaterialTheme.typography.bodyLarge,
                  color = if (selected) Lavender else TextMain,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
                if (selected) {
                  Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Lavender, modifier = Modifier.size(19.dp))
                }
              }
            }
          }
          else -> Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 20.dp, vertical = 14.dp),
          ) {
            Text("DISPLAY MODE", style = MaterialTheme.typography.labelSmall, color = TextMuted, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              LibraryDisplayMode.entries.chunked(2).forEach { rowModes ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  rowModes.forEach { mode ->
                    val selected = settings.libraryDisplayMode == mode
                    Surface(
                      shape = RoundedCornerShape(50),
                      color = if (selected) LavenderSoft else InkCard,
                      modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .clickable { onSetDisplayMode(mode) },
                    ) {
                      Box(Modifier.padding(vertical = 9.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
                        Text(
                          text = mode.label,
                          style = MaterialTheme.typography.labelMedium,
                          color = if (selected) Lavender else TextMain,
                          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }
                  if (rowModes.size == 1) Spacer(Modifier.weight(1f))
                }
              }
            }
            if (settings.libraryDisplayMode == LibraryDisplayMode.DETAILED) {
              Spacer(Modifier.height(12.dp))
              DisplayCheckRow(
                label = "Running text for long title",
                checked = settings.detailedRunningTitle,
                onToggle = { onSetDetailedRunningTitle(!settings.detailedRunningTitle) },
              )
              DisplayCheckRow(
                label = "Title only",
                checked = settings.detailedTitleOnly,
                onToggle = { onSetDetailedTitleOnly(!settings.detailedTitleOnly) },
              )
            } else {
              Spacer(Modifier.height(12.dp))
              DisplayCheckRow(
                label = "Remove indicator from thumbnail",
                checked = settings.hideThumbnailIndicator,
                onToggle = { onSetHideIndicator(!settings.hideThumbnailIndicator) },
              )
              Spacer(Modifier.height(12.dp))
              Text("GRID SIZE", style = MaterialTheme.typography.labelSmall, color = TextMuted, fontWeight = FontWeight.SemiBold)
              Spacer(Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 3, 4).forEach { columns ->
                  val selected = settings.libraryColumns == columns
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) LavenderSoft else InkCard,
                    modifier = Modifier
                      .weight(1f)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { onSetColumns(columns) },
                  ) {
                    Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                      Text(
                        text = "$columns columns",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) Lavender else TextMain,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                      )
                    }
                  }
                }
              }
            }
            Spacer(Modifier.height(16.dp))
          }
        }
      }
    }
  }

  if (addToGroupOpen) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { addToGroupOpen = false },
      sheetState = sheetState,
      containerColor = InkRaised,
      dragHandle = { SheetHandle() },
    ) {
      Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        Text("Add to a group", style = MaterialTheme.typography.titleLarge, color = TextMain)
        Spacer(Modifier.height(4.dp))
        Text(
          "${selectedCards.size} selected card${if (selectedCards.size == 1) "" else "s"}. Tap a group name to add to that group only, or tick several groups and tap Add to group.",
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
        )
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
          if (state.libraryGroups.isEmpty()) {
            Text("No groups yet. Create one below.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
          }
          state.libraryGroups.forEach { group ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = group.id in checkedGroups,
                onCheckedChange = { checked ->
                  checkedGroups = if (checked) checkedGroups + group.id else checkedGroups - group.id
                },
                colors = CheckboxDefaults.colors(
                  checkedColor = Lavender,
                  checkmarkColor = OnLavender,
                  uncheckedColor = TextMuted,
                ),
              )
              Row(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    onAddToGroup(group.id, selectedEntries())
                    addToGroupOpen = false
                    exitSelectMode()
                  }
                  .padding(horizontal = 4.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = group.name,
                  modifier = Modifier.weight(1f),
                  style = MaterialTheme.typography.bodyLarge,
                  color = TextMain,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = TextMuted, modifier = Modifier.size(17.dp))
              }
            }
          }
        }
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              addToGroupOpen = false
              newGroupName = ""
              newGroupDialog = true
            },
            modifier = Modifier.weight(1f).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Lavender),
          ) {
            Text("+ New group", fontWeight = FontWeight.SemiBold, color = Lavender)
          }
          Button(
            onClick = {
              onAddToGroups(checkedGroups.toList(), selectedEntries())
              addToGroupOpen = false
              exitSelectMode()
            },
            enabled = checkedGroups.isNotEmpty() && selectedCards.isNotEmpty(),
            modifier = Modifier.weight(1f).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = Lavender,
              contentColor = OnLavender,
            ),
          ) {
            Text("Add to group", fontWeight = FontWeight.SemiBold, color = OnLavender)
          }
        }
      }
    }
  }

  if (ungroupOpen) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedPairs = selectedEntries().toSet()
    val groupsWithSelection = state.libraryGroups.filter { group ->
      state.libraryGroupItems.any { it.groupId == group.id && (it.sourceId to it.itemKey) in selectedPairs }
    }
    ModalBottomSheet(
      onDismissRequest = { ungroupOpen = false },
      sheetState = sheetState,
      containerColor = InkRaised,
      dragHandle = { SheetHandle() },
    ) {
      Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        Text("Ungroup", style = MaterialTheme.typography.titleLarge, color = TextMain)
        Spacer(Modifier.height(4.dp))
        Text(
          "Groups containing the selected card${if (selectedCards.size == 1) "" else "s"}. Tap the exit icon to remove them from that group.",
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
        )
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
          if (groupsWithSelection.isEmpty()) {
            Text("The selected cards are not in any group.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
          }
          groupsWithSelection.forEach { group ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = group.name,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = TextMain,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              IconButton(
                onClick = { onRemoveFromGroup(group.id, selectedEntries()) },
                modifier = Modifier.size(42.dp),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove from ${group.name}", tint = TextMuted, modifier = Modifier.size(20.dp))
              }
            }
          }
        }
      }
    }
  }

  if (newGroupDialog) {
    AlertDialog(
      onDismissRequest = { newGroupDialog = false },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("New group") },
      text = {
        OutlinedTextField(
          value = newGroupName,
          onValueChange = { newGroupName = it.take(60) },
          modifier = Modifier.fillMaxWidth().focusRequester(newGroupFocus),
          singleLine = true,
          label = { Text("Group name") },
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
      },
      confirmButton = {
        TextButton(
          enabled = newGroupName.isNotBlank(),
          onClick = {
            onCreateGroup(newGroupName.trim(), selectedEntries())
            newGroupDialog = false
            exitSelectMode()
          },
        ) { Text("Create", color = if (newGroupName.isNotBlank()) Lavender else TextMuted) }
      },
      dismissButton = {
        TextButton(onClick = { newGroupDialog = false }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  renameGroupTarget?.let { group ->
    AlertDialog(
      onDismissRequest = { renameGroupTarget = null },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Rename group") },
      text = {
        OutlinedTextField(
          value = renameGroupText,
          onValueChange = { renameGroupText = it.take(60) },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          label = { Text("Group name") },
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
      },
      confirmButton = {
        TextButton(
          enabled = renameGroupText.isNotBlank(),
          onClick = {
            onRenameGroup(group.id, renameGroupText.trim())
            renameGroupTarget = null
          },
        ) { Text("Save", color = if (renameGroupText.isNotBlank()) Lavender else TextMuted) }
      },
      dismissButton = {
        TextButton(onClick = { renameGroupTarget = null }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  deleteGroupTarget?.let { group ->
    AlertDialog(
      onDismissRequest = { deleteGroupTarget = null },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Delete group \"${group.name}\"?") },
      text = { Text("This only removes the visual group. Your Library cards and site accounts stay untouched.") },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteGroup(group.id)
            deleteGroupTarget = null
          },
        ) { Text("Delete", color = com.finnuen.lemonary.ui.theme.ErrorRed) }
      },
      dismissButton = {
        TextButton(onClick = { deleteGroupTarget = null }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  openGroup?.let { group ->
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { openGroup = null },
      sheetState = sheetState,
      containerColor = InkRaised,
      dragHandle = { SheetHandle() },
    ) {
      Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
        Text("Open on", style = MaterialTheme.typography.labelMedium, color = TextMuted)
        Spacer(Modifier.height(4.dp))
        Text(group.primary.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        group.entries.forEach { entry ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .clickable {
                openGroup = null
                onOpenEntry(entry.sourceId, entry.url)
              }
              .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            SourceIcon(entry.sourceName, entry.sourceIconUrl, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
              Text(entry.sourceName, style = MaterialTheme.typography.titleMedium, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
              val sub = listOf(entry.subtitle, entry.meta).filter { it.isNotBlank() }.joinToString(" Â· ")
              if (sub.isNotBlank()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = TextMuted, modifier = Modifier.size(19.dp))
          }
        }
      }
    }
  }
}

