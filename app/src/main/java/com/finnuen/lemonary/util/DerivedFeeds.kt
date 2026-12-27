package com.finnuen.lemonary.util

/** Decides when a Library label change counts as an advance worth an update/history row. */
object DerivedFeeds {
  fun isAdvance(oldSubtitle: String, newSubtitle: String): Boolean {
    val old = ChapterText.progressCurrent(oldSubtitle) ?: return false
    val new = ChapterText.progressCurrent(newSubtitle) ?: return false
    return new > old
  }
}
