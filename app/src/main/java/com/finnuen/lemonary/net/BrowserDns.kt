package com.finnuen.lemonary.net

import android.content.Context
import android.util.Log
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import coil.Coil
import coil.ImageLoader
import com.finnuen.lemonary.data.DnsSettings
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Installs the selected DNS setting for this process: a loopback HTTP proxy
 * used by every WebView (visible browser, hidden sync pool and background
 * worker) plus Coil cover/site-icon requests. Update checks and blocklist
 * downloads keep the system DNS.
 */
object BrowserDns {
  private const val TAG = "LemonaryDns"
  @Volatile private var proxy: LocalBrowserProxy? = null
  @Volatile private var installedSelection: String? = null

  // WebView's proxy controller keeps this executor and can post callbacks to it
  // later, so it must stay alive for the process lifetime.
  private val proxyExecutor = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "lemonary-dns-config").apply { isDaemon = true }
  }

  /** Makes the active proxied DNS match [selection], reconfiguring in place. */
  @Synchronized
  fun ensure(context: Context, selection: String) {
    val effective = if (DnsSettings.isActive(selection)) selection else DnsSettings.SYSTEM
    if (installedSelection == null && effective == DnsSettings.SYSTEM) {
      installedSelection = DnsSettings.SYSTEM
      return
    }
    if (installedSelection == effective) return
    val previous = proxy
    proxy = null
    runCatching { previous?.close() }
    try {
      if (effective == DnsSettings.SYSTEM) {
        clearWebViewProxy()
        Coil.setImageLoader(ImageLoader.Builder(context).build())
        installedSelection = effective
        Log.i(TAG, "DNS proxy off (Internet provider)")
        return
      }
      val local = LocalBrowserProxy(DnsResolver(effective))
      proxy = local
      if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
        val config = ProxyConfig.Builder()
          .addProxyRule("127.0.0.1:${local.port}")
          .build()
        val latch = CountDownLatch(1)
        ProxyController.getInstance().setProxyOverride(config, proxyExecutor) {
          Log.i(TAG, "WebView proxy ready on 127.0.0.1:${local.port} (${DnsSettings.label(effective)})")
          latch.countDown()
        }
        latch.await(3, TimeUnit.SECONDS)
      } else {
        Log.w(TAG, "ProxyController override is not supported by this WebView")
      }
      val imageLoader = ImageLoader.Builder(context)
        .okHttpClient {
          OkHttpClient.Builder()
            .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", local.port)))
            .build()
        }
        .build()
      Coil.setImageLoader(imageLoader)
      installedSelection = effective
    } catch (t: Throwable) {
      runCatching { proxy?.close() }
      proxy = null
      installedSelection = null
      Log.e(TAG, "Could not start DNS proxy", t)
    }
  }

  private fun clearWebViewProxy() {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
    val latch = CountDownLatch(1)
    runCatching {
      ProxyController.getInstance().clearProxyOverride(proxyExecutor) { latch.countDown() }
      latch.await(2, TimeUnit.SECONDS)
    }
  }
}
