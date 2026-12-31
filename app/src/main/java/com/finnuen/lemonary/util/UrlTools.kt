package com.finnuen.lemonary.util

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

object UrlTools {
  private val trackingParams = setOf(
    "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
    "gclid", "fbclid", "ref", "ref_src",
  )
  private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")
  private val htmlExtensionRegex = Regex("""\.(?:html?|php|aspx?)$""")

  /**
   * Turns text pasted into a URL field into an absolute http(s) URL. A value
   * starting with "/" is resolved against [base]. Returns null when the result
   * is not a usable web URL.
   */
  fun normalizeInput(raw: String, base: String? = null): String? {
    var value = raw.trim()
    if (value.isEmpty()) return null
    if (value.startsWith("//")) value = "https:$value"
    if (value.startsWith("/")) {
      val origin = originOf(base) ?: return null
      value = origin + value
    }
    if (!schemeRegex.containsMatchIn(value)) {
      value = "https://$value"
    }
    return try {
      val uri = URI(value)
      val scheme = uri.scheme?.lowercase()
      if (scheme != "http" && scheme != "https") return null
      if (uri.host.isNullOrBlank()) return null
      uri.toString()
    } catch (_: Exception) {
      null
    }
  }

  fun originOf(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return try {
      val uri = URI(url)
      val scheme = uri.scheme ?: return null
      val host = uri.host ?: return null
      val port = if (uri.port == -1) "" else ":${uri.port}"
      "$scheme://$host$port"
    } catch (_: Exception) {
      null
    }
  }

  /** Stable key form of an item URL: no fragment, no tracking query, no trailing slash. */
  fun canonical(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return ""
    return try {
      val uri = URI(trimmed)
      val keptQuery = uri.rawQuery
        ?.split("&")
        ?.filter { part ->
          val name = part.substringBefore("=").lowercase()
          name.isNotEmpty() && name !in trackingParams
        }
        ?.joinToString("&")
        ?.takeIf { it.isNotEmpty() }
      val path = (uri.rawPath ?: "").trimEnd('/').ifEmpty { "" }
      val port = if (uri.port == -1) "" else ":${uri.port}"
      val query = if (keptQuery != null) "?$keptQuery" else ""
      "${uri.scheme?.lowercase()}://${uri.host?.lowercase()}$port$path$query"
    } catch (_: Exception) {
      trimmed.trimEnd('/')
    }
  }

  /**
   * True when two item links are the same series path: identical, or one path
   * is a prefix of the other after stripping common page extensions (for
   * example "/manga/123.html" and "/manga/123/chapter-5.html"). This is the
   * high-confidence form of [sameSeries], without the shared-token fallback.
   */
  fun sameSeriesStrict(a: String, b: String): Boolean {
    val ca = canonical(a).substringBefore('?').trimEnd('/').lowercase()
    val cb = canonical(b).substringBefore('?').trimEnd('/').lowercase()
    if (ca.isEmpty() || cb.isEmpty()) return false
    if (ca == cb) return true
    fun stem(value: String): String = value.replace(htmlExtensionRegex, "")
    val sa = stem(ca)
    val sb = stem(cb)
    return ca.startsWith("$sb/") || cb.startsWith("$sa/")
  }

  /**
   * True when two item links point at the same series: a path relation, or
   * same host and a shared meaningful path token across reader links
   * (/manga/ID vs /read/ID/chapter).
   */
  fun sameSeries(a: String, b: String): Boolean {
    if (sameSeriesStrict(a, b)) return true
    val ca = canonical(a).substringBefore('?').trimEnd('/').lowercase()
    val cb = canonical(b).substringBefore('?').trimEnd('/').lowercase()
    if (ca.isEmpty() || cb.isEmpty()) return false
    val ua = runCatching { URI(ca) }.getOrNull() ?: return false
    val ub = runCatching { URI(cb) }.getOrNull() ?: return false
    if (!ua.host.equals(ub.host, ignoreCase = true)) return false
    fun tokens(path: String?): Set<String> =
      (path ?: "").split('/')
        .map { it.trim().lowercase(Locale.ROOT) }
        .filter { it.length >= 4 && !seriesRouteToken.matches(it) }
        .toSet()
    val ta = tokens(ua.path)
    val tb = tokens(ub.path)
    return ta.isNotEmpty() && tb.isNotEmpty() && ta.any { it in tb }
  }

  private val seriesRouteToken = Regex(
    """(?:\d{1,4}|(?:chapter|ch|episode|ep|vol|volume|read|reader|manga|comic|title|series|watch|anime|book|novel|webtoon|info|view|show|user|profile|bookmarks?|followed|home|page)(?:[-_].*)?)""",
    RegexOption.IGNORE_CASE,
  )

  /** The host shown under a source name, with a leading www. removed. */
  fun hostLabel(url: String): String = try {
    (URI(url).host ?: url).removePrefix("www.")
  } catch (_: Exception) {
    url
  }

  /**
   * Lowercase host for http(s) URLs without allocating a [URI]. Used on the
   * per-subresource adblock path. Falls back to [URI] for IPv6 literals.
   */
  fun fastHost(url: String): String {
    val schemeEnd = url.indexOf("://")
    if (schemeEnd <= 0) return ""
    var start = schemeEnd + 3
    val end = url.indexOfAny(charArrayOf('/', '?', '#'), start).let { if (it < 0) url.length else it }
    if (start >= end) return ""
    val at = url.lastIndexOf('@', end - 1)
    if (at >= start) start = at + 1
    if (start >= end) return ""
    if (url[start] == '[') {
      return runCatching { URI(url).host?.lowercase(Locale.ROOT) }.getOrNull().orEmpty()
    }
    val colon = url.indexOf(':', start)
    val hostEnd = if (colon in start until end) colon else end
    if (start >= hostEnd) return ""
    return url.substring(start, hostEnd).lowercase(Locale.ROOT)
  }

  /** Raw path (without query/fragment), lowercased, for rule/type matching. */
  fun fastPathLower(url: String): String {
    val schemeEnd = url.indexOf("://")
    if (schemeEnd < 0) return ""
    val authorityStart = schemeEnd + 3
    val pathStart = url.indexOf('/', authorityStart)
    if (pathStart < 0) return ""
    var pathEnd = url.length
    val q = url.indexOf('?', pathStart)
    if (q in pathStart until pathEnd) pathEnd = q
    val h = url.indexOf('#', pathStart)
    if (h in pathStart until pathEnd) pathEnd = h
    if (pathEnd <= pathStart) return ""
    return url.substring(pathStart, pathEnd).lowercase(Locale.ROOT)
  }

  /** "example.org" -> "Example". */
  fun nameFromHost(url: String): String {
    val label = hostLabel(url).substringBefore('.')
    if (label.isBlank()) return "Site"
    return label.replaceFirstChar { it.uppercaseChar() }
  }

  fun hostMatches(url: String, domain: String): Boolean {
    val host = hostLabel(url).lowercase()
    return host == domain || host.endsWith(".$domain")
  }

  /** Resolve a possibly relative URL against a base. Returns "" when invalid. */
  fun resolve(base: String, maybeRelative: String): String {
    val value = maybeRelative.trim()
    if (value.isEmpty()) return ""
    return try {
      val resolved = URI(base).resolve(value)
      val scheme = resolved.scheme?.lowercase()
      if (scheme == "http" || scheme == "https") resolved.toString() else ""
    } catch (_: Exception) {
      ""
    }
  }

  @Suppress("unused")
  private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

  @Suppress("unused")
  private fun decode(value: String): String = URLDecoder.decode(value, "UTF-8")
}
