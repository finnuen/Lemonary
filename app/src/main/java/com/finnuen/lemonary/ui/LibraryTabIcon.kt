package com.finnuen.lemonary.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Library tab icon: three upright book spines and one leaning spine, drawn as
 * a clean rounded outline that stays legible at 23dp.
 */
val LibraryTabIcon: ImageVector by lazy {
  ImageVector.Builder(
    name = "LibraryTabIcon",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
  ).apply {
    fun outline(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
      path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.6f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block,
      )
    }
    // Three upright books: clean rectangles, no inner clutter.
    outline {
      moveTo(2.5f, 4.0f)
      lineTo(5.9f, 4.0f)
      lineTo(5.9f, 20.0f)
      lineTo(2.5f, 20.0f)
      close()
    }
    outline {
      moveTo(6.9f, 3.0f)
      lineTo(10.3f, 3.0f)
      lineTo(10.3f, 20.0f)
      lineTo(6.9f, 20.0f)
      close()
    }
    outline {
      moveTo(11.3f, 4.6f)
      lineTo(14.7f, 4.6f)
      lineTo(14.7f, 20.0f)
      lineTo(11.3f, 20.0f)
      close()
    }
    // Fourth book leaning right.
    outline {
      moveTo(16.9f, 4.9f)
      lineTo(20.6f, 5.8f)
      lineTo(18.9f, 20.0f)
      lineTo(15.2f, 19.1f)
      close()
    }
  }.build()
}
