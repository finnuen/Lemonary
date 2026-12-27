package com.finnuen.lemonary

import androidx.compose.ui.geometry.Offset
import com.finnuen.lemonary.ui.DragSelectState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DragSelectTest {
  @Test
  fun dragRangeExtendsFromPreDragSnapshotAndReversesCleanly() {
    val state = DragSelectState<Int>()
    val ids = listOf(10, 20, 30, 40, 50)
    var selected = emptySet<Int>()
    val onChange: (Set<Int>) -> Unit = { selected = it }
    state.start(1, ids, emptySet(), Offset.Zero, onChange)
    assertTrue(state.active)
    assertEquals(setOf(20), selected)
    state.extendTo(3, onChange)
    assertEquals(setOf(20, 30, 40), selected)
    // Reversing direction recomputes from the pre-drag snapshot.
    state.extendTo(0, onChange)
    assertEquals(setOf(10, 20), selected)
    state.end()
    assertFalse(state.active)
  }

  @Test
  fun startingOnSelectedItemDeselectsRange() {
    val state = DragSelectState<Int>()
    val ids = listOf(10, 20, 30, 40, 50)
    var selected = setOf(20, 30, 40)
    val onChange: (Set<Int>) -> Unit = { selected = it }
    state.start(1, ids, selected, Offset.Zero, onChange)
    assertEquals(setOf(30, 40), selected)
    state.extendTo(3, onChange)
    assertEquals(emptySet<Int>(), selected)
    state.extendTo(0, onChange)
    assertEquals(setOf(30, 40), selected)
    state.end()
  }
}
