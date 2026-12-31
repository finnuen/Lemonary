package com.finnuen.lemonary.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.Source
import com.finnuen.lemonary.ui.theme.ErrorRed
import com.finnuen.lemonary.ui.theme.Ink
import com.finnuen.lemonary.ui.theme.InkCard
import com.finnuen.lemonary.ui.theme.InkOutline
import com.finnuen.lemonary.ui.theme.InkRaised
import com.finnuen.lemonary.ui.theme.Lavender
import com.finnuen.lemonary.ui.theme.OnLavender
import com.finnuen.lemonary.ui.theme.TextFaint
import com.finnuen.lemonary.ui.theme.TextMain
import com.finnuen.lemonary.ui.theme.TextMuted
import com.finnuen.lemonary.util.AdBlocker
import com.finnuen.lemonary.util.UrlTools
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.atomic.AtomicReference

data class BrowserRequest(
  val sourceId: Long?,
  val sourceName: String,
  val url: String,
)

/**
 * A persistent, pre-warmed browser. The WebView is created once when the app
 * starts and stays alive behind the app surface while [request] is null; a new
 * request only navigates that existing WebView, so opening a title does not
 * pay WebView construction and first-layout cost again.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
  request: BrowserRequest?,
  source: Source?,
  onAddSourceLink: (FeedKind, String) -> Unit,
  onClose: () -> Unit,
  onLoginCaptured: (sourceId: Long, username: String, password: String) -> Unit = { _, _, _ -> },
  onLoadSavedLogin: (sourceId: Long, onLoaded: (com.finnuen.lemonary.data.SavedLogin?) -> Unit) -> Unit = { _, cb -> cb(null) },
  clearBrowsingRequest: Int = 0,
  clearCacheRequest: Int = 0,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val isOpen = request != null
  // Read from the WebView's touch listener: while the browser is hidden behind
  // the app it must swallow touches, and once open it must let them through.
  val openState = rememberUpdatedState(isOpen)

  var webView by remember { mutableStateOf<WebView?>(null) }
  // Build the warm WebView after the first frame so app launch paints without
  // waiting for Chromium initialization. Requests opened earlier simply wait
  // for the webView state to arrive (see LaunchedEffect(request, webView)).
  var webViewReady by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    withFrameNanos { }
    webViewReady = true
  }
  val pageUrlRef = remember { AtomicReference<String?>(null) }
  val adblockInjectedKey = remember { AtomicReference<String?>(null) }
  var loadedRequest by remember { mutableStateOf<BrowserRequest?>(null) }
  var pageTitle by remember { mutableStateOf("") }
  var currentUrl by remember { mutableStateOf("") }
  var progress by remember { mutableIntStateOf(0) }
  var loading by remember { mutableStateOf(false) }
  var pageError by remember { mutableStateOf<BrowserLoadError?>(null) }
  // True once the current document has finished loading; a half-loaded page
  // is never served from the warm-page cache.
  var pageSettled by remember { mutableStateOf(false) }
  // Shows a small boot hint when Chromium takes a while on a first load.
  var loadingSlow by remember { mutableStateOf(false) }
  // True when the document-start pause script is installed in every frame.
  var pauseBridgeInstalled by remember { mutableStateOf(false) }
  // True from the moment a new request starts until its first page finishes.
  // The WebView is reused, so its old back/forward list is cleared and a back
  // press during this first load closes the browser instead of visiting the
  // previous site's history.
  var freshNavigation by remember { mutableStateOf(false) }
  var menuOpen by remember { mutableStateOf(false) }
  // Hosts the user has deliberately entered in this browsing session. Silent
  // redirects and pop-ups to any other host are blocked; a user tap on a
  // cross-site link asks before leaving.
  var trustedHosts by remember { mutableStateOf(emptySet<String>()) }
  var openLinkOpen by remember { mutableStateOf(false) }
  var linkDraft by remember { mutableStateOf("") }
  var linkError by remember { mutableStateOf<String?>(null) }
  var pickerOpen by remember { mutableStateOf(false) }
  var pickerButtons by remember { mutableStateOf<List<BrowserButton>>(emptyList()) }
  // A player's fullscreen view (WebChromeClient.onShowCustomView) is shown in a
  // black overlay above the browser toolbar until the page or Back hides it.
  var fullscreenView by remember { mutableStateOf<View?>(null) }
  var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
  var playingFrames by remember { mutableStateOf(emptySet<String>()) }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val playbackBridge = remember {
    PlaybackBridge { frameId, playing ->
      mainHandler.post {
        playingFrames = if (playing) playingFrames + frameId else playingFrames - frameId
      }
    }
  }
  val sourceState = rememberUpdatedState(source)
  val trustedHostsState = rememberUpdatedState(trustedHosts)
  val onLoginCapturedState = rememberUpdatedState(onLoginCaptured)
  val loginBridge = remember {
    LoginBridge { host, username, password ->
      mainHandler.post {
        val src = sourceState.value ?: return@post
        val targetHost = host.lowercase().removePrefix("www.")
        val homeHost = hostKey(src.homeUrl)
        if (targetHost == homeHost || targetHost in trustedHostsState.value) {
          onLoginCapturedState.value(src.id, username, password)
        }
      }
    }
  }

  // While a brand-new request has not reached loadedRequest yet (first frame),
  // show the requested URL/name instead of the previous page's title.
  val loaded = request != null && loadedRequest == request
  val barTitle = when {
    request == null -> ""
    loaded -> pageTitle.ifBlank { request.sourceName }.substringBefore(" - ").ifBlank { request.sourceName }
    else -> request.sourceName
  }
  val barUrl = when {
    request == null -> ""
    loaded && currentUrl.isNotBlank() -> currentUrl
    else -> request.url
  }
  val barLoading = request != null && (!loaded || loading)

  fun loadTyped(url: String) {
    trustedHosts = trustedHosts + hostKey(url)
    webView?.loadUrl(url)
  }

  fun listPageButtons() {
    val view = webView ?: return
    view.evaluateJavascript(LIST_BUTTONS_JS) { raw ->
      val decoded = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull().orEmpty()
      val array = runCatching { JSONArray(decoded.ifBlank { "[]" }) }.getOrNull()
      val list = buildList {
        if (array != null) {
          for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            add(BrowserButton(o.optString("label"), o.optString("tag"), o.optInt("index")))
          }
        }
      }
      pickerButtons = list
      pickerOpen = true
    }
  }

  fun triggerPageButton(button: BrowserButton) {
    // Find the control by its label at click time rather than keeping a DOM
    // reference: single-page sites re-render often, and a stored index can
    // point at a detached element or nothing at all.
    val quotedLabel = JSONObject.quote(button.label)
    val quotedTag = JSONObject.quote(button.tag)
    val js = """(function(){
      var label = $quotedLabel, tag = $quotedTag;
      var all = Array.prototype.slice.call(document.querySelectorAll('button, a[href], [role="button"], input[type="submit"], input[type="button"]'));
      for (var i = 0; i < all.length; i++) {
        var el = all[i];
        var r = el.getBoundingClientRect();
        if (r.width < 8 || r.height < 8) continue;
        if (tag && el.tagName.toLowerCase() !== tag) continue;
        var text = (el.innerText || el.getAttribute('aria-label') || el.getAttribute('title') || el.value || '').replace(/\s+/g, ' ').trim();
        if (text === label) { el.click(); return true; }
      }
      return false;
    })()"""
    webView?.evaluateJavascript(js, null)
  }

  fun fillSavedLoginFields(username: String, password: String) {
    val js = FILL_LOGIN_JS
      .replace("__USER__", JSONObject.quote(username))
      .replace("__PASS__", JSONObject.quote(password))
    runCatching { webView?.evaluateJavascript(js, null) }
  }

  fun injectAdblock(view: WebView?) {
    if (view == null || !AdBlocker.isBlockingEnabled()) return
    val key = hostKey(view.url.orEmpty()) + "|" + AdBlocker.rulesGeneration()
    if (adblockInjectedKey.get() == key) return
    val js = runCatching { AdBlocker.cosmeticJs(context, view.url) }.getOrNull().orEmpty()
    if (js.isEmpty()) {
      adblockInjectedKey.set(key)
      return
    }
    runCatching { view.evaluateJavascript(js, null) }
    adblockInjectedKey.set(key)
  }

  fun leave() {
    runCatching { webView?.stopLoading() }
    runCatching { CookieManager.getInstance().flush() }
    playingFrames = emptySet()
    loading = false
    onClose()
  }

  /** Reloads the page, or retries the failed URL shown in the error view. */
  fun reloadPage() {
    val view = webView ?: return
    val error = pageError
    if (error != null) {
      val target = error.url?.takeIf { it.startsWith("http") }
        ?: currentUrl.takeIf { it.startsWith("http") }
        ?: request?.url
        ?: return
      pageError = null
      loading = true
      pageSettled = false
      freshNavigation = true
      runCatching { view.loadUrl(target) }
    } else {
      runCatching { view.reload() }
    }
  }

  fun openExternally(url: String) {
    val target = url.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
  }

  /** Toolbar Back walks the WebView's own history, closing at the first page. */
  fun goBackOrLeave() {
    val view = webView
    if (view != null && view.canGoBack()) view.goBack() else leave()
  }

  /**
   * Removes the fullscreen player view. [notifyPage] is true when the user
   * backed out (the page is told through the custom-view callback); a page
   * initiated exit calls us from onHideCustomView instead.
   */
  fun finishFullscreen(notifyPage: Boolean) {
    val view = fullscreenView
    val callback = fullscreenCallback
    (view?.parent as? ViewGroup)?.removeView(view)
    fullscreenView = null
    fullscreenCallback = null
    if (notifyPage) runCatching { callback?.onCustomViewHidden() }
  }

  BackHandler(enabled = isOpen) {
    if (fullscreenView != null) finishFullscreen(true) else leave()
  }

  LaunchedEffect(isOpen, barLoading) {
    loadingSlow = false
    if (!isOpen || !barLoading) return@LaunchedEffect
    delay(900L)
    loadingSlow = true
  }

  LaunchedEffect(request, webView) {
    val view = webView
    val req = request
    if (req == null) {
      // Close only hides the browser. Keep the loaded page alive so reopening
      // the same title is instant; stop any video/audio in the top page and
      // every iframe through the document-start bridge instead of navigating
      // to about:blank (which forced a full reload on every open).
      loadedRequest = null
      menuOpen = false
      openLinkOpen = false
      linkError = null
      pickerOpen = false
      pickerButtons = emptyList()
      loading = false
      pageError = null
      playingFrames = emptySet()
      if (fullscreenView != null) finishFullscreen(notifyPage = false)
      val cached = webView
      if (cached != null) {
        if (pauseBridgeInstalled) {
          runCatching { cached.evaluateJavascript(PAUSE_MEDIA_JS, null) }
        } else if (!cached.url.isNullOrBlank() && cached.url != "about:blank") {
          // Old WebViews without document-start scripts cannot pause a
          // cross-origin player, so fall back to clearing the page.
          runCatching { cached.stopLoading() }
          runCatching { cached.loadUrl("about:blank") }
        }
        if (!pageSettled) runCatching { cached.stopLoading() }
      }
      return@LaunchedEffect
    }
    if (view == null || loadedRequest == req) return@LaunchedEffect
    if (fullscreenView != null) finishFullscreen(notifyPage = false)
    loadedRequest = req
    menuOpen = false
    openLinkOpen = false
    linkError = null
    pickerOpen = false
    pickerButtons = emptyList()
    pageError = null
    trustedHosts = setOf(hostKey(req.url))
    val reuseCachedPage = pageSettled && samePagePath(view.url, req.url)
    if (reuseCachedPage) {
      // The exact page is still loaded in the warm WebView: re-show it without
      // a network reload and just drop its back stack so Back closes the browser.
      pageTitle = view.title?.takeIf { it.isNotBlank() } ?: req.sourceName
      currentUrl = view.url ?: req.url
      progress = 100
      loading = false
      freshNavigation = false
      playingFrames = emptySet()
      runCatching { view.clearHistory() }
      return@LaunchedEffect
    }
    pageTitle = req.sourceName
    currentUrl = req.url
    progress = 0
    loading = true
    pageSettled = false
    freshNavigation = true
    // Drop the previous site's back/forward list before the new first page.
    runCatching { view.clearHistory() }
    view.loadWhenLaidOut(req.url)
  }

  // Single-page apps change routes through history.pushState/replaceState
  // without onPageStarted/onPageFinished. doUpdateVisitedHistory catches most
  // of those, and this light poll while the browser is open covers the rest
  // so the toolbar always shows the real current URL.
  LaunchedEffect(isOpen, webView) {
    if (!isOpen) return@LaunchedEffect
    while (true) {
      val view = webView ?: break
      if (pageError == null) {
        val url = view.url
        if (!url.isNullOrBlank() && url != currentUrl) {
          currentUrl = url
          pageUrlRef.set(url)
        }
        val title = view.title?.takeIf { it.isNotBlank() }
        if (title != null && title != pageTitle) pageTitle = title
      }
      delay(400L)
    }
  }

  LaunchedEffect(clearBrowsingRequest) {
    if (clearBrowsingRequest > 0) {
      val view = webView ?: return@LaunchedEffect
      runCatching {
        view.stopLoading()
        view.clearCache(true)
        view.clearHistory()
        view.clearFormData()
        view.loadUrl("about:blank")
      }
      loadedRequest = null
      pageUrlRef.set(null)
      adblockInjectedKey.set(null)
      pageTitle = ""
      currentUrl = ""
      progress = 0
      loading = false
      pageSettled = false
      pageError = null
      freshNavigation = false
      playingFrames = emptySet()
      trustedHosts = emptySet()
    }
  }

  LaunchedEffect(clearCacheRequest) {
    if (clearCacheRequest > 0) {
      runCatching { webView?.clearCache(true) }
    }
  }

  val hostActivity = remember(context) { context.findActivity() }
  DisposableEffect(fullscreenView, hostActivity) {
    val activity = hostActivity
    if (fullscreenView == null || activity == null) {
      onDispose { }
    } else {
      val window = activity.window
      val controller = WindowInsetsControllerCompat(window, window.decorView)
      val previousOrientation = activity.requestedOrientation
      runCatching {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
      }
      onDispose {
        runCatching {
          controller.show(WindowInsetsCompat.Type.systemBars())
          activity.requestedOrientation = previousOrientation
        }
      }
    }
  }

  // Keep the screen on while any frame is playing media outside fullscreen, or
  // while a player's fullscreen view is open. One effect owns the flag so the
  // two states cannot clear it for each other.
  val keepScreenOn = isOpen && (playingFrames.isNotEmpty() || fullscreenView != null)
  DisposableEffect(keepScreenOn, hostActivity) {
    val activity = hostActivity
    if (!keepScreenOn || activity == null) {
      onDispose { }
    } else {
      val window = activity.window
      val hadKeepScreenOn = (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
      runCatching { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
      onDispose {
        runCatching { if (!hadKeepScreenOn) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
      }
    }
  }

  Box(modifier = modifier.fillMaxSize().background(Ink)) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    if (request != null) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(58.dp)
          .background(InkRaised)
          .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = { goBackOrLeave() },
          modifier = Modifier.size(42.dp),
        ) {
          Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextMain)
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
          Text(
            text = barTitle,
            style = MaterialTheme.typography.titleSmall,
            color = TextMain,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = barUrl,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        BrowserAction(Icons.Rounded.Refresh, "Reload", enabled = !barLoading) { reloadPage() }
        Box {
          BrowserAction(Icons.Rounded.MoreVert, "Browser menu") { menuOpen = true }
          DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = InkRaised,
          ) {
            if (source != null) {
              val pageUrl = webView?.url ?: barUrl
              val canAttach = pageUrl.startsWith("http") && hostKey(pageUrl) == hostKey(source.homeUrl)
              val attach: (FeedKind, String) -> Unit = { kind, url ->
                menuOpen = false
                onAddSourceLink(kind, url)
              }
              SourceLinkMenuItem(
                label = "Add as library link",
                icon = Icons.Rounded.AutoStories,
                kind = FeedKind.LIBRARY,
                pageUrl = pageUrl,
                canAttach = canAttach,
                source = source,
                onAdd = attach,
              )
            }
            if (source != null) {
              DropdownMenuItem(
                text = { Text("Fill saved login", color = TextMain) },
                leadingIcon = { Icon(Icons.Rounded.AutoStories, null, tint = TextMuted) },
                onClick = {
                  menuOpen = false
                  val src = source
                  onLoadSavedLogin(src.id) { login ->
                    mainHandler.post {
                      if (login != null) {
                        fillSavedLoginFields(login.username, login.password)
                      } else {
                        android.widget.Toast.makeText(
                          context,
                          "No saved login for ${src.name}.",
                          android.widget.Toast.LENGTH_SHORT,
                        ).show()
                      }
                    }
                  }
                },
              )
            }
            DropdownMenuItem(
              text = { Text("Open link…", color = TextMain) },
              leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = TextMuted) },
              onClick = {
                menuOpen = false
                linkDraft = barUrl
                linkError = null
                openLinkOpen = true
              },
            )
            DropdownMenuItem(
              text = { Text("Choose a button on the page…", color = TextMain) },
              leadingIcon = { Icon(Icons.Rounded.TouchApp, null, tint = TextMuted) },
              onClick = {
                menuOpen = false
                listPageButtons()
              },
            )
            DropdownMenuItem(
              text = { Text("Open in browser", color = TextMain) },
              leadingIcon = { Icon(Icons.Rounded.OpenInNew, null, tint = TextMuted) },
              onClick = {
                menuOpen = false
                runCatching {
                  context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(barUrl)))
                }
              },
            )
            DropdownMenuItem(
              text = { Text("Close", color = TextMain) },
              leadingIcon = { Icon(Icons.Rounded.Close, null, tint = TextMuted) },
              onClick = {
                menuOpen = false
                leave()
              },
            )
          }
        }
      }
      if (barLoading) {
        LinearProgressIndicator(
          progress = { if (progress in 1..99) progress / 100f else 0.15f },
          modifier = Modifier.fillMaxWidth().height(2.dp),
          color = Lavender,
          trackColor = InkRaised,
          strokeCap = StrokeCap.Butt,
        )
      } else {
        Spacer(Modifier.height(2.dp))
      }
      if (request != null && barLoading && loadingSlow && !loaded) {
        Text(
          text = "Starting browser…",
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          textAlign = TextAlign.Center,
        )
      }
    } else {
      // Same 60dp as toolbar + progress line, so the warm WebView keeps the
      // same size whether the browser layer is shown or hidden.
      Spacer(Modifier.fillMaxWidth().height(60.dp))
    }

    if (request != null && source != null && !source.hasFeed(FeedKind.LIBRARY)) {
      val pageUrl = currentUrl.ifBlank { webView?.url ?: barUrl }
      val canAttach = pageUrl.startsWith("http") && hostKey(pageUrl) == hostKey(source.homeUrl)
      SetupBanner(
        source = source,
        canAttach = canAttach,
        onAddLibraryLink = { onAddSourceLink(FeedKind.LIBRARY, webView?.url ?: pageUrl) },
      )
    }

    Box(Modifier.fillMaxSize()) {
    if (webViewReady) AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { ctx ->
        WebView(ctx).apply {
          // Compose's AndroidView otherwise leaves the child on WRAP_CONTENT
          // layout params. A WebView that wraps its content gives Chromium a
          // zero-height layout viewport, so CSS 100vh/100dvh compute to 0px
          // and dvh-sized login sheets collapse. MATCH_PARENT is the fix;
          // wait for the first real layout before loading as a second guard.
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
          setBackgroundColor(android.graphics.Color.parseColor("#0E0E12"))
          // Touches pass through only while the browser layer is open. When it
          // is warm behind the app, this WebView swallows stray taps.
          setOnTouchListener { _, _ -> !openState.value }
          settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
          }
          CookieManager.getInstance().setAcceptCookie(true)
          CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
          addJavascriptInterface(playbackBridge, "LemonaryPlayback")
          addJavascriptInterface(loginBridge, "LemonaryLogin")
          // Install the click-hijack guard and login watcher in the top page
          // and every iframe before any page script runs.
          if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
              val guard = ctx.assets.open("tap_guard.js").bufferedReader().use { it.readText() }
              WebViewCompat.addDocumentStartJavaScript(this, guard, setOf("*"))
            }.onSuccess {
              pauseBridgeInstalled = true
            }.onFailure {
              android.util.Log.w("LemonaryBrowser", "tap guard not installed: ${it.message}")
            }
            runCatching {
              val watcher = ctx.assets.open("login_watch.js").bufferedReader().use { it.readText() }
              WebViewCompat.addDocumentStartJavaScript(this, watcher, setOf("*"))
            }.onFailure {
              android.util.Log.w("LemonaryBrowser", "login watcher not installed: ${it.message}")
            }
          } else {
            android.util.Log.w("LemonaryBrowser", "tap guard unsupported by this WebView")
          }
          webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
              AdBlocker.intercept(ctx, request, pageUrlRef.get())?.let { return it }
              return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
              val uri = request?.url ?: return false
              // Embedded players live in cross-origin iframes. Subframe loads
              // are part of the page, not a top-level popup; only main-frame
              // navigation is challenged. A iframe that changes the top window
              // still arrives here as a main-frame request and is guarded.
              if (!request.isForMainFrame) return false
              val scheme = uri.scheme?.lowercase()
              if (scheme != "http" && scheme != "https") {
                if (request.hasGesture()) {
                  runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                }
                return true
              }
              val target = uri.host?.lowercase()?.removePrefix("www.") ?: return false
              val pageUrl = view?.url.orEmpty()
              val current = if (pageUrl.isBlank() || pageUrl == "about:blank") null else hostKey(pageUrl)
              if (current == null) {
                // First hop of a redirect chain (for example a moved domain) is allowed.
                trustedHosts = trustedHosts + target
                return false
              }
              if (target == current || target in trustedHosts) return false
              // Cross-site link popups/navigations are allowed only when the
              // full URL contains "auth" (case-insensitive; covers oauth and
              // authorize). The host is trusted afterwards for the login flow.
              if (uri.toString().lowercase().contains("auth")) {
                trustedHosts = trustedHosts + target
                return false
              }
              android.util.Log.d("LemonaryBrowser", "Blocked non-auth cross-site navigation to $target")
              return true
            }

            override fun onReceivedError(
              view: WebView?,
              request: WebResourceRequest?,
              error: WebResourceError?,
            ) {
              super.onReceivedError(view, request, error)
              if (request?.isForMainFrame != true) return
              val url = request.url?.toString() ?: view?.url
              pageError = BrowserLoadError.fromWebError(
                code = error?.errorCode ?: 0,
                description = error?.description?.toString(),
                url = url,
              )
              loading = false
              pageSettled = false
              if (!url.isNullOrBlank()) {
                currentUrl = url
                pageUrlRef.set(url)
              }
            }

            override fun onReceivedSslError(
              view: WebView?,
              handler: SslErrorHandler?,
              error: SslError?,
            ) {
              // Never bypass an invalid certificate; explain the failure instead.
              handler?.cancel()
              val url = error?.url ?: view?.url
              pageError = BrowserLoadError(
                kind = BrowserLoadError.Kind.CERTIFICATE,
                detail = error?.let { "SSL error ${it.primaryError}" },
                url = url,
              )
              loading = false
              pageSettled = false
              if (!url.isNullOrBlank()) {
                currentUrl = url
                pageUrlRef.set(url)
              }
            }

            override fun onReceivedHttpError(
              view: WebView?,
              request: WebResourceRequest?,
              errorResponse: WebResourceResponse?,
            ) {
              super.onReceivedHttpError(view, request, errorResponse)
              if (request?.isForMainFrame != true) return
              val code = errorResponse?.statusCode ?: return
              if (code < 400) return
              val url = request.url?.toString() ?: view?.url
              pageError = BrowserLoadError(
                kind = BrowserLoadError.Kind.HTTP,
                detail = errorResponse.reasonPhrase?.takeIf { it.isNotBlank() },
                statusCode = code,
                url = url,
              )
              loading = false
              pageSettled = false
              if (!url.isNullOrBlank()) {
                currentUrl = url
                pageUrlRef.set(url)
              }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
              super.onPageStarted(view, url, favicon)
              adblockInjectedKey.set(null)
              pageError = null
              if (!url.isNullOrBlank()) {
                currentUrl = url
                pageUrlRef.set(url)
              }
              loading = true
              pageSettled = false
              playingFrames = emptySet()
              if (freshNavigation) {
                // Drop the previous site's back/forward entry once the new
                // first page commits. This keeps toolbar Back on the first
                // page from jumping back to a different site, while later
                // navigations in this site still build real WebView history.
                runCatching { view?.clearHistory() }
                freshNavigation = false
              }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
              super.onPageCommitVisible(view, url)
              injectAdblock(view)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              super.onPageFinished(view, url)
              injectAdblock(view)
              if (!url.isNullOrBlank()) {
                currentUrl = url
                pageUrlRef.set(url)
              }
              val title = view?.title?.takeIf { it.isNotBlank() }
              if (title != null) pageTitle = title else if (url != null) pageTitle = UrlTools.hostLabel(url)
              loading = false
              if (pageError == null) pageSettled = true
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
              super.doUpdateVisitedHistory(view, url, isReload)
              injectAdblock(view)
              if (!url.isNullOrBlank()) {
                currentUrl = url
                pageUrlRef.set(url)
              }
              val title = view?.title?.takeIf { it.isNotBlank() }
              if (title != null) pageTitle = title
            }
          }
          webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
              progress = newProgress
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
              if (!title.isNullOrBlank()) pageTitle = title
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
              if (view == null) {
                callback?.onCustomViewHidden()
                return
              }
              if (fullscreenView != null) {
                callback?.onCustomViewHidden()
                return
              }
              fullscreenView = view
              fullscreenCallback = callback
            }

            override fun onHideCustomView() {
              finishFullscreen(notifyPage = false)
            }
          }
          webView = this
          // The WebView is created just after the first frame; a request
          // arriving before its first layout still waits through loadWhenLaidOut.
        }
      },
      onRelease = { view ->
        runCatching { CookieManager.getInstance().flush() }
        runCatching { view.stopLoading() }
        runCatching { view.destroy() }
        if (webView === view) webView = null
      },
    )
    val error = pageError
    if (error != null) {
      BrowserLoadErrorView(
        error = error,
        onRetry = { reloadPage() },
        onOpenBrowser = {
          openExternally(error.url ?: currentUrl.ifBlank { barUrl })
        },
      )
    }
    }
  }

    // Fullscreen player layer, above the toolbar and the whole browser page.
    if (fullscreenView != null) {
      AndroidView(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        factory = { ctx -> FrameLayout(ctx) },
        update = { holder ->
          val view = fullscreenView
          if (view != null && view.parent !== holder) {
            (view.parent as? ViewGroup)?.removeView(view)
            holder.removeAllViews()
            holder.addView(
              view,
              FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
              ),
            )
          }
        },
        onRelease = { holder ->
          val view = fullscreenView
          if (view != null && view.parent === holder) holder.removeView(view)
        },
      )
    }
  }

  if (request != null && openLinkOpen) {
    AlertDialog(
      onDismissRequest = { openLinkOpen = false },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Open link") },
      text = {
        Column {
          OutlinedTextField(
            value = linkDraft,
            onValueChange = { linkDraft = it; linkError = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Address") },
            isError = linkError != null,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = InkCard,
              unfocusedContainerColor = InkCard,
              focusedBorderColor = Lavender,
              unfocusedBorderColor = InkOutline,
              cursorColor = Lavender,
              focusedLabelColor = Lavender,
              unfocusedLabelColor = TextMuted,
              focusedTextColor = TextMain,
              unfocusedTextColor = TextMain,
            ),
          )
          if (linkError != null) {
            Spacer(Modifier.height(6.dp))
            Text(linkError ?: "", style = MaterialTheme.typography.labelSmall, color = com.finnuen.lemonary.ui.theme.ErrorRed)
          }
          Spacer(Modifier.height(6.dp))
          Text(
            "Use this to return to a page, or to open a site's sign-in page directly.",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val url = UrlTools.normalizeInput(linkDraft)
          if (url == null) {
            linkError = "Enter a valid http or https link."
          } else {
            openLinkOpen = false
            loadTyped(url)
          }
        }) { Text("Open", color = Lavender) }
      },
      dismissButton = {
        TextButton(onClick = { openLinkOpen = false }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  if (request != null && pickerOpen) {
    AlertDialog(
      onDismissRequest = { pickerOpen = false },
      containerColor = InkRaised,
      titleContentColor = TextMain,
      textContentColor = TextMuted,
      title = { Text("Choose a button on the page") },
      text = {
        if (pickerButtons.isEmpty()) {
          Text("No labelled buttons or links were found on this page. Wait for the page to finish loading and try again.")
        } else {
          Column {
            Text(
              "Picking one triggers that control directly. Use this when a tap keeps opening an ad or the wrong link.",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
              items(pickerButtons, key = { "${it.index}-${it.tag}" }) { button ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                      pickerOpen = false
                      triggerPageButton(button)
                    }
                    .padding(horizontal = 8.dp, vertical = 11.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = button.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMain,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(button.tag, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
              }
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { pickerOpen = false }) { Text("Cancel", color = TextMuted) }
      },
    )
  }

  DisposableEffect(Unit) {
    onDispose { runCatching { CookieManager.getInstance().flush() } }
  }
}


@Composable
private fun BrowserLoadErrorView(
  error: BrowserLoadError,
  onRetry: () -> Unit,
  onOpenBrowser: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Ink)
      .padding(horizontal = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.WarningAmber,
      contentDescription = null,
      tint = Lavender,
      modifier = Modifier.size(44.dp),
    )
    Spacer(Modifier.height(12.dp))
    Text(
      text = error.title,
      style = MaterialTheme.typography.headlineSmall,
      color = TextMain,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(8.dp))
    Surface(shape = RoundedCornerShape(10.dp), color = InkCard) {
      Text(
        text = error.typeLabel,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        style = MaterialTheme.typography.labelMedium,
        color = Lavender,
        fontWeight = FontWeight.SemiBold,
      )
    }
    Spacer(Modifier.height(12.dp))
    Text(
      text = error.message,
      style = MaterialTheme.typography.bodyMedium,
      color = TextMuted,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(8.dp))
    Text(
      text = error.providerHint,
      style = MaterialTheme.typography.bodyMedium,
      color = ErrorRed,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
    )
    error.detail?.takeIf { it.isNotBlank() }?.let { detail ->
      Spacer(Modifier.height(6.dp))
      Text(
        text = detail,
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
        textAlign = TextAlign.Center,
      )
    }
    Spacer(Modifier.height(20.dp))
    Button(
      onClick = onRetry,
      modifier = Modifier.fillMaxWidth().height(50.dp),
      shape = RoundedCornerShape(14.dp),
      colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = OnLavender),
    ) {
      Text("Retry", color = OnLavender, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
      onClick = onOpenBrowser,
      modifier = Modifier.fillMaxWidth().height(48.dp),
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, InkOutline),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = TextMain),
    ) {
      Text("Open in browser", color = TextMain)
    }
  }
}
