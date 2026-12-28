package com.finnuen.lemonary

import com.finnuen.lemonary.data.DnsSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsSettingsTest {
  @Test
  fun labelsAndCustomSelection() {
    assertEquals("Internet provider", DnsSettings.label(DnsSettings.SYSTEM))
    assertEquals("Google", DnsSettings.label(DnsSettings.GOOGLE))
    assertEquals("Cloudflare", DnsSettings.label(DnsSettings.CLOUDFLARE))
    val selection = DnsSettings.customSelection(" 192.0.2.53 ")
    assertEquals("192.0.2.53", DnsSettings.customServer(selection))
    assertEquals("192.0.2.53", DnsSettings.label(selection))
  }

  @Test
  fun validatesIpHostnameAndDohUrl() {
    assertNull(DnsSettings.validateCustom("192.0.2.53"))
    assertNull(DnsSettings.validateCustom("2001:4860:4860::8888"))
    assertNull(DnsSettings.validateCustom("resolver.example.org"))
    assertNull(DnsSettings.validateCustom("https://resolver.example.org/dns-query"))
  }

  @Test
  fun rejectsBadCustomValues() {
    assertNotNull(DnsSettings.validateCustom(""))
    assertNotNull(DnsSettings.validateCustom("999.1.1.1"))
    assertNotNull(DnsSettings.validateCustom("http://resolver.example.org/dns-query"))
    assertNotNull(DnsSettings.validateCustom("not a dns"))
    assertTrue(DnsSettings.sameServer("Resolver.Example.org", " resolver.example.org "))
  }
}
