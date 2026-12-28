package com.finnuen.lemonary.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.withTimeoutOrNull

/**
 * State of one long-press slide-to-select gesture, shared between the gesture
 * handler and the auto-scroll loop (ported from Neat Gallery's DragSelect).
 *
 * The range is always recomputed from the snapshot taken when the drag began
 * ([preDrag]) instead of toggling items one by one, so a fast flick cannot skip
 * items and reversing direction restores what the drag covered earlier.
 */
class DragSelectState<T> {
  var active by mutableStateOf(false)
    internal set
  var pointer by mutableStateOf(Offset.Zero)
    internal set

  internal var ids: List<T> = emptyList()
  internal var anchor = -1
  internal var target = true
  internal var lastIndex = -1
  internal var preDrag: Set<T> = emptySet()

  /** True once the finger has moved after the long press; auto-scroll waits for it. */
  var moved = false
    internal set

  fun start(
    index: Int,
    ids: List<T>,
    selected: Set<T>,
    pointer: Offset,
    onSelectionChange: (Set<T>) -> Unit,
  ) {
    if (index !in ids.indices) return
    this.ids = ids
    anchor = index
    lastIndex = -1
    preDrag = selected
    target = ids[index] !in selected
    this.pointer = pointer
    moved = false
    active = true
    extendTo(index, onSelectionChange)
  }

  fun extendTo(index: Int, onSelectionChange: (Set<T>) -> Unit) {
    if (!active || index !in ids.indices || index == lastIndex) return
    lastIndex = index
    val start = min(anchor, index)
    val end = max(anchor, index)
    val next = preDrag.toMutableSet()
    for (i in start..end) {
      if (target) next.add(ids[i]) else next.remove(ids[i])
    }
    onSelectionChange(next)
  }

  fun end() {
    active = false
    anchor = -1
    lastIndex = -1
    ids = emptyList()
    preDrag = emptySet()
  }
}

/**
 * Long-press starts a selection drag; while the finger stays down, every item
 * between the anchor and the finger is selected (or deselected, if the anchor
 * was already selected). A plain tap is reported through [onTap] and a normal
 * drag still scrolls.
 */
@Composable
fun <T> Modifier.dragSelect(
  dragState: DragSelectState<T>,
  selectedIds: () -> Set<T>,
  ids: () -> List<T>,
  onSelectionChange: (Set<T>) -> Unit,
  onTap: (Int) -> Unit,
  haptics: HapticFeedback,
  indexAt: (Offset) -> Int,
  indexAtDrag: (Offset) -> Int = indexAt,
  firstItemIndex: Int = 0,
): Modifier {
  // pointerInput(Unit) keeps its coroutine across recompositions, so every
  // dynamic input must be read through rememberUpdatedState. Otherwise a list
  // change (for example adding a site) leaves onTap/ids capturing the old list
  // and taps silently do nothing.
  val currentSelectedIds by rememberUpdatedState(selectedIds)
  val currentIds by rememberUpdatedState(ids)
  val currentOnSelectionChange by rememberUpdatedState(onSelectionChange)
  val currentOnTap by rememberUpdatedState(onTap)
  val currentHaptics by rememberUpdatedState(haptics)
  val currentIndexAt by rememberUpdatedState(indexAt)
  val currentIndexAtDrag by rememberUpdatedState(indexAtDrag)
  val currentFirstItemIndex by rememberUpdatedState(firstItemIndex)

  return pointerInput(Unit) {
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val slop = viewConfiguration.touchSlop

    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      var up: PointerInputChange? = null
      var cancelled = false

      val timedOut = withTimeoutOrNull(longPressTimeout) {
        while (true) {
          val event = awaitPointerEvent()
          val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
          if (!change.pressed) {
            up = change
            return@withTimeoutOrNull false
          }
          if (change.isConsumed || (change.position - down.position).getDistance() > slop) {
            cancelled = true
            return@withTimeoutOrNull false
          }
        }
        @Suppress("UNREACHABLE_CODE")
        false
      } == null

      if (timedOut) {
        val first = currentFirstItemIndex
        val index = currentIndexAtDrag(down.position)
        if (index >= first) {
          currentHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
          dragState.start(
            index - first,
            currentIds(),
            currentSelectedIds(),
            down.position,
            currentOnSelectionChange,
          )
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            change.consume()
            dragState.pointer = change.position
            if (change.position != down.position) dragState.moved = true
            if (!change.pressed) break
            dragState.extendTo(
              (currentIndexAtDrag(change.position) - first).coerceAtLeast(0),
              currentOnSelectionChange,
            )
          }
          dragState.end()
        } else {
          while (true) {
            val event = awaitPointerEvent()
            event.changes.forEach { it.consume() }
            if (event.changes.none { it.pressed }) break
          }
        }
      } else if (up != null && !up.isConsumed && !cancelled) {
        val index = currentIndexAt(down.position)
        if (index >= 0) currentOnTap(index)
      }
    }
  }
}

/** Grid item index under [position], or -1 when the point is outside every visible item. */
fun indexAtGrid(gridState: LazyGridState, position: Offset): Int {
  val items = gridState.layoutInfo.visibleItemsInfo
  for (item in items) {
    val x = item.offset.x.toFloat()
    val y = item.offset.y.toFloat()
    if (position.x >= x && position.x < x + item.size.width &&
      position.y >= y && position.y < y + item.size.height
    ) {
      return item.index
    }
  }
  return -1
}

/** Grid item index under [position], clamped to the nearest visible item for drags. */
fun indexAtGridClamped(gridState: LazyGridState, position: Offset): Int {
  val items = gridState.layoutInfo.visibleItemsInfo
  if (items.isEmpty()) return -1
  indexAtGrid(gridState, position).let { if (it >= 0) return it }
  val first = items.first()
  val last = items.last()
  return when {
    position.y < first.offset.y -> first.index
    position.y > last.offset.y + last.size.height -> last.index
    else -> items.minByOrNull { abs(position.y - (it.offset.y + it.size.height / 2f)) }?.index ?: -1
  }
}

/**
 * List row index under [position], mapped from the LazyColumn item index via
 * [rowForItemIndex], or -1 when the point is outside every visible item.
 */
fun indexAtList(
  listState: LazyListState,
  position: Offset,
  rowForItemIndex: (Int) -> Int,
): Int {
  val items = listState.layoutInfo.visibleItemsInfo
  for (item in items) {
    val y = item.offset.toFloat()
    if (position.y >= y && position.y < y + item.size) {
      return rowForItemIndex(item.index)
    }
  }
  return -1
}

/** List row index under [position], clamped to the nearest visible item for drags. */
fun indexAtListClamped(
  listState: LazyListState,
  position: Offset,
  rowForItemIndex: (Int) -> Int,
): Int {
  val items = listState.layoutInfo.visibleItemsInfo
  if (items.isEmpty()) return -1
  indexAtList(listState, position, rowForItemIndex).let { if (it >= 0) return it }
  val first = items.first()
  val last = items.last()
  val candidate = when {
    position.y < first.offset -> first
    position.y > last.offset + last.size -> last
    else -> items.minByOrNull { abs(position.y - (it.offset + it.size / 2f)) } ?: return -1
  }
  return rowForItemIndex(candidate.index)
}
