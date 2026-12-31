package com.finnuen.lemonary.util

import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Ad/tracker blocking for WebView subresources and page cosmetics.
 *
 * The bundled MIT host list (StevenBlack) is always available. The larger
 * EasyList/EasyPrivacy and uBlock Origin rule files are downloaded separately
 * under their own licenses and loaded only from app filesDir.
 * Rule files stream in once; URL and cosmetic matching use compact indexes
 * and per-host cache entries so requests do not scan the full rule sets.
 */
object AdBlocker {
  private const val ASSET_HOSTS = "blocklist.txt"
  private const val OVERRIDE_HOSTS = "blocklist_hosts.txt"
  private const val MARKER = "adblock_compiled.ok"
  private val SUPPLEMENTAL = setOf("llvpn.com", "luugy.com", "inkvm.com")
  private val EXTRA_COSMETIC = listOf(
    "[id^=\"zone_\"]",
    "[id^=\"google_ads_iframe\"]",
    "iframe[id^=\"google_ads_iframe\"]",
    "ins.adsbygoogle",
    ".adsbygoogle",
  )
  private val IMAGE_EXT = Regex("""\.(png|jpe?g|gif|webp|svg|ico|bmp|avif)(\?|$)""")
  private val FONT_EXT = Regex("""\.(woff2?|ttf|otf|eot)(\?|$)""")
  private val MEDIA_EXT = Regex("""\.(mp4|webm|m3u8|mp3|aac|ogg|m4a)(\?|$)""")

  private val EXTRA_URL_PATTERNS = listOf(
    "/prebid-",
    "prebid-ads",
    "/popunder",
    "popunder.js",
  )

  private data class Loaded(
    val hosts: Set<String>,
    val allowHosts: Set<String>,
    val hostPaths: Map<String, List<String>>,
    val urlRules: List<UrlRule>,
    val urlExceptions: List<UrlRule>,
    val regexRules: List<RegexRule>,
    val regexExceptions: List<RegexRule>,
    val cosmetic: List<String>,
    val cosmeticRules: List<CosmeticRule>,
    val cosmeticExceptions: List<CosmeticRule>,
    val scriptlets: List<ScriptletRule>,
    val genericHideDomains: Set<String>,
    val elemHideDomains: Set<String>,
  ) {
    val lists: AdblockLists = AdblockLists(
        hosts = hosts,
        allowHosts = allowHosts,
        hostPaths = hostPaths,
        urlRules = urlRules,
        cosmetic = cosmetic,
        urlExceptions = urlExceptions,
        regexRules = regexRules,
        regexExceptions = regexExceptions,
        cosmeticRules = cosmeticRules,
        cosmeticExceptions = cosmeticExceptions,
        scriptlets = scriptlets,
        genericHideDomains = genericHideDomains,
        elemHideDomains = elemHideDomains,
      )
  }

  @Volatile private var loaded: Loaded? = null
  @Volatile private var asyncLoadQueued = false
  private val loadExecutor = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "lemonary-adblock-load").apply { isDaemon = true }
  }
  @Volatile private var cosmeticCssCache: String? = null
  @Volatile private var enabled: Boolean = true
  @Volatile private var generation: Long = 0L
  // Single reference so concurrent WebView request threads never observe a
  // URL and host from different updates.
  @Volatile private var cachedPage: Pair<String, String?>? = null
  private val cosmeticJsCache = object : LinkedHashMap<String, String>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 16
  }

  fun setBlockingEnabled(value: Boolean) {
    enabled = value
  }

  fun isBlockingEnabled(): Boolean = enabled

  fun reload() {
    synchronized(this) {
      loaded = null
      cosmeticCssCache = null
      synchronized(cosmeticJsCache) { cosmeticJsCache.clear() }
      cachedPage = null
      generation += 1
    }
  }

  /** Incremented by [reload]; lets the browser re-inject when rules changed. */
  fun rulesGeneration(): Long = generation

  fun overrideFile(context: Context): File = File(context.applicationContext.filesDir, OVERRIDE_HOSTS)

  fun usingDownloaded(context: Context): Boolean =
    File(context.applicationContext.filesDir, MARKER).isFile

  /**
   * Streams one downloaded rule file from filesDir line by line. Returns false
   * when the rules marker or file is absent; nothing rule-related is bundled
   * in the APK except the MIT host list.
   */
  private fun forEachDownloadedLine(
    context: Context,
    name: String,
    onLine: (String) -> Unit,
  ): Boolean {
    val app = context.applicationContext
    if (!usingDownloaded(app)) return false
    val file = File(app.filesDir, name)
    if (!file.isFile) return false
    val reader = runCatching { file.bufferedReader() }.getOrNull() ?: return false
    reader.use { r -> r.forEachLine(onLine) }
    return true
  }

  private fun ensureLoaded(context: Context) {
    if (loaded != null) return
    synchronized(this) {
      if (loaded != null) return
      val app = context.applicationContext
      val hosts = HashSet<String>(240_000)
      val allow = HashSet<String>(2_000)
      val hostPaths = HashMap<String, MutableList<String>>()
      val urlRules = ArrayList<UrlRule>(10_000)
      val urlExceptions = ArrayList<UrlRule>(4_000)
      val regexRules = ArrayList<RegexRule>()
      val regexExceptions = ArrayList<RegexRule>()
      val cosmetic = LinkedHashSet<String>()
      val cosmeticRules = LinkedHashSet<CosmeticRule>()
      val cosmeticExceptions = LinkedHashSet<CosmeticRule>()
      val scriptlets = LinkedHashSet<ScriptletRule>()
      val genericHide = HashSet<String>()
      val elemHide = HashSet<String>()
      runCatching {
        val baseFile = overrideFile(app)
        if (baseFile.isFile) {
          baseFile.bufferedReader().useLines { lines -> BlocklistParser.parseInto(lines, hosts) }
        } else {
          app.assets.open(ASSET_HOSTS).bufferedReader().useLines { lines -> BlocklistParser.parseInto(lines, hosts) }
        }
        forEachDownloadedLine(app, "adblock_hosts.txt") { line ->
          val h = BlocklistParser.normalize(line)
          if (h != null) hosts.add(h)
        }
        forEachDownloadedLine(app, "adblock_allow_hosts.txt") { line ->
          val h = BlocklistParser.normalize(line)
          if (h != null) allow.add(h)
        }
        forEachDownloadedLine(app, "adblock_host_paths.txt") { line ->
          val idx = line.indexOf('|')
          if (idx > 0) {
            val h = line.substring(0, idx).lowercase(Locale.ROOT)
            hostPaths.getOrPut(h) { ArrayList() }.add(line.substring(idx + 1))
          }
        }
        val decodedRules = forEachDownloadedLine(app, "adblock_rules.txt") { line ->
          AdblockCodec.decodeUrlRule(line)?.let { urlRules.add(it) }
        }
        if (!decodedRules) {
          forEachDownloadedLine(app, "adblock_urls.txt") { line ->
            val p = line.trim()
            if (p.isNotEmpty()) urlRules.add(UrlRule(p, AdblockCompiler.tokenOf(p).lowercase(Locale.ROOT)))
          }
        }
        forEachDownloadedLine(app, "adblock_exceptions.txt") { line ->
          AdblockCodec.decodeUrlRule(line)?.let { urlExceptions.add(it) }
        }
        forEachDownloadedLine(app, "adblock_regex.txt") { line ->
          AdblockCodec.decodeRegexRule(line)?.let { regexRules.add(it) }
        }
        forEachDownloadedLine(app, "adblock_regex_exceptions.txt") { line ->
          AdblockCodec.decodeRegexRule(line)?.let { regexExceptions.add(it) }
        }
        EXTRA_URL_PATTERNS.forEach { p ->
          urlRules.add(UrlRule(p, AdblockCompiler.tokenOf(p).lowercase(Locale.ROOT)))
        }
        forEachDownloadedLine(app, "adblock_cosmetic.txt") { line ->
          val s = line.trim()
          if (s.isNotEmpty()) cosmetic.add(s)
        }
        val decodedCosmetic = forEachDownloadedLine(app, "adblock_cosmetic_domains.txt") { line ->
          AdblockCodec.decodeCosmeticRule(line)?.let { cosmeticRules.add(it) }
        }
        if (!decodedCosmetic) {
          cosmetic.forEach { s ->
            cosmeticRules.add(CosmeticRule(s, procedural = AdblockCompiler.isProcedural(s)))
          }
        }
        forEachDownloadedLine(app, "adblock_cosmetic_exceptions.txt") { line ->
          AdblockCodec.decodeCosmeticRule(line)?.let { cosmeticExceptions.add(it) }
        }
        forEachDownloadedLine(app, "adblock_scriptlets.txt") { line ->
          AdblockCodec.decodeScriptlet(line)?.let { scriptlets.add(it) }
        }
        forEachDownloadedLine(app, "adblock_domain_flags.txt") { line ->
          val t = line.trim()
          when {
            t.startsWith("g:") -> genericHide.add(t.drop(2).lowercase(Locale.ROOT))
            t.startsWith("e:") -> elemHide.add(t.drop(2).lowercase(Locale.ROOT))
          }
        }
      }
      hosts.addAll(SUPPLEMENTAL)
      EXTRA_COSMETIC.forEach { s ->
        cosmetic.add(s)
        cosmeticRules.add(CosmeticRule(s))
      }
      val built = Loaded(
        hosts = hosts,
        allowHosts = allow,
        hostPaths = hostPaths.mapValues { it.value.toList() },
        urlRules = urlRules,
        urlExceptions = urlExceptions,
        regexRules = regexRules,
        regexExceptions = regexExceptions,
        cosmetic = cosmetic.toList(),
        cosmeticRules = cosmeticRules.toList(),
        cosmeticExceptions = cosmeticExceptions.toList(),
        scriptlets = scriptlets.toList(),
        genericHideDomains = genericHide,
        elemHideDomains = elemHide,
      )
      // Build the lookup indexes on the same background thread that loaded
      // the rules, so the first page request does not pay for it.
      built.lists.urlIndex
      built.lists.urlExceptionIndex
      built.lists.regexIndex
      built.lists.regexExceptionIndex
      built.lists.cosmeticIndex
      loaded = built
    }
  }

  fun preload(context: Context) {
    ensureLoaded(context)
    cosmeticCss(context)
  }

  /**
   * Starts loading rules without making a WebView request thread wait for the
   * large host list and index build. Requests pass through until loading ends.
   */
  private fun startBackgroundLoad(context: Context) {
    if (asyncLoadQueued || loaded != null) return
    synchronized(this) {
      if (asyncLoadQueued || loaded != null) return
      asyncLoadQueued = true
    }
    loadExecutor.execute {
      try {
        ensureLoaded(context.applicationContext)
      } finally {
        asyncLoadQueued = false
      }
    }
  }

  fun hostCount(context: Context): Int {
    ensureLoaded(context)
    return loaded?.hosts?.size ?: 0
  }

  /** Generic cosmetic CSS (kept for compatibility/preload). */
  fun cosmeticCss(context: Context): String {
    cosmeticCssCache?.let { return it }
    ensureLoaded(context)
    val selectors = loaded?.cosmetic ?: return ""
    val css = selectors.joinToString("\n") { "$it{display:none!important}" }
    cosmeticCssCache = css
    return css
  }

  /** True when [host] or any parent domain is on the blocklist and not excepted. */
  fun isBlocked(context: Context, host: String): Boolean {
    if (!enabled) return false
    ensureLoaded(context)
    val current = loaded ?: return false
    return AdblockMatcher.hostBlocked(host, current.lists)
  }

  private fun pageHostOf(url: String?): String? {
    if (url == null) return null
    cachedPage?.let { if (it.first == url) return it.second }
    val host = UrlTools.fastHost(url).removePrefix("www.").takeIf { it.isNotEmpty() }
    cachedPage = url to host
    return host
  }

  private fun inferType(url: String, headers: Map<String, String>?): String {
    val dest = headers?.entries?.firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }?.value
      ?.lowercase(Locale.ROOT)
    if (!dest.isNullOrBlank()) {
      return when (dest) {
        "script" -> "script"
        "image" -> "image"
        "style" -> "stylesheet"
        "font" -> "font"
        "iframe", "frame" -> "subdocument"
        "empty" -> "xmlhttprequest"
        "video", "audio" -> "media"
        "document" -> "document"
        else -> "other"
      }
    }
    val accept = headers?.entries?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value?.lowercase(Locale.ROOT).orEmpty()
    val path = UrlTools.fastPathLower(url)
    return when {
      path.endsWith(".js") || accept.contains("javascript") -> "script"
      path.endsWith(".css") || accept.contains("text/css") -> "stylesheet"
      IMAGE_EXT.containsMatchIn(path) || accept.startsWith("image/") -> "image"
      FONT_EXT.containsMatchIn(path) || accept.contains("font") -> "font"
      MEDIA_EXT.containsMatchIn(path) -> "media"
      accept.contains("text/html") -> "document"
      else -> "xmlhttprequest"
    }
  }

  /**
   * Returns an empty 204 response for a blocked subresource request, or null to
   * let WebView load it normally. Main-frame requests are never matched here.
   */
  fun intercept(context: Context, request: WebResourceRequest?, pageUrl: String? = null): WebResourceResponse? {
    if (!enabled) return null
    val url = request?.url ?: return null
    if (request.isForMainFrame) return null
    val scheme = url.scheme?.lowercase(Locale.ROOT)
    if (scheme != "http" && scheme != "https") return null
    val current = loaded
    if (current == null) {
      startBackgroundLoad(context)
      return null
    }
    val headers = runCatching { request.requestHeaders }.getOrNull()
    val type = inferType(url.toString(), headers)
    val pageHost = pageHostOf(pageUrl)
    if (!AdblockMatcher.urlBlocked(url.toString(), current.lists, pageHost, type)) return null
    return WebResourceResponse(
      "text/plain",
      "utf-8",
      204,
      "No Content",
      emptyMap(),
      ByteArrayInputStream(ByteArray(0)),
    )
  }

  /**
   * Returns a JS snippet that installs matching cosmetic CSS, procedural
   * hiders (with a MutationObserver) and safe scriptlets for [pageUrl].
   */
  fun cosmeticJs(context: Context, pageUrl: String?): String {
    if (!enabled) return ""
    val current = loaded
    if (current == null) {
      startBackgroundLoad(context)
      return ""
    }
    val host = pageHostOf(pageUrl)
    val cacheKey = host ?: ""
    synchronized(cosmeticJsCache) { cosmeticJsCache[cacheKey] }?.let { return it }
    val matchedRules = AdblockMatcher.matchingCosmeticRules(host, current.lists)
    val scriptletRules = AdblockMatcher.matchingScriptlets(host, current.lists)
    if (matchedRules.isEmpty() && scriptletRules.isEmpty()) {
      synchronized(cosmeticJsCache) { cosmeticJsCache[cacheKey] = "" }
      return ""
    }
    val simple = ArrayList<String>(matchedRules.size)
    val procedural = ArrayList<String>()
    for (rule in matchedRules) {
      if (rule.procedural) procedural.add(rule.selector) else simple.add(rule.selector)
    }
    val css = simple.joinToString("\n") { "$it{display:none!important}" }
    val scriptletJs = scriptletRules
      .mapNotNull { scriptletCode(it) }
      .joinToString("\n")
    val procJson = procedural.joinToString(",") { JSONObject.quote(it) }
    val js = buildString {
      append("(function(){")
      append("var css=").append(JSONObject.quote(css)).append(";")
      append("if(css){var s=document.getElementById('__lemonary_adblock');")
      append("if(!s){s=document.createElement('style');s.id='__lemonary_adblock';")
      append("(document.head||document.documentElement).appendChild(s);}s.textContent=css;}")
      append(scriptletJs)
      append("var procs=[").append(procJson).append("];")
      append(PROCEDURAL_JS)
      append("})()")
    }
    synchronized(cosmeticJsCache) { cosmeticJsCache[cacheKey] = js }
    return js
  }

  private fun scriptletCode(rule: ScriptletRule): String? {
    return when (rule.name) {
      "set-constant" -> {
      val chain = rule.args.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
      val rawValue = rule.args.getOrNull(1)?.trim() ?: "true"
      val valueJs = when {
        rawValue == "true" || rawValue == "false" || rawValue == "null" -> rawValue
        rawValue == "undefined" -> "undefined"
        rawValue == "noopFunc" -> "(function(){})"
        rawValue == "emptyArr" -> "[]"
        rawValue == "emptyObj" -> "({})"
        rawValue.toDoubleOrNull() != null -> rawValue
        else -> JSONObject.quote(rawValue)
      }
      val parts = chain.split('.').filter { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '_' || c == '$' } }
      if (parts.isEmpty()) return null
      val path = parts.joinToString(".") { JSONObject.quote(it) }
      "(function(){try{var p=[$path];var o=window;for(var i=0;i<p.length-1;i++){if(o[p[i]]==null)o[p[i]]={};o=o[p[i]];}" +
        "var k=p[p.length-1];var v=$valueJs;try{Object.defineProperty(o,k,{get:function(){return v;},set:function(){},configurable:false});}catch(e){o[k]=v;}}catch(e){}})();\n"
    }
    "abort-on-property-read" -> {
      val prop = rule.args.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
      val parts = prop.split('.').filter { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '_' || c == '$' } }
      if (parts.isEmpty()) return null
      val path = parts.joinToString(".") { JSONObject.quote(it) }
      "(function(){try{var p=[$path];var o=window;for(var i=0;i<p.length-1;i++){if(o[p[i]]==null)o[p[i]]={};o=o[p[i]];}" +
        "var k=p[p.length-1];Object.defineProperty(o,k,{get:function(){throw new Error('aborted');},configurable:true});}catch(e){}})();\n"
    }
      "nowebrtc" -> "(function(){try{window.RTCPeerConnection=function(){throw new Error('blocked');};window.webkitRTCPeerConnection=window.RTCPeerConnection;}catch(e){}})();\n"
      else -> null
    }
  }

  private val PROCEDURAL_JS = """
    var __lmHide=function(){
      for(var i=0;i<procs.length;i++){
        var sel=procs[i]; if(!sel)continue;
        try{
          var m=sel.match(/^(.*?):has-text\(["']?(.*?)["']?\)$/);
          if(m){var base=m[1]||'*';var text=m[2];var els=document.querySelectorAll(base);
            for(var j=0;j<els.length;j++){if((els[j].innerText||els[j].textContent||'').indexOf(text)>=0){els[j].style.display='none!important';}}continue;}
          m=sel.match(/^(.*?):contains\(["']?(.*?)["']?\)$/);
          if(m){var base2=m[1]||'*';var text2=m[2];var els2=document.querySelectorAll(base2);
            for(var j2=0;j2<els2.length;j2++){if((els2[j2].innerText||els2[j2].textContent||'').indexOf(text2)>=0){els2[j2].style.display='none!important';}}continue;}
          m=sel.match(/^(.*?):xpath\((.*)\)$/);
          if(m){var res=document.evaluate(m[2],document,null,XPathResult.ORDERED_NODE_SNAPSHOT_TYPE,null);
            for(var k=0;k<res.snapshotLength;k++){var n=res.snapshotItem(k);if(n&&n.style)n.style.display='none!important';}continue;}
          m=sel.match(/^(.*?):upward\((\d+)\)$/);
          if(m){var els3=document.querySelectorAll(m[1]);var up=parseInt(m[2],10);
            for(var j3=0;j3<els3.length;j3++){var e=els3[j3];for(var u=0;u<up&&e;u++)e=e.parentElement;if(e)e.style.display='none!important';}continue;}
          m=sel.match(/^(.*?):remove\(\)$/);
          if(m){var els4=document.querySelectorAll(m[1]);for(var j4=0;j4<els4.length;j4++){els4[j4].remove();}continue;}
          var els5=document.querySelectorAll(sel);
          for(var j5=0;j5<els5.length;j5++){els5[j5].style.display='none!important';}
        }catch(e){}
      }
    };
    var __lmRun=function(){try{__lmHide();}catch(e){}};
    if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',__lmRun);}
    __lmRun();
    try{var mo=new MutationObserver(function(){if(window.__lmT)return;window.__lmT=setTimeout(function(){window.__lmT=0;__lmRun();},120);});
      mo.observe(document.documentElement||document,{childList:true,subtree:true});}catch(e){}
  """.trimIndent()
}
