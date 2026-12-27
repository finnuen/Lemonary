package com.finnuen.lemonary.util

enum class CoverIndicator {
  /** A current/total pair with chapters or episodes left. */
  REMAINING,
  /** Progress exists but no reliable total (no tracker). */
  NO_TRACKER,
  NONE,
}

/** Chooses which top-left indicator a Library cover shows from its subtitle. */
object LibraryBadge {
  fun indicator(subtitle: String): CoverIndicator {
    if (ChapterText.remaining(subtitle) != null) return CoverIndicator.REMAINING
    if (ChapterText.isFinished(subtitle)) return CoverIndicator.NONE
    // Any recognized chapter/episode progress that cannot produce a reliable
    // remaining count falls back to No tracker instead of a guessed number.
    if (ChapterText.hasProgress(subtitle) || ChapterText.progressCurrent(subtitle) != null) {
      return CoverIndicator.NO_TRACKER
    }
    return CoverIndicator.NONE
  }
}
