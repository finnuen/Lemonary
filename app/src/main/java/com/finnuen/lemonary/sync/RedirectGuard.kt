package com.finnuen.lemonary.sync

import java.net.URI

/**
 * Decides whether a page the sync asked for as a private list has ended up on
 * a sign-in wall instead. This catches single-page sites that briefly render
 * the requested URL, then route a signed-out visitor back to the homepage or
 * a login screen full of public catalogue cards.
 */
object RedirectGuard {
  private val loginPath = Regex("""(^|/)(login|signin|sign-in|register|signup|sign-up)(/|$)""")
  private val privateHint = Regex("""user|account|profile|library|bookmark|follow|history|reading|notification|my\b""")
  private val authSegment = Regex("""(^|/)auth(/|$)""")

  fun isSignInRedirect(requestedUrl: String, landedUrl: String): Boolean {
    return try {
      val requested = URI(requestedUrl)
      val landed = URI(landedUrl)
      val reqHost = requested.host?.lowercase()?.removePrefix("www.")
      val landHost = landed.host?.lowercase()?.removePrefix("www.")
      if (reqHost != null && landHost != null && reqHost != landHost) return true
      val reqPath = (requested.path ?: "").trimEnd('/').lowercase()
      val landPath = (landed.path ?: "").trimEnd('/').lowercase()
      if (landPath.isBlank()) return reqPath.isNotBlank()
      // Staying on the requested page (or a locale-prefixed variant) is not a
      // sign-in redirect, even if the requested path itself contains a word
      // like "auth" or "login".
      if (reqPath.isNotBlank() && (landPath == reqPath || landPath.endsWith(reqPath))) return false
      if (loginPath.containsMatchIn(landPath)) return true
      // A private section bounced to a public landing route (e.g. /user/followed
      // -> /browse or /home) is a sign-in wall. Locale prefixes that keep the
      // private hint (e.g. /en/user/followed) are not treated as redirects.
      val reqPrivate = privateHint.containsMatchIn(reqPath) || authSegment.containsMatchIn(reqPath)
      val landPrivate = privateHint.containsMatchIn(landPath) || authSegment.containsMatchIn(landPath)
      if (reqPrivate && !landPrivate) return true
      false
    } catch (_: Exception) {
      false
    }
  }
}
