package com.finnuen.lemonary.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finnuen.lemonary.data.MediaType
import com.finnuen.lemonary.ui.theme.Lavender

/**
 * Theme-drawn media category glyph: a thin rounded-square outline with a
 * play triangle (Anime), picture (Manga) or text lines (Novel) inside.
 */
@Composable
fun MediaTypeGlyph(
  media: MediaType,
  modifier: Modifier = Modifier,
  size: Dp = 16.dp,
  tint: Color = Lavender,
) {
  Canvas(
    modifier
      .size(size)
      .semantics { contentDescription = media.label },
  ) {
    val s = this.size.minDimension
    val stroke = (s * 0.085f).coerceAtLeast(1f)
    val inset = stroke / 2f + s * 0.035f
    val corner = s * 0.23f
    val outline = Rect(Offset(inset, inset), Size(s - inset * 2f, s - inset * 2f))
    drawRoundRect(
      color = tint,
      topLeft = outline.topLeft,
      size = outline.size,
      cornerRadius = CornerRadius(corner, corner),
      style = Stroke(width = stroke),
    )
    when (media) {
      MediaType.ANIME -> {
        val cx = s * 0.53f
        val cy = s * 0.50f
        val r = s * 0.17f
        val path = Path().apply {
          moveTo(cx - r * 0.72f, cy - r)
          lineTo(cx + r * 0.92f, cy)
          lineTo(cx - r * 0.72f, cy + r)
          close()
        }
        drawPath(
          path = path,
          color = tint,
          style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
      }
      MediaType.MANGA -> {
        drawCircle(
          color = tint,
          radius = s * 0.074f,
          center = Offset(s * 0.35f, s * 0.34f),
          style = Stroke(width = stroke),
        )
        val path = Path().apply {
          moveTo(s * 0.20f, s * 0.75f)
          lineTo(s * 0.43f, s * 0.47f)
          lineTo(s * 0.57f, s * 0.63f)
          lineTo(s * 0.68f, s * 0.53f)
          lineTo(s * 0.83f, s * 0.75f)
        }
        drawPath(
          path = path,
          color = tint,
          style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
      }
      MediaType.NOVEL -> {
        // Three rows with equal spacing: an indented paragraph row, then two
        // matching full rows beneath it.
        val rows = listOf(
          Triple(0.34f, 0.36f, 0.73f),
          Triple(0.49f, 0.25f, 0.73f),
          Triple(0.64f, 0.25f, 0.73f),
        )
        for ((y, start, end) in rows) {
          drawLine(
            color = tint,
            start = Offset(s * start, s * y),
            end = Offset(s * end, s * y),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
          )
        }
      }
    }
  }
}
