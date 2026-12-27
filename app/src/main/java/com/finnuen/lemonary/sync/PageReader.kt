package com.finnuen.lemonary.sync

import android.os.SystemClock
import android.util.Log
import android.webkit.WebView
import com.finnuen.lemonary.util.UrlTools
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * One WebView that renders a list page and extracts its feed. Shared by the
 * visible hidden-worker pool and the headless background-sync worker so both
 * use the exact same adaptive timing and sign-in guards.
 */
class PageReader(
  val webView: WebView,
  private val extractorSource: String,
  private val emptySettleMs: Long = EMPTY_SETTLE_MS,
) {
  private class LoadAttempt {
    var started = false
    var error: String? = null
    var docVersion = 0
    val startedSignal = CompletableDeferred<Unit>()
  }

  private var active: LoadAttempt? = null
  private var requestHost: String? = null

  fun onPageStarted(url: String?) {
    if (url.isNullOrBlank() || url == "about:blank") return
    val attempt = active ?: return
    attempt.docVersion++
    if (!attempt.started) {
      attempt.started = true
      attempt.startedSignal.complete(Unit)
    }
  }

  fun onPageError(description: String?) {
    val attempt = active ?: return
    if (attempt.error == null) {
      attempt.error = description?.takeIf { it.isNotBlank() } ?: "Couldn't load page"
    }
    attempt.startedSignal.complete(Unit)
  }

  fun cancel(reason: String? = null) {
    val attempt = active ?: return
    if (reason != null && attempt.error == null) attempt.error = reason
    attempt.startedSignal.complete(Unit)
  }

  /** Only pages on the requested site (or its subdomains) may load. */
  fun isHostAllowed(targetHost: String): Boolean {
    val expected = requestHost ?: return true
    val target = targetHost.lowercase().removePrefix("www.")
    return target == expected || target.endsWith(".$expected")
  }

  /**
   * Loads one URL and polls for a usable result instead of sleeping through
   * fixed settle/scroll delays. Returns null for a failed/timed-out read;
   * sign-in walls, empty pages and extracted lists return a FeedExtraction.
   */
  suspend fun loadAndExtract(url: String): FeedExtraction? {
    val attempt = LoadAttempt()
    requestHost = UrlTools.hostLabel(url).lowercase().removePrefix("www.")
    runCatching { webView.stopLoading() }
    active = attempt
    try {
      try {
        webView.loadUrl(url)
      } catch (_: Exception) {
        return null
      }

      // Wait until the main frame actually starts committing. Only after this
      // point does the old document stop being a candidate for extraction.
      val started = withTimeoutOrNull(PAGE_START_TIMEOUT_MS) { attempt.startedSignal.await() }
      if (started == null) {
        Log.i(TAG, "feed=${UrlTools.hostLabel(url)} no navigation start within timeout")
        return null
      }
      if (attempt.error != null) {
        Log.i(TAG, "feed=${UrlTools.hostLabel(url)} load error: ${attempt.error}")
        return null
      }

      val begin = SystemClock.elapsedRealtime()
      var candidateSince = 0L
      var emptySince = 0L
      var lastResult: FeedExtraction? = null
      var installedDocVersion = -1

      while (true) {
        if (attempt.error != null) {
          Log.i(TAG, "feed=${UrlTools.hostLabel(url)} load error: ${attempt.error}")
          return null
        }
        val now = SystemClock.elapsedRealtime()
        val landedNow = webView.url ?: url
        if (RedirectGuard.isSignInRedirect(url, landedNow)) {
          Log.i(TAG, "feed=${UrlTools.hostLabel(url)} signed-out wall: $url -> $landedNow")
          return signedOutResult()
        }
        if (now - begin > EXTRACT_MAX_WAIT_MS) break

        // The extractor source is ~29 KB. Install it once per document, then
        // call the installed function on each poll instead of re-sending and
        // re-parsing the whole script every 180 ms. A new main-frame document
        // (onPageStarted increments docVersion) gets a fresh install.
        val raw = if (installedDocVersion == attempt.docVersion) {
          val quick = evaluateString(webView, CALL_EXTRACTOR_JS)
          if (quick == MISSING_SENTINEL) {
            installedDocVersion = -1
            evaluateString(webView, extractorSource + "\nwindow.__lemonaryExtract();")
              ?.also { installedDocVersion = attempt.docVersion }
          } else {
            quick
          }
        } else {
          evaluateString(webView, extractorSource + "\nwindow.__lemonaryExtract();")
            ?.also { installedDocVersion = attempt.docVersion }
        }
        if (!raw.isNullOrBlank()) {
          // The page may have navigated while the extractor ran.
          val landed = webView.url ?: url
          if (RedirectGuard.isSignInRedirect(url, landed)) {
            Log.i(TAG, "feed=${UrlTools.hostLabel(url)} signed-out wall: $url -> $landed")
            return signedOutResult()
          }
          val result = FeedExtraction.parse(raw, landed)
          lastResult = result
          if (result.loginRequired) {
            Log.i(TAG, "feed=${UrlTools.hostLabel(url)} login wall mode=${result.mode} landed=$landed")
            return result
          }
          if (result.items.isNotEmpty()) {
            emptySince = 0L
            if (candidateSince == 0L) candidateSince = now
            if (now - candidateSince >= CANDIDATE_SETTLE_MS) {
              Log.d(TAG, "feed=${UrlTools.hostLabel(url)} mode=${result.mode} items=${result.items.size} took=${now - begin}ms")
              return result
            }
          } else {
            candidateSince = 0L
            val ready = evaluateString(webView, READY_STATE_JS)
            if (ready == "interactive" || ready == "complete") {
              if (emptySince == 0L) emptySince = now
              if (now - emptySince >= emptySettleMs) {
                Log.d(TAG, "feed=${UrlTools.hostLabel(url)} empty page mode=${result.mode} took=${now - begin}ms")
                return result
              }
            } else {
              emptySince = 0L
            }
          }
        } else {
          // No document or no extractor yet (navigation in progress): an earlier
          // candidate must not survive through this gap.
          candidateSince = 0L
          emptySince = 0L
        }
        delay(POLL_INTERVAL_MS)
      }

      val finalUrl = webView.url ?: url
      if (RedirectGuard.isSignInRedirect(url, finalUrl)) {
        Log.i(TAG, "feed=${UrlTools.hostLabel(url)} signed-out wall: $url -> $finalUrl")
        return signedOutResult()
      }
      lastResult?.let {
        Log.i(TAG, "feed=${UrlTools.hostLabel(url)} timeout fallback mode=${it.mode} items=${it.items.size}")
      }
      return lastResult
    } finally {
      if (active === attempt) active = null
    }
  }

  /**
   * Loads a site's main page, discovers and submits its own search form with
   * [query] using generic heuristics, and extracts the changed results list.
   * Returns null when the search control cannot be found, the site redirects
   * to sign-in, or results never settle; callers show a browser fallback.
   */
  suspend fun searchAndExtract(homeUrl: String, query: String, searchScript: String): FeedExtraction? {
    val attempt = LoadAttempt()
    requestHost = UrlTools.hostLabel(homeUrl).lowercase().removePrefix("www.")
    runCatching { webView.stopLoading() }
    active = attempt
    try {
      try {
        webView.loadUrl(homeUrl)
      } catch (_: Exception) {
        return null
      }
      val started = withTimeoutOrNull(PAGE_START_TIMEOUT_MS) { attempt.startedSignal.await() } ?: return null
      if (attempt.error != null) return null

      val readyDeadline = SystemClock.elapsedRealtime() + SEARCH_READY_TIMEOUT_MS
      var ready = false
      while (SystemClock.elapsedRealtime() < readyDeadline) {
        if (attempt.error != null) return null
        val landed = webView.url ?: homeUrl
        if (RedirectGuard.isSignInRedirect(homeUrl, landed)) return null
        val state = evaluateString(webView, READY_STATE_JS)
        if (state == "interactive" || state == "complete") {
          ready = true
          break
        }
        delay(POLL_INTERVAL_MS)
      }
      if (!ready) return null
      delay(SEARCH_SETTLE_BEFORE_SUBMIT_MS)

      var installedDocVersion = -1
      val homeExtract = extractRaw(attempt, installedDocVersion)
      val homeRaw = homeExtract.first
      installedDocVersion = homeExtract.second
      val homeLanding = webView.url ?: homeUrl
      if (RedirectGuard.isSignInRedirect(homeUrl, homeLanding)) return null
      val homeSignature = homeRaw?.let { raw ->
        val parsed = FeedExtraction.parse(raw, homeLanding)
        if (parsed.loginRequired) return null
        signatureOf(parsed.items)
      } ?: ""
      val homeUrlAtSubmit = webView.url ?: homeUrl

      var submitted = false
      for (attemptIndex in 0 until SEARCH_DISCOVERY_ATTEMPTS) {
        val call = searchScript + "\nwindow.__lemonarySearch(" + JSONObject.quote(query) + ");"
        val raw = evaluateString(webView, call)
        val status = runCatching { JSONObject(raw ?: "").optString("status") }.getOrNull()
        if (status == "submitted") {
          submitted = true
          break
        }
        if (status == "clicked") {
          delay(SEARCH_TOGGLE_WAIT_MS)
          continue
        }
        break
      }
      if (!submitted) return null

      val begin = SystemClock.elapsedRealtime()
      var candidateSince = 0L
      var emptySince = 0L
      var lastChanged: FeedExtraction? = null
      while (true) {
        if (attempt.error != null) return null
        val now = SystemClock.elapsedRealtime()
        val landedNow = webView.url ?: homeUrl
        if (RedirectGuard.isSignInRedirect(homeUrl, landedNow)) return null
        if (now - begin > EXTRACT_MAX_WAIT_MS) break

        val extracted = extractRaw(attempt, installedDocVersion)
        val raw = extracted.first
        installedDocVersion = extracted.second
        if (!raw.isNullOrBlank()) {
          val landed = webView.url ?: homeUrl
          if (RedirectGuard.isSignInRedirect(homeUrl, landed)) return null
          val result = FeedExtraction.parse(raw, landed)
          if (result.loginRequired) return null
          val changed = landed != homeUrlAtSubmit || signatureOf(result.items) != homeSignature
          if (result.items.isNotEmpty()) {
            emptySince = 0L
            if (changed) {
              lastChanged = result
              if (candidateSince == 0L) candidateSince = now
              if (now - candidateSince >= CANDIDATE_SETTLE_MS) {
                Log.d(TAG, "search=${UrlTools.hostLabel(homeUrl)} mode=${result.mode} items=${result.items.size} took=${now - begin}ms")
                return result
              }
            } else {
              candidateSince = 0L
            }
          } else {
            candidateSince = 0L
            if (emptySince == 0L) emptySince = now
            if (now - emptySince >= emptySettleMs) {
              Log.d(TAG, "search=${UrlTools.hostLabel(homeUrl)} empty results took=${now - begin}ms")
              return result
            }
          }
        } else {
          candidateSince = 0L
          emptySince = 0L
        }
        delay(POLL_INTERVAL_MS)
      }
      return lastChanged
    } finally {
      if (active === attempt) active = null
    }
  }

  private suspend fun extractRaw(attempt: LoadAttempt, installedDocVersion: Int): Pair<String?, Int> {
    return if (installedDocVersion == attempt.docVersion) {
      val quick = evaluateString(webView, CALL_EXTRACTOR_JS)
      if (quick == MISSING_SENTINEL) {
        val full = evaluateString(webView, extractorSource + "\nwindow.__lemonaryExtract();")
        full to if (full != null) attempt.docVersion else -1
      } else {
        quick to installedDocVersion
      }
    } else {
      val full = evaluateString(webView, extractorSource + "\nwindow.__lemonaryExtract();")
      full to if (full != null) attempt.docVersion else -1
    }
  }

  private fun signatureOf(items: List<com.finnuen.lemonary.data.ExtractedItem>): String =
    items.joinToString("\u0001") { it.url + "|" + it.title }

  private fun signedOutResult(): FeedExtraction =
    FeedExtraction(emptyList(), "login", loginRequired = true, truncated = false)

  /** evaluateJavascript that returns the JS string value, or null on any failure. */
  private suspend fun evaluateString(web: WebView, script: String): String? {
    val raw = withTimeoutOrNull(JS_TIMEOUT_MS) {
      suspendCancellableCoroutine<String?> { cont ->
        try {
          web.evaluateJavascript(script) { value -> if (cont.isActive) cont.resume(value) }
        } catch (_: Exception) {
          if (cont.isActive) cont.resume(null)
        }
      }
    } ?: return null
    if (raw.isBlank() || raw == "null") return null
    return try {
      val decoded = JSONTokener(raw).nextValue()
      when (decoded) {
        is String -> decoded
        else -> null
      }
    } catch (_: Exception) {
      null
    }
  }

  companion object {
    private const val TAG = "LemonarySync"
    const val PAGE_START_TIMEOUT_MS = 20_000L
    const val EXTRACT_MAX_WAIT_MS = 15_000L
    const val CANDIDATE_SETTLE_MS = 900L
    // SPA shells finish "complete" before their account data arrives; give an
    // apparently empty page several seconds so a slow list is never saved as
    // "empty" just because it rendered late.
    const val EMPTY_SETTLE_MS = 5_000L
    const val POLL_INTERVAL_MS = 180L
    const val JS_TIMEOUT_MS = 5_000L
    private const val SEARCH_READY_TIMEOUT_MS = 12_000L
    private const val SEARCH_SETTLE_BEFORE_SUBMIT_MS = 250L
    private const val SEARCH_DISCOVERY_ATTEMPTS = 4
    private const val SEARCH_TOGGLE_WAIT_MS = 350L
    private const val READY_STATE_JS = "document.readyState"
    private const val MISSING_SENTINEL = "__LM_MISSING__"
    private const val CALL_EXTRACTOR_JS =
      "(typeof window.__lemonaryExtract==='function')?window.__lemonaryExtract():'$MISSING_SENTINEL'"
  }
}
