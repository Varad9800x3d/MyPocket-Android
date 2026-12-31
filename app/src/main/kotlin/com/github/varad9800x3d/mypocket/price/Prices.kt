// Price reading: picks real item prices out of listing text and throws away
// discounts, EMIs and list prices.
package com.github.varad9800x3d.mypocket.price

import kotlin.math.abs
import kotlin.math.max

class Region(
    val code: String,
    val currency: String,
    val ddg: String, // search region
    val lang: String, // search language
    val dollar: List<String>?, // letters allowed in front of "$"
    val amazon: String,
    val ebay: String,
)

val regions: Map<String, Region> = listOf(
    Region("IN", "INR", "in-en", "en-IN", null, "www.amazon.in", ""),
    Region("US", "USD", "us-en", "en-US", listOf("", "US"), "www.amazon.com", "www.ebay.com"),
    Region("GB", "GBP", "uk-en", "en-GB", null, "www.amazon.co.uk", "www.ebay.co.uk"),
    Region("CA", "CAD", "ca-en", "en-CA", listOf("", "C", "CA"), "www.amazon.ca", "www.ebay.ca"),
    Region("AU", "AUD", "au-en", "en-AU", listOf("", "A", "AU"), "www.amazon.com.au", "www.ebay.com.au"),
    Region("DE", "EUR", "de-de", "de-DE", null, "www.amazon.de", "www.ebay.de"),
    Region("FR", "EUR", "fr-fr", "fr-FR", null, "www.amazon.fr", "www.ebay.fr"),
    Region("ES", "EUR", "es-es", "es-ES", null, "www.amazon.es", "www.ebay.es"),
    Region("IT", "EUR", "it-it", "it-IT", null, "www.amazon.it", "www.ebay.it"),
    Region("NL", "EUR", "nl-nl", "nl-NL", null, "www.amazon.nl", "www.ebay.nl"),
    Region("IE", "EUR", "ie-en", "en-IE", null, "www.amazon.ie", "www.ebay.ie"),
).associateBy { it.code }

/** A pattern that ignores capitals. */
internal fun re(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

// ---------- amounts ----------

private const val AMOUNT =
    """(\d{1,3}(?:(?:,\d{2})*,\d{3}|(?:\.\d{3})+|(?:[\x{00a0}\x{202f}]\d{3})+)|\d+)((?:[.,]\d{1,2})?)(\s?(?:lakhs?|lacs?|crores?)\b|k\b)?"""

private class Symbols(val before: Regex, val after: Regex? = null) // symbol before or after the number

private val dollarRe = re("""(?:\b([a-z]{1,3}))?\$\s?""" + AMOUNT)

private val currencies = mapOf(
    "INR" to Symbols(re("""(?:₹|\bRs\.?|\bINR)\s*""" + AMOUNT), re("""\b""" + AMOUNT + """\s?INR\b""")),
    "USD" to Symbols(re("""\bUSD\s?""" + AMOUNT)),
    "CAD" to Symbols(re("""\bCAD\s?""" + AMOUNT)),
    "AUD" to Symbols(re("""\bAUD\s?""" + AMOUNT)),
    "GBP" to Symbols(re("""(?:£|\bGBP)\s?""" + AMOUNT)),
    "EUR" to Symbols(re("""(?:€|\bEUR)\s?""" + AMOUNT), re(AMOUNT + """\s?(?:€|EUR\b)""")),
)

// Words just before an amount that show it is not the selling price.
private val notPriceBefore = re(
    """(?:\bsav(?:e[sd]?|ings?)\b[^₹$£€\d.]{0,25}|\badditional|\bextra|\bflat|\bcashback(?: of)?|\bdiscount(?: of)?|\boff\b|\bemi\b(?: starting)?(?: from| at)?|\bdelivery(?: charges?)?|\bshipping(?: fee| charges?)?|\bfee(?: of)?|\bwarranty(?: at)?|\bunder|\bbelow|\bless than|\bup ?to|\bby|\bcoupon(?: of)?|\bvoucher|\bexchange(?: value| bonus)?(?: of)?(?: up ?to)?|\bincrease of|\bdecrease of|\bwas|\+)\s*[\-(:]*\s*\z""",
)
private val listPriceBefore = re(
    """(?:\bmrp\b|m\.r\.p|\blaunch(?:ed)?\b|\boriginal(?:ly)?\b|\bretail price\b)[^₹$£€\d]{0,30}(?:\d+ ?[gt]b[^₹$£€\d]{0,8})?\z""",
)
private val notPriceAfter = re(
    """^\s*(?:/-)?\s*(?:off\b|discount|cashback|saving|price (?:cut|drop)|cheaper\b|/ ?mo|per month|a month|p\.m\b|emi\b|extra\b|instant|shipping|delivery (?:charge|fee))""",
)
private val rangeRe = re("""^\s*(?:-|–|—|to)\s*\z""")
private val percentRe = re("""(\d{1,2})\s?%""")

class PriceHit(
    val value: Double,
    val label: String, // the text in front of the price, used to spot other models
    val upper: Boolean, // the top end of a range such as "₹28,000–₹34,000"
)

private fun parseAmount(whole: String, fraction: String, unit: String): Double {
    var v = whole.filter { it in '0'..'9' }.toDoubleOrNull() ?: return 0.0
    if (fraction.length > 1) v += "0.${fraction.substring(1)}".toDoubleOrNull() ?: 0.0
    val u = unit.trim().lowercase()
    return when {
        u == "k" -> v * 1e3
        u.startsWith("la") -> v * 1e5
        u.startsWith("cr") -> v * 1e7
        else -> v
    }
}

fun findPrices(text: String, reg: Region): List<PriceHit> {
    class Found(val start: Int, val end: Int, val value: Double)

    val all = mutableListOf<Found>()
    fun add(m: MatchResult, group: Int) {
        val value = parseAmount(m.groupValues[group], m.groupValues[group + 1], m.groupValues[group + 2])
        all.add(Found(m.range.first, m.range.last + 1, value))
    }
    val symbols = currencies.getValue(reg.currency)
    for (pattern in listOfNotNull(symbols.before, symbols.after)) {
        for (m in pattern.findAll(text)) add(m, 1)
    }
    if (reg.dollar != null) {
        for (m in dollarRe.findAll(text)) if (m.groupValues[1].uppercase() in reg.dollar) add(m, 2)
    }
    all.sortBy { it.start }

    // A price that another one undercuts by the advertised percentage is the
    // crossed-out list price, as in "₹36,299 ₹61,667 41% OFF".
    val percents = percentRe.findAll(text).map { it.groupValues[1].toDouble() }.filter { it >= 10 }.toList()
    fun listPrice(v: Double) = percents.any { p ->
        all.any { it.value < v && abs(v * (1 - p / 100) - it.value) <= v * 0.015 }
    }

    val out = mutableListOf<PriceHit>()
    var last = 0
    var dropped = false
    for (m in all) {
        if (m.start < last) continue
        var label = text.substring(last, m.start)
        val ranged = last > 0 && rangeRe.containsMatchIn(label)
        last = m.end
        label = label.substring(label.lastIndexOfAny(charArrayOf('\n', '|', '•')) + 1).takeLast(90)
        val before = text.substring(max(0, m.start - 45), m.start)
        // The second half of a rejected range is rejected too.
        if (m.value <= 0 || (ranged && dropped) || listPrice(m.value) || notPriceBefore.containsMatchIn(before) ||
            listPriceBefore.containsMatchIn(before) || notPriceAfter.containsMatchIn(text.substring(m.end))
        ) {
            dropped = true
            continue
        }
        dropped = false
        out.add(PriceHit(m.value, label, ranged))
    }
    return out
}
