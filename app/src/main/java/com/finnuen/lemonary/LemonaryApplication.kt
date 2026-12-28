package com.finnuen.lemonary

import android.app.Application
import com.finnuen.lemonary.data.DnsSettings
import com.finnuen.lemonary.data.SettingsStore
import com.finnuen.lemonary.net.BrowserDns

class LemonaryApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    val settings = SettingsStore(this).settings.value
    BrowserDns.ensure(this, settings.dnsProvider)
  }
}
