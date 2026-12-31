package com.finnuen.lemonary.data

import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Finds copies of the same series across different sources. This only groups
 * presentation: entries stay untouched in storage and on the sites.
 *
 * Matching is deliberately conservative. A missed duplicate is a cosmetic
 * annoyance; a wrong group hides a distinct series behind another one's cover.
 */
object DuplicateGrouper {
  private val bracketContent = Regex("""[\(\[\{【（].*?[\)\]\}】）]""")
  private val nonWord = Regex("""[^\p{L}\p{N}]+""")
  private val multiSpace = Regex("""\s+""")
  private val diacriticMarks = Regex("""\p{M}+""")
  private val progressPrefix = Regex(
    """^\s*(?:(?:last|latest|current|new|read|reading)\s+)?(?:chapter|ch\.?|episode|ep\.?|volume|vol\.?|progress)\s*[:#-]?\s*(?:\d+(?:\.\d+)?|n\s*/\s*a|na|unknown|\?+)?\s*[-–—:|]\s*""",
    RegexOption.IGNORE_CASE,
  )

  fun normalize(title: String): String {
    val folded = Normalizer.normalize(title, Normalizer.Form.NFD).replace(diacriticMarks, "")
    val basic = folded.lowercase(Locale.ROOT)
      .replace("&", " and ")
      .replace("’", "")
      .replace("'", "")
      .replace(nonWord, " ")
      .replace(multiSpace, " ")
      .trim()
    return basic.removePrefix("the ").trim()
  }

  /** Drops a leading card label such as "Chapter N/A - " or "Ch. 12: ". */
  fun stripProgressPrefix(title: String): String {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return ""
    val stripped = progressPrefix.replaceFirst(trimmed, "").trim()
    return if (stripped.length >= 2) stripped else trimmed
  }

  /** Normalized title with any progress-card prefix removed. */
  fun titleKey(title: String): String {
    val core = normalize(stripProgressPrefix(title))
    return core.ifEmpty { normalize(title) }
  }

  fun baseTitle(title: String): String = normalize(bracketContent.replace(title, " "))

  fun baseKey(title: String): String = baseTitle(stripProgressPrefix(title))

  /** Title-only compatibility, allowing progress-prefixed and bracket variants. */
  fun titlesMatch(a: String, b: String): Boolean {
    val na = normalize(a)
    val nb = normalize(b)
    if (na.isEmpty() || nb.isEmpty()) return false
    if (na == nb && na.length >= 2) return true
    val ka = titleKey(a)
    val kb = titleKey(b)
    if (ka.isNotEmpty() && ka == kb && ka.length >= 2) return true
    val ba = baseKey(a)
    val bb = baseKey(b)
    if (ba.isNotEmpty() && ba == bb && ba.length >= 3) return true
    return similarity(ka, kb) >= 0.86
  }

  fun entryKey(item: LibraryItem): String =
    "${item.sourceId}:${item.itemKey.ifBlank { normalize(item.title) }}"

  fun pairKey(a: LibraryItem, b: LibraryItem): String {
    val x = entryKey(a)
    val y = entryKey(b)
    return if (x <= y) "$x|$y" else "$y|$x"
  }

  fun looksSame(a: LibraryItem, b: LibraryItem): Boolean {
    if (a.sourceId == b.sourceId) return false
    // Different media categories (Manga, Anime, Novel) never represent the same item,
    // even when the title is identical (Chapter 1 / 176 is not Episode 1 / 176).
    if (a.mediaType != b.mediaType) return false
    return looksSameNormalized(titleKey(a.title), baseKey(a.title), titleKey(b.title), baseKey(b.title))
  }

  private fun looksSameNormalized(na: String, ba: String, nb: String, bb: String): Boolean {
    if (na.isEmpty() || nb.isEmpty()) return false
    if (na == nb && na.length >= 2) return true
    if (ba.isNotEmpty() && ba == bb && ba.length >= 3) return true
    return similarity(na, nb) >= 0.86
  }

  /** Max of token Jaccard and same-prefix bigram Dice; conservative on sequels. */
  fun similarity(a: String, b: String): Double {
    if (a == b) return 1.0
    if (a.length < 4 || b.length < 4) return 0.0
    val ta = a.split(' ').filter { it.isNotEmpty() }
    val tb = b.split(' ').filter { it.isNotEmpty() }
    val numbersA = ta.filter { token -> token.any { it.isDigit() } }.toSet()
    val numbersB = tb.filter { token -> token.any { it.isDigit() } }.toSet()
    if (numbersA != numbersB) return 0.0
    val sa = ta.toSet()
    val sb = tb.toSet()
    val inter = sa.count { it in sb }
    val union = sa.size + sb.size - inter
    val jaccard = if (union == 0) 0.0 else inter.toDouble() / union
    val ca = a.filterNot { it == ' ' }
    val cb = b.filterNot { it == ' ' }
    val lenDiff = kotlin.math.abs(ca.length - cb.length)
    val bigramScore = if (lenDiff <= 8) {
      val dice = diceBigrams(ca, cb)
      if (dice >= 0.93) dice else 0.0
    } else {
      0.0
    }
    return max(jaccard, bigramScore)
  }

  private fun diceBigrams(a: String, b: String): Double {
    if (a.length < 2 || b.length < 2) return 0.0
    val ga = HashMap<String, Int>()
    for (i in 0 until a.length - 1) {
      val g = a.substring(i, i + 2)
      ga[g] = (ga[g] ?: 0) + 1
    }
    val gb = HashMap<String, Int>()
    for (i in 0 until b.length - 1) {
      val g = b.substring(i, i + 2)
      gb[g] = (gb[g] ?: 0) + 1
    }
    var overlap = 0
    for ((g, count) in ga) {
      val other = gb[g] ?: 0
      overlap += min(count, other)
    }
    val total = (a.length - 1) + (b.length - 1)
    return if (total == 0) 0.0 else 2.0 * overlap / total
  }

  /**
   * Groups [entries] when [enabled]. Every group holds at most one entry from
   * any single source. Pairs recorded in [ignoredPairs] are never joined.
   */
  fun group(
    entries: List<LibraryItem>,
    ignoredPairs: Set<String> = emptySet(),
    enabled: Boolean = true,
  ): List<SeriesGroup> {
    if (entries.isEmpty()) return emptyList()
    val byId = entries.withIndex().associate { (index, item) -> index to item }
    val parent = IntArray(entries.size) { it }
    val members = Array(entries.size) { mutableListOf(it) }

    fun find(x: Int): Int {
      var i = x
      while (parent[i] != i) {
        parent[i] = parent[parent[i]]
        i = parent[i]
      }
      return i
    }

    if (enabled) {
      data class Pair(val a: Int, val b: Int, val score: Double)
      val normalized = Array(entries.size) { titleKey(entries[it].title) }
      val baseTitles = Array(entries.size) { baseKey(entries[it].title) }
      val entryKeys = Array(entries.size) { entryKey(entries[it]) }
      val pairs = mutableListOf<Pair>()
      for (i in entries.indices) {
        val a = entries[i]
        val na = normalized[i]
        val ba = baseTitles[i]
        for (j in i + 1 until entries.size) {
          val b = entries[j]
          if (a.sourceId == b.sourceId) continue
          if (a.mediaType != b.mediaType) continue
          val key = if (entryKeys[i] <= entryKeys[j]) "${entryKeys[i]}|${entryKeys[j]}" else "${entryKeys[j]}|${entryKeys[i]}"
          if (key in ignoredPairs) continue
          if (!looksSameNormalized(na, ba, normalized[j], baseTitles[j])) continue
          val score = when {
            na == normalized[j] -> 2.0
            ba == baseTitles[j] -> 1.5
            else -> similarity(na, normalized[j])
          }
          pairs += Pair(i, j, score)
        }
      }
      pairs.sortWith(compareByDescending<Pair> { it.score }.thenBy { it.a }.thenBy { it.b })

      for (p in pairs) {
        val ra = find(p.a)
        val rb = find(p.b)
        if (ra == rb) continue
        val ma = members[ra]
        val mb = members[rb]
        // One card must never hold two entries from the same source.
        val sourcesA = ma.mapTo(HashSet()) { entries[it].sourceId }
        if (mb.any { entries[it].sourceId in sourcesA }) continue
        // Any ignored pair between the two clusters keeps them apart.
        val blocked = ma.any { x ->
          mb.any { y -> pairKey(entries[x], entries[y]) in ignoredPairs }
        }
        if (blocked) continue
        parent[rb] = ra
        ma += mb
        members[rb] = mutableListOf()
      }
    }

    val groups = mutableListOf<SeriesGroup>()
    for (i in entries.indices) {
      if (find(i) != i) continue
      val list = members[i].map { entries[it] }
        .sortedWith(compareByDescending<LibraryItem> { it.sourcePinned }.thenBy { it.sourceName.lowercase(Locale.ROOT) }.thenBy { it.id })
      groups += SeriesGroup("g${list.minOf { it.id }}", list)
    }
    val normalizedTitleById = entries.indices.associate { entries[it].id to titleKey(entries[it].title) }
    return groups.sortedWith(
      compareBy<SeriesGroup> { normalizedTitleById[it.primary.id] ?: titleKey(it.primary.title) }
        .thenBy { it.primary.id },
    )
  }
}
