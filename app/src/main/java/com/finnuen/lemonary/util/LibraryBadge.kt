package com.finnuen.lemonary.util

enum class CoverIndicator {
  /** A current/total pair with chapters or episodes left. */
  REMAINING,
  /** A single latest-chapter label without a total (no tracker). */
  NO_TRACKER,
  NONE,
}

/** Chooses which top-left indicator a Library cover shows from its subtitle. */
object LibraryBadge {
  fun indicator(subtitle: String): CoverIndicator {
    if (ChapterText.remaining(subtitle) != null) return CoverIndicator.REMAINING
    if (!ChapterText.hasProgress(subtitle) && ChapterText.progressCurrent(subtitle) != null) {
      return CoverIndicator.NO_TRACKER
    }
    return CoverIndicator.NONE
  }
}
