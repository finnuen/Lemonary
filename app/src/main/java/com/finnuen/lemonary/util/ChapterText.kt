package com.finnuen.lemonary.util

import kotlin.math.ceil

/**
 * Helpers for progress labels shown under covers and in list rows.
 *
 * Sites write "Ch. 1 / 176", "Ep. 5 / 12", "Last chapter: 18.1" or the full
 * words; Lemonary displays "Chapter" for manga sources and "Episode" for anime
 * sources, and reads the progress pair when the label contains one.
 */
object ChapterText {
  private const val LABEL = """(?:(?:last|latest|current|new)\s+)?(?:chapter|ch\.?|episode|eps?\.?)"""
  private val progressToken = Regex("""(?i)\b(?:chapters?|ch|episodes?|eps?|ep)\.?\s*(?=\d)""")
  private val labelPrefix = Regex("""(?i)^(?:(?:last|latest|current|new)\s+)?(?:chapter|ch\.?|episode|eps?\.?)\s*:?\s*""")
  private val progress = Regex(
    """(?i)\b$LABEL\s*:?\s*(\d+(?:\.\d+)?)\s*(?:/|of)\s*(\d+(?:\.\d+)?)\b""",
  )
  private val singleProgress = Regex("""(?i)\b$LABEL\s*:?\s*(\d+(?:\.\d+)?)""")
  private val spaces = Regex("""[ \t]+""")

  /** Rewrites chapter/episode labels for the source's media type. */
  fun formatProgress(text: String, isAnime: Boolean): String {
    if (text.isBlank()) return text
    val word = if (isAnime) "Episode" else "Chapter"
    val pair = progress.find(text)
    if (pair != null) {
      val replaced = labelPrefix.replaceFirst(pair.value, "$word ")
      return text.replaceRange(pair.range, replaced)
    }
    val single = singleProgress.find(text)
    if (single != null) {
      val replaced = labelPrefix.replaceFirst(single.value, "$word ")
      return text.replaceRange(single.range, replaced)
    }
    return progressToken.replace(text, "$word ").replace(spaces, " ").trim()
  }

  /** Manga default; kept for callers that do not know a source type. */
  fun expandLabels(text: String): String = formatProgress(text, isAnime = false)

  /** True when [text] carries both a current position and a total. */
  fun hasProgress(text: String): Boolean = progress.containsMatchIn(text)

  /**
   * The current chapter/episode number in a label, with or without a total:
   * "Chapter 12", "Ch. 3 / 86", "EP 2/12" and "Last chapter: 18.1" all return
   * their current number. Plain totals such as "12" return null, so a bare
   * watchlist count never looks like progress.
   */
  fun progressCurrent(text: String): Double? {
    progress.find(text)?.let { match ->
      return match.groupValues[1].toDoubleOrNull()
    }
    singleProgress.find(text)?.let { match ->
      return match.groupValues[1].toDoubleOrNull()
    }
    return null
  }

  fun isFinished(text: String): Boolean {
    val match = progress.find(text) ?: return false
    val current = match.groupValues[1].toDoubleOrNull() ?: return false
    val total = match.groupValues[2].toDoubleOrNull() ?: return false
    return total > 0.0 && current >= total
  }

  /**
   * "Chapter 1 / 176" or "Episode 5 / 12" -> the number left. Returns null when
   * the label does not carry both the current position and the total, or when
   * nothing is left.
   */
  fun remaining(text: String): Int? {
    val match = progress.find(text) ?: return null
    val current = match.groupValues[1].toDoubleOrNull() ?: return null
    val total = match.groupValues[2].toDoubleOrNull() ?: return null
    if (total <= 0.0) return null
    val left = ceil(total - current).toInt()
    return if (left > 0) left else null
  }
}
