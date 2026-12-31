// Just enough HTML handling to read shop pages.
package com.github.varad9800x3d.mypocket.price

private val entityRe = Regex("""&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,30});""")

// The named characters 160 to 255, in order.
private val latin1 = ("nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr deg plusmn sup2 sup3 " +
    "acute micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave Aacute Acirc Atilde Auml Aring " +
    "AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times " +
    "Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig agrave aacute acirc atilde auml aring aelig ccedil egrave " +
    "eacute ecirc euml igrave iacute icirc iuml eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute " +
    "ucirc uuml yacute thorn yuml").split(' ').withIndex().associate { (i, name) -> name to (160 + i) }

private val entities: Map<String, Int> = latin1 + mapOf(
    "amp" to 38, "lt" to 60, "gt" to 62, "quot" to 34, "apos" to 39, "euro" to 8364, "trade" to 8482,
    "ndash" to 8211, "mdash" to 8212, "lsquo" to 8216, "rsquo" to 8217, "sbquo" to 8218, "ldquo" to 8220,
    "rdquo" to 8221, "bdquo" to 8222, "bull" to 8226, "hellip" to 8230, "prime" to 8242, "Prime" to 8243,
    "thinsp" to 8201, "ensp" to 8194, "emsp" to 8195, "zwnj" to 8204, "zwj" to 8205, "minus" to 8722,
    "comma" to 44, "period" to 46, "colon" to 58, "excl" to 33, "quest" to 63, "num" to 35, "dollar" to 36,
    "percnt" to 37, "lpar" to 40, "rpar" to 41, "plus" to 43, "sol" to 47, "lsqb" to 91, "rsqb" to 93,
    "equals" to 61, "hyphen" to 8208, "larr" to 8592, "rarr" to 8594, "star" to 9734, "starf" to 9733,
)

internal fun unescapeHtml(s: String): String {
    if ('&' !in s) return s
    return entityRe.replace(s) { m ->
        val name = m.groupValues[1]
        val code = when {
            name.startsWith("#x") || name.startsWith("#X") -> name.substring(2).toIntOrNull(16)
            name.startsWith("#") -> name.substring(1).toIntOrNull()
            else -> entities[name]
        }
        if (code != null && code > 0 && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
    }
}

internal val tagRe = Regex("""<[^>]*>""")
internal val hrefRe = Regex("""\bhref="([^"]*)"""")

/** The text of a piece of HTML on one line. */
internal fun plain(s: String) = fields(unescapeHtml(tagRe.replace(s, ""))).joinToString(" ")

internal val hiddenRe = Regex(
    """<script\b.*?</script>|<style\b.*?</style>|<noscript\b.*?</noscript>|<svg\b.*?</svg>|<!--.*?-->""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)

/** Turns HTML into the lines a person would see. */
internal fun visibleText(html: String): String =
    unescapeHtml(tagRe.replace(html, "\n")).split('\n').mapNotNull { line ->
        // Only ordinary spaces: some countries write 1 299 with a special one.
        line.split(' ', '\t', '\r').filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { null }
    }.joinToString("\n")
