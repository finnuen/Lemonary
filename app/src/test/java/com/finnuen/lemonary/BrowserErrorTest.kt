package com.finnuen.lemonary

import com.finnuen.lemonary.ui.BrowserLoadError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserErrorTest {
  @Test
  fun certificateErrorNamesTypeAndProviderBlockHint() {
    val error = BrowserLoadError(
      kind = BrowserLoadError.Kind.CERTIFICATE,
      detail = "SSL error 3",
      url = "https://example.org/",
    )
    assertEquals("Certificate error", error.typeLabel)
    assertTrue(error.message.contains("invalid certificate"))
    assertEquals("It's possible your internet provider blocked this website.", error.providerHint)
  }

  @Test
  fun connectionErrorIncludesProviderBlockHint() {
    val error = BrowserLoadError(BrowserLoadError.Kind.NETWORK, "ERR_CONNECTION_REFUSED")
    assertEquals("Connection error", error.typeLabel)
    assertTrue(error.message.contains("check your internet connection", ignoreCase = true))
    assertEquals("It's possible your internet provider blocked this website.", error.providerHint)
  }

  @Test
  fun httpErrorShowsStatusCodeAndReason() {
    val error = BrowserLoadError(
      kind = BrowserLoadError.Kind.HTTP,
      detail = "Forbidden",
      statusCode = 403,
    )
    assertEquals("HTTP error 403", error.typeLabel)
    assertTrue(error.message.contains("HTTP 403"))
    assertTrue(error.message.contains("Forbidden"))
    assertEquals("It's possible your internet provider blocked this website.", error.providerHint)
  }
}
