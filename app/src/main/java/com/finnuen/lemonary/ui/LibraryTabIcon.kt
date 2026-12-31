package com.finnuen.lemonary.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Library tab icon: four thin-outline book spines, the last one leaning, drawn
 * to match the app's rounded-stroke glyph style.
 */
val LibraryTabIcon: ImageVector by lazy {
  ImageVector.Builder(
    name = "LibraryTabIcon",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
  ).apply {
    fun spine(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, x4: Float, y4: Float) {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.45f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(x1, y1)
        lineTo(x2, y2)
        lineTo(x3, y3)
        lineTo(x4, y4)
        close()
      }
    }
    // Three upright spines with slightly different heights.
    spine(2.6f, 3.2f, 5.6f, 3.2f, 5.6f, 20.4f, 2.6f, 20.4f)
    spine(6.7f, 2.7f, 9.7f, 2.7f, 9.7f, 20.4f, 6.7f, 20.4f)
    spine(10.8f, 3.5f, 13.8f, 3.5f, 13.8f, 20.4f, 10.8f, 20.4f)
    // Fourth spine leaning to the right.
    spine(16.5f, 4.1f, 20.2f, 5.2f, 18.5f, 20.4f, 14.8f, 19.3f)

    // Small spine bands near the top and bottom.
    fun band(x1: Float, y1: Float, x2: Float, y2: Float) {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.1f,
        strokeLineCap = StrokeCap.Round,
      ) {
        moveTo(x1, y1)
        lineTo(x2, y2)
      }
    }
    band(2.6f, 6.0f, 5.6f, 6.0f)
    band(2.6f, 17.6f, 5.6f, 17.6f)
    band(6.7f, 5.5f, 9.7f, 5.5f)
    band(6.7f, 17.6f, 9.7f, 17.6f)
    band(10.8f, 6.2f, 13.8f, 6.2f)
    band(10.8f, 17.6f, 13.8f, 17.6f)
    band(15.1f, 6.9f, 19.7f, 8.4f)
    band(14.9f, 16.9f, 18.8f, 18.1f)
  }.build()
}
