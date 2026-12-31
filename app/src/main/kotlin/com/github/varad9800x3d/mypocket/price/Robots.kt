// Each site says in /robots.txt which pages programs may read. The app obeys
// it (RFC 9309).
package com.github.varad9800x3d.mypocket.price

/** A robots.txt pattern: "*" stands for anything and a final "$" for the end. */
internal fun robotsMatch(pattern: String, path: String): Boolean {
    val anchored = pattern.endsWith("$")
    val parts = pattern.removeSuffix("$").split('*')
    if (!path.startsWith(parts[0])) return false
    var at = parts[0].length
    for (i in 1 until parts.size) {
        val part = parts[i]
        if (anchored && i == parts.lastIndex) return path.length - part.length >= at && path.endsWith(part)
        val found = path.indexOf(part, at)
        if (found < 0) return false
        at = found + part.length
    }
    return !anchored || at == path.length
}

private class Rule(val allow: Boolean, val pattern: String)

/**
 * Applies the rules for "mypocket" if there are any, else "*". The longest
 * matching rule wins, and Allow wins a tie.
 */
internal fun robotsAllows(robots: String, path: String): Boolean {
    val ours = mutableListOf<Rule>()
    val everyone = mutableListOf<Rule>()
    val agents = mutableListOf<String>()
    var named = false
    var inRules = false
    for (raw in robots.removePrefix("\uFEFF").split('\n')) {
        val line = raw.substringBefore('#')
        if (':' !in line) continue
        val key = line.substringBefore(':').trim().lowercase()
        val value = line.substringAfter(':').trim()
        if (key == "user-agent") {
            if (inRules) {
                agents.clear()
                inRules = false
            }
            agents.add(value.lowercase())
            named = named || value.equals("mypocket", ignoreCase = true)
        } else if (key == "allow" || key == "disallow") {
            inRules = true
            if (value.isEmpty()) continue
            for (agent in agents) {
                if (agent == "mypocket") ours.add(Rule(key == "allow", value))
                if (agent == "*") everyone.add(Rule(key == "allow", value))
            }
        }
    }
    var allowed = true
    var best = -1
    for (rule in if (named) ours else everyone) {
        val length = rule.pattern.length
        if ((length > best || (length == best && rule.allow)) && robotsMatch(rule.pattern, path)) {
            allowed = rule.allow
            best = length
        }
    }
    return allowed
}
