package com.finnuen.lemonary.util

import java.util.Locale

/**
 * Parses both bundled plain host lists (one hostname per line) and hosts-file
 * format ("0.0.0.0 ads.example.com") from the upstream StevenBlack list.
 * Pure so it can be unit tested without Android.
 */
object BlocklistParser {
  private val ipv4 = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
  private val skipHosts = setOf(
    "localhost",
    "localhost.localdomain",
    "local",
    "broadcasthost",
    "ip6-localhost",
    "ip6-loopback",
    "ip6-localnet",
    "ip6-mcastprefix",
    "ip6-allnodes",
    "ip6-allrouters",
    "ip6-allhosts",
    "0.0.0.0",
  )

  fun parse(lines: Sequence<String>): Set<String> {
    val out = HashSet<String>(120_000)
    parseInto(lines, out)
    return out
  }

  /** Parses into an existing set without allocating a second 100k-host collection. */
  fun parseInto(lines: Sequence<String>, out: MutableSet<String>) {
    for (raw in lines) {
      val line = raw.substringBefore('#').trim()
      if (line.isEmpty() || line.startsWith("!")) continue
      var i = 0
      while (i < line.length && !line[i].isWhitespace()) i++
      val first = line.substring(0, i)
      var j = i
      while (j < line.length && line[j].isWhitespace()) j++
      val candidate = if (j < line.length && (ipv4.matches(first) || first.contains(':'))) {
        var k = j
        while (k < line.length && !line[k].isWhitespace()) k++
        line.substring(j, k)
      } else {
        first
      }
      val host = normalize(candidate) ?: continue
      out.add(host)
    }
  }

  fun normalize(raw: String): String? {
    var host = raw.trim().lowercase(Locale.ROOT).trimEnd('.')
    if (host.startsWith("*.")) host = host.removePrefix("*.")
    if (host.isEmpty() || host in skipHosts) return null
    if (host.length > 253 || host.contains('/') || host.contains(':')) return null
    if (ipv4.matches(host)) return null
    // Manual label validation: same rule as the label regex, without running
    // a Matcher for every label of ~100k hosts during adblock load.
    var labels = 0
    var lastLabelStart = 0
    var i = 0
    val n = host.length
    while (i <= n) {
      var j = i
      while (j < n && host[j] != '.') j++
      val len = j - i
      if (len == 0 || len > 63) return null
      if (!isLabelStart(host[i])) return null
      if (len > 1 && !isLabelStart(host[j - 1])) return null
      for (k in i + 1 until j - 1) {
        val c = host[k]
        if (!(isLabelStart(c) || c == '-')) return null
      }
      labels++
      lastLabelStart = i
      if (j >= n) break
      i = j + 1
    }
    if (labels < 2) return null
    var allDigits = true
    for (k in lastLabelStart until n) {
      if (host[k] !in '0'..'9') {
        allDigits = false
        break
      }
    }
    if (allDigits) return null
    return host
  }

  private fun isLabelStart(c: Char): Boolean = c in 'a'..'z' || c in '0'..'9'
}
