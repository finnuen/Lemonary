Direct download latest

Android        :  https://github.com/finnuen/Lemonary/releases/latest/download/Lemonary.apk

# Lemonary

Lemonary is a blank Android shelf for the manga and anime sites you already use. You add a site's name, main page and Library link, mark anime sites, sign in on the site's own page inside the app, and Lemonary reads the linked Library page (plus any Updates or History page you optionally link) into one dark interface. Reading and playback stay on the site, in its own reader or player.

![Lemonary Library and Browse screens](docs/screenshot.png)

Current version: **1.1**.

Lemonary ships no site links, site presets, catalogs or recommendations. Every address in the app is one the user pasted.

## What it does

- **Add any site with just its Library link.** Tap **+**, enter the site's name, main page and tick **Anime website** if it streams episodes. The site opens in Lemonary's browser with a **FINISH SETUP** bar: sign in, open the Library / followed-titles page, then tap the prominent **Add as library link** button (also available in the 3-dot browser menu). Lemonary returns to the site sheet with the Library URL saved and a note that `Update and history is based on library` — no separate Updates or History links are needed.
- **Library-based Updates and History.** Updates and History are built from Library progress changes; the site sheet only needs the Library link. Any existing stored list links are kept but are no longer shown for editing.
- **Library-derived Updates and History.** When a Library row's chapter/episode label advances after a baseline sync, Lemonary records an Update and a History row from that change. A progress increase first seen by the post-browser quick refresh is stored as an already-read Update so your own reading does not look like a new release. First sync never invents updates or history; bare totals such as `12` are ignored until a real chapter/episode pair appears.
- **Sign in on the real site** in the in-app browser. Lemonary can optionally save the login you type (encrypted on this phone) to fill the form later; the site's own page keeps the session.
- **Syncing pill in the header.** While a sync runs, a small outlined `Syncing` pill sits beside the Library count (or the screen title on other tabs). A bright segment travels around the pill's border; the active site and step stay in the accessibility label.
- **Library** shows cover cards from every linked Library page. Only the cover is rounded; the title and progress line are never clipped with it. Manga labels read `Chapter 1 / 176`; an `Anime website` reads `Episode 1 / 10` instead. Toggling the flag relabels existing entries immediately. When a site's card only gives a total (`12`), Lemonary borrows the newest matching progress from History (`Episode 2/12`) for display — even if that History row was hidden from the History tab.
- **Library bottom sheet.** The 3-line button in the Library header opens a bottom sheet with three tabs: **Filter**, **Sort** and **Display**. In Standard cards the two-line title slot is reserved so the `Chapter/Episode n / n` line always sits on the third row, even for one-line titles.
  - **Filter:** **Hide finished title** first (hides cards whose current/total pair shows 0 remaining; titles without a progress pair stay visible), then the hint `Tap and hold pill button to show more option.`, then `[All]` `[Anime]` `[Manga]` pills; tap selects a type, tap-and-hold opens a checklist of that group's sites to include/exclude. Below them is a wrapping row of visual group pills: `[All]` plus each custom group. Nothing selected or `All` shows every card; tapping a group filters to its cards, and tap-and-hold on a group pill offers **Rename** / **Delete**. Groups are stored on the phone only and never change anything on a site.
  - **Select mode:** tap-and-hold a Library card to start selecting; drag the finger to extend the selection range (hold near an edge to auto-scroll); tap cards to toggle them, **Select all/Deselect all** toggles every visible card, **Add to a group** opens a sheet with a checkbox per group, **+ New group** (focuses the name field) and **Add to group**. Tapping a group name adds only to that group; ticking several groups and tapping **Add to group** adds to all of them. **Ungroup** removes the selected cards from the active group when filtered, or opens a sheet listing the groups containing the selected cards with an exit icon per row when viewing All. System Back or **Cancel** exits select mode.
  - **Sort:** `Separate manga and anime` comes first and cycles on tap through `=` (off — manga and anime mixed together), `↓` Manga first and `↑` Anime first; it works alongside the active sort, so Manga first + Unread count sorts each media group by unread count with all manga first. Below it are `Title`, `Recently updated`, `Recently read`, `Unread count`; tapping the selected sort row reverses ascending/descending, tapping another row selects it with its default direction, and the arrow shows the current direction.
  - **Display:** one row of pills `[Standard]` `[Compact]` `[Thumbnail only]`; **Remove indicator from thumbnail** hides the top-left badge; grid size 2 / 3 / 4 columns. Compact and Thumbnail only use the same vertical and horizontal card spacing; Standard keeps a larger vertical gap. Sort, columns, display mode, indicator and filter choices are saved settings. Layout/display controls live only here, not in Settings; Sync all sites, Add site and Group duplicates live only in Settings.
  - Tapping the **Library** tab while already on Library opens this bottom sheet; tapping it from another tab only switches to Library.
- **Chapters or episodes left on the cover.** When a label has a current and total (`Chapter 1 / 176`, `Episode 1 / 10`), the badge sits flush in the cover's top-left corner and shows the site's own icon, a play triangle for anime (or an open book for manga), and just the number left. A card that only gives a latest chapter with no total (for example `Chapter 18.1` from a site with no tracker) shows a `⚠️ No tracker` pill in the same corner instead.
- **Media-aware filters.** Library, Updates and History offer `All`, `Anime`, each anime site, `Manga` and each manga site, omitting empty groups.
- **Playback** uses the site's own player in the in-app browser. Embedded players load in their frames, ad/tracker hosts are blocked, invisible click-hijack sheets are removed, fullscreen switches to immersive landscape, and closing the browser pauses playback while keeping the page warm for an instant reopen. Non-fullscreen playback keeps the screen on while any video/audio is playing. The browser toolbar shows the full current URL and follows single-page route changes. Android system Back closes the browser directly back to the tab you came from; the toolbar Back arrow walks the WebView's page history first and closes only at the first page (fullscreen exits first either way).
- **Updates** shows entries from linked updates pages and library-derived updates. Unread entries show a dot and an unread badge on the Updates tab; **Mark all as read** clears them. Left-swiping a row marks it read without removing it. Duplicate updates (same series, media type and chapter/episode from different sites) are folded into one row whose source line joins the sources with ` · `, for example `Site A · Site B · 2 days ago`.
- **History** merges reading/watch history from linked history pages and library-derived progress changes, grouped by day, with chapter/episode and time. Nested read-progress timestamps (`readAtFormatted`, `lastReadAt`, etc.) are preferred over catalogue dates.
- **Strict pull-to-refresh.** Pulling down on Library, Updates, History or Browse reloads and syncs all sites only after a long deliberate downward pull from the very top, and only on release. Short pulls, upward drags and normal scrolling never trigger it.
- **Background sync.** Settings → **Background sync** checks complete sites automatically every 12 hours by default (the `DD:HH` editor accepts down to 1 hour) using WorkManager with network + battery-not-low constraints and a short foreground-service notification. To keep it light, only sites due for a sync (never synced or older than half the interval) are processed; if nothing is due, no WebView or foreground service starts. Due sites are synced sequentially in one headless WebView; if the 7-minute budget runs out, a one-time catch-up work item continues later. Because Chromium suspends client-rendered pages while an app is in the background, background sync still needs **Display over other apps** permission; enabling the switch opens that system setting and turns sync on automatically after returning once granted. A **Battery optimization** action helps avoid Doze delays. Without overlay permission the worker skips WebView work and posts a reminder notification if allowed. Transient run failures retry with WorkManager backoff.
- **Sync reliability and visibility.** **Auto-retry failed feeds** (on by default) retries a timed-out/failed page once; sign-in walls, empty pages and successful reads are never retried. Browse shows a **Retry Library / Updates / History** chip for each failed feed. **Settings → Sync activity** lists recent outcomes per site/feed, including retries, empty pages, sign-in walls and errors.
- **Notifications.** **Notify new updates** asks for notification permission; background sync posts an alert when it discovers new unseen updates, and tapping it opens the Updates tab.
- **Search** is available on Library, Updates, History and Browse using the same search field.
- **Updates, History and Browse select mode.** Long-press a row to enter select mode; drag up/down to extend the selection range (with edge auto-scroll above the floating action bar); selected rows use a lavender highlight (no checkbox/check mark); tap toggles, **Select all/Deselect all** toggles visible rows, pull-to-refresh is disabled, and Back/Cancel exits. Updates offers **Read selected** (local seen state only); History offers **Delete selected** (hides from History while keeping rows for Library progress fallback); Browse offers **Sync selected** and **Remove selected** with confirmation. Browse groups sites into **Manga** above **Anime**.
- **Saved logins.** After a site login form is submitted, Lemonary can show a browser-style **Save login for `<site>`?** dialog. Saved username/email + password are encrypted on-device with Android Keystore; the site edit sheet has a **Saved login** section with Clear, and the browser menu has **Fill saved login** to fill the site's login fields (you still tap the site's Login button; no auto-submit). Deleting a source removes its saved login.
- **Ad blocking on/off and update.** Bundled StevenBlack hosts (MIT) plus downloaded EasyList/EasyPrivacy and uBlock Origin compiled rules support host, host+path, domain/third-party/type URL rules, exceptions, regex rules, generic and site-specific cosmetic selectors, procedural hiding with MutationObserver, and safe scriptlets. The larger rule files are not bundled: they download on first use from `finnuen/lemonary-adblock`, with the original upstream sources as fallback. Settings → **Ad blocking** turns blocking off; **Update blocklist** downloads fresh rules and swaps them in only on success. Invisible click-hijack sheets are always removed.
- **Backup and restore.** Settings → **Export backup** asks for a backup password (password + retype, with the warning `Forgetting password means the backup is unrecoverable`) and shows a checkbox **Include browser data in backups** (saved from the last use, on by default) inside the password dialog; it writes an encrypted `.lmb` file containing all sources, Library, visual groups, Updates, History, ignored pairs, sync log, settings and downloaded blocklist. With the checkbox on, site login cookies/sessions and saved logins are added; with it off, browser data stays on the phone and out of that backup, and restoring such a backup leaves existing browser data untouched. **Import backup** asks for the password and offers **Replace** or **Merge** (Merge keeps current data/settings and adds missing items; Replace restores everything including browser data when present). **Auto-backup** is off by default; enabling also shows the **Include browser data in backups** checkbox in its password dialog, then asks for a folder (for example `Lemonary` in phone storage), writes encrypted `lemonary-backup.lmb` and creates a new numbered `lemonary-backup (2).lmb` file on each re-enable instead of overwriting older backups. The Auto-backup row shows whether it is backing up browser data or app data only. Disabling auto-backup requires phone screen unlock, not the backup password. Cookies can expire; sites storing login tokens only in localStorage may still need sign-in.
- **Browsing data.** Settings → BROWSING has **Clear browsing data** (warns that all sites must sign in again, requires phone screen unlock, clears cookies/storage/cache/history) and **Clear browsing cache** (cache only, stays signed in).
- **Site icons fill their canvas.** The icon is drawn edge to edge inside the rounded square with a thin white outline around the canvas, and no white padding around the image. Icons come from the site's own icon links (falling back to its own `/favicon.ico`); no third-party favicon service is used.
- **Faster opening and syncing.** The in-app browser is a single warm WebView reused for every site and title, and the hidden sync pool is built right after the first frame so launch paints sooner. Reopening the same title page reuses the loaded page without reloading. Syncing loads a source's feeds in parallel in the hidden pool and polls adaptively instead of fixed sleeps; the extractor script is installed once per page, JSON captures are cached, and DOM scans are skipped when captured JSON already has the list. Adblock rules are indexed so each request only checks rules whose token or domain matches, and cosmetic injection is cached per host and applied once per document.
- **Duplicate review** lists groups that span more than one site and lets you split a wrong match. Manga and anime entries are never grouped together. Grouping only changes presentation.
- **Browse** lists your sites with their full main URL, lets you pin, edit, sync, clear the Updates list or remove them, shows `Needs library link · tap to continue` for incomplete sites, and shows per-feed Retry chips after failed reads.
- **Unified search in Browse.** The search bar filters sites locally while typing and, on submit, searches every added site through its own search form (generic discovery, no site-specific rules). Results use the same grid/visual settings as Library, with Manga above Anime, at most 3 rows per section and a `More...` button to show the rest; result cards show the site icon and name instead of the chapter-left badge. Tapping opens the title in the browser; sites whose search cannot be read get an **Open in browser** fallback.
- **Settings tab** (gear icon) holds sync, duplicate review, sync all sites, group duplicates, ad blocking, backup and About. **Show welcome tour again** replays the three-page first-run guide, which also appears once on a fresh install. The app uses normal system bars rather than edge-to-edge drawing.

## Adding a site

Open **Browse → +** (or *Add a site* from an empty tab). Give the site a name and its main page (for example `https://example.com/`) and tick **Anime website** if it streams episodes. After tapping **Add site**, the site opens in Lemonary's browser:

1. Sign in on the site and open its Library / followed titles page.
2. Tap **Add as library link** in the **FINISH SETUP** bar (or the 3-dot menu). Lemonary closes the browser and reopens the site sheet with the Library URL filled in and `Update and history is based on library` under it.
3. Review the Anime flag and tap **Save changes** (or dismiss the sheet; the link is already saved). A sync starts and fills Library, plus Updates and History from later Library progress changes.

The Edit site sheet can show and correct the Library link directly. Existing stored Updates/History links are preserved but no longer shown for editing; new Updates or History links are not offered from the browser menu.

Later, closing the browser after reading or watching refreshes that source's Library and History; use the refresh button, pull-to-refresh, *Sync now* in the site menu, or *Sync all sites* for a full sync. Sources are also synced at launch when their last sync is more than 15 minutes old.

### When a site misbehaves

- **A tap opens an ad instead of the site's own button.** Ad/tracker hosts, host+path rules, domain/third-party/type URL and regex rules with exceptions from the blocklist, EasyList, EasyPrivacy and uBlock Origin filters are blocked from loading; generic and site-specific cosmetic rules plus procedural hiding/scriptlets hide ad containers; invisible click-hijack sheets are removed automatically in the page and embedded player frames, so normal taps reach the real controls. If a site still hijacks a tap with a visible or differently shaped overlay, open the browser menu and choose **Choose a button on the page…**, then pick the control by its label (for example *Log in*). This triggers the page's own control directly.
- **A link goes to another website.** Cross-site link popups/navigations are allowed only when the full URL contains `auth` in any casing (covering `Auth`, `oauth`, `authorize`, etc.); that host is then trusted for the rest of the login flow. Every other cross-site link/popup is blocked silently with no prompt. User-typed links via **Open link…** still open; embedded player frames load normally.
- **A feed failed.** Browse shows a **Retry** chip for that feed; **Settings → Sync activity** explains what happened. A failed read never deletes stored rows.
- **You need a specific page.** Browser menu → **Open link…** lets you type an address.
- **Open in browser** in the same menu hands the current page to your default browser.

## How it reads a page

Lemonary does not scrape a site from raw HTTP and ships no parser for any particular site. For every linked page it:

1. Loads the page in a hidden, logged-in WebView pool (three workers; a source's feeds load in parallel) so the site's own client renders it. Background sync uses one sequential headless WebView attached to a full-size, nearly transparent overlay window (`alpha 0.01`) so Chromium renders pages while Lemonary is in the background.
2. Waits for the new document to start, then polls for a usable result. Before and after every extraction it rejects a sign-in redirect, so landing on the homepage or a login page is treated as **Sign in to sync**, never as library data.
3. Captures the JSON responses the page fetched while loading and looks for the list of title/cover/link objects. Nested progress objects (`readProgress`, `readingProgress`, `progress`, etc.) supply the read chapter and real read time; cover images are not downloaded in the foreground hidden readers.
4. Falls back to visible cards: repeated links with a cover, filtering out navigation, folder/status labels, chapter-only lines and progress percentages.

A non-empty list is accepted once its URL has stayed valid for a short settle window. A genuinely empty page waits longer before being reported, because single-page apps often finish loading their shell before their account data arrives.

A list page that renders correctly but is empty is a quiet note (for example *Updates page is empty*), not an error.

## What it does not do

- No extension system, no migration feature and no local source. Sites are added by link only.
- No native reader or player, no chapter/stream extraction, no downloads and no offline storage. Reading and playback happen on the site; Lemonary adds fullscreen and keep-screen-on handling for the WebView's own player.
- No hand-written site-specific ad rules or bypassing of DRM, paywalls, sign-in walls or Turnstile. Public EasyList/EasyPrivacy rules (network, host+path, generic URL patterns and generic cosmetic selectors) and StevenBlack hosts are applied generically; some first-party/inline or unlisted ads can still appear.
- No accounts, servers or catalogs for Lemonary itself. Data stays on the phone, and Android backup is disabled. Exported/auto backups are encrypted with the user's backup password; with **Include browser data in backups** on (default) they also contain cookies and saved logins, readable only by someone with the backup password. Forgetting the password means the backup is unrecoverable.
- Generic extraction is best-effort. A site that blocks embedded browsers, renders lists in canvas, or changes its markup can require the browser-only fallback or a later extractor improvement.
- A Library card whose site only gives a total episode count borrows progress from a matching History row for the same source. Without any synced history row for that title, it keeps the site's label (`12`) and shows no remaining-count badge. A site that only gives a latest chapter with no total shows `⚠️ No tracker` because the real total is not available on that page — a deliberate simplicity trade-off; most sites have a tracker. Derived Updates can also reflect read-progress changes on sites whose Library label behaves that way.
- Reusing the warm page only works when you reopen the same host and path. A different title still loads from the site's network, and the page is not refreshed until you press Reload or reopen a different page.
- Background sync is approximate, needs the **Display over other apps** permission, and shows a brief ongoing notification while it runs. Sites whose sessions expired are skipped until you sign in again in the browser. Saved-login capture is generic best-effort: 2FA, CAPTCHA, passkey/OAuth-only logins, and unusual forms may still need manual sign-in, and localStorage-only tokens are not captured in backups.

## Build

Requirements: JDK 21, Android SDK with API 37, and the Gradle wrapper included here.

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk21'
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -KeepVersion
```

The script runs unit tests, builds the debug APK and copies it to:

```text
build\Lemonary_v1.1.apk
```

Without `-KeepVersion` the second digit is bumped before building; `-Version 1.1` sets it explicitly. The version lives in `version.properties` and is read by the build.

Direct Gradle commands:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The APK is `app\build\outputs\apk\debug\app-debug.apk` before the script renames its copy.

Release builds are signed when a gitignored `keystore.properties` exists at the repository root (copy `keystore.properties.example` and point `storeFile` at the release keystore). Build and verify a signed release APK with:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -Release -KeepVersion
```

## License

Lemonary is licensed under the Apache License, Version 2.0. See `LICENSE` and `NOTICE`. The bundled StevenBlack host list keeps its MIT notice (`app/src/main/assets/blocklist_LICENSE.txt`). EasyList/EasyPrivacy and uBlock Origin adblock rules are not bundled in the APK: they are downloaded separately from `finnuen/lemonary-adblock` under their own GPLv3/CC BY-SA licenses; see `app/src/main/assets/adblock_LICENSE.txt`.

## Project layout

```text
app/src/main/assets/capture_hook.js       records JSON responses a page fetches
app/src/main/assets/feed_extractor.js     generic JSON-first, DOM-second feed reader
app/src/main/assets/tap_guard.js          click-hijack guard, cross-frame media pause + playback bridge
app/src/main/assets/search_watch.js       generic search-form discovery for unified Browse search
app/src/main/assets/blocklist.txt         bundled host blocklist (StevenBlack/hosts, MIT)
app/src/main/assets/blocklist_LICENSE.txt MIT license notice for the bundled host list
app/src/main/assets/adblock_LICENSE.txt   notice for separately downloaded adblock rules
app/src/main/java/com/finnuen/lemonary/
  MainActivity.kt                         entry point, normal system bars, cookie flush, resume refresh
  LemonaryViewModel.kt                    state, sync queue, settings, backups, update check, blocklist, tour
  data/                                   SQLite database/repository, models, settings store, backup codec/manager, duplicate grouping
  sync/                                   adaptive PageReader/PagePool, generic search runner, FeedSyncer, background worker/scheduler, redirect guard, update checker
  ui/                                     theme, five tabs (gear Settings), warm browser, Library bottom sheet, unified Browse search, Updates, History, Browse, Settings, Sync log, Welcome tour, strict pull refresh
  util/                                   chapter/episode labels, history-progress fallback, derived feed detection, update grouping, library ordering, search result shaping, indexed ad blocker/index/parser/updater, sync interval, favicon finder, time text, URL tools
app/src/test/                             JVM unit tests for the pure logic
version.properties                        VERSION and VERSION_CODE
build.ps1                                 version bump, tests, build, versioned APK copy
keystore.properties.example               release signing properties template (real file gitignored)
LICENSE                                   Apache License 2.0
NOTICE                                    copyright notice
docs/screenshot.png                       README screenshot (Library and Browse)
```
