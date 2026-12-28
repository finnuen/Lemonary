package com.finnuen.lemonary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import kotlinx.coroutines.isActive
import com.finnuen.lemonary.LemonaryUiState
import com.finnuen.lemonary.SyncUiState
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.HistoryItem
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.util.TimeText

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
  state: LemonaryUiState,
  syncState: SyncUiState,
  onOpenHistory: (HistoryItem) -> Unit,
  onHideHistory: (HistoryItem) -> Unit,
  onHideHistorySelected: (List<Long>) -> Unit,
  onSync: () -> Unit,
  onRefresh: () -> Unit,
  onAddSite: () -> Unit,
  onGoBrowse: () -> Unit,
) {
  var searchOpen by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  var filter by remember { mutableStateOf<FeedFilter>(FeedFilter.All) }
  var filterOpen by remember { mutableStateOf(false) }
  var selectMode by remember { mutableStateOf(false) }
  var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
  val listState = rememberLazyListState()
  val dragState = remember { DragSelectState<Long>() }
  val haptics = LocalHapticFeedback.current
  val density = LocalDensity.current

  BackHandler(enabled = selectMode) {
    selectMode = false
    selectedIds = emptySet()
  }

  // Sources with a real history page OR a Library feed (library-derived history).
  val availableSources = state.sources.filter { it.hasFeed(FeedKind.HISTORY) || it.hasFeed(FeedKind.LIBRARY) }
  val activeFilter = filter.resolvedAgainst(availableSources)
  val visible = remember(state.history, activeFilter, query) {
    val q = query.trim()
    state.history.filter { item ->
      activeFilter.matches(item.sourceId, item.sourceIsAnime) &&
        (q.isEmpty() || item.title.contains(q, ignoreCase = true) ||
          item.subtitle.contains(q, ignoreCase = true) || item.sourceName.contains(q, ignoreCase = true))
    }
  }
  val sections = remember(visible) {
    val map = LinkedHashMap<java.time.LocalDate, MutableList<HistoryItem>>()
    for (item in visible) {
      map.getOrPut(TimeText.dayKey(item.occurredAt)) { mutableListOf() }.add(item)
    }
    map.toList()
  }
  val hasHistoryFeed = availableSources.isNotEmpty()
  val orderedItems = remember(sections) { sections.flatMap { it.second } }
  val lazyToRow = remember(sections) {
    val map = HashMap<Int, Int>()
    var lazyIndex = 0
    var row = 0
    for ((_, entries) in sections) {
      lazyIndex++ // day header item
      for (i in entries.indices) {
        map[lazyIndex++] = row++
      }
    }
    map
  }
  fun exitSelect() {
    selectMode = false
    selectedIds = emptySet()
  }
  val onDragSelection: (Set<Long>) -> Unit = { next ->
    selectedIds = next
    selectMode = true
  }

  // Keep the selection range growing while the finger rests near an edge.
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
      TopHeader(title = "History", syncDescription = syncState.pillDescription) {
        HeaderAction(Icons.Rounded.Search, "Search history") {
          if (searchOpen) query = ""
          searchOpen = !searchOpen
        }
        Box {
          HeaderAction(Icons.Rounded.FilterList, "Filter history", enabled = availableSources.isNotEmpty()) { filterOpen = true }
          FeedFilterMenu(
            expanded = filterOpen,
            onDismissRequest = { filterOpen = false },
            sources = availableSources,
            selected = activeFilter,
            onSelect = { filter = it },
          )
        }
        HeaderAction(Icons.Rounded.Refresh, "Sync all sites", enabled = !syncState.isSyncing, tint = if (syncState.isSyncing) TextMuted else TextMain) { onSync() }
      }

      if (searchOpen || query.isNotEmpty()) {
        SearchField(
          value = query,
          onValueChange = { query = it },
          placeholder = "Search history",
          onClose = {
            query = ""
            searchOpen = false
          },
        )
      }

      StrictPullRefresh(
        isRefreshing = syncState.isSyncing,
        enabled = !syncState.isSyncing && !selectMode,
        onRefresh = onRefresh,
        modifier = Modifier.weight(1f),
      ) {
        when {
          state.loaded && state.sources.isEmpty() -> EmptyState(
            icon = Icons.Rounded.History,
            title = "No sites yet",
            body = "Add a site and link its Library page. Reads and watches appear here from its history page or from Library progress changes.",
            buttonLabel = "Add a site",
            onButton = onAddSite,
          )
          state.loaded && !hasHistoryFeed -> EmptyState(
            icon = Icons.Rounded.History,
            title = "No library link yet",
            body = "Open Browse, edit a site, and add its Library / followed-titles page. History is built from its history page or from Library progress changes.",
            buttonLabel = "Open Browse",
            onButton = onGoBrowse,
          )
          state.loaded && visible.isEmpty() -> {
            val hasQuery = query.isNotBlank() || activeFilter != FeedFilter.All
            EmptyState(
              icon = Icons.Rounded.History,
              title = if (hasQuery) "No matches" else "No history yet",
              body = if (hasQuery) {
                "Nothing in history matches that search or filter."
              } else {
                "Read or watch something on one of your sites, then sync. Lemonary imports a linked history page, or adds a row when a Library label advances."
              },
              buttonLabel = if (!hasQuery) "Sync now" else null,
              onButton = if (!hasQuery) onSync else null,
            )
          }
          else -> LazyColumn(
            state = listState,
            modifier = Modifier
              .fillMaxSize()
              .dragSelect(
                dragState = dragState,
                selectedIds = { selectedIds },
                ids = { orderedItems.map { it.id } },
                onSelectionChange = onDragSelection,
                onTap = { index ->
                  orderedItems.getOrNull(index)?.let { item ->
                    if (selectMode) {
                      selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                    } else {
                      onOpenHistory(item)
                    }
                  }
                },
                haptics = haptics,
                indexAt = { pos -> indexAtList(listState, pos) { lazyToRow[it] ?: -1 } },
                indexAtDrag = { pos -> indexAtListClamped(listState, pos) { lazyToRow[it] ?: -1 } },
              ),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = if (selectMode) 170.dp else 24.dp),
          ) {
            sections.forEach { (day, entries) ->
              item(key = "day-$day") {
                Text(
                  text = TimeText.dayHeader(entries.first().occurredAt),
                  modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 6.dp),
                  style = MaterialTheme.typography.labelMedium,
                  color = TextMuted,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              items(entries, key = { "h-${it.id}" }) { item ->
                val selected = item.id in selectedIds
                HistoryRow(
                  item = item,
                  selectMode = selectMode,
                  selected = selected,
                  onHide = { onHideHistory(item) },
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
                selectedIds = if (selectedIds.isNotEmpty()) emptySet() else orderedItems.map { it.id }.toSet()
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
          Button(
            onClick = {
              if (selectedIds.isNotEmpty()) onHideHistorySelected(selectedIds.toList())
              exitSelect()
            },
            enabled = selectedIds.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = OnLavender),
          ) {
            Text("Delete selected", fontWeight = FontWeight.SemiBold, color = OnLavender)
          }
        }
      }
    }
  }
}

@Composable
private fun HistoryRow(
  item: HistoryItem,
  selectMode: Boolean,
  selected: Boolean,
  onHide: () -> Unit,
) {
  val shape = RoundedCornerShape(14.dp)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(if (selectMode && selected) Lavender.copy(alpha = 0.20f) else Color.Transparent)
      .then(if (selectMode && selected) Modifier.border(2.dp, Lavender, shape) else Modifier)
      .padding(start = 4.dp, end = 0.dp, top = 9.dp, bottom = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CoverImage(
      url = item.cover,
      title = item.title,
      modifier = Modifier.size(width = 50.dp, height = 68.dp),
      shape = RoundedCornerShape(8.dp),
    )
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(
        text = item.title,
        style = MaterialTheme.typography.titleMedium,
        color = TextMain,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(3.dp))
      val line = buildString {
        if (item.subtitle.isNotBlank()) append(item.subtitle)
        if (item.subtitle.isNotBlank()) append("  ·  ")
        append(TimeText.clock(item.occurredAt))
      }
      Text(line, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Spacer(Modifier.height(2.dp))
      Text(item.sourceName, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (!selectMode) {
      IconButton(onClick = onHide, modifier = Modifier.size(42.dp)) {
        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from local history", tint = TextMuted, modifier = Modifier.size(20.dp))
      }
    }
  }
}
