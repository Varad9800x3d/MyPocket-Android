// Is it the right item? Throws away accessories and other models, sorts
// listings by condition and sums up the prices.
package com.github.varad9800x3d.mypocket.price

import kotlin.math.floor

internal class Query(
    val words: List<String>, // ordinary words
    val models: List<String>, // words with digits, such as "13" or "wh1000xm4"
    val prev: Map<String, String>, // the word in front of each model
    val capacity: String, // "128gb"
    val all: Set<String>,
) {
    fun withoutWords() = Query(emptyList(), models, prev, capacity, all)
}

internal val capacityRe = re("""\b(\d+)\s?(gb|tb)\b""")
private val unitsRe = re("""\b\d+(?:\.\d+)?\s?(?:gb|tb|mah|hz|mm|cm|inch|mp|w)\b""")
private val nonWord = Regex("""[^\p{L}\p{N}]+""")
private val decimalRe = Regex("""\d+\.\d+""")

private fun wordSet(s: String) = s.split(' ').toSet()

private val fillerWords = wordSet("a an the of for with and my old used new second hand refurbished price buy")
private val variantWords = wordSet("pro max mini plus ultra lite se fe neo")
private val accessoryWords = wordSet(
    "case cover protector tempered glass skin charger cable adapter adaptor strap band stand holder mount earpads " +
        "cushion cushions replacement spare parts repair pouch sleeve dummy compatible guard film sticker wallet dock lens",
)

/** Splits at any kind of space, including the unbreakable ones. */
internal fun fields(s: String): List<String> = buildList {
    var start = -1
    for (i in 0..s.length) {
        val space = i == s.length || s[i].isWhitespace() || s[i] == '\u00a0' || s[i] == '\u202f' || s[i] == '\u2007'
        if (space && start >= 0) {
            add(s.substring(start, i))
            start = -1
        } else if (!space && start < 0) {
            start = i
        }
    }
}

internal fun spaced(s: String) = " " + nonWord.replace(s.lowercase(), " ").trim() + " "
internal fun squash(s: String) = nonWord.replace(s.lowercase(), "")
private fun hasDigit(s: String) = s.any { it in '0'..'9' }
internal fun hasLetter(s: String) = s.any { it > '9' }
private fun isDigitAt(s: String, i: Int) = i < s.length && s[i] in '0'..'9'
private fun isAlnum(c: Char) = c in 'a'..'z' || c in '0'..'9'

internal fun parseQuery(item: String): Query {
    val words = mutableListOf<String>()
    val models = mutableListOf<String>()
    val prev = HashMap<String, String>()
    val all = HashSet<String>()
    var text = item.lowercase()
    var capacity = ""
    capacityRe.find(text)?.let {
        capacity = it.groupValues[1] + it.groupValues[2]
        text = capacityRe.replace(text, " ")
    }
    var before = ""
    for (field in fields(text)) {
        val parts = if (hasDigit(field)) listOf(field) else fields(nonWord.replace(field, " "))
        for (part in parts) {
            val number = part.trim('(', ')', '[', ']', ',')
            var p = if (decimalRe.matches(number)) number else squash(part) // "wh-1000xm4" becomes "wh1000xm4"
            if (p.isEmpty()) continue
            all.add(p)
            all.addAll(fields(spaced(field)))
            if (hasDigit(p)) {
                models.add(p)
                prev[p] = before
            } else if (p !in fillerWords) {
                if (p.length > 3) p = p.removeSuffix("s")
                words.add(p)
            }
            before = p
        }
    }
    return Query(words, models, prev, capacity, all)
}

/**
 * Finds a model name such as "wh1000xm4" in lower-case text, also when written
 * "WH-1000XM4" or "wh 1000 xm4", as a whole word that does not run on into
 * another digit.
 */
private fun containsToken(s: String, token: String): Boolean {
    for (i in s.indices) {
        if (i > 0 && isAlnum(s[i - 1])) continue
        var j = i
        var k = 0
        while (j < s.length && k < token.length) {
            if (s[j] == token[k]) {
                j++
                k++
            } else if (k > 0 && s[j] in " -_/" && j + 1 < s.length && s[j + 1] == token[k]) {
                j++
            } else {
                break
            }
        }
        if (k == token.length && !isDigitAt(s, j)) return true
    }
    return false
}

/** The numbers that follow stem, as in "xm3" or "s22". */
private fun numbersAfter(s: String, stem: String): List<String> {
    val separator = if (stem.length >= 3) "[ \\-_/]?" else ""
    val letters = stem.map { Regex.escape(it.toString()) }.joinToString(separator)
    return Regex("(?:^|[^a-z0-9'])$letters$separator([0-9]+)").findAll(s).map { it.groupValues[1] }.toList()
}

/** Finds "2" also when written "2nd". */
private fun hasNumber(spacedText: String, n: String) =
    listOf(" ", "st ", "nd ", "rd ", "th ").any { " $n$it" in spacedText }

/** Whether the text names the item being looked for. */
internal fun relevant(q: Query, text: String): Boolean {
    val sp = spaced(text)
    val sq = squash(text)
    val low = text.lowercase()
    for (m in q.models) {
        if (hasLetter(m) || decimalRe.matches(m)) {
            if (!containsToken(low, m)) return false
        } else if (!hasNumber(sp, m) && (q.prev[m].isNullOrEmpty() || !containsToken(low, q.prev[m] + m))) {
            return false
        }
    }
    var found = 0
    for (w in q.words) {
        if (" $w" in sp || (w.length >= 5 && w in sq)) found++ else if (w in variantWords) return false
    }
    return found >= (q.words.size * 3 + 4) / 5 && q.words.size + q.models.size > 0
}

/** Text about a sibling, like "iPhone 14" or "XM3". */
internal fun otherModel(q: Query, text: String): Boolean {
    val low = unitsRe.replace(text, " | ").lowercase()
    for (m in q.models) {
        var stem = m.trimEnd { it in '0'..'9' }
        val number: String
        val word = q.prev[m].orEmpty()
        if (hasLetter(m)) {
            number = m.substring(stem.length)
            if (number.isEmpty()) continue // such as "5g"
        } else if (word.isNotEmpty() && !decimalRe.matches(m)) {
            stem = word
            number = m
        } else {
            continue
        }
        val found = numbersAfter(low, stem)
        if (found.isNotEmpty() && number !in found) return true
    }
    return false
}

/** "13 Pro" when the search was for plain "13". */
internal fun otherVariant(q: Query, text: String): Boolean {
    val anchor = q.models.lastOrNull() ?: q.words.lastOrNull() ?: ""
    val words = fields(spaced(text))
    for ((i, w) in words.withIndex()) {
        val joined = if (i > 0) words[i - 1] + w else w
        if (w != anchor && !joined.endsWith(anchor)) continue
        var j = i + 1
        while (j < words.size && words[j] in variantWords) {
            if (words[j] !in q.all) return true
            j++
        }
    }
    return false
}

internal fun otherCapacity(q: Query, text: String): Boolean {
    if (q.capacity.isEmpty()) return false
    val found = capacityRe.findAll(text).toList()
    return found.isNotEmpty() && found.none { (it.groupValues[1] + it.groupValues[2]).lowercase() == q.capacity }
}

// What follows "with" or "+" is something extra in the box, not the item sold.
private val extrasRe = re("""\s(?:with|includes|including|incl\.?)\s|\+""")
private val batteryForRe = re("""\b(?:battery (?:for|pack)|only box|box only|empty box|for parts)\b""")

internal fun accessory(q: Query, title: String): Boolean {
    if (batteryForRe.containsMatchIn(title) && "battery" !in q.all) return true
    val main = extrasRe.find(title)?.let { title.substring(0, it.range.first) } ?: title
    return fields(spaced(main)).any { it in accessoryWords && it !in q.all }
}

internal fun wrongItem(q: Query, text: String) = otherModel(q, text) || otherVariant(q, text) || otherCapacity(q, text)

// ---------- condition ----------

internal enum class Condition { NEW, USED, REFURBISHED }

private val refurbRe = re("""refurb|renewed|certified pre[- ]?owned|open[- ]?box|unboxed""")
private val usedRe = re(
    """second[- ]?hand|pre[- ]?owned|\bused (?:mobile|phone|laptop|item|product|camera|console|for sale)|buy used|condition:? ?used|\bolx\b|\bquikr\b""",
)
private val usedHeadRe = re("""\bused\b""")
internal val newsRe = re("""\blaunch""")
internal val tradeInRe = re("""\bsell (?:your|old|used)|sell-old|/sell/|\brent(?:al)?\b""")

/** Whether a listing belongs in the column for this condition. */
internal fun fits(c: Condition, head: String, body: String): Boolean {
    val refurbished = refurbRe.containsMatchIn(head)
    val used = usedRe.containsMatchIn(head) || usedHeadRe.containsMatchIn(head)
    return when (c) {
        Condition.NEW -> !refurbished && !used
        Condition.USED -> !refurbished && (used || usedRe.containsMatchIn(body))
        Condition.REFURBISHED -> refurbished || refurbRe.containsMatchIn(body)
    }
}

// ---------- summary ----------

internal data class Offer(val price: Double, val url: String, val host: String, val title: String)

internal fun median(v: List<Double>): Double {
    if (v.isEmpty()) return 0.0
    val s = v.sorted()
    val n = s.size
    return if (n % 2 == 0) (s[n / 2 - 1] + s[n / 2]) / 2 else s[n / 2]
}

internal class Summary(
    val offers: List<Offer> = emptyList(),
    val typical: Double = 0.0,
    val low: Double = 0.0,
    val high: Double = 0.0,
    val confidence: String = "",
)

/**
 * Drops outliers. newPrice, when known, caps used and refurbished prices and
 * removes tiny amounts that are really accessories.
 */
internal fun summarise(offers: List<Offer>, newPrice: Double): Summary {
    var kept = offers.filter { newPrice == 0.0 || (it.price <= newPrice * 1.02 && it.price >= newPrice * 0.1) }
    if (kept.size >= 3) {
        val m = median(kept.map { it.price })
        kept = kept.filter { it.price >= m * 0.5 && it.price <= m * 1.9 }
    }
    if (kept.isEmpty()) return Summary()
    val v = kept.map { it.price }.sorted()
    var typical = median(v)
    if (typical >= 100) typical = floor(typical + 0.5)
    // How far apart the middle half of the listings is.
    val spread = v[v.size * 3 / 4] / v[v.size / 4]
    val confidence = when {
        v.size >= 5 && spread <= 1.35 -> "good"
        v.size >= 3 && spread <= 1.75 -> "fair"
        else -> "rough"
    }
    return Summary(kept, typical, v.first(), v.last(), confidence)
}
