/*
 * Generic feed reader. It runs inside the page after the site's own client has
 * rendered it. Two strategies, best first:
 *
 *   1. Read JSON responses the page fetched while loading (capture_hook.js).
 *   2. Read visible cards: repeated links with a cover and a title.
 *
 * No site names or site-specific selectors appear here. The result is a JSON
 * string: { items, mode, login, truncated, domCount, captured }.
 *
 * Repeated polls reuse cached per-response JSON extraction and a short-lived
 * DOM extraction cache (invalidated by mutations and a 500 ms TTL); DOM work
 * is skipped entirely when captured JSON already supplies 3+ usable items.
 */
window.__lemonaryExtract = function () {
  var MAX_ITEMS = 80;
  var origin = location.origin;
  var host = location.hostname.replace(/^www\./, '');

  function clean(value) {
    if (value === null || value === undefined) return '';
    return String(value).replace(/\s+/g, ' ').trim();
  }

  function absUrl(value) {
    if (!value) return '';
    try {
      var u = new URL(String(value).trim(), location.href);
      if (u.protocol !== 'http:' && u.protocol !== 'https:') return '';
      return u.href;
    } catch (e) {
      return '';
    }
  }

  function isImageUrl(value) {
    if (!value) return false;
    var v = String(value).trim();
    return v.indexOf('data:image') === 0 || /\.(jpe?g|png|webp|gif|avif)(\?|#|$)/i.test(v);
  }

  // ------------------------------------------------------------ JSON reader

  function textOf(value) {
    if (typeof value === 'string') return clean(value);
    if (typeof value === 'number' && isFinite(value)) return clean(value);
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      var keys = ['title', 'name', 'label', 'en', 'english', 'romaji', 'value'];
      for (var i = 0; i < keys.length; i++) {
        var v = value[keys[i]];
        if (typeof v === 'string' && clean(v)) return clean(v);
        if (typeof v === 'number' && isFinite(v)) return clean(v);
      }
    }
    return '';
  }

  function subObjects(o) {
    var keys = ['manga', 'comic', 'series', 'title', 'media', 'webtoon', 'book', 'item', 'entry', 'target'];
    var out = [];
    for (var i = 0; i < keys.length; i++) {
      var v = o[keys[i]];
      if (v && typeof v === 'object' && !Array.isArray(v)) out.push(v);
    }
    return out;
  }

  function pickTitle(o) {
    var direct = ['title', 'manga_title', 'comic_title', 'series_title', 'mangaTitle', 'comicTitle',
      'seriesTitle', 'title_name', 'english_title', 'englishTitle', 'romaji_title', 'name'];
    for (var i = 0; i < direct.length; i++) {
      var t = textOf(o[direct[i]]);
      if (t) return t;
    }
    var subs = subObjects(o);
    for (var j = 0; j < subs.length; j++) {
      var s = textOf(subs[j]);
      if (s) return s;
    }
    return '';
  }

  function urlFrom(value) {
    if (typeof value === 'string') {
      var v = value.trim();
      if (!v) return '';
      if (v.charAt(0) === '/' || /^https?:\/\//i.test(v)) return absUrl(v);
      return '';
    }
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      var keys = ['url', 'href', 'link', 'permalink', 'path', 'web_url', 'view_url', 'read_url'];
      for (var i = 0; i < keys.length; i++) {
        var u = urlFrom(value[keys[i]]);
        if (u) return u;
      }
    }
    return '';
  }

  function pickUrl(o) {
    var direct = ['url', 'href', 'link', 'permalink', 'web_url', 'view_url', 'read_url', 'manga_url', 'comic_url'];
    for (var i = 0; i < direct.length; i++) {
      var u = urlFrom(o[direct[i]]);
      if (u) return u;
    }
    var subs = subObjects(o);
    for (var j = 0; j < subs.length; j++) {
      var su = pickUrlShallow(subs[j]);
      if (su) return su;
    }
    return '';
  }

  function pickUrlShallow(o) {
    var keys = ['url', 'href', 'link', 'permalink', 'path', 'web_url', 'view_url', 'read_url'];
    for (var i = 0; i < keys.length; i++) {
      var u = urlFrom(o[keys[i]]);
      if (u) return u;
    }
    // Some payloads put the chapter link inside a nested chapter object.
    if (o.chapter && typeof o.chapter === 'object') {
      for (var j = 0; j < keys.length; j++) {
        var cu = urlFrom(o.chapter[keys[j]]);
        if (cu) return cu;
      }
    }
    return '';
  }

  function coverFrom(value) {
    if (typeof value === 'string') {
      var v = value.trim();
      if (!v) return '';
      if (/^https?:\/\//i.test(v) || v.charAt(0) === '/' || v.indexOf('//') === 0) {
        // Covers can be extensionless CDN URLs; accept any absolute-ish path.
        return usableImageUrl(v);
      }
      return '';
    }
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      var keys = ['large', 'medium', 'original', 'url', 'src', 'image', 'small', 'thumbnail'];
      for (var i = 0; i < keys.length; i++) {
        var c = coverFrom(value[keys[i]]);
        if (c) return c;
      }
    }
    return '';
  }

  function pickCover(o) {
    var keys = ['poster', 'cover', 'cover_url', 'coverUrl', 'image', 'image_url', 'imageUrl', 'thumbnail',
      'thumbnail_url', 'thumbnailUrl', 'thumb', 'img', 'picture', 'poster_url', 'posterUrl'];
    for (var i = 0; i < keys.length; i++) {
      var c = coverFrom(o[keys[i]]);
      if (c) return c;
    }
    var subs = subObjects(o);
    for (var j = 0; j < subs.length; j++) {
      var sub = subs[j];
      for (var k = 0; k < keys.length; k++) {
        var sc = coverFrom(sub[keys[k]]);
        if (sc) return sc;
      }
    }
    return '';
  }

  function progressObjects(o) {
    var keys = ['readProgress', 'readingProgress', 'read_progress', 'reading_progress', 'progress',
      'readState', 'read_state', 'userProgress', 'user_progress', 'readingState',
      'chapterProgress', 'chapter_progress', 'episodeProgress', 'episode_progress'];
    var holders = [o].concat(subObjects(o));
    var out = [];
    for (var h = 0; h < holders.length; h++) {
      for (var i = 0; i < keys.length; i++) {
        var v = holders[h][keys[i]];
        if (v && typeof v === 'object' && !Array.isArray(v)) out.push(v);
      }
    }
    return out;
  }

  function chapterNumber(value) {
    if (typeof value === 'number' && isFinite(value)) return String(value);
    if (typeof value === 'string') {
      var s = clean(value);
      if (!s) return '';
      var m = /^(?:(?:last|latest|current|new|read)\s+)?(?:chapter|ch\.?|episode|eps?\.?|ep\.?)?\s*:?\s*(\d+(?:\.\d+)?)(?:\s*(?:\/|of|out\s+of)\s*\d+(?:\.\d+)?)?$/i.exec(s);
      if (m) return m[1];
    }
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      var keys = ['number', 'no', 'chapter', 'episode', 'value', 'chapterNumber', 'episodeNumber'];
      for (var i = 0; i < keys.length; i++) {
        var n = chapterNumber(value[keys[i]]);
        if (n) return n;
      }
    }
    return '';
  }

  function firstChapterNumber(o, keys) {
    if (!o) return '';
    for (var i = 0; i < keys.length; i++) {
      var n = chapterNumber(o[keys[i]]);
      if (n) return n;
    }
    return '';
  }

  /** Read chapter ("chapter") plus total/latest count from a nested progress object. */
  function readProgressSubtitle(o) {
    var progress = progressObjects(o);
    var readKeys = ['chapter', 'readChapter', 'read_chapter', 'lastReadChapter', 'last_read_chapter',
      'currentChapter', 'current_chapter', 'readingChapter', 'reading_chapter', 'chapterNumber', 'chapter_number',
      'episode', 'readEpisode', 'read_episode', 'lastReadEpisode', 'last_read_episode',
      'currentEpisode', 'current_episode', 'readingEpisode', 'reading_episode', 'episodeNumber', 'episode_number',
      'read', 'current', 'number', 'no'];
    var totalKeys = ['latestChapter', 'latest_chapter', 'lastChapter', 'last_chapter', 'totalChapters',
      'total_chapters', 'chapterCount', 'chapter_count', 'chaptersCount', 'chapters_count', 'totalChapter',
      'chaptersTotal', 'chapters_total', 'totalChapterCount', 'total_chapter_count', 'latestChapterNumber',
      'latest_chapter_number', 'maxChapter', 'max_chapter', 'episodes', 'episodesTotal', 'episodes_total',
      'episodeCount', 'episode_count', 'episodesCount', 'episodes_count', 'latestEpisode', 'latest_episode',
      'lastEpisode', 'last_episode', 'totalEpisodes', 'total_episodes', 'totalEpisode', 'total_episode',
      'total', 'count'];
    var topReadKeys = ['readChapter', 'read_chapter', 'lastReadChapter', 'last_read_chapter',
      'currentChapter', 'current_chapter', 'readingChapter', 'reading_chapter', 'chapterNumber', 'chapter_number',
      'readEpisode', 'read_episode', 'lastReadEpisode', 'last_read_episode', 'currentEpisode', 'current_episode',
      'readingEpisode', 'reading_episode', 'episodeNumber', 'episode_number'];
    for (var i = 0; i < progress.length; i++) {
      var p = progress[i];
      var read = firstChapterNumber(p, readKeys);
      if (!read) continue;
      var total = firstChapterNumber(p, totalKeys) || firstChapterNumber(o, totalKeys);
      if (total) return 'Chapter ' + read + ' / ' + total;
      return 'Chapter ' + read;
    }
    var topRead = firstChapterNumber(o, topReadKeys);
    if (topRead) {
      var topTotal = firstChapterNumber(o, totalKeys);
      if (topTotal) return 'Chapter ' + topRead + ' / ' + topTotal;
      return 'Chapter ' + topRead;
    }
    return '';
  }

  function chapterText(value) {
    if (value && typeof value === 'object' && !Array.isArray(value)) {
      var keys = ['number', 'no', 'chapter', 'index', 'name', 'title', 'label'];
      for (var i = 0; i < keys.length; i++) {
        var t = chapterText(value[keys[i]]);
        if (t) return t;
      }
      return '';
    }
    if (typeof value === 'number' && isFinite(value)) return 'Chapter ' + value;
    if (typeof value !== 'string') return '';
    var s = clean(value);
    if (!s) return '';
    if (/^\d+(\.\d+)?$/.test(s)) return 'Chapter ' + s;
    return s;
  }

  function pickSubtitle(o) {
    var progressSubtitle = readProgressSubtitle(o);
    if (progressSubtitle) return progressSubtitle;
    var keys = ['chapter', 'chapter_title', 'chapterTitle', 'chapter_name', 'chapterName',
      'latestChapter', 'latest_chapter', 'latest_chapter_name', 'latestChapterName', 'latestChapterTitle',
      'last_chapter', 'lastChapter', 'readingChapter', 'read_chapter', 'readChapter', 'currentChapter',
      'current_chapter', 'latestEpisode', 'latest_episode', 'lastEpisode', 'last_episode', 'episode',
      'episodeNumber', 'episode_number', 'currentEpisode', 'current_episode', 'progressText', 'progress'];
    for (var i = 0; i < keys.length; i++) {
      var v = o[keys[i]];
      var t = chapterText(v);
      if (t) return t;
    }
    var subs = subObjects(o);
    for (var j = 0; j < subs.length; j++) {
      for (var k = 0; k < keys.length; k++) {
        var t2 = chapterText(subs[j][keys[k]]);
        if (t2) return t2;
      }
      if (subs[j].latest_chapter && typeof subs[j].latest_chapter === 'object') {
        var lt = chapterText(subs[j].latest_chapter);
        if (lt) return lt;
      }
    }
    return '';
  }

  function metaValue(value) {
    if (value === null || value === undefined) return '';
    if (typeof value === 'number' && isFinite(value)) {
      var ms = value > 100000000000 ? value : value * 1000;
      try { return new Date(ms).toISOString(); } catch (e) { return ''; }
    }
    if (typeof value === 'string') {
      var s = clean(value);
      if (!s) return '';
      if (/^\d{10,13}$/.test(s)) {
        var n = Number(s);
        var m = n > 100000000000 ? n : n * 1000;
        try { return new Date(m).toISOString(); } catch (e) { return s; }
      }
      return s;
    }
    return '';
  }

  function readProgressMeta(o) {
    var progress = progressObjects(o);
    if (!progress.length) return '';
    var keys = ['readAtFormatted', 'readAt', 'read_at', 'lastReadAtFormatted', 'lastReadAt', 'last_read_at',
      'readTimeFormatted', 'readTime', 'readDateFormatted', 'readDate', 'read_date',
      'lastViewedAt', 'last_viewed_at', 'timeFormatted', 'time'];
    for (var i = 0; i < progress.length; i++) {
      for (var k = 0; k < keys.length; k++) {
        var m = metaValue(progress[i][keys[k]]);
        if (m) return m;
      }
    }
    return '';
  }

  function pickMeta(o) {
    // A nested read-progress timestamp is the actual read time; prefer it over
    // top-level createdAt/updatedAt timestamps on catalogue-shaped payloads.
    var progressMeta = readProgressMeta(o);
    if (progressMeta) return progressMeta;
    var keys = ['time', 'timeFormatted', 'readAtFormatted', 'readAt', 'read_at', 'lastReadAt', 'last_read_at',
      'date', 'dateFormatted', 'createdAtFormatted', 'created_at', 'createdAt',
      'updatedAtFormatted', 'updated_at', 'updatedAt', 'timestamp', 'chapterUpdatedAtFormatted'];
    for (var i = 0; i < keys.length; i++) {
      var m = metaValue(o[keys[i]]);
      if (m) return m;
    }
    var subs = subObjects(o);
    for (var j = 0; j < subs.length; j++) {
      for (var k = 0; k < keys.length; k++) {
        var m2 = metaValue(subs[j][keys[k]]);
        if (m2) return m2;
      }
    }
    return '';
  }

  function fromObject(o) {
    if (!o || typeof o !== 'object' || Array.isArray(o)) return null;
    var title = pickTitle(o);
    if (!title || title.length < 2) return null;
    var url = pickUrl(o);
    // Do not treat a chapter/reader URL nested in a chapter object as the title URL when a better one exists.
    var cover = pickCover(o);
    if (!url && !cover) return null;
    var subtitle = pickSubtitle(o);
    var meta = pickMeta(o);
    // Reject obvious non-catalogue objects such as comments or users: they have text but no cover/url pair.
    if (!cover && !subtitle) return null;
    var score = 1;
    if (cover) score += 2;
    if (url) score += 2;
    if (subtitle) score += 1;
    if (meta) score += 1;
    if (url && cover && title) score += 1;
    return {
      score: score,
      item: {
        title: title.slice(0, 300),
        url: url,
        cover: cover,
        lines: [subtitle, meta].filter(function (v) { return !!v; })
      }
    };
  }

  function collectArrays(node, depth, out, seen) {
    if (!node || typeof node !== 'object' || depth > 6) return;
    if (seen.indexOf(node) >= 0) return;
    seen.push(node);
    if (Array.isArray(node)) {
      if (node.length > 0 && node.length <= 200 && typeof node[0] === 'object' && node[0] !== null && !Array.isArray(node[0])) {
        out.push(node);
      }
      for (var i = 0; i < Math.min(node.length, 30); i++) collectArrays(node[i], depth + 1, out, seen);
      return;
    }
    var keys = Object.keys(node);
    for (var k = 0; k < keys.length && k < 60; k++) {
      var v = node[keys[k]];
      if (v && typeof v === 'object') collectArrays(v, depth + 1, out, seen);
    }
  }

  function extractCapturedCap(cap) {
    var arrays = [];
    collectArrays(cap.data, 0, arrays, []);
    var best = null;
    for (var a = 0; a < arrays.length; a++) {
      var arr = arrays[a];
      var mapped = [];
      for (var i = 0; i < arr.length; i++) {
        var m = fromObject(arr[i]);
        if (m) mapped.push(m);
      }
      if (mapped.length === 0) continue;
      var ratio = mapped.length / arr.length;
      if (ratio < 0.5) continue;
      var total = 0;
      for (var t = 0; t < mapped.length; t++) total += mapped[t].score;
      var avg = total / mapped.length;
      if (avg < 4.5) continue;
      var score = avg * Math.min(arr.length, 25) * ratio;
      var u = String(cap.url || '').toLowerCase();
      if (/(library|bookmark|follow|history|reading|notification|update|feed|collection|list)/.test(u)) score *= 1.6;
      var query = String(window.__lemonarySearchQuery || '').toLowerCase();
      if (query && /(search|query|find|filter|lookup)/.test(u)) score *= 1.8;
      if (query && u.indexOf(encodeURIComponent(query).toLowerCase()) >= 0) score *= 1.5;
      if (arr.length === 1) score *= 0.55;
      if (!best || score > best.score) {
        best = {
          score: score,
          url: cap.url,
          items: mapped.map(function (x) { return x.item; })
        };
      }
    }
    return best;
  }

  function fromCaptured() {
    var list = Array.isArray(window.__lemonaryCaptured) ? window.__lemonaryCaptured : [];
    var start = Math.max(0, list.length - 14);
    var capCache = window.__lemonaryCapturedCache;
    if (!capCache && typeof WeakMap === 'function') {
      capCache = new WeakMap();
      window.__lemonaryCapturedCache = capCache;
    }
    var best = null;
    for (var c = start; c < list.length; c++) {
      var cap = list[c];
      if (!cap || cap.data === undefined) continue;
      // Search mode ignores responses captured before the query was submitted,
      // so stale home-page lists can never masquerade as search results.
      if (cap.__beforeSearch) continue;
      var found = capCache ? capCache.get(cap) : undefined;
      if (found === undefined) {
        found = extractCapturedCap(cap);
        if (capCache) capCache.set(cap, found);
      }
      if (found && (!best || found.score > best.score)) best = found;
    }
    return best;
  }

  // ------------------------------------------------------------- DOM reader

  var SKIP_PATH = /^\/(login|signin|sign-in|logout|register|signup|sign-up|forgot-password|auth|user\/login|user\/register)(\/|$)/i;
  var BAD_EXT = /\.(css|js|mjs|json|xml|pdf|zip|png|jpe?g|webp|gif|svg|ico|woff2?)(\?|#|$)/i;
  var NON_TITLE = /^(read( now| online| more)?|continue|view( all| more)?|latest|follow|following|unfollow|bookmark|bookmarked|save|saved|remove|delete|more|next|prev|previous|comments?|reviews?|report|share|login|log in|sign in|sign up|register|forgot password|all|home|browse|library|history|notifications?|settings?|profile|search|menu|close|open|eye|heart|like|reading|completed|ongoing|finished|on-hold|on hold|hiatus|on hiatus|dropped|plan to read|currently reading|want to read|select|manage folders|advanced|added|updated|start reading|manga|manhwa|manhua|webtoon|novel|other|comic|comics|tv short|tv|movie|ova|ona|special|music)$/i;
  var CHAPTER_LIKE = /^(?:(?:ch(?:apter)?\.?|ep(?:isode)?\.?|vol(?:ume)?\.?)\s*#?\s*(?:[\d.]+|n\s*\/\s*a|na|unknown|\?+|-+)(?:\s*[-–—:|/]|\s|$)|#\s*\d+)/i;
  var TITLE_PROGRESS_PREFIX = /^\s*(?:(?:last|latest|current|new|read|reading)\s+)?(?:chapter|ch\.?|episode|ep\.?|volume|vol\.?|progress)\s*[:#-]?\s*(?:\d+(?:\.\d+)?|n\s*\/\s*a|na|unknown|\?+)?\s*[-\u2013\u2014:|]\s*/i;
  var GENERIC_ALT = /^(cover|image|poster|thumbnail|thumb|manga|comic|banner|avatar|logo|book)$/i;

  function stripTitleProgressPrefix(value) {
    var t = clean(value);
    if (!t) return '';
    var stripped = clean(t.replace(TITLE_PROGRESS_PREFIX, ''));
    return stripped.length >= 2 ? stripped : t;
  }

  function usableHref(href) {
    if (!href) return false;
    try {
      var u = new URL(href);
      if (u.protocol !== 'http:' && u.protocol !== 'https:') return false;
      if (u.hostname.replace(/^www\./, '') !== host) return false;
      if (BAD_EXT.test(u.pathname)) return false;
      if (SKIP_PATH.test(u.pathname)) return false;
      if (u.pathname === '/' || u.pathname === '') return false;
      return true;
    } catch (e) {
      return false;
    }
  }

  function insideChrome(el) {
    return !!(el.closest && el.closest('nav, header, footer, [role="navigation"], [role="banner"], [role="contentinfo"], [data-nav-page]'));
  }

  function looksLikeSiteChrome(el) {
    try {
      if (!el) return false;
      if (el.hasAttribute && (el.hasAttribute('data-nav-page') || el.hasAttribute('data-nav') || el.hasAttribute('data-tip'))) return true;
      var node = el;
      for (var depth = 0; depth < 3 && node && node !== document.body; depth++, node = node.parentElement) {
        var cls = (typeof node.className === 'string' ? node.className : (node.getAttribute ? (node.getAttribute('class') || '') : '')) + ' ' + (node.id || '');
        if (/(^|[\s_-])(logo|brand|navbar|navigation|menu|sidebar|header|footer|breadcrumb|topbar|bottombar|tabbar|guide|drawer|masthead)([\s_-]|$)/i.test(cls)) return true;
      }
      var aria = (el.getAttribute && (el.getAttribute('aria-label') || el.getAttribute('title') || '')) || '';
      if (/^(home|back|menu|close|search|settings|profile|login|sign in|sign up|logo)$/i.test(clean(aria))) return true;
    } catch (e) {}
    return false;
  }

  // Lazy-loading galleries often put a data: placeholder in src and the real
  // cover in data-src/data-srcset or a picture source. Gather every candidate
  // and skip placeholders instead of stopping at the first non-empty attribute.
  var PLACEHOLDER_TOKENS = {
    blank: 1, placeholder: 1, spacer: 1, loading: 1, lazy: 1, lazyplace: 1,
    transparent: 1, pixel: 1, '1x1': 1, dummy: 1, empty: 1
  };

  function looksLikePlaceholder(u) {
    var name = '';
    try { name = decodeURIComponent((u.pathname || '').split('/').pop() || ''); } catch (e) { name = (u.pathname || '').split('/').pop() || ''; }
    var stem = name.toLowerCase().replace(/\.[a-z0-9]+$/i, '');
    if (!stem) return false;
    var parts = stem.split(/[_\-.\s]+/);
    for (var i = 0; i < parts.length; i++) {
      if (PLACEHOLDER_TOKENS[parts[i]]) return true;
    }
    return false;
  }

  function usableImageUrl(value) {
    if (!value) return '';
    var v = String(value).trim();
    if (!v) return '';
    var m = /^url\((.*)\)$/i.exec(v);
    if (m) {
      v = m[1].trim().replace(/^['"]|['"]$/g, '').trim();
      if (!v) return '';
    }
    if (/^(?:data:|blob:|about:|javascript:)/i.test(v)) return '';
    var resolved = absUrl(v);
    if (!resolved) return '';
    try {
      if (looksLikePlaceholder(new URL(resolved))) return '';
    } catch (e) {}
    return resolved;
  }

  function firstSrcsetUrl(value) {
    if (!value) return '';
    var parts = String(value).split(',');
    for (var i = 0; i < parts.length; i++) {
      var u = (parts[i] || '').trim().split(/\s+/)[0] || '';
      if (usableImageUrl(u)) return u;
    }
    return '';
  }

  function backgroundImageOf(el) {
    if (!el || !el.getAttribute) return '';
    var attrs = ['data-background-image', 'data-background', 'data-bg', 'data-bg-src', 'data-cover'];
    for (var i = 0; i < attrs.length; i++) {
      var a = usableImageUrl(el.getAttribute(attrs[i]));
      if (a) return a;
    }
    var style = el.getAttribute('style') || '';
    var m = /background(?:-image)?\s*:[^;]*url\(\s*['"]?([^'")]+)['"]?\s*\)/i.exec(style);
    if (m) return usableImageUrl(m[1]);
    return '';
  }

  function imageSrc(img) {
    if (!img) return '';
    // Explicit lazy-load attributes describe the intended cover, so prefer
    // them over currentSrc/src which may still hold a low-res placeholder.
    var lazy = [];
    function addLazy(value) { if (value) lazy.push(value); }
    var attrs = ['data-src', 'data-lazy-src', 'data-original', 'data-original-src', 'data-url',
      'data-lazy', 'data-echo', 'data-img', 'data-image', 'data-lazyload', 'data-bg-src', 'data-cover'];
    for (var i = 0; i < attrs.length; i++) addLazy(img.getAttribute(attrs[i]));
    addLazy(firstSrcsetUrl(img.getAttribute('data-srcset')));
    addLazy(firstSrcsetUrl(img.getAttribute('srcset')));
    var picture = img.closest ? img.closest('picture') : null;
    var source = picture ? picture.querySelector('source[srcset], source[data-srcset]') : null;
    if (source) {
      addLazy(firstSrcsetUrl(source.getAttribute('data-srcset')));
      addLazy(firstSrcsetUrl(source.getAttribute('srcset')));
    }
    addLazy(backgroundImageOf(img));
    for (var c = 0; c < lazy.length; c++) {
      var fromLazy = usableImageUrl(lazy[c]);
      if (fromLazy) return fromLazy;
    }
    var w = Number(img.getAttribute('width') || 0);
    var h = Number(img.getAttribute('height') || 0);
    if ((w > 0 && w < 24) || (h > 0 && h < 24)) return '';
    var fallbacks = [img.currentSrc, img.getAttribute('src'), backgroundImageOf(img)];
    for (var f = 0; f < fallbacks.length; f++) {
      var resolved = usableImageUrl(fallbacks[f]);
      if (resolved) return resolved;
    }
    return '';
  }

  function imageInfo(el) {
    if (!el) return null;
    var img = el.tagName === 'IMG' ? el : (el.querySelector ? el.querySelector('img') : null);
    if (img) {
      var src = imageSrc(img);
      if (src) return { src: src, alt: clean(img.getAttribute('alt') || img.getAttribute('title') || '') };
    }
    if (el.querySelectorAll) {
      var images = el.querySelectorAll('img');
      for (var i = 0; i < images.length && i < 4; i++) {
        var extra = imageSrc(images[i]);
        if (extra) return { src: extra, alt: clean(images[i].getAttribute('alt') || images[i].getAttribute('title') || '') };
      }
    }
    var bg = backgroundImageOf(el);
    if (bg) {
      return {
        src: bg,
        alt: clean((el.getAttribute && (el.getAttribute('title') || el.getAttribute('aria-label') || el.getAttribute('data-title'))) || ''),
      };
    }
    return null;
  }

  function imageInAncestors(anchor) {
    var el = anchor.parentElement;
    for (var depth = 0; depth < 4 && el && el !== document.body; depth++, el = el.parentElement) {
      try {
        var hrefs = {};
        var links = el.querySelectorAll('a[href]');
        var distinct = 0;
        for (var i = 0; i < links.length && i < 25; i++) {
          var h = absUrl(links[i].getAttribute('href'));
          if (h && !hrefs[h]) { hrefs[h] = 1; distinct++; }
        }
        if (distinct > 3) break;
      } catch (e) {}
      var info = imageInfo(el);
      if (info) return info;
      if (distinct > 3) break;
    }
    return null;
  }

  function splitLines(text) {
    return String(text || '').split(/\n+/).map(clean).filter(function (x) { return x.length > 0; });
  }

  function tidyAlt(value) {
    // Image alt text often describes the action or the crop rather than the
    // title itself: "Cover for Title", "Poster of Title", "Play Title".
    var t = clean(value);
    if (!t) return '';
    var m = /^(?:cover|poster|thumbnail|banner|image|artwork)\s+(?:for|of)\s+(.+)$/i.exec(t);
    if (m && clean(m[1]).length >= 2) return clean(m[1]);
    m = /^play\s+(.+)$/i.exec(t);
    if (m && clean(m[1]).length >= 2) return clean(m[1]);
    return t;
  }

  function looksLikeTitle(line) {
    if (!line) return false;
    if (line.length < 2 || line.length > 180) return false;
    if (NON_TITLE.test(line)) return false;
    if (CHAPTER_LIKE.test(line)) return false;
    if (/^\d+(\.\d+)?%$/.test(line)) return false;
    // Watch progress ("03:15/23:39", "12:30"), bare fractions and durations
    // ("24 mins") are card metadata, not titles.
    if (/^\d{1,2}:\d{2}(?::\d{2})?(?:\s*\/\s*\d{1,2}:\d{2}(?::\d{2})?)?$/.test(line)) return false;
    if (/^\d+(?:\.\d+)?\s*\/\s*\d+(?:\.\d+)?$/.test(line)) return false;
    if (/^\d+(?:\.\d+)?\s*(?:secs?|seconds?|mins?|minutes?|hrs?|hours?|days?|weeks?|months?|years?)$/i.test(line)) return false;
    if (/^\d+\s*(?:secs?|seconds?|mins?|minutes?|hrs?|hours?|days?|weeks?|months?|years?)\s+ago$/i.test(line)) return false;
    if (/^\d+[smhdwy]\s+ago$/i.test(line)) return false;
    if (/^\d+(?:\.\d+)?$/.test(line)) return false;
    if (/^(?:19|20)\d{2}$/.test(line)) return false;
    if (/^(continue|resume|read|start reading|open) /i.test(line)) return false;
    return true;
  }

  function titleFromAnchor(a, lines, img) {
    // Cards often carry a status chip and a chapter line above the title
    // ("Ch.0 / 176", "Reading", then the title). The title is the longest
    // line that is not a chapter reference or an action/status label.
    var best = '';
    function consider(candidate) {
      var t = stripTitleProgressPrefix(candidate);
      if (t.length > best.length && looksLikeTitle(t)) best = t;
    }
    for (var i = 0; i < lines.length; i++) consider(lines[i]);
    var alts = [];
    if (img && img.alt) alts.push(tidyAlt(img.alt));
    var aria = clean(a.getAttribute('aria-label') || '');
    if (aria) alts.push(tidyAlt(aria));
    var titleAttr = clean(a.getAttribute('title') || '');
    if (titleAttr) alts.push(tidyAlt(titleAttr));
    for (var j = 0; j < alts.length; j++) {
      var alt = alts[j];
      if (alt && !GENERIC_ALT.test(alt)) consider(alt);
    }
    return best;
  }

  function cardFor(anchor, title, lines) {
    // If the anchor itself already holds title + extra lines, it is the card.
    if (lines.length > 1) return anchor;
    var el = anchor;
    for (var depth = 0; depth < 5 && el && el !== document.body; depth++, el = el.parentElement) {
      var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
      if (rect && (rect.width < 40 || rect.height < 28)) continue;
      var text = clean(el.innerText || '');
      if (text.length < 2) continue;
      var limit = (title ? title.length : 0) + 240;
      if (text.length > limit) continue;
      var imgs = el.querySelectorAll ? el.querySelectorAll('img').length : 0;
      if (imgs > 3) continue;
      // A title link inside a row usually carries no cover of its own; climb
      // past text-only wrappers to the row/card that holds the cover and the
      // chapter/time lines.
      if (imgs < 1) continue;
      try {
        var seenHref = {};
        var distinct = 0;
        var links = el.querySelectorAll('a[href]');
        for (var i = 0; i < links.length && i < 20; i++) {
          var h = absUrl(links[i].getAttribute('href'));
          if (h && !seenHref[h]) { seenHref[h] = 1; distinct++; }
        }
        if (distinct > 3) continue;
      } catch (e) { continue; }
      return el;
    }
    return null;
  }

  var NON_SUBTITLE = /^(?:tv|tv short|movie|ova|ona|special|music|manga|manhwa|manhua|novel|light novel|webtoon|one ?shot|\d{4})$/i;

  function usefulLine(line) {
    var t = clean(line);
    if (t.length < 2) return false;
    if (NON_TITLE.test(t)) return false;
    if (NON_SUBTITLE.test(t)) return false;
    if (/^\d+(\.\d+)?%$/.test(t)) return false;
    if (/^(continue|resume) /i.test(t)) return false;
    // Watch timestamps ("03:15/23:39") are metadata, not chapter/episode text.
    if (/^\d{1,2}:\d{2}(?::\d{2})?(?:\s*\/\s*\d{1,2}:\d{2}(?::\d{2})?)?$/.test(t)) return false;
    if (/^[·•|,\-–—]$/.test(t)) return false;
    return true;
  }

  var PROGRESS_LINE = /(?:^|\b)(?:(?:last|latest|current|new|read)\s+)?(?:(?:chapter|ch\.?|episode|ep\.?|eps?\.?|vol(?:ume)?\.?)\s*:?\s*\d|\d+(?:\.\d+)?\s*(?:\/|of|out\s+of)\s*\d+(?:\.\d+)?(?:\b|$))/i;
  var TIME_LINE = /\b(?:sec|secs|second|seconds|min|mins|minute|minutes|hr|hrs|hour|hours|day|days|week|weeks|month|months|year|years)\b.*\bago\b|\bago\b|^\d{1,2}:\d{2}(?::\d{2})?$|^\d+\s*[smhdwy]$/i;

  function prioritizeLines(lines) {
    // Some cards put the relative time before the chapter label. Keep the
    // progress line first and push time-only lines into metadata, so the
    // subtitle is the chapter/episode whenever the card exposes one.
    var progress = [];
    var other = [];
    var times = [];
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i];
      if (PROGRESS_LINE.test(line)) progress.push(line);
      else if (TIME_LINE.test(line)) times.push(line);
      else other.push(line);
    }
    return progress.concat(other, times);
  }

  function progressFromAria(card) {
    if (!card || !card.querySelector) return '';
    var bars = [];
    try { bars = card.querySelectorAll('[role="progressbar"]'); } catch (e) { return ''; }
    for (var i = 0; i < bars.length; i++) {
      var b = bars[i];
      var label = ((b.getAttribute('aria-label') || '') + ' ' + (b.getAttribute('title') || '')).toLowerCase();
      if (label && !/episode|chapter|progress|watch|read/.test(label)) continue;
      var text = clean(b.getAttribute('aria-valuetext') || '');
      var m = /(\d+(?:\.\d+)?)\s*(?:of|\/)\s*(\d+(?:\.\d+)?)/i.exec(text);
      if (m) return m[1] + ' / ' + m[2];
      var now = b.getAttribute('aria-valuenow');
      var max = b.getAttribute('aria-valuemax');
      if (now !== null && max !== null && isFinite(Number(now)) && isFinite(Number(max)) && Number(max) > 0) {
        return clean(now) + ' / ' + clean(max);
      }
    }
    return '';
  }

  function linesFromCard(card, title, anchor) {
    var raw = splitLines(card.innerText || '');
    var titleLower = clean(title).toLowerCase();
    var out = [];
    for (var i = 0; i < raw.length; i++) {
      var line = raw[i];
      if (clean(line).toLowerCase() === titleLower) continue;
      if (stripTitleProgressPrefix(line).toLowerCase() === titleLower) continue;
      if (!usefulLine(line)) continue;
      out.push(line);
    }
    if (out.length === 0 && raw.length <= 1) {
      // Some layouts put everything inline. Remove the title once and keep the remainder.
      var full = clean(card.innerText || '');
      var idx = full.toLowerCase().indexOf(titleLower);
      if (idx >= 0) {
        var rest = clean(full.slice(0, idx) + ' ' + full.slice(idx + titleLower.length));
        // Break the remainder into chapter/date-looking chunks where possible.
        rest = rest.replace(/\s+(?=(?:ch(?:apter)?\.?\s*\d|vol(?:ume)?\.?\s*\d))/ig, '\n');
        out = splitLines(rest).filter(usefulLine);
      } else if (full && full.toLowerCase() !== titleLower && usefulLine(full)) {
        out = [full];
      }
    }
    // Some cards split "Chapter 12" and "/ 176" across two elements; join them
    // so the progress badge can read the pair.
    var merged = [];
    var singleLine = /^(?:(?:last|latest|current|new)\s+)?(?:chapter|ch\.?|episode|ep\.?|eps?\.?)\s*:?\s*\d+(?:\.\d+)?$/i;
    var totalLine = /^(?:\/|of|out\s+of)\s*\d+(?:\.\d+)?$/i;
    for (var m = 0; m < out.length; m++) {
      if (m + 1 < out.length && singleLine.test(clean(out[m])) && totalLine.test(clean(out[m + 1]))) {
        merged.push(clean(out[m]) + ' ' + clean(out[m + 1]));
        m++;
      } else {
        merged.push(out[m]);
      }
    }
    var ariaProgress = progressFromAria(card);
    if (ariaProgress) merged.unshift(ariaProgress);
    return prioritizeLines(merged).slice(0, 4);
  }

  function ensureDomWatch() {
    if (window.__lemonaryDomWatch) return window.__lemonaryDomWatch;
    var watch = { version: 1 };
    try {
      var mo = new MutationObserver(function () { watch.version++; });
      mo.observe(document, {
        childList: true,
        subtree: true,
        characterData: true,
        attributes: true,
        attributeFilter: ['class', 'style', 'hidden', 'src', 'srcset', 'data-src', 'data-srcset', 'href']
      });
    } catch (e) {}
    window.__lemonaryDomWatch = watch;
    return watch;
  }

  function extractDom() {
    var watch = ensureDomWatch();
    var href = String(location.href || '');
    var now = Date.now();
    var cache = window.__lemonaryDomCache;
    if (cache && cache.watch === watch && cache.version === watch.version &&
        cache.href === href && (now - cache.at) < 500) {
      return cache.items;
    }
    var items = extractDomUncached();
    window.__lemonaryDomCache = { watch: watch, version: watch.version, href: href, at: now, items: items };
    return items;
  }

  function extractDomUncached() {
    var anchors = [];
    try { anchors = Array.prototype.slice.call(document.querySelectorAll('a[href]')); } catch (e) { return []; }
    var byHref = {};
    var order = [];

    for (var i = 0; i < anchors.length; i++) {
      var a = anchors[i];
      if (insideChrome(a)) continue;
      if (looksLikeSiteChrome(a)) continue;
      var href = absUrl(a.getAttribute('href'));
      if (!usableHref(href)) continue;
      var lines = splitLines(a.innerText || '');
      var img = imageInfo(a);
      if (!lines.length && !img) continue;
      var rec = byHref[href];
      if (!rec) {
        rec = { href: href, anchors: [], title: '', cover: '', order: order.length };
        byHref[href] = rec;
        order.push(rec);
      }
      var candidateTitle = titleFromAnchor(a, lines, img);
      rec.anchors.push({ el: a, lines: lines, img: img, title: candidateTitle });
      if (img && img.src && !rec.cover) rec.cover = img.src;
      if (candidateTitle && candidateTitle.length > rec.title.length) rec.title = candidateTitle;
    }

    var items = [];
    for (var r = 0; r < order.length; r++) {
      var item = order[r];
      var chosen = null;
      // Prefer the anchor that supplied the chosen title (same href can appear
      // on a cover link and on a folder/status chip inside the card).
      for (var k = 0; k < item.anchors.length; k++) {
        if (item.title && item.anchors[k].title === item.title && item.anchors[k].lines.length > 0) { chosen = item.anchors[k]; break; }
      }
      if (!chosen) {
        for (var k2 = 0; k2 < item.anchors.length; k2++) {
          if (item.anchors[k2].lines.length > 0) { chosen = item.anchors[k2]; break; }
        }
      }
      if (!chosen) chosen = item.anchors[0];
      var cover = item.cover || (chosen.img && chosen.img.src) || '';
      var info = chosen.img || (chosen.el.parentElement ? imageInAncestors(chosen.el) : null);
      if (!cover && info) cover = info.src;
      if (!cover) continue;
      var title = item.title || titleFromAnchor(chosen.el, chosen.lines, info);
      if (!title || !looksLikeTitle(title)) continue;
      var card = cardFor(chosen.el, title, chosen.lines);
      var rest = card ? linesFromCard(card, title, chosen.el) : [];
      if (rest.length === 0 && chosen.lines.length > 1) {
        rest = prioritizeLines(chosen.lines.slice(1).filter(function (l) { return !NON_TITLE.test(l); }));
      }
      rest = rest.filter(function (l) { return clean(l).toLowerCase() !== clean(title).toLowerCase(); });
      items.push({ title: title.slice(0, 300), url: item.href, cover: cover, lines: rest.slice(0, 3) });
    }
    return items;
  }

  // ---------------------------------------------------------------- combine

  function dedupe(items) {
    var seen = {};
    var out = [];
    for (var i = 0; i < items.length; i++) {
      var it = items[i];
      if (!it || !it.title) continue;
      var titleKey = clean(it.title).toLowerCase();
      var subKey = clean((it.lines || [])[0] || '').toLowerCase();
      var key = (it.url ? it.url : '') + '|' + titleKey + '|' + subKey;
      if (seen[key]) continue;
      seen[key] = 1;
      out.push(it);
    }
    return out;
  }

  var PROGRESS_PAIR = /(?:(?:last|latest|current|new)\s+)?(?:chapter|ch\.?|episode|ep\.?|eps?\.?)\s*:?\s*\d+(?:\.\d+)?\s*(?:\/|of|out\s+of)\s*\d+(?:\.\d+)?|(?:^|\s)\d+(?:\.\d+)?\s*(?:\/|of|out\s+of)\s*\d+(?:\.\d+)?(?:\s|$)/i;

  function itemHasPair(it) {
    if (!it || !it.lines || !it.lines.length) return false;
    return PROGRESS_PAIR.test(clean(it.lines[0]));
  }

  function itemsHavePair(items) {
    for (var i = 0; i < items.length; i++) {
      if (itemHasPair(items[i])) return true;
    }
    return false;
  }

  /** Keep captured titles/covers but take better progress lines from matching DOM cards. */
  function mergeDomProgress(items, dom) {
    var byUrl = {};
    for (var i = 0; i < dom.length; i++) {
      if (dom[i].url) byUrl[dom[i].url] = dom[i];
    }
    var out = [];
    for (var j = 0; j < items.length; j++) {
      var it = items[j];
      var d = it.url ? byUrl[it.url] : null;
      if (d && itemHasPair(d) && !itemHasPair(it)) {
        out.push({ title: it.title, url: it.url, cover: it.cover || d.cover, lines: d.lines });
      } else {
        out.push(it);
      }
    }
    return out;
  }

  var HISTORY_NUMBER_KEYS = ['episode_number', 'episodeNumber', 'episode_no', 'episodeNo', 'episode',
    'chapter_number', 'chapterNumber', 'chapter_no', 'chapterNo', 'chapter',
    'last_episode', 'lastEpisode', 'last_read_chapter', 'lastReadChapter',
    'read_chapter', 'readChapter', 'current_episode', 'currentEpisode',
    'current_chapter', 'currentChapter'];
  var HISTORY_ID_KEYS = ['anime_id', 'animeId', 'manga_id', 'mangaId', 'comic_id', 'comicId',
    'series_id', 'seriesId', 'media_id', 'mediaId', 'title_id', 'titleId', 'book_id', 'bookId'];

  function historyProgressMap() {
    var list = Array.isArray(window.__lemonaryCaptured) ? window.__lemonaryCaptured : [];
    var start = Math.max(0, list.length - 14);
    var map = {};
    for (var c = start; c < list.length; c++) {
      var cap = list[c];
      if (!cap || cap.data === undefined || cap.__beforeSearch) continue;
      var arrays = [];
      try { collectArrays(cap.data, 0, arrays, []); } catch (e) { continue; }
      for (var a = 0; a < arrays.length; a++) {
        var arr = arrays[a];
        for (var i = 0; i < arr.length && i < 60; i++) {
          var o = arr[i];
          if (!o || typeof o !== 'object' || Array.isArray(o)) continue;
          var ep = null;
          for (var n = 0; n < HISTORY_NUMBER_KEYS.length; n++) {
            if (o[HISTORY_NUMBER_KEYS[n]] === undefined || o[HISTORY_NUMBER_KEYS[n]] === null) continue;
            var num = Number(chapterNumber(o[HISTORY_NUMBER_KEYS[n]]));
            if (isFinite(num) && num > 0) { ep = num; break; }
          }
          if (ep === null) continue;
          var id = '';
          for (var k = 0; k < HISTORY_ID_KEYS.length; k++) {
            var v = o[HISTORY_ID_KEYS[k]];
            if (typeof v === 'string' && v.length >= 4) { id = v; break; }
          }
          if (!id) continue;
          if (!map[id] || ep > map[id]) map[id] = ep;
        }
      }
    }
    return map;
  }

  /** Use newer site history watched episodes when they are ahead of the card's current count. */
  function mergeHistoryProgress(items, map) {
    var ids = Object.keys(map);
    if (!ids.length) return items;
    return items.map(function (it) {
      if (!it || !it.lines || !it.lines.length || !it.url) return it;
      var line = clean(it.lines[0]);
      var m = /(\d+(?:\.\d+)?)\s*(?:\/|of|out\s+of)\s*(\d+(?:\.\d+)?)/i.exec(line);
      if (!m) return it;
      var cur = Number(m[1]);
      var total = Number(m[2]);
      if (!isFinite(cur) || !isFinite(total) || total <= 0) return it;
      var urlLower = it.url.toLowerCase();
      var best = null;
      for (var i = 0; i < ids.length; i++) {
        var id = ids[i];
        if (it.url.indexOf(id) < 0 && urlLower.indexOf(id.toLowerCase()) < 0) continue;
        var v = map[id];
        if (v > cur && v <= total && (best === null || v > best)) best = v;
      }
      if (best === null) return it;
      var lines = it.lines.slice();
      lines[0] = line.substring(0, m.index) + m[0].replace(m[1], String(best)) + line.substring(m.index + m[0].length);
      return { title: it.title, url: it.url, cover: it.cover, lines: lines };
    });
  }

  var captured = fromCaptured();
  var domCount = 0;
  var dom = [];

  var items = [];
  var mode = 'none';
  if (captured && captured.items.length > 0) {
    items = dedupe(captured.items);
    mode = 'json';
    // A tiny JSON result while the page visibly shows many cards is usually a
    // sidebar/widget array. Also check the DOM when captured JSON has no
    // current/total pair, because cards often show read progress the API omits.
    if (items.length < 3 || !itemsHavePair(items)) {
      try {
        dom = dedupe(extractDom());
        domCount = dom.length;
      } catch (e) {}
      if (domCount > items.length) {
        items = dom;
        mode = 'dom';
      } else if (!itemsHavePair(items) && itemsHavePair(dom)) {
        items = mergeDomProgress(items, dom);
      }
    }
  } else {
    try {
      dom = dedupe(extractDom());
      domCount = dom.length;
    } catch (e) {}
    if (domCount > 0) {
      items = dom;
      mode = 'dom';
    }
  }

  var histMap = historyProgressMap();
  if (Object.keys(histMap).length) items = mergeHistoryProgress(items, histMap);

  var truncated = items.length > MAX_ITEMS;
  if (truncated) items = items.slice(0, MAX_ITEMS);
  items = items.map(function (it) {
    return {
      title: it.title,
      url: it.url || '',
      cover: it.cover || '',
      lines: (it.lines || []).map(clean).filter(function (x) { return !!x; }).slice(0, 3)
    };
  });

  var passwordInput = false;
  try {
    var pw = document.querySelectorAll('input[type="password"]');
    for (var p = 0; p < pw.length; p++) {
      var rect = pw[p].getBoundingClientRect ? pw[p].getBoundingClientRect() : null;
      if (!rect || (rect.width > 0 || rect.height > 0)) { passwordInput = true; break; }
    }
  } catch (e) {}
  var path = '';
  try { path = location.pathname.toLowerCase(); } catch (e) {}
  var loginPath = /(^|\/)(login|signin|sign-in|register|signup|sign-up)(\/|$)/.test(path);
  // A visible sign-in form always means this is not a usable list page, even
  // when the site draws public catalogue cards behind or beside the form.
  var login = loginPath || passwordInput;
  if (login) {
    items = [];
    mode = 'login';
    truncated = false;
  }

  return JSON.stringify({
    items: items,
    mode: mode,
    login: login,
    truncated: truncated,
    domCount: domCount,
    captured: Array.isArray(window.__lemonaryCaptured) ? window.__lemonaryCaptured.length : 0,
    title: clean(document.title || ''),
    url: String(location.href || '')
  });
};
