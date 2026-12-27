package com.finnuen.lemonary.util

/** Serializes/deserializes compiled adblock rule files (one rule per line). */
object AdblockCodec {
  private const val SEP = "\t"
  private const val ARG_SEP = "\u001F"

  fun encodeUrlRule(rule: UrlRule): String {
    val flags = buildString {
      if (rule.thirdPartyOnly) append('3')
      if (rule.firstPartyOnly) append('1')
      if (rule.important) append('i')
    }
    return listOf(
      rule.pattern,
      rule.token,
      rule.includeDomains.joinToString(","),
      rule.excludeDomains.joinToString(","),
      rule.requiredTypes.joinToString(","),
      rule.excludedTypes.joinToString(","),
      flags,
    ).joinToString(SEP)
  }

  fun decodeUrlRule(line: String): UrlRule? {
    val p = line.split(SEP)
    if (p.size < 7 || p[0].isEmpty()) return null
    val flags = p[6]
    return UrlRule(
      pattern = p[0],
      token = p[1],
      includeDomains = splitSet(p[2]),
      excludeDomains = splitSet(p[3]),
      requiredTypes = splitSet(p[4]),
      excludedTypes = splitSet(p[5]),
      thirdPartyOnly = flags.contains('3'),
      firstPartyOnly = flags.contains('1'),
      important = flags.contains('i'),
    )
  }

  fun encodeRegexRule(rule: RegexRule): String {
    val flags = buildString {
      if (rule.thirdPartyOnly) append('3')
      if (rule.firstPartyOnly) append('1')
    }
    return listOf(
      rule.source,
      rule.includeDomains.joinToString(","),
      rule.excludeDomains.joinToString(","),
      rule.requiredTypes.joinToString(","),
      rule.excludedTypes.joinToString(","),
      flags,
    ).joinToString(SEP)
  }

  fun decodeRegexRule(line: String): RegexRule? {
    val p = line.split(SEP)
    if (p.size < 6 || p[0].length !in 2 until 300) return null
    val regex = runCatching { Regex(p[0], RegexOption.IGNORE_CASE) }.getOrNull() ?: return null
    return RegexRule(
      source = p[0],
      regex = regex,
      includeDomains = splitSet(p[1]),
      excludeDomains = splitSet(p[2]),
      requiredTypes = splitSet(p[3]),
      excludedTypes = splitSet(p[4]),
      thirdPartyOnly = p[5].contains('3'),
      firstPartyOnly = p[5].contains('1'),
    )
  }

  fun encodeCosmeticRule(rule: CosmeticRule): String = listOf(
    rule.selector,
    rule.includeDomains.joinToString(","),
    rule.excludeDomains.joinToString(","),
    if (rule.procedural) "1" else "0",
  ).joinToString(SEP)

  fun decodeCosmeticRule(line: String): CosmeticRule? {
    val p = line.split(SEP)
    if (p.isEmpty() || p[0].isEmpty()) return null
    return CosmeticRule(
      selector = p[0],
      includeDomains = splitSet(p.getOrElse(1) { "" }),
      excludeDomains = splitSet(p.getOrElse(2) { "" }),
      procedural = p.getOrElse(3) { "0" } == "1",
    )
  }

  fun encodeScriptlet(rule: ScriptletRule): String = listOf(
    rule.name,
    rule.args.joinToString(ARG_SEP),
    rule.includeDomains.joinToString(","),
    rule.excludeDomains.joinToString(","),
  ).joinToString(SEP)

  fun decodeScriptlet(line: String): ScriptletRule? {
    val p = line.split(SEP)
    if (p.size < 4 || p[0].isEmpty()) return null
    return ScriptletRule(
      name = p[0],
      args = if (p[1].isEmpty()) emptyList() else p[1].split(ARG_SEP),
      includeDomains = splitSet(p[2]),
      excludeDomains = splitSet(p[3]),
    )
  }

  private fun splitSet(raw: String): Set<String> =
    if (raw.isBlank()) emptySet() else raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}
