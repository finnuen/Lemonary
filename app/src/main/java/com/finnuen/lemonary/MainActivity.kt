package com.finnuen.lemonary

import android.graphics.Color
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import com.finnuen.lemonary.data.SettingsStore
import com.finnuen.lemonary.net.BrowserDns
import com.finnuen.lemonary.ui.LemonaryApp
import com.finnuen.lemonary.ui.theme.LemonaryTheme

class MainActivity : ComponentActivity() {
  private val viewModel: LemonaryViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // A normal non-fullscreen window: Android reserves the notification bar
    // and navigation bar outside the app content instead of drawing over it.
    WindowCompat.setDecorFitsSystemWindows(window, true)
    window.statusBarColor = Color.parseColor("#0E0E12")
    window.navigationBarColor = Color.parseColor("#121218")
    val initialTab = if (intent?.getBooleanExtra("open_updates", false) == true) "UPDATES" else null
    // A DNS restart relaunches this activity in the same process; make the
    // process' proxy match the saved setting before any WebView is built.
    BrowserDns.ensure(this, SettingsStore(this).settings.value.dnsProvider)
    setContent {
      LemonaryTheme {
        LemonaryApp(viewModel, initialTab = initialTab)
      }
    }
  }

  override fun onResume() {
    super.onResume()
    // Background sync or a restored backup may have changed local data while paused.
    viewModel.refreshFromStore()
  }

  override fun onPause() {
    super.onPause()
    runCatching { CookieManager.getInstance().flush() }
  }
}
