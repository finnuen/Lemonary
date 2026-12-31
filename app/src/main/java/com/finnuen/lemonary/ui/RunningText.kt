package com.finnuen.lemonary.ui

import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Single-line label that scrolls horizontally only while the text is wider
 * than the space it is given; short labels stay still.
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
  Text(
    text = text,
    modifier = modifier.basicMarquee(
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
}
