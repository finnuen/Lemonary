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
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import com.finnuen.lemonary.data.UpdateItem
import com.finnuen.lemonary.ui.theme.BlueDot
import com.finnuen.lemonary.ui.theme.Ink
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.LavenderSoft
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.util.TimeText
import com.finnuen.lemonary.util.UpdateGroup
import com.finnuen.lemonary.util.UpdateGrouper

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UpdatesScreen(
  state: LemonaryUiState,
  syncState: SyncUiState,
  onOpenUpdate: (UpdateItem) -> Unit,
  onMarkUpdatesRead: (List<UpdateItem>) -> Unit,
  onSync: () -> Unit,
  onRefresh: () -> Unit,
  onMarkAllRead: () -> Unit,
  onAddSite: () -> Unit,
  onGoBrowse: () -> Unit,
) {
  var filter by remember { mutableStateOf<FeedFilter>(FeedFilter.All) }
  var filterOpen by remember { mutableStateOf(false) }
  var moreOpen by remember { mutableStateOf(false) }
  var searchOpen by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  var selectMode by remember { mutableStateOf(false) }
  var selectedKeys by remember { mutableStateOf(emptySet<String>()) }
  val listState = rememberLazyListState()
  val dragState = remember { DragSelectState<String>() }
  val haptics = LocalHapticFeedback.current
  val density = LocalDensity.current

  BackHandler(enabled = selectMode) {
    selectMode = false
    selectedKeys = emptySet()
  }

  // Sources with a real updates page OR a Library feed (library-derived updates).
  val availableSources = state.sources.filter { it.hasFeed(FeedKind.UPDATES) || it.hasFeed(FeedKind.LIBRARY) }
  val activeFilter = filter.resolvedAgainst(availableSources)
  val visible = remember(state.updates, activeFilter, query) {
    val q = query.trim()
    state.updates.filter { item ->
      activeFilter.matches(item.sourceId, item.sourceIsAnime) &&
        (q.isEmpty() || item.title.contains(q, ignoreCase = true) ||
          item.subtitle.contains(q, ignoreCase = true) || item.sourceName.contains(q, ignoreCase = true))
    }
  }
  val groups = remember(visible) { UpdateGrouper.group(visible) }
  val sections = remember(groups) {
    val map = LinkedHashMap<java.time.LocalDate, MutableList<UpdateGroup>>()
    for (group in groups) {
      val day = TimeText.dayKey(group.primary.firstSeenAt)
      map.getOrPut(day) { mutableListOf() }.add(group)
    }
    map.toList()
  }
  val hasUpdatesSource = availableSources.isNotEmpty()
  val unseen = state.updates.count { it.seenAt == null }
  val orderedGroups = remember(sections) { sections.flatMap { it.second } }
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
    selectedKeys = emptySet()
  }
  val onDragSelection: (Set<String>) -> Unit = { next ->
    selectedKeys = next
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
      TopHeader(title = "Updates", syncDescription = syncState.pillDescription) {
        HeaderAction(Icons.Rounded.Search, "Search updates") {
          if (searchOpen) query = ""
          searchOpen = !searchOpen
        }
        Box {
          HeaderAction(Icons.Rounded.FilterList, "Filter updates", enabled = availableSources.isNotEmpty()) { filterOpen = true }
          FeedFilterMenu(
            expanded = filterOpen,
            onDismissRequest = { filterOpen = false },
            sources = availableSources,
            selected = activeFilter,
            onSelect = { filter = it },
          )
        }
        HeaderAction(Icons.Rounded.Refresh, "Sync all sites", enabled = !syncState.isSyncing, tint = if (syncState.isSyncing) TextMuted else TextMain) { onSync() }
        Box {
          HeaderAction(Icons.Rounded.MoreVert, "Updates menu") { moreOpen = true }
          DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }, containerColor = InkRaised) {
            DropdownMenuItem(
              text = { Text("Mark all as read", color = TextMain) },
              leadingIcon = { Icon(Icons.Rounded.DoneAll, null, tint = TextMuted) },
              enabled = unseen > 0,
              onClick = { moreOpen = false; onMarkAllRead() },
            )
          }
        }
      }

      if (searchOpen || query.isNotEmpty()) {
        SearchField(
          value = query,
          onValueChange = { query = it },
          placeholder = "Search updates",
          onClose = {
            query = ""
            searchOpen = false
          },
        )
      }

      Text(
        text = "Library last updated: " + (state.lastSyncAt?.let { TimeText.relative(it) } ?: "not yet"),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        color = TextMuted,
        fontWeight = FontWeight.Medium,
      )
      Spacer(Modifier.height(4.dp))

      StrictPullRefresh(
        isRefreshing = syncState.isSyncing,
        enabled = !syncState.isSyncing && !selectMode,
        onRefresh = onRefresh,
        modifier = Modifier.weight(1f),
      ) {
        when {
          state.loaded && state.sources.isEmpty() -> EmptyState(
            icon = Icons.Rounded.NotificationsActive,
            title = "No sites yet",
            body = "Add a site and link its Library page. New chapters and episodes from titles you follow collect here, from its updates page or from Library progress changes.",
            buttonLabel = "Add a site",
            onButton = onAddSite,
          )
          state.loaded && !hasUpdatesSource -> EmptyState(
            icon = Icons.Rounded.NotificationsActive,
            title = "No library link yet",
            body = "Open Browse, edit a site, and add its Library / followed-titles page. Updates are built from its updates page or from Library progress changes.",
            buttonLabel = "Open Browse",
            onButton = onGoBrowse,
          )
          state.loaded && visible.isEmpty() -> {
            val hasQuery = query.isNotBlank() || activeFilter != FeedFilter.All
            EmptyState(
              icon = Icons.Rounded.NotificationsActive,
              title = if (hasQuery) "No matches" else "No updates yet",
              body = when {
                query.isNotBlank() -> "Nothing in updates matches that search or filter."
                activeFilter != FeedFilter.All -> "Choose All to see updates from the other sites."
                else -> "When an updates page shows a new notification, or a Library label advances, it appears here after a sync."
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
                selectedIds = { selectedKeys },
                ids = { orderedGroups.map { it.key } },
                onSelectionChange = onDragSelection,
                onTap = { index ->
                  orderedGroups.getOrNull(index)?.let { group ->
                    if (selectMode) {
                      selectedKeys = if (group.key in selectedKeys) selectedKeys - group.key else selectedKeys + group.key
                    } else {
                      onMarkUpdatesRead(group.entries)
                      onOpenUpdate(group.primary)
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
                  text = TimeText.dayHeader(entries.first().primary.firstSeenAt),
                  modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
                  style = MaterialTheme.typography.labelMedium,
                  color = TextMuted,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              items(entries, key = { "ug-${it.key}" }) { group ->
                val selected = group.key in selectedKeys
                if (selectMode) {
                  UpdateRow(
                    group = group,
                    selectMode = true,
                    selected = selected,
                  )
                } else {
                  SwipeableUpdateRow(
                    group = group,
                    onMarkRead = { onMarkUpdatesRead(group.entries) },
                  )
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
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${selectedKeys.size} selected", style = MaterialTheme.typography.titleSmall, color = TextMain)
            Spacer(Modifier.weight(1f))
            TextButton(
              onClick = {
                selectedKeys = if (selectedKeys.isNotEmpty()) emptySet() else orderedGroups.map { it.key }.toSet()
              },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
              Text(if (selectedKeys.isNotEmpty()) "Deselect all" else "Select all", color = Lavender)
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
              val chosen = orderedGroups.filter { it.key in selectedKeys }.flatMap { it.entries }
              if (chosen.isNotEmpty()) onMarkUpdatesRead(chosen)
              exitSelect()
            },
            enabled = selectedKeys.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = OnLavender),
          ) {
            Text("Read selected", fontWeight = FontWeight.SemiBold, color = OnLavender)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableUpdateRow(
  group: UpdateGroup,
  onMarkRead: () -> Unit,
) {
  val state = rememberSwipeToDismissBoxState(
    confirmValueChange = { value ->
      if (value == SwipeToDismissBoxValue.EndToStart) onMarkRead()
      false
    },
  )
  SwipeToDismissBox(
    state = state,
    enableDismissFromStartToEnd = false,
    enableDismissFromEndToStart = true,
    backgroundContent = {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clip(RoundedCornerShape(14.dp))
          .background(LavenderSoft)
          .padding(end = 22.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        Icon(Icons.Rounded.Check, contentDescription = "Mark read", tint = Lavender)
      }
    },
  ) {
    UpdateRow(
      group = group,
      selectMode = false,
      selected = false,
    )
  }
}

@Composable
private fun UpdateRow(
  group: UpdateGroup,
  selectMode: Boolean,
  selected: Boolean,
) {
  val item = group.primary
  val shape = RoundedCornerShape(14.dp)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(if (selectMode && selected) Lavender.copy(alpha = 0.20f) else Ink)
      .then(if (selectMode && selected) Modifier.border(2.dp, Lavender, shape) else Modifier)
      .padding(horizontal = 4.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CoverImage(
      url = item.cover,
      title = item.title,
      modifier = Modifier.size(width = 48.dp, height = 66.dp),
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
      if (item.subtitle.isNotBlank()) {
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (group.hasUnread) {
            Box(
              modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(BlueDot),
            )
            Spacer(Modifier.width(7.dp))
          }
          Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      val sourceLine = if (item.meta.isNotBlank()) "${group.sourceLabel} · ${item.meta}" else group.sourceLabel
      Spacer(Modifier.height(3.dp))
      Text(sourceLine, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (!selectMode) {
      Spacer(Modifier.width(8.dp))
      Icon(Icons.Rounded.OpenInNew, contentDescription = "Open update", tint = TextMuted, modifier = Modifier.size(20.dp))
    }
  }
}
