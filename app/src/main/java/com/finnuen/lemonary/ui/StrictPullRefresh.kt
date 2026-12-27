package com.finnuen.lemonary.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.TextMuted
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Deliberately strict pull-to-refresh: it only arms when the scrollable child
 * is already at its very top and the finger drags downward, needs a long pull
 * (with resistance) past a high threshold, and fires only on release. A scroll
 * upward, a short release or a fling never triggers it.
 */
@Composable
fun StrictPullRefresh(
  isRefreshing: Boolean,
  enabled: Boolean,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val density = LocalDensity.current
  val thresholdPx = with(density) { 150.dp.toPx() }
  val indicatorPx = with(density) { 56.dp.toPx() }
  val maxPullPx = thresholdPx * 1.35f
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  var pull by remember { mutableFloatStateOf(0f) }
  var armed by remember { mutableStateOf(false) }
  var triggered by remember { mutableStateOf(false) }
  var sawRefreshing by remember { mutableStateOf(false) }
  var settleJob by remember { mutableStateOf<Job?>(null) }

  val refreshState = rememberUpdatedState(isRefreshing)
  val enabledState = rememberUpdatedState(enabled)
  val onRefreshState = rememberUpdatedState(onRefresh)

  fun settleTo(target: Float) {
    settleJob?.cancel()
    settleJob = scope.launch {
      animate(
        initialValue = pull,
        targetValue = target,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
      ) { value, _ -> pull = value }
    }
  }

  val connection = remember {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y < 0f && pull > 0f) {
          // Dragging upward while the indicator is out collapses it first, so
          // the list never starts scrolled while a pull is partly open.
          val consumed = (-available.y).coerceAtMost(pull)
          pull -= consumed
          if (pull <= 0f) {
            pull = 0f
            armed = false
          }
          return Offset(0f, -consumed)
        }
        return Offset.Zero
      }

      override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (!enabledState.value || refreshState.value || triggered) return Offset.Zero
        // Only the part the list could not consume at its very top arrives here
        // as a positive downward drag.
        if (available.y > 0f) {
          val next = (pull + available.y * 0.5f).coerceAtMost(maxPullPx)
          pull = next
          if (!armed && next >= thresholdPx) {
            armed = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          }
          return Offset(0f, available.y)
        }
        return Offset.Zero
      }
    }
  }

  LaunchedEffect(triggered, isRefreshing) {
    if (!triggered) {
      sawRefreshing = false
      return@LaunchedEffect
    }
    if (isRefreshing) {
      sawRefreshing = true
      settleTo(indicatorPx)
    } else if (sawRefreshing) {
      settleTo(0f)
      triggered = false
      sawRefreshing = false
    } else {
      // The refresh may finish almost immediately (or be a no-op with no
      // sites); never leave the indicator hanging.
      delay(700L)
      if (!refreshState.value) {
        settleTo(0f)
        triggered = false
      }
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .nestedScroll(connection)
      .pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            if (event.changes.none { it.pressed }) break
          }
          if (armed && pull >= thresholdPx && enabledState.value && !refreshState.value) {
            armed = false
            triggered = true
            onRefreshState.value()
            settleTo(indicatorPx)
          } else {
            armed = false
            if (pull > 0f) settleTo(0f)
          }
        }
      },
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer { translationY = pull },
      content = content,
    )
    if (pull > 1f || triggered) {
      val progress = (pull / thresholdPx).coerceIn(0f, 1f)
      Box(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        if (isRefreshing) {
          CircularProgressIndicator(modifier = Modifier.size(26.dp), color = Lavender, strokeWidth = 2.5.dp)
        } else {
          CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.size(26.dp),
            color = if (progress >= 1f) Lavender else TextMuted,
            trackColor = InkOutline,
            strokeWidth = 2.5.dp,
          )
        }
      }
    }
  }
}
