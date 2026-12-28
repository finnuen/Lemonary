package com.finnuen.lemonary.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.finnuen.lemonary.data.FeedKind
import com.finnuen.lemonary.data.Source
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

internal tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

internal fun WebView.loadWhenLaidOut(url: String) {
  if (width > 0 && height > 0) {
    loadUrl(url)
    return
  }
  addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
    override fun onLayoutChange(
      v: View,
      left: Int,
      top: Int,
      right: Int,
      bottom: Int,
      oldLeft: Int,
      oldTop: Int,
      oldRight: Int,
      oldBottom: Int,
    ) {
      val wv = v as? WebView ?: return
      if (wv.width > 0 && wv.height > 0) {
        wv.removeOnLayoutChangeListener(this)
        runCatching { wv.loadUrl(url) }
      }
    }
  })
}

internal data class BrowserButton(val label: String, val tag: String, val index: Int)

internal const val LIST_BUTTONS_JS = """(function(){
  var all = Array.prototype.slice.call(document.querySelectorAll('button, a[href], [role="button"], input[type="submit"], input[type="button"]'));
  var out = [];
  for (var i = 0; i < all.length && out.length < 60; i++) {
    var el = all[i];
    var r = el.getBoundingClientRect();
    if (r.width < 8 || r.height < 8) continue;
    var label = (el.innerText || el.getAttribute('aria-label') || el.getAttribute('title') || el.value || '').replace(/\s+/g, ' ').trim();
    if (!label || label.length > 48) continue;
    out.push({ index: out.length, label: label, tag: el.tagName.toLowerCase() });
  }
  return JSON.stringify(out);
})()"""

internal const val PAUSE_MEDIA_JS = "window.__lemonaryPauseMedia && window.__lemonaryPauseMedia();"

internal fun samePageUrl(a: String?, b: String?): Boolean {
  if (a.isNullOrBlank() || b.isNullOrBlank()) return false
  return UrlTools.canonical(a) == UrlTools.canonical(b)
}

/**
 * Compares the host and path of two URLs, ignoring query and fragment. Some
 * sites add episode/audio query parameters to a title's URL after loading
 * (for example "?ep=2&audio=sub"), so the cached title page must still match
 * the library card's plain title URL.
 */
internal fun samePagePath(a: String?, b: String?): Boolean {
  if (a.isNullOrBlank() || b.isNullOrBlank()) return false
  return runCatching {
    val ua = Uri.parse(a)
    val ub = Uri.parse(b)
    val ha = ua.host?.lowercase()?.removePrefix("www.") ?: return false
    val hb = ub.host?.lowercase()?.removePrefix("www.") ?: return false
    if (ha != hb) return false
    val pa = (ua.path ?: "").trimEnd('/').ifEmpty { "/" }
    val pb = (ub.path ?: "").trimEnd('/').ifEmpty { "/" }
    pa == pb
  }.getOrDefault(false)
}

internal fun hostKey(url: String): String {
  return runCatching {
    Uri.parse(url).host?.lowercase()?.removePrefix("www.") ?: ""
  }.getOrDefault("").ifBlank { UrlTools.hostLabel(url).lowercase() }
}

internal data class BrowserLoadError(
  val kind: Kind,
  val detail: String? = null,
  val statusCode: Int? = null,
  val url: String? = null,
) {
  enum class Kind { NETWORK, CERTIFICATE, HTTP, OTHER }

  val typeLabel: String
    get() = when (kind) {
      Kind.NETWORK -> "Connection error"
      Kind.CERTIFICATE -> "Certificate error"
      Kind.HTTP -> "HTTP error ${statusCode ?: ""}".trim()
      Kind.OTHER -> "Page error"
    }

  val title: String get() = "Couldn't load this page"

  val message: String
    get() = when (kind) {
      Kind.NETWORK -> "The site could not be reached. Check your internet connection."
      Kind.CERTIFICATE ->
        "This site's security certificate is not valid for this address, or the site has a certificate problem. " +
          "Lemonary won't bypass an invalid certificate."
      Kind.HTTP ->
        "The site answered with HTTP ${statusCode ?: "error"}${if (!detail.isNullOrBlank()) " ($detail)" else ""}."
      Kind.OTHER ->
        "The page failed to load${if (!detail.isNullOrBlank()) ": $detail" else ""}."
    }

  val providerHint: String = "It's possible your internet provider blocked this website."

  companion object {
    fun fromWebError(code: Int, description: String?, url: String?): BrowserLoadError {
      val kind = when (code) {
        WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> Kind.CERTIFICATE
        WebViewClient.ERROR_HOST_LOOKUP,
        WebViewClient.ERROR_CONNECT,
        WebViewClient.ERROR_TIMEOUT,
        -> Kind.NETWORK
        else -> Kind.OTHER
      }
      val detail = listOfNotNull(
        description?.takeIf { it.isNotBlank() },
        if (code != 0) "code $code" else null,
      ).joinToString(" · ").takeIf { it.isNotBlank() }
      return BrowserLoadError(kind, detail, url = url)
    }
  }
}

@Composable
internal fun SetupBanner(
  source: Source,
  canAttach: Boolean,
  onAddLibraryLink: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().background(InkCard)) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    ) {
      Text(
        text = "FINISH SETUP",
        style = MaterialTheme.typography.labelSmall,
        color = Lavender,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = if (canAttach) {
          "Sign in if needed, open your Library / followed page, then tap Add as library link. Updates and History follow your Library automatically."
        } else {
          "Sign in if needed and open your Library / followed page on ${source.name}'s site to enable Add as library link. Updates and History follow your Library automatically."
        },
        style = MaterialTheme.typography.labelSmall,
        color = TextMain,
      )
      Spacer(Modifier.height(8.dp))
      Button(
        onClick = onAddLibraryLink,
        enabled = canAttach,
        modifier = Modifier.fillMaxWidth().height(40.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = Lavender,
          contentColor = OnLavender,
        ),
      ) {
        Text("Add as library link", color = OnLavender, fontWeight = FontWeight.SemiBold)
      }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(InkOutline))
  }
}

/** Receives the per-frame media playing state from tap_guard.js. */
internal class PlaybackBridge(
  private val onPlaying: (frameId: String, playing: Boolean) -> Unit,
) {
  @JavascriptInterface
  fun setPlaying(frameId: String?, playing: Boolean) {
    if (!frameId.isNullOrBlank()) onPlaying(frameId, playing)
  }
}

/** Write-only bridge from login_watch.js; never exposes saved credentials to pages. */
internal class LoginBridge(
  private val onCaptured: (host: String, username: String, password: String) -> Unit,
) {
  @JavascriptInterface
  fun captured(host: String?, username: String?, password: String?) {
    if (!host.isNullOrBlank() && !username.isNullOrBlank() && !password.isNullOrBlank()) {
      onCaptured(host, username, password)
    }
  }
}

@Composable
internal fun SourceLinkMenuItem(
  label: String,
  icon: ImageVector,
  kind: FeedKind,
  pageUrl: String,
  canAttach: Boolean,
  source: Source,
  onAdd: (FeedKind, String) -> Unit,
) {
  val existing = source.urlFor(kind)
  val alreadySet = !existing.isNullOrBlank() && samePageUrl(existing, pageUrl)
  val enabled = canAttach && !alreadySet
  val tint = if (enabled) TextMain else TextFaint
  DropdownMenuItem(
    text = { Text(label, color = tint) },
    leadingIcon = { Icon(icon, contentDescription = null, tint = if (enabled) TextMuted else TextFaint) },
    trailingIcon = if (alreadySet) {
      { Icon(Icons.Rounded.Check, contentDescription = "Linked", tint = Lavender) }
    } else {
      null
    },
    enabled = enabled,
    onClick = { onAdd(kind, pageUrl) },
  )
}

internal val FILL_LOGIN_JS = """(function(u,p){
  if (window.top !== window) return;
  var pw = document.querySelector('input[type="password"]');
  if (!pw) return;
  var form = pw.form || (pw.closest && pw.closest('form')) || document;
  var inputs = form.querySelectorAll('input');
  var user = null;
  for (var i = 0; i < inputs.length; i++) {
    var el = inputs[i];
    if (el === pw) continue;
    var type = (el.type || 'text').toLowerCase();
    if (type === 'password' || type === 'hidden' || type === 'submit' || type === 'button' ||
      type === 'checkbox' || type === 'radio' || type === 'file') continue;
    if (el.offsetWidth < 8 || el.offsetHeight < 8) continue;
    var hint = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.getAttribute('autocomplete') || '')).toLowerCase();
    if (type === 'email' || /user|email|e-mail|login|account/.test(hint)) { user = el; break; }
  }
  function setVal(el, val) {
    if (!el) return;
    try {
      var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      var desc = Object.getOwnPropertyDescriptor(proto, 'value');
      if (desc && desc.set) desc.set.call(el, val); else el.value = val;
    } catch (e) { el.value = val; }
    try {
      el.dispatchEvent(new Event('input', { bubbles: true }));
      el.dispatchEvent(new Event('change', { bubbles: true }));
    } catch (e) {}
  }
  if (user) setVal(user, u);
  setVal(pw, p);
})(__USER__, __PASS__)"""

@Composable
internal fun BrowserAction(
  icon: ImageVector,
  label: String,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(42.dp)) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (enabled) TextMain else TextFaint,
      modifier = Modifier.size(22.dp),
    )
  }
}
