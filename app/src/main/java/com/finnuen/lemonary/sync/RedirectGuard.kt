package com.finnuen.lemonary.sync

import java.net.URI

/**
 * Decides whether a page the sync asked for as a private list has ended up on
 * a sign-in wall instead. This catches single-page sites that briefly render
 * the requested URL, then route a signed-out visitor back to the homepage or
 * a login screen full of public catalogue cards.
 */
object RedirectGuard {
  private val loginPath = Regex("""(^|/)(login|signin|sign-in|auth|register|signup|sign-up)(/|$)""")
  private val privateHint = Regex("""user|account|profile|library|bookmark|follow|history|reading|notification|my\b""")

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
      if (loginPath.containsMatchIn(landPath)) return true
      // A private section bounced to a public landing route (e.g. /user/followed
      // -> /browse or /home) is a sign-in wall. Locale prefixes that keep the
      // private hint (e.g. /en/user/followed) are not treated as redirects.
      if (privateHint.containsMatchIn(reqPath) && !privateHint.containsMatchIn(landPath)) return true
      false
    } catch (_: Exception) {
      false
    }
  }
}
