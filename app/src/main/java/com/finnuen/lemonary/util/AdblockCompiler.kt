package com.finnuen.lemonary.util

import java.util.Locale

/**
 * Compiled EasyList/EasyPrivacy/uBO-style rules used by [AdBlocker].
 * Lazy indexes keep matching fast and are shared safely across request threads.
 */
data class AdblockLists(
  val hosts: Set<String> = emptySet(),
  val allowHosts: Set<String> = emptySet(),
  val hostPaths: Map<String, List<String>> = emptyMap(),
  val urlRules: List<UrlRule> = emptyList(),
  val cosmetic: List<String> = emptyList(),
  val urlExceptions: List<UrlRule> = emptyList(),
  val regexRules: List<RegexRule> = emptyList(),
  val regexExceptions: List<RegexRule> = emptyList(),
  val cosmeticRules: List<CosmeticRule> = emptyList(),
  val cosmeticExceptions: List<CosmeticRule> = emptyList(),
  val scriptlets: List<ScriptletRule> = emptyList(),
  val genericHideDomains: Set<String> = emptySet(),
  val elemHideDomains: Set<String> = emptySet(),
) {
  internal val urlIndex: TokenRuleIndex by lazy(LazyThreadSafetyMode.PUBLICATION) { TokenRuleIndex(urlRules) }
  internal val urlExceptionIndex: TokenRuleIndex by lazy(LazyThreadSafetyMode.PUBLICATION) { TokenRuleIndex(urlExceptions) }
  internal val regexIndex: RegexRuleIndex by lazy(LazyThreadSafetyMode.PUBLICATION) { RegexRuleIndex(regexRules) }
  internal val regexExceptionIndex: RegexRuleIndex by lazy(LazyThreadSafetyMode.PUBLICATION) { RegexRuleIndex(regexExceptions) }
  internal val cosmeticIndex: CosmeticIndex by lazy(LazyThreadSafetyMode.PUBLICATION) {
    CosmeticIndex(cosmeticRules, cosmeticExceptions)
  }
}

data class UrlRule(
  val pattern: String,
  val token: String,
  val includeDomains: Set<String> = emptySet(),
  val excludeDomains: Set<String> = emptySet(),
  val requiredTypes: Set<String> = emptySet(),
  val excludedTypes: Set<String> = emptySet(),
  val thirdPartyOnly: Boolean = false,
  val firstPartyOnly: Boolean = false,
  val important: Boolean = false,
)

data class RegexRule(
  val source: String,
  val regex: Regex,
  val includeDomains: Set<String> = emptySet(),
  val excludeDomains: Set<String> = emptySet(),
  val requiredTypes: Set<String> = emptySet(),
  val excludedTypes: Set<String> = emptySet(),
  val thirdPartyOnly: Boolean = false,
  val firstPartyOnly: Boolean = false,
)

data class CosmeticRule(
  val selector: String,
  val includeDomains: Set<String> = emptySet(),
  val excludeDomains: Set<String> = emptySet(),
  val procedural: Boolean = false,
)

data class ScriptletRule(
  val name: String,
  val args: List<String>,
  val includeDomains: Set<String> = emptySet(),
  val excludeDomains: Set<String> = emptySet(),
)

/**
 * Pure parser for EasyList/EasyPrivacy filter syntax: hosts, host+path,
 * generic/domain-scoped URL patterns, third-party and type options, exception
 * rules, regex rules, generic/domain cosmetic filters and scriptlets.
 */
object AdblockCompiler {
  private val optionsRegex = Regex("""^(.*)\$([a-z0-9_~=.,|\-]+)$""", RegexOption.IGNORE_CASE)
  private val hostOnlyRegex = Regex("""^([a-z0-9.-]+)\^$""")
  private val hostPathRegex = Regex("""^([a-z0-9.-]+)(/.*)$""")
  private val regexLineRegex = Regex("""^/(.+)/$""")
  private val cosmeticDomainRegex = Regex("""^~?[a-z0-9.-]+$""")
  private val adKeyword = Regex("""(?i)(ad|ads|advert|banner|pop|prebid|sponsor|promo|track|pixel|analytics|monet|juicy|click|tag|pub)""")
  private val proceduralTokens = listOf(
    ":has-text(", ":contains(", ":xpath(", ":upward(", ":nth-ancestor(",
    ":remove(", ":matches-css", ":-abp-", ":style(",
  )
  private val unsafeCosmetic = listOf(":style(", ":-abp-", "::before", "::after")
  private val typeOptions = setOf(
    "script", "image", "stylesheet", "css", "font", "media", "xmlhttprequest", "xhr",
    "subdocument", "frame", "websocket", "ping", "object", "other",
  )
  private val ignoredOptions = setOf(
    "match-case", "important", "first-party", "~third-party", "strict3p", "strict1p",
  )

  private data class ParsedOptions(
    val includeDomains: Set<String> = emptySet(),
    val excludeDomains: Set<String> = emptySet(),
    val requiredTypes: Set<String> = emptySet(),
    val excludedTypes: Set<String> = emptySet(),
    val thirdPartyOnly: Boolean = false,
    val firstPartyOnly: Boolean = false,
    val important: Boolean = false,
    val genericHide: Boolean = false,
    val elemHide: Boolean = false,
    val skip: Boolean = false,
  )

  fun compile(lines: Sequence<String>): AdblockLists {
    val hosts = HashSet<String>(120_000)
    val allow = HashSet<String>(1_000)
    val hostPaths = HashMap<String, MutableSet<String>>()
    val urlRules = LinkedHashSet<UrlRule>()
    val urlExceptions = LinkedHashSet<UrlRule>()
    val genericCosmetic = LinkedHashSet<String>()
    val cosmeticRules = LinkedHashSet<CosmeticRule>()
    val cosmeticExceptions = LinkedHashSet<CosmeticRule>()
    val scriptlets = LinkedHashSet<ScriptletRule>()
    val regexRules = mutableListOf<RegexRule>()
    val regexExceptions = mutableListOf<RegexRule>()
    val genericHide = HashSet<String>()
    val elemHide = HashSet<String>()

    for (raw in lines) {
      val line = raw.trim()
      if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) continue
      if (line.contains("#@#") || line.contains("##") || line.contains("#?#")) {
        parseCosmetic(line, genericCosmetic, cosmeticRules, cosmeticExceptions)?.let { scriptlets.add(it) }
        continue
      }
      if (line.contains("#$#")) continue
      if (line.startsWith("@@")) {
        val body = line.substring(2)
        val (pattern, options) = splitOptions(body)
        val parsed = parseOptions(options)
        if (parsed.skip || pattern.isEmpty()) continue
        if (pattern.startsWith("||")) {
          val rest = pattern.substring(2)
          hostOnlyRegex.matchEntire(rest)?.let {
            val host = it.groupValues[1].lowercase(Locale.ROOT)
            if (parsed.includeDomains.isEmpty() && parsed.excludeDomains.isEmpty() &&
              parsed.requiredTypes.isEmpty() && parsed.excludedTypes.isEmpty() &&
              !parsed.thirdPartyOnly && !parsed.firstPartyOnly
            ) {
              allow.add(host)
            } else {
              urlExceptions.add(
                UrlRule(
                  pattern = "//$host^",
                  token = host,
                  includeDomains = parsed.includeDomains,
                  excludeDomains = parsed.excludeDomains,
                  requiredTypes = parsed.requiredTypes,
                  excludedTypes = parsed.excludedTypes,
                  thirdPartyOnly = parsed.thirdPartyOnly,
                  firstPartyOnly = parsed.firstPartyOnly,
                ),
              )
            }
            return@let
          }
          if (pattern.startsWith("||")) {
            val norm = "//" + rest
            if (norm.length in 4 until 400) {
              urlExceptions.add(
                UrlRule(
                  pattern = norm,
                  token = longestLiteralSegment(norm).lowercase(Locale.ROOT),
                  includeDomains = parsed.includeDomains,
                  excludeDomains = parsed.excludeDomains,
                  requiredTypes = parsed.requiredTypes,
                  excludedTypes = parsed.excludedTypes,
                  thirdPartyOnly = parsed.thirdPartyOnly,
                  firstPartyOnly = parsed.firstPartyOnly,
                ),
              )
            }
          }
        } else {
          regexLineRegex.matchEntire(pattern)?.let { match ->
            val source = match.groupValues[1]
            if (source.length in 2 until 300) {
              runCatching { Regex(source, RegexOption.IGNORE_CASE) }.getOrNull()?.let { regex ->
                regexExceptions.add(
                  RegexRule(
                    source = source,
                    regex = regex,
                    includeDomains = parsed.includeDomains,
                    excludeDomains = parsed.excludeDomains,
                    requiredTypes = parsed.requiredTypes,
                    excludedTypes = parsed.excludedTypes,
                    thirdPartyOnly = parsed.thirdPartyOnly,
                    firstPartyOnly = parsed.firstPartyOnly,
                  ),
                )
              }
            }
            return@let
          } ?: run {
            val norm = normalizePattern(pattern)
            if (norm.length in 4 until 400) {
              urlExceptions.add(
                UrlRule(
                  pattern = norm,
                  token = longestLiteralSegment(norm).lowercase(Locale.ROOT),
                  includeDomains = parsed.includeDomains,
                  excludeDomains = parsed.excludeDomains,
                  requiredTypes = parsed.requiredTypes,
                  excludedTypes = parsed.excludedTypes,
                  thirdPartyOnly = parsed.thirdPartyOnly,
                  firstPartyOnly = parsed.firstPartyOnly,
                ),
              )
            }
          }
        }
        continue
      }

      val (pattern, options) = splitOptions(line)
      val parsed = parseOptions(options)
      if (parsed.skip) continue
      if (parsed.genericHide || parsed.elemHide) {
        if (pattern.isEmpty() || pattern == "*") {
          if (parsed.genericHide) genericHide.addAll(parsed.includeDomains)
          if (parsed.elemHide) elemHide.addAll(parsed.includeDomains)
          if (parsed.includeDomains.isEmpty()) {
            if (parsed.genericHide) genericHide.add("*")
            if (parsed.elemHide) elemHide.add("*")
          }
          continue
        }
      }
      if (parsed.important) continue
      if (pattern.startsWith("||")) {
        val rest = pattern.substring(2)
        hostOnlyRegex.matchEntire(rest)?.let {
          val host = it.groupValues[1].lowercase(Locale.ROOT)
          if (parsed.includeDomains.isEmpty() && parsed.excludeDomains.isEmpty() &&
            parsed.requiredTypes.isEmpty() && parsed.excludedTypes.isEmpty() &&
            !parsed.thirdPartyOnly && !parsed.firstPartyOnly
          ) {
            hosts.add(host)
          } else {
            urlRules.add(
              UrlRule(
                pattern = "//$host^",
                token = host,
                includeDomains = parsed.includeDomains,
                excludeDomains = parsed.excludeDomains,
                requiredTypes = parsed.requiredTypes,
                excludedTypes = parsed.excludedTypes,
                thirdPartyOnly = parsed.thirdPartyOnly,
                firstPartyOnly = parsed.firstPartyOnly,
              ),
            )
          }
          return@let
        }
        hostPathRegex.matchEntire(rest)?.let {
          val host = it.groupValues[1].lowercase(Locale.ROOT)
          val path = it.groupValues[2]
          if (path.none { c -> c == '*' || c == '^' || c == '|' } &&
            parsed.includeDomains.isEmpty() && parsed.excludeDomains.isEmpty() &&
            parsed.requiredTypes.isEmpty() && parsed.excludedTypes.isEmpty() &&
            !parsed.thirdPartyOnly && !parsed.firstPartyOnly
          ) {
            hostPaths.getOrPut(host) { LinkedHashSet() }.add(path)
          } else if (path.length < 300) {
            val norm = "//$host$path"
            urlRules.add(
              UrlRule(
                pattern = norm,
                token = longestLiteralSegment(norm).lowercase(Locale.ROOT),
                includeDomains = parsed.includeDomains,
                excludeDomains = parsed.excludeDomains,
                requiredTypes = parsed.requiredTypes,
                excludedTypes = parsed.excludedTypes,
                thirdPartyOnly = parsed.thirdPartyOnly,
                firstPartyOnly = parsed.firstPartyOnly,
              ),
            )
          }
          return@let
        }
        continue
      }
      regexLineRegex.matchEntire(pattern)?.let { match ->
        val source = match.groupValues[1]
        if (source.length in 2 until 300) {
          runCatching { Regex(source, RegexOption.IGNORE_CASE) }.getOrNull()?.let { regex ->
            regexRules.add(
              RegexRule(
                source = source,
                regex = regex,
                includeDomains = parsed.includeDomains,
                excludeDomains = parsed.excludeDomains,
                requiredTypes = parsed.requiredTypes,
                excludedTypes = parsed.excludedTypes,
                thirdPartyOnly = parsed.thirdPartyOnly,
                firstPartyOnly = parsed.firstPartyOnly,
              ),
            )
          }
        }
        return@let
      } ?: run {
        val generic = normalizePattern(pattern)
        if (generic.length in 4 until 300 &&
          (pattern.startsWith("|") || generic.startsWith("/") || generic.contains('*') || generic.contains('^')) &&
          adKeyword.containsMatchIn(generic)
        ) {
          val literal = generic.filterNot { it == '*' || it == '^' }
          val token = longestLiteralSegment(generic).lowercase(Locale.ROOT)
          if (literal.length >= 5 && token.length >= 3) {
            urlRules.add(
              UrlRule(
                pattern = generic,
                token = token,
                includeDomains = parsed.includeDomains,
                excludeDomains = parsed.excludeDomains,
                requiredTypes = parsed.requiredTypes,
                excludedTypes = parsed.excludedTypes,
                thirdPartyOnly = parsed.thirdPartyOnly,
                firstPartyOnly = parsed.firstPartyOnly,
              ),
            )
          }
        }
      }
    }

    return AdblockLists(
      hosts = hosts,
      allowHosts = allow,
      hostPaths = hostPaths.mapValues { it.value.toList() },
      urlRules = urlRules.toList(),
      cosmetic = genericCosmetic.toList(),
      urlExceptions = urlExceptions.toList(),
      regexRules = regexRules,
      regexExceptions = regexExceptions,
      cosmeticRules = cosmeticRules.toList(),
      cosmeticExceptions = cosmeticExceptions.toList(),
      scriptlets = scriptlets.toList(),
      genericHideDomains = genericHide,
      elemHideDomains = elemHide,
    )
  }

  private fun splitOptions(line: String): Pair<String, String> {
    optionsRegex.matchEntire(line)?.let { return it.groupValues[1] to it.groupValues[2] }
    return line to ""
  }

  private fun parseOptions(options: String): ParsedOptions {
    if (options.isEmpty()) return ParsedOptions()
    val includeDomains = LinkedHashSet<String>()
    val excludeDomains = LinkedHashSet<String>()
    val requiredTypes = LinkedHashSet<String>()
    val excludedTypes = LinkedHashSet<String>()
    var thirdPartyOnly = false
    var firstPartyOnly = false
    var important = false
    var genericHide = false
    var elemHide = false
    for (rawOpt in options.split(',')) {
      val opt = rawOpt.trim().lowercase(Locale.ROOT)
      if (opt.isEmpty()) continue
      when {
        opt.startsWith("domain=") -> {
          val value = rawOpt.substringAfter("=", "").trim()
          for (entry in value.split('|')) {
            val e = entry.trim().lowercase(Locale.ROOT)
            if (e.isEmpty()) continue
            if (e.startsWith("~")) excludeDomains.add(e.drop(1)) else includeDomains.add(e)
          }
        }
        opt == "third-party" || opt == "3p" -> thirdPartyOnly = true
        opt == "~third-party" || opt == "first-party" || opt == "1p" -> firstPartyOnly = true
        opt == "important" -> important = true
        opt == "generichide" || opt == "ghide" -> genericHide = true
        opt == "elemhide" || opt == "ehide" -> elemHide = true
        opt == "badfilter" || opt == "denyallow" || opt.startsWith("denyallow=") ||
          opt == "csp" || opt.startsWith("csp=") || opt.startsWith("redirect") ||
          opt.startsWith("removeparam") || opt.startsWith("header=") ||
          opt == "document" || opt == "doc" || opt == "popup" || opt == "popunder" ||
          opt.contains("$") -> return ParsedOptions(skip = true)
        opt.startsWith("~") -> {
          val type = normalizeType(opt.drop(1))
          if (type != null) excludedTypes.add(type)
          else if (opt.drop(1) !in ignoredOptions) return ParsedOptions(skip = true)
        }
        else -> {
          val type = normalizeType(opt)
          when {
            type != null -> requiredTypes.add(type)
            opt in ignoredOptions -> Unit
            else -> Unit
          }
        }
      }
    }
    return ParsedOptions(
      includeDomains = includeDomains,
      excludeDomains = excludeDomains,
      requiredTypes = requiredTypes,
      excludedTypes = excludedTypes,
      thirdPartyOnly = thirdPartyOnly,
      firstPartyOnly = firstPartyOnly,
      important = important,
      genericHide = genericHide,
      elemHide = elemHide,
    )
  }

  private fun normalizeType(raw: String): String? = when (raw) {
    "script" -> "script"
    "image", "img" -> "image"
    "stylesheet", "css" -> "stylesheet"
    "font" -> "font"
    "media" -> "media"
    "xmlhttprequest", "xhr", "xhr-block" -> "xmlhttprequest"
    "subdocument", "frame" -> "subdocument"
    "websocket" -> "websocket"
    "ping", "beacon" -> "ping"
    "object" -> "object"
    "other" -> "other"
    else -> null
  }

  private fun parseCosmetic(
    line: String,
    genericCosmetic: MutableSet<String>,
    cosmeticRules: MutableSet<CosmeticRule>,
    cosmeticExceptions: MutableSet<CosmeticRule>,
  ): ScriptletRule? {
    val exception = line.contains("#@#")
    val marker = when {
      line.contains("#@#") -> "#@#"
      line.contains("#?#") -> "#?#"
      else -> "##"
    }
    val idx = line.indexOf(marker)
    if (idx < 0) return null
    val domainsPart = line.substring(0, idx).trim()
    val selector = line.substring(idx + marker.length).trim()
    if (selector.isEmpty() || selector.length > 320) return null
    val include = LinkedHashSet<String>()
    val exclude = LinkedHashSet<String>()
    if (domainsPart.isNotEmpty()) {
      for (rawDomain in domainsPart.split(',')) {
        val d = rawDomain.trim().lowercase(Locale.ROOT)
        if (d.isEmpty()) continue
        if (!cosmeticDomainRegex.matches(d)) return null
        if (d.startsWith("~")) exclude.add(d.drop(1)) else include.add(d)
      }
    }
    if (selector.startsWith("+js(")) {
      if (exception) return null
      val inner = selector.substringAfter("+js(").trimEnd(')')
      val parts = splitScriptletArgs(inner)
      val name = parts.firstOrNull()?.trim()?.lowercase(Locale.ROOT) ?: return null
      if (name !in SUPPORTED_SCRIPTLET_SET) return null
      return ScriptletRule(name, parts.drop(1), include, exclude)
    }
    if (selector == "html" || selector == "body" || selector == "*" ||
      selector.none { c -> c == '{' || c == '}' || c == ';' || c == '|' } && selector.startsWith("^")
    ) return null
    if (selector.any { it == '{' || it == '}' || it == ';' || it == '|' }) return null
    if (selector.startsWith("^")) return null
    if (unsafeCosmetic.any { selector.contains(it) }) return null
    val procedural = isProcedural(selector)
    val rule = CosmeticRule(selector, include, exclude, procedural)
    if (exception) {
      cosmeticExceptions.add(rule)
    } else {
      cosmeticRules.add(rule)
      if (!procedural && include.isEmpty() && exclude.isEmpty() && marker != "#?#") {
        genericCosmetic.add(selector)
      }
    }
    return null
  }

  private fun splitScriptletArgs(inner: String): List<String> {
    val out = mutableListOf<String>()
    val current = StringBuilder()
    var quote: Char? = null
    var i = 0
    while (i < inner.length) {
      val c = inner[i]
      if (quote != null) {
        if (c == quote) quote = null else current.append(c)
      } else if (c == ',' || c == '\\') {
        if (c == '\\') { i++; if (i < inner.length) current.append(inner[i]) }
        else {
          out.add(current.toString().trim())
          current.clear()
        }
      } else if (c == '"' || c == '\'') {
        quote = c
      } else {
        current.append(c)
      }
      i++
    }
    out.add(current.toString().trim())
    return out
  }

  fun isProcedural(selector: String): Boolean = proceduralTokens.any { selector.contains(it, ignoreCase = true) }

  private fun normalizePattern(pattern: String): String {
    var p = pattern
    if (p.startsWith("||")) p = "//" + p.substring(2)
    else if (p.startsWith("|")) p = p.substring(1)
    if (p.endsWith("|")) p = p.dropLast(1)
    return p
  }

  fun tokenOf(pattern: String): String = longestLiteralSegment(pattern)

  fun longestLiteralSegment(pattern: String): String {
    var best = ""
    var current = StringBuilder()
    for (c in pattern) {
      if (c == '*' || c == '^' || c == '|') {
        if (current.length > best.length) best = current.toString()
        current = StringBuilder()
      } else {
        current.append(c)
      }
    }
    if (current.length > best.length) best = current.toString()
    return best
  }

  const val SUPPORTED_SCRIPTLETS = "set-constant,abort-on-property-read,nowebrtc"
  val SUPPORTED_SCRIPTLET_SET = SUPPORTED_SCRIPTLETS.split(',').toSet()
}

/** Pure matching helpers for compiled rules; used by [AdBlocker] and tests. */
object AdblockMatcher {
  fun hostBlocked(host: String, lists: AdblockLists): Boolean {
    var cur = host.lowercase(Locale.ROOT).trimEnd('.')
    while (cur.isNotEmpty()) {
      if (cur in lists.allowHosts) return false
      if (cur in lists.hosts) return true
      val dot = cur.indexOf('.')
      if (dot < 0) break
      cur = cur.substring(dot + 1)
    }
    return false
  }

  fun urlBlocked(
    url: String,
    lists: AdblockLists,
    pageHost: String? = null,
    requestType: String? = null,
  ): Boolean {
    val lower = url.lowercase(Locale.ROOT)
    val requestHost = UrlTools.fastHost(url)
    val page = pageHost?.lowercase(Locale.ROOT)?.removePrefix("www.")
    var blocked = requestHost.isNotEmpty() && hostBlocked(requestHost, lists)
    if (!blocked && requestHost.isNotEmpty()) {
      var cur = requestHost.trimEnd('.')
      while (cur.isNotEmpty()) {
        val paths = lists.hostPaths[cur]
        if (paths != null) {
          val afterHost = lower.substringAfter(cur, "")
          if (paths.any { afterHost.contains(it) }) {
            blocked = true
            break
          }
        }
        val dot = cur.indexOf('.')
        if (dot < 0) break
        cur = cur.substring(dot + 1)
      }
    }
    if (!blocked) {
      blocked = lists.urlIndex.anyMatch(lower) { rule ->
        conditionsMatch(rule, page, requestHost, requestType) &&
          wildcardMatchSubstring(rule.pattern, lower)
      }
    }
    if (!blocked) {
      blocked = lists.regexIndex.anyMatch(page) { rule ->
        conditionsMatchRegex(rule, page, requestHost, requestType) &&
          rule.regex.containsMatchIn(url)
      }
    }
    if (blocked) {
      if (lists.urlExceptionIndex.anyMatch(lower) { rule ->
          conditionsMatch(rule, page, requestHost, requestType) &&
            wildcardMatchSubstring(rule.pattern, lower)
        }
      ) return false
      if (lists.regexExceptionIndex.anyMatch(page) { rule ->
          conditionsMatchRegex(rule, page, requestHost, requestType) &&
            rule.regex.containsMatchIn(url)
        }
      ) return false
    }
    return blocked
  }

  private fun conditionsMatch(
    rule: UrlRule,
    pageHost: String?,
    requestHost: String,
    requestType: String?,
  ): Boolean {
    if (rule.thirdPartyOnly && pageHost != null && requestHost.isNotEmpty() && sameSite(pageHost, requestHost)) return false
    if (rule.firstPartyOnly && pageHost != null && requestHost.isNotEmpty() && !sameSite(pageHost, requestHost)) return false
    if (rule.requiredTypes.isNotEmpty() && requestType != null && requestType !in rule.requiredTypes) return false
    if (rule.excludedTypes.contains(requestType)) return false
    if (rule.includeDomains.isNotEmpty() && (pageHost == null || rule.includeDomains.none { domainMatches(pageHost, it) })) return false
    if (rule.excludeDomains.any { pageHost != null && domainMatches(pageHost, it) }) return false
    return true
  }

  private fun conditionsMatchRegex(
    rule: RegexRule,
    pageHost: String?,
    requestHost: String,
    requestType: String?,
  ): Boolean {
    if (rule.thirdPartyOnly && pageHost != null && requestHost.isNotEmpty() && sameSite(pageHost, requestHost)) return false
    if (rule.firstPartyOnly && pageHost != null && requestHost.isNotEmpty() && !sameSite(pageHost, requestHost)) return false
    if (rule.requiredTypes.isNotEmpty() && requestType != null && requestType !in rule.requiredTypes) return false
    if (rule.excludedTypes.contains(requestType)) return false
    if (rule.includeDomains.isNotEmpty() && (pageHost == null || rule.includeDomains.none { domainMatches(pageHost, it) })) return false
    if (rule.excludeDomains.any { pageHost != null && domainMatches(pageHost, it) }) return false
    return true
  }

  private fun sameSite(a: String, b: String): Boolean {
    val x = a.removePrefix("www.")
    val y = b.removePrefix("www.")
    return x == y || x.endsWith(".$y") || y.endsWith(".$x")
  }

  fun domainMatches(host: String, domain: String): Boolean {
    val h = host.lowercase(Locale.ROOT).removePrefix("www.")
    val d = domain.lowercase(Locale.ROOT).removePrefix("www.")
    return h == d || h.endsWith(".$d")
  }

  fun domainListMatches(host: String?, include: Set<String>, exclude: Set<String>): Boolean {
    if (host == null) return include.isEmpty()
    if (exclude.any { domainMatches(host, it) }) return false
    if (include.isEmpty()) return true
    return include.any { domainMatches(host, it) }
  }

  fun matchingCosmeticRules(host: String?, lists: AdblockLists): List<CosmeticRule> {
    val h = host?.lowercase(Locale.ROOT)?.removePrefix("www.")
    val elemHide = lists.elemHideDomains.any { it == "*" || (h != null && domainMatches(h, it)) }
    if (elemHide) return emptyList()
    val genericHide = lists.genericHideDomains.any { it == "*" || (h != null && domainMatches(h, it)) }
    val index = lists.cosmeticIndex
    val exceptions = index.exceptionSelectors(h)
    if (lists.cosmeticRules.isEmpty()) {
      if (genericHide) return emptyList()
      return lists.cosmetic.filter { it !in exceptions }
        .map { CosmeticRule(it, procedural = AdblockCompiler.isProcedural(it)) }
    }
    return index.rules(h, genericHide, exceptions)
  }

  fun matchingCosmeticSelectors(host: String?, lists: AdblockLists): List<String> =
    matchingCosmeticRules(host, lists).map { it.selector }

  fun matchingScriptlets(host: String?, lists: AdblockLists): List<ScriptletRule> {
    val h = host?.lowercase(Locale.ROOT)?.removePrefix("www.")
    return lists.scriptlets.filter { domainListMatches(h, it.includeDomains, it.excludeDomains) }
  }

  fun wildcardMatchSubstring(pattern: String, value: String): Boolean {
    if (pattern.isEmpty()) return false
    if (pattern.indexOf('*') < 0 && pattern.indexOf('^') < 0) return value.contains(pattern)
    for (start in 0..value.length) {
      if (wildcardMatch(pattern, value, start)) return true
    }
    return false
  }

  /** Matches [pattern] starting at [valueIndex]; trailing characters in value are allowed. */
  private fun wildcardMatch(pattern: String, value: String, valueIndex: Int): Boolean {
    // `*` matches any run; `^` matches a separator or end (ABP semantics).
    fun match(pi: Int, vi: Int): Boolean {
      var p = pi
      var v = vi
      while (p < pattern.length) {
        val c = pattern[p]
        if (c == '*') {
          while (p < pattern.length && pattern[p] == '*') p++
          if (p == pattern.length) return true
          for (k in v..value.length) {
            if (match(p, k)) return true
          }
          return false
        }
        if (c == '^') {
          if (v == value.length) {
            p++
            continue
          }
          val ch = value[v]
          if (ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == '.' || ch == '%') return false
          p++
          v++
          continue
        }
        if (v >= value.length || value[v] != c) return false
        p++
        v++
      }
      return true
    }
    return match(0, valueIndex)
  }
}
