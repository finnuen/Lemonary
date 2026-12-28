package com.finnuen.lemonary.util

enum class CoverIndicator {
  /** A current/total pair with a reliable remaining count (including 0). */
  REMAINING,
  /** No reliable total (or no recognizable progress); show the site + No tracker. */
  NO_TRACKER,
  NONE,
}

/** Chooses which top-left indicator a Library cover shows from its subtitle. */
object LibraryBadge {
  fun indicator(subtitle: String): CoverIndicator {
    if (ChapterText.remainingIncludingZero(subtitle) != null) return CoverIndicator.REMAINING
    // The cover badge always shows at least the site icon + No tracker when a
    // chapter count cannot be computed.
    return CoverIndicator.NO_TRACKER
  }
}
