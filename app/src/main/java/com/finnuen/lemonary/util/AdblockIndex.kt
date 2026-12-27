package com.finnuen.lemonary.util

import java.util.Locale

/**
 * Aho-Corasick index over the longest literal token of each URL rule.
 * A URL request scans its lowercased text once and only tests rules whose
 * token actually occurs in it, instead of walking every compiled rule.
 * Immutable after construction, so concurrent WebView request threads can
 * share it safely.
 */
internal class TokenRuleIndex(rules: List<UrlRule>) {
  private val alwaysRules: List<UrlRule>
  private val tokenRules: Array<List<UrlRule>>
  private val edgeStart: IntArray
  private val edgeChar: CharArray
  private val edgeTo: IntArray
  private val fail: IntArray
  private val outLink: IntArray
  private val terminal: IntArray

  init {
    val byToken = LinkedHashMap<String, MutableList<UrlRule>>()
    val always = ArrayList<UrlRule>()
    for (rule in rules) {
      val token = rule.token
      if (token.isEmpty()) always.add(rule) else byToken.getOrPut(token) { ArrayList() }.add(rule)
    }
    alwaysRules = always
    val tokens = byToken.keys.toList()
    tokenRules = Array(tokens.size) { byToken.getValue(tokens[it]) }
    if (tokens.isEmpty()) {
      edgeStart = IntArray(1)
      edgeChar = CharArray(0)
      edgeTo = IntArray(0)
      fail = IntArray(1)
      outLink = IntArray(1)
      terminal = IntArray(1) { -1 }
    } else {
      val trans = HashMap<Long, Int>(tokens.size * 4)
      val term = ArrayList<Int>()
      term.add(-1)
      val parent = ArrayList<Int>()
      parent.add(-1)
      val parentChar = ArrayList<Char>()
      parentChar.add('\u0000')
      val depth = ArrayList<Int>()
      depth.add(0)
      var maxDepth = 0

      for ((tokenId, token) in tokens.withIndex()) {
        var node = 0
        for (ch in token) {
          val key = keyOf(node, ch)
          var next = trans[key]
          if (next == null) {
            next = term.size
            trans[key] = next
            term.add(-1)
            parent.add(node)
            parentChar.add(ch)
            val d = depth[node] + 1
            depth.add(d)
            if (d > maxDepth) maxDepth = d
          }
          node = next
        }
        term[node] = tokenId
      }

      val n = term.size
      val failArr = IntArray(n)
      val outArr = IntArray(n)
      val buckets = Array(maxDepth + 1) { ArrayList<Int>() }
      for (i in 1 until n) buckets[depth[i]].add(i)
      for (d in 1..maxDepth) {
        for (v in buckets[d]) {
          val c = parentChar[v]
          var f = failArr[parent[v]]
          var target = trans[keyOf(f, c)]
          while (target == null && f != 0) {
            f = failArr[f]
            target = trans[keyOf(f, c)]
          }
          val failTo = if (target != null && target != v) target else 0
          failArr[v] = failTo
          outArr[v] = when {
            failTo == 0 -> 0
            term[failTo] >= 0 -> failTo
            else -> outArr[failTo]
          }
        }
      }

      // Convert the temporary hash transitions to sorted per-node edge slices.
      // Scanning then does primitive binary search with no boxing, and the
      // HashMap is freed once loading finishes.
      val start = IntArray(n + 1)
      for (v in 1 until n) start[parent[v] + 1]++
      for (i in 1..n) start[i] += start[i - 1]
      val cursor = start.copyOf(n)
      val chars = CharArray(n - 1)
      val targets = IntArray(n - 1)
      for (v in 1 until n) {
        val p = parent[v]
        val pos = cursor[p]++
        chars[pos] = parentChar[v]
        targets[pos] = v
      }
      for (node in 0 until n) {
        val l = start[node]
        val r = start[node + 1] - 1
        if (l < r) {
          for (i in l + 1..r) {
            val c = chars[i]
            val t = targets[i]
            var j = i - 1
            while (j >= l && chars[j] > c) {
              chars[j + 1] = chars[j]
              targets[j + 1] = targets[j]
              j--
            }
            chars[j + 1] = c
            targets[j + 1] = t
          }
        }
      }
      edgeStart = start
      edgeChar = chars
      edgeTo = targets
      fail = failArr
      outLink = outArr
      terminal = term.toIntArray()
    }
  }

  /** True as soon as any rule whose token occurs in [lowerUrl] satisfies [predicate]. */
  fun anyMatch(lowerUrl: String, predicate: (UrlRule) -> Boolean): Boolean {
    for (i in alwaysRules.indices) if (predicate(alwaysRules[i])) return true
    if (tokenRules.isEmpty() || lowerUrl.isEmpty()) return false
    var seen: HashSet<Int>? = null
    var state = 0
    for (i in lowerUrl.indices) {
      val c = lowerUrl[i]
      var next = transition(state, c)
      while (next < 0 && state != 0) {
        state = fail[state]
        next = transition(state, c)
      }
      state = if (next >= 0) next else 0
      if (terminal[state] >= 0 || outLink[state] != 0) {
        var v = state
        while (v != 0) {
          val tokenId = terminal[v]
          if (tokenId >= 0) {
            val set = seen ?: HashSet<Int>().also { seen = it }
            if (set.add(tokenId)) {
              val group = tokenRules[tokenId]
              for (k in group.indices) if (predicate(group[k])) return true
            }
          }
          v = outLink[v]
        }
      }
    }
    return false
  }

  private fun transition(node: Int, c: Char): Int {
    var lo = edgeStart[node]
    var hi = edgeStart[node + 1] - 1
    while (lo <= hi) {
      val mid = (lo + hi) ushr 1
      val mc = edgeChar[mid]
      if (mc == c) return edgeTo[mid]
      if (mc < c) lo = mid + 1 else hi = mid - 1
    }
    return -1
  }

  private fun keyOf(node: Int, ch: Char): Long = (node.toLong() shl 16) or ch.code.toLong()
}

/** Index for regex rules: generic rules plus rules keyed by included page domain. */
internal class RegexRuleIndex(rules: List<RegexRule>) {
  private val genericRules: List<RegexRule>
  private val includeMap: Map<String, List<RegexRule>>

  init {
    val generic = ArrayList<RegexRule>()
    val byDomain = HashMap<String, MutableList<RegexRule>>()
    for (rule in rules) {
      if (rule.includeDomains.isEmpty()) {
        generic.add(rule)
      } else {
        for (domain in rule.includeDomains) {
          val key = normalizeDomain(domain)
          if (key.isNotEmpty()) byDomain.getOrPut(key) { ArrayList() }.add(rule)
        }
      }
    }
    genericRules = generic
    includeMap = byDomain
  }

  fun anyMatch(host: String?, predicate: (RegexRule) -> Boolean): Boolean {
    for (i in genericRules.indices) if (predicate(genericRules[i])) return true
    if (host == null || includeMap.isEmpty()) return false
    val h = host.lowercase(Locale.ROOT).removePrefix("www.").trimEnd('.')
    var seen: HashSet<RegexRule>? = null
    var cur = h
    while (cur.isNotEmpty()) {
      val list = includeMap[cur]
      if (list != null) {
        for (i in list.indices) {
          val rule = list[i]
          val set = seen ?: HashSet<RegexRule>().also { seen = it }
          if (set.add(rule) && predicate(rule)) return true
        }
      }
      val dot = cur.indexOf('.')
      if (dot < 0) break
      cur = cur.substring(dot + 1)
    }
    return false
  }

  private fun normalizeDomain(domain: String): String =
    domain.lowercase(Locale.ROOT).removePrefix("www.").trimEnd('.')
}

/**
 * Domain-indexed cosmetic rules and exceptions. Generic rules stay in two
 * pre-split lists; domain-scoped rules are looked up by walking the page
 * host's suffixes instead of filtering all ~25k rules on every page.
 */
internal class CosmeticIndex(
  rules: List<CosmeticRule>,
  exceptions: List<CosmeticRule>,
) {
  private val rulePartition = Partition(rules)
  private val exceptionPartition = Partition(exceptions)

  fun exceptionSelectors(host: String?): Set<String> {
    val out = HashSet<String>()
    exceptionPartition.matching(host, genericHide = false) { out.add(it.selector) }
    return out
  }

  fun rules(host: String?, genericHide: Boolean, exceptions: Set<String>): List<CosmeticRule> {
    val out = ArrayList<CosmeticRule>()
    rulePartition.matching(host, genericHide) {
      if (it.selector !in exceptions) out.add(it)
    }
    return out
  }

  fun selectors(host: String?, genericHide: Boolean, exceptions: Set<String>): List<String> =
    rules(host, genericHide, exceptions).map { it.selector }

  private class Partition(rules: List<CosmeticRule>) {
    private val pureGeneric: List<CosmeticRule>
    private val genericWithExclude: List<CosmeticRule>
    private val includeMap: Map<String, List<CosmeticRule>>

    init {
      val pure = ArrayList<CosmeticRule>()
      val excluded = ArrayList<CosmeticRule>()
      val byDomain = HashMap<String, MutableList<CosmeticRule>>()
      for (rule in rules) {
        if (rule.includeDomains.isEmpty()) {
          if (rule.excludeDomains.isEmpty()) pure.add(rule) else excluded.add(rule)
        } else {
          for (domain in rule.includeDomains) {
            val key = normalizeDomain(domain)
            if (key.isNotEmpty()) byDomain.getOrPut(key) { ArrayList() }.add(rule)
          }
        }
      }
      pureGeneric = pure
      genericWithExclude = excluded
      includeMap = byDomain
    }

    fun matching(host: String?, genericHide: Boolean, onRule: (CosmeticRule) -> Unit) {
      if (host == null) {
        if (!genericHide) {
          for (i in pureGeneric.indices) onRule(pureGeneric[i])
        }
        // domainListMatches(null, include = empty, exclude = any) is true.
        for (i in genericWithExclude.indices) onRule(genericWithExclude[i])
        return
      }
      val h = host.lowercase(Locale.ROOT).removePrefix("www.").trimEnd('.')
      if (!genericHide) {
        for (i in pureGeneric.indices) onRule(pureGeneric[i])
      }
      for (i in genericWithExclude.indices) {
        val rule = genericWithExclude[i]
        if (rule.excludeDomains.none { AdblockMatcher.domainMatches(h, it) }) onRule(rule)
      }
      if (includeMap.isEmpty()) return
      val seen = HashSet<CosmeticRule>()
      var cur = h
      while (cur.isNotEmpty()) {
        val list = includeMap[cur]
        if (list != null) {
          for (i in list.indices) {
            val rule = list[i]
            if (seen.add(rule) && rule.excludeDomains.none { AdblockMatcher.domainMatches(h, it) }) {
              onRule(rule)
            }
          }
        }
        val dot = cur.indexOf('.')
        if (dot < 0) break
        cur = cur.substring(dot + 1)
      }
    }

    private fun normalizeDomain(domain: String): String =
      domain.lowercase(Locale.ROOT).removePrefix("www.").trimEnd('.')
  }
}
