package com.finnuen.lemonary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finnuen.lemonary.data.SeriesGroup
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.util.ChapterText

/**
 * One plain Library list row: source favicon, media glyph, progress fraction
 * and remaining count, then the series title (scrolling only when it overflows).
 */
@Composable
fun LibraryDetailedRow(
  group: SeriesGroup,
  selected: Boolean,
  selectMode: Boolean,
  runningTitle: Boolean,
  titleOnly: Boolean,
) {
  val entry = group.primary
  val fraction = ChapterText.progressFraction(entry.subtitle)
  val remaining = ChapterText.remainingIncludingZero(entry.subtitle)
  val shape = RoundedCornerShape(10.dp)
  val rowModifier = if (selected && selectMode) {
    Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(Lavender.copy(alpha = 0.22f))
      .border(2.dp, Lavender, shape)
      .padding(horizontal = 8.dp, vertical = 10.dp)
  } else {
    Modifier
      .fillMaxWidth()
      .padding(horizontal = 8.dp, vertical = 10.dp)
  }
  Row(
    modifier = rowModifier,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (!titleOnly) {
      SourceIcon(
        name = entry.sourceName,
        iconUrl = entry.sourceIconUrl.ifBlank { null },
        size = 18.dp,
      )
      Spacer(Modifier.width(7.dp))
      MediaTypeGlyph(
        media = entry.mediaType,
        size = 18.dp,
        tint = Lavender,
      )
      Spacer(Modifier.width(10.dp))
      if (remaining != null) {
        Text(
          text = remaining.toString(),
          style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
          color = TextMain,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
        Spacer(Modifier.width(10.dp))
      }
    }
    val titleStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp)
    if (runningTitle) {
      RunningText(
        text = entry.title,
        modifier = Modifier.weight(1f),
        style = titleStyle,
        color = TextMain,
        fontWeight = FontWeight.Medium,
        initialDelayMillis = 900,
        repeatDelayMillis = 1200,
      )
    } else {
      Text(
        text = entry.title,
        modifier = Modifier.weight(1f),
        style = titleStyle,
        color = TextMain,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (!titleOnly) {
      Spacer(Modifier.width(10.dp))
      if (fraction != null) {
        Text(
          text = fraction,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
          color = TextMuted,
          maxLines = 1,
        )
      } else {
        Text(
          text = "No tracker",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
          color = TextMuted,
          maxLines = 1,
        )
      }
    }
  }
}
