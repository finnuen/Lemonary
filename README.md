Direct download latest

Android        :  https://github.com/finnuen/Lemonary/releases/latest/download/Lemonary.apk

# Lemonary

Lemonary is a simple, dark Android shelf for the manga and anime sites you already use. Add a site by pasting its link, sign in on the site's own page, and Lemonary keeps its Library, updates and history in one place. It ships with no site links, presets, catalogs or recommendations.

![Lemonary Library and Browse screens](docs/screenshot.png)

Current version: **1.11**.

## What it does

- **Add any site.** Tap **+**, enter a name and main page, and mark it as an anime site if it streams episodes. Sign in in the built-in browser, open your Library or followed-titles page, then tap **Add as library link**. Updates and History are built from your Library progress automatically.
- **Library.** Cover cards with a clean grid, sorting, filters, search and custom groups. Long-press to select cards, drag to select a range, and add them to groups.
- **Progress badges.** Cards show how many chapters or episodes are left when the site gives a current and total count. When no reliable total is available, the card shows **No tracker** instead of a guessed number.
- **Updates and History.** Unread updates, duplicate updates from different sites folded into one row, and history grouped by day.
- **Browse search.** Search your sites from one bar. Results use the Library layout, with Manga above Anime, and sites that cannot be searched get an **Open in browser** fallback.
- **Built-in browser.** A warm WebView with fullscreen video, keep-screen-on during playback, saved-login fill and ad/tracker blocking. Settings → BROWSING offers a DNS selector (Internet provider, Google, Cloudflare, or saved custom DNS/DoH). System Back closes the browser; toolbar Back walks page history.
- **Background sync.** Settings → **Auto-update every** checks your sites on a schedule and notifies you about new chapters or episodes. It needs **Display over other apps** permission and can be helped by allowing Lemonary to ignore battery optimization.
- **Ad blocking.** Bundled MIT host list works offline. Larger EasyList/EasyPrivacy and uBlock Origin rules download separately from `finnuen/lemonary-adblock`.
- **Backup.** Encrypted export/import and optional auto-backup, with browser data (cookies and saved logins) included by default.
- **Saved logins.** Optionally save a site login encrypted on the phone and fill it from the browser menu.

## How it works

Lemonary does not scrape sites from raw HTTP and has no per-site parsers. For each linked page it loads the page in a hidden, logged-in WebView, reads the JSON the site fetches or falls back to visible cards, and rejects sign-in walls so they never fill your Library. Reading and playback stay on the site; Lemonary does not download chapters or bypass paywalls, DRM or sign-in walls.

## Build

Requirements: JDK 21, Android SDK with API 37, and the included Gradle wrapper.

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk21'
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -KeepVersion
```

The script runs unit tests, builds the APK and copies it to `build\Lemonary_v1.11.apk`. Use `-Release` with a gitignored `keystore.properties` for a signed release APK. Direct check: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`.

## License

Lemonary is licensed under the Apache License, Version 2.0. See `LICENSE` and `NOTICE`. The bundled StevenBlack host list keeps its MIT notice; separately downloaded adblock rules keep their own GPLv3/CC BY-SA notices.
