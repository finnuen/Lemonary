package com.finnuen.lemonary.ui

import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Single-line label that scrolls horizontally only while the text is wider
 * than the space it is given; short labels stay still. A trailing ">" marks
 * the ones that actually scroll.
 */
@Composable
fun RunningText(
  text: String,
  modifier: Modifier = Modifier,
  style: TextStyle = MaterialTheme.typography.labelSmall,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  fontWeight: FontWeight? = null,
  initialDelayMillis: Int = 900,
  repeatDelayMillis: Int = 1200,
  velocity: Dp = 30.dp,
) {
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  BoxWithConstraints(modifier) {
    val maxWidthPx = with(density) { maxWidth.roundToPx() }
    val natural = measurer.measure(
      text = text,
      style = style.copy(fontWeight = fontWeight),
      maxLines = 1,
      softWrap = false,
      constraints = Constraints(),
    )
    val overflows = natural.size.width > maxWidthPx
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = text,
        modifier = Modifier
          .weight(1f)
          .basicMarquee(
            iterations = Int.MAX_VALUE,
            initialDelayMillis = initialDelayMillis,
            repeatDelayMillis = repeatDelayMillis,
            spacing = MarqueeSpacing(4.dp),
            velocity = velocity,
          ),
        style = style,
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
      )
      if (overflows) {
        Spacer(Modifier.width(4.dp))
        Text(
          text = ">",
          style = style,
          color = color,
          fontWeight = fontWeight,
          maxLines = 1,
        )
      }
    }
  }
}
