package com.finnuen.lemonary

import com.finnuen.lemonary.sync.RedirectGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedirectGuardTest {
  @Test
  fun samePageIsNotARedirect() {
    assertFalse(RedirectGuard.isSignInRedirect("https://example.org/user/followed", "https://example.org/user/followed"))
    assertFalse(RedirectGuard.isSignInRedirect("https://example.org/user/followed/", "https://example.org/user/followed?x=1"))
  }

  @Test
  fun privatePageSentToRootIsASignInWall() {
    assertTrue(RedirectGuard.isSignInRedirect("https://example.org/user/followed", "https://example.org/"))
    assertTrue(RedirectGuard.isSignInRedirect("https://example.com/library", "https://example.com/"))
  }

  @Test
  fun loginRouteIsASignInWall() {
    assertTrue(RedirectGuard.isSignInRedirect("https://example.org/user/history", "https://example.org/login?next=/user/history"))
    assertTrue(RedirectGuard.isSignInRedirect("https://example.com/user/followed", "https://example.com/auth/signin"))
  }

  @Test
  fun privateSectionBouncedToPublicLandingIsASignInWall() {
    assertTrue(RedirectGuard.isSignInRedirect("https://example.com/user/followed", "https://example.com/browse"))
    assertTrue(RedirectGuard.isSignInRedirect("https://example.com/bookmarks", "https://example.com/home"))
  }

  @Test
  fun localePrefixKeepingThePrivateHintIsNotARedirect() {
    assertFalse(RedirectGuard.isSignInRedirect("https://example.com/user/followed", "https://example.com/en/user/followed"))
    assertFalse(RedirectGuard.isSignInRedirect("https://example.org/user/history", "https://www.example.org/user/history"))
  }

  @Test
  fun leavingTheHostIsASignInWall() {
    assertTrue(RedirectGuard.isSignInRedirect("https://example.org/user/followed", "https://accounts.google.com/o/oauth2"))
  }

  @Test
  fun publicPagesAreNotPrivateSections() {
    assertFalse(RedirectGuard.isSignInRedirect("https://example.com/browse", "https://example.com/discover"))
    assertFalse(RedirectGuard.isSignInRedirect("https://example.com/", "https://example.com/browse"))
  }

  @Test
  fun requestedPathContainingAuthIsNotALoginRedirect() {
    assertFalse(
      RedirectGuard.isSignInRedirect(
        "https://example.com/anime/auth/bookmarks",
        "https://example.com/anime/auth/bookmarks",
      ),
    )
    assertFalse(
      RedirectGuard.isSignInRedirect(
        "https://example.com/anime/auth",
        "https://example.com/en/anime/auth",
      ),
    )
    assertTrue(
      RedirectGuard.isSignInRedirect(
        "https://example.com/anime/auth",
        "https://example.com/home",
      ),
    )
    assertTrue(
      RedirectGuard.isSignInRedirect(
        "https://example.com/anime/auth/bookmarks",
        "https://example.com/login?next=/anime/auth/bookmarks",
      ),
    )
  }
}
