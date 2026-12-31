package com.finnuen.lemonary.util

import kotlin.math.ceil

/**
 * Helpers for progress labels shown under covers and in list rows.
 *
 * Sites write "Ch. 1 / 176", "Ep. 5 / 12", "12 / 176", "12 of 176",
 * "Last chapter: 18.1" or the full words; Lemonary displays "Chapter" for
 * manga sources and "Episode" for anime sources, and reads the progress pair
 * when the label contains one.
 */
object ChapterText {
  private const val LABEL = """(?:(?:last|latest|current|new)\s+)?(?:chapter|ch\.?|episode|eps?\.?|ep\.?)"""
  private val progressToken = Regex("""(?i)\b(?:chapters?|ch|episodes?|eps?|ep)\.?\s*(?=\d)""")
  private val progressWordPrefix = Regex("""(?i)^\s*(?:reading\s+)?progress\b\s*[:\-–—]?\s*""")
  private val labelPrefix = Regex("""(?i)^(?:(?:last|latest|current|new)\s+)?(?:chapter|ch\.?|episode|eps?\.?|ep\.?)\s*:?\s*""")
  private val labeledProgress = Regex(
    """(?i)\b$LABEL\s*:?\s*(\d+(?:\.\d+)?)\s*(?:/|of|out\s+of)\s*(\d+(?:\.\d+)?)\b""",
  )
  private val bareProgress = Regex(
    """(?i)(?<![\d.])(\d+(?:\.\d+)?)\s*(?:/|of|out\s+of)\s*(\d+(?:\.\d+)?)(?![\d.])""",
  )
  private val singleProgress = Regex("""(?i)\b$LABEL\s*:?\s*(\d+(?:\.\d+)?)""")
  private val ratingHint = Regex("""(?i)(?:rating|rated|score|stars?|[★⭐])""")
  private val spaces = Regex("""[ \t]+""")

  private data class Pair(val current: Double, val total: Double)

  /** Parses a current/total pair, preferring an explicit chapter/episode label. */
  private fun pair(text: String): Pair? {
    labeledProgress.find(text)?.let { match ->
      val current = match.groupValues[1].toDoubleOrNull() ?: return null
      val total = match.groupValues[2].toDoubleOrNull() ?: return null
      if (total <= 0.0) return null
      return Pair(current, total)
    }
    if (ratingHint.containsMatchIn(text)) return null
    val match = bareProgress.find(text) ?: return null
    val current = match.groupValues[1].toDoubleOrNull() ?: return null
    val total = match.groupValues[2].toDoubleOrNull() ?: return null
    // A bare pair is only progress when it is plausible: total positive and
    // the current position does not exceed it (rejects "24/7"-style text).
    if (total <= 0.0 || current > total) return null
    return Pair(current, total)
  }

  /** Rewrites chapter/episode labels for the source's media type. */
  fun formatProgress(text: String, isAnime: Boolean): String {
    if (text.isBlank()) return text
    val cleaned = progressWordPrefix.replaceFirst(text, "").trim()
    if (cleaned.isBlank()) return cleaned
    val word = if (isAnime) "Episode" else "Chapter"
    val labeled = labeledProgress.find(cleaned)
    if (labeled != null) {
      val replaced = labelPrefix.replaceFirst(labeled.value, "$word ")
      return cleaned.replaceRange(labeled.range, replaced)
    }
    if (!ratingHint.containsMatchIn(cleaned)) {
      val bare = bareProgress.find(cleaned)
      if (bare != null) {
        val current = bare.groupValues[1].toDoubleOrNull()
        val total = bare.groupValues[2].toDoubleOrNull()
        if (current != null && total != null && total > 0.0 && current <= total) {
          val replacement = "$word ${bare.groupValues[1]} / ${bare.groupValues[2]}"
          return cleaned.replaceRange(bare.range, replacement)
        }
      }
    }
    val single = singleProgress.find(cleaned)
    if (single != null) {
      val replaced = labelPrefix.replaceFirst(single.value, "$word ")
      return cleaned.replaceRange(single.range, replaced)
    }
    return progressToken.replace(cleaned, "$word ").replace(spaces, " ").trim()
  }

  private fun formatNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

  /** "Chapter 3 / 5" or "Progress: Ch. 3/5" -> "3/5"; null when there is no pair. */
  fun progressFraction(text: String): String? {
    val match = pair(text) ?: return null
    return "${formatNumber(match.current)}/${formatNumber(match.total)}"
  }

  /** Manga default; kept for callers that do not know a source type. */
  fun expandLabels(text: String): String = formatProgress(text, isAnime = false)

  /** True when [text] carries both a current position and a total. */
  fun hasProgress(text: String): Boolean = pair(text) != null

  /**
   * The current chapter/episode number in a label, with or without a total:
   * "Chapter 12", "Ch. 3 / 86", "EP 2/12", "12 / 176" and
   * "Last chapter: 18.1" all return their current number. Plain totals such as
   * "12" return null, so a bare watchlist count never looks like progress.
   */
  fun progressCurrent(text: String): Double? {
    pair(text)?.let { return it.current }
    singleProgress.find(text)?.let { match ->
      return match.groupValues[1].toDoubleOrNull()
    }
    return null
  }

  fun isFinished(text: String): Boolean {
    val match = pair(text) ?: return false
    return match.total > 0.0 && match.current >= match.total
  }

  /**
   * "Chapter 1 / 176", "Episode 5 / 12" or "12 / 176" -> the number left.
   * Returns null when the label does not carry both the current position and
   * the total, or when nothing is left.
   */
  fun remaining(text: String): Int? {
    val left = remainingIncludingZero(text) ?: return null
    return if (left > 0) left else null
  }

  /**
   * Like [remaining], but returns 0 for a finished current/total pair so the
   * cover badge can still show an accurate count instead of disappearing.
   */
  fun remainingIncludingZero(text: String): Int? {
    val match = pair(text) ?: return null
    if (match.total <= 0.0) return null
    val left = ceil(match.total - match.current).toInt()
    return if (left > 0) left else 0
  }
}
