package com.finnuen.lemonary.util

import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.min

/**
 * Finds a site-owned icon for a source by reading the icon links on its home
 * page, and falls back to /favicon.ico. Nothing is looked up through a
 * third-party favicon service: the app only asks the site itself.
 */
object FaviconFinder {
  private const val MAX_HTML_BYTES = 200_000
  private const val TIMEOUT_MS = 4_000
  private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

  private data class Fetched(val html: String, val finalUrl: String)

  private val linkTagRegex = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE)
  private val attributeRegex = Regex(
    """([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""",
  )
  private val relWhitespace = Regex("""\s+""")
  private val sizeRegex = Regex("""(\d+)\s*[xX]\s*(\d+)""")

  /**
   * Returns a raster icon URL from the home page's [link rel=icon] tags. SVG
   * icons are skipped because the app's image loader cannot draw them; a null
   * result means "use the /favicon.ico fallback".
   */
  fun parseIconUrl(html: String, baseUrl: String): String? {
    data class Candidate(val url: String, val score: Int)
    val candidates = mutableListOf<Candidate>()
    for (tag in linkTagRegex.findAll(html)) {
      val attrs = HashMap<String, String>()
      for (m in attributeRegex.findAll(tag.value)) {
        val key = m.groupValues[1].lowercase(Locale.ROOT)
        val value = m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }
        attrs[key] = value
      }
      val rel = attrs["rel"]?.lowercase(Locale.ROOT)?.trim().orEmpty()
      if (rel.isEmpty() || rel.contains("mask-icon")) continue
      val relTokens = rel.split(relWhitespace)
      val isApple = "apple-touch-icon" in relTokens || "apple-touch-icon-precomposed" in relTokens
      if (!isApple && "icon" !in relTokens) continue
      val href = attrs["href"]?.trim().orEmpty()
      if (href.isEmpty() || href.startsWith("data:", ignoreCase = true)) continue
      val resolved = UrlTools.resolve(baseUrl, href)
      if (resolved.isEmpty()) continue
      val type = attrs["type"]?.lowercase(Locale.ROOT).orEmpty()
      val path = resolved.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
      val isSvg = type.contains("svg") || path.endsWith(".svg") || path.endsWith(".svgz")
      if (isSvg) continue
      var score = 2
      if (isApple) score += 5
      if (type.contains("png") || path.endsWith(".png")) score += 5
      else if (type.contains("jpeg") || type.contains("jpg") || path.endsWith(".jpg") || path.endsWith(".jpeg")) score += 4
      else if (type.contains("webp") || path.endsWith(".webp")) score += 4
      else if (type.contains("icon") || path.endsWith(".ico")) score += 3
      else score += 1
      val largest = sizesOf(attrs["sizes"]).maxOrNull() ?: 0
      if (largest > 0) score += min(largest, 256) / 64
      candidates += Candidate(resolved, score)
    }
    return candidates.maxByOrNull { it.score }?.url
  }

  private fun sizesOf(sizes: String?): List<Int> {
    if (sizes.isNullOrBlank()) return emptyList()
    return sizeRegex.findAll(sizes).mapNotNull { m ->
      val w = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
      val h = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
      min(w, h)
    }.toList()
  }

  /** The site's own /favicon.ico, used only when the home page names no usable icon. */
  fun fallbackIconUrl(homeUrl: String): String? {
    val origin = UrlTools.originOf(homeUrl) ?: return null
    return "$origin/favicon.ico"
  }

  /**
   * Network lookup. Returns null only when the home page could not be fetched
   * at all; otherwise returns either the discovered icon or /favicon.ico.
   */
  fun find(homeUrl: String): String? {
    val fetched = fetchHome(homeUrl) ?: return null
    return parseIconUrl(fetched.html, fetched.finalUrl) ?: fallbackIconUrl(homeUrl)
  }

  private fun fetchHome(homeUrl: String): Fetched? {
    var connection: HttpURLConnection? = null
    return try {
      connection = (URL(homeUrl).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        requestMethod = "GET"
        setRequestProperty("User-Agent", USER_AGENT)
        setRequestProperty("Accept", "text/html,application/xhtml+xml")
        setRequestProperty("Accept-Encoding", "identity")
      }
      val code = connection.responseCode
      if (code !in 200..299) return null
      val bytes = connection.inputStream.use { stream ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        var total = 0
        while (total < MAX_HTML_BYTES) {
          val read = stream.read(buffer, 0, minOf(buffer.size, MAX_HTML_BYTES - total))
          if (read < 0) break
          out.write(buffer, 0, read)
          total += read
        }
        out.toByteArray()
      }
      val html = String(bytes, Charsets.UTF_8)
      val finalUrl = connection.url?.toString() ?: homeUrl
      Fetched(html, finalUrl)
    } catch (_: Exception) {
      null
    } finally {
      connection?.disconnect()
    }
  }
}
