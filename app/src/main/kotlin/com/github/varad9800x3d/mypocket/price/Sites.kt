// The marketplaces the app reads: Amazon for new, OLX or eBay for second hand,
// Cashify or eBay for refurbished. eBay has no Indian site and Cashify and OLX
// are the Indian choices, so the pick depends on the country.
package com.github.varad9800x3d.mypocket.price

import java.io.IOException
import java.net.URL
import java.net.MalformedURLException
import kotlin.math.max
import kotlin.math.min
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

internal class Site(
    val name: String,
    val domain: String,
    val product: Regex?, // links to one listing; group 1 identifies it
    val box: Regex?, // marks a listing's box, when the site has that
)

private val amazonItem = Regex("""/(?:dp|gp/product)/([A-Z0-9]{10})""")
private val olxItem = Regex("""/item/[^"'?#]*-iid-(\d+)""")
private val ebayItem = Regex("""/itm/(?:[^"'?#/]*/)?(\d{9,})""")
private val amazonBox = Regex("""data-asin="([A-Z0-9]{10})"""")

internal fun siteFor(c: Condition, region: Region): Site = when {
    c == Condition.NEW -> Site("Amazon", region.amazon.removePrefix("www."), amazonItem, amazonBox)
    region.code != "IN" -> Site("eBay", region.ebay.removePrefix("www."), ebayItem, null)
    c == Condition.USED -> Site("OLX", "olx.in", olxItem, null)
    else -> Site("Cashify", "cashify.in", null, null)
}

internal fun slug(s: String) = spaced(s).trim().replace(" ", "-")

/** The pages to read for this item, best first. */
internal fun Site.urls(c: Condition, item: String, region: Region): List<String> {
    val q = encode(item)
    return when (name) {
        "Amazon" -> listOf("https://${region.amazon}/s?k=$q")
        "OLX" -> listOf("https://www.olx.in/items/q-" + encode(slug(item)))
        "eBay" -> {
            val ids = if (c == Condition.REFURBISHED) "2000%7C2010%7C2020%7C2030%7C2500" else "3000" // 3000 is used
            // LH_BIN leaves out auctions, whose current bid is not a price.
            listOf("https://${region.ebay}/sch/i.html?_nkw=$q&LH_BIN=1&LH_ItemCondition=$ids")
        }
        else -> cashifyPages(item)
    }
}

/** Whether a search result is a page of this site worth reading. */
internal fun Site.owns(link: String): Boolean {
    val url = parseUrl(link) ?: return false
    if (url.host != domain && !url.host.endsWith(".$domain")) return false
    val path = readablePath(url)
    return when (name) {
        "Amazon" -> product?.containsMatchIn(path) == true // product pages only; its search pages mix many items
        "eBay" -> "/itm/" in path || "/p/" in path
        "Cashify" -> path.startsWith("/buy-") // "/sell-" pages show what Cashify pays, not what it charges
        else -> true
    }
}

// ---------- Cashify has no search, so work out which page to open ----------

private class Kind(val words: Regex, val path: String, val byBrand: Boolean = false)

private val cashifyKinds = listOf(
    Kind(re("""\b(?:buds|airpods|earbuds?|earphones?|headphones?|speakers?|tws|w[hf] ?\d{3,4}\w*)\b"""), "buy-refurbished-audio-devices"),
    Kind(re("""\bwatch\b"""), "buy-refurbished-smart-watches"),
    Kind(re("""\b(?:ipad|tab|tablet|pad)\b"""), "buy-refurbished-tablets"),
    Kind(re("""\b(?:macbook|laptop|thinkpad|ideapad|latitude|inspiron|pavilion|vivobook|chromebook)\b"""), "buy-refurbished-laptops", true),
    Kind(re("""\b(?:playstation|ps4|ps5|xbox|nintendo)\b"""), "buy-refurbished-gaming-consoles"),
    Kind(re("""\b(?:camera|dslr|eos|mirrorless)\b"""), "buy-refurbished-dslr-cameras"),
    Kind(re("""\b(?:kindle|echo dot|fire tv)\b"""), "buy-refurbished-amazon-devices"),
    Kind(re("""\b(?:iphone|galaxy|pixel|redmi|oneplus|realme|oppo|vivo|poco|moto\w*|iqoo|phone|mobile)\b"""), "buy-refurbished-mobile-phones", true),
)

private val cashifyBrands = listOf(
    """\b(?:apple|iphone|ipad|macbook|airpods)\b""" to "apple",
    """\b(?:samsung|galaxy)\b""" to "samsung",
    """\b(?:google|pixel)\b""" to "google",
    """\b(?:xiaomi|redmi)\b""" to "xiaomi",
    """\boneplus\b""" to "oneplus",
    """\boppo\b""" to "oppo",
    """\bvivo\b""" to "vivo",
    """\bpoco\b""" to "poco",
    """\b(?:motorola|moto\w*)\b""" to "motorola",
    """\brealme\b""" to "realme",
    """\bdell\b""" to "dell",
    """\blenovo\b""" to "lenovo",
    """\bhp\b""" to "hp",
    """\bacer\b""" to "acer",
    """\basus\b""" to "asus",
).map { (words, name) -> re(words) to name }

/** The model's own page, then the list it should be on. */
internal fun cashifyPages(item: String): List<String> {
    val base = "https://www.cashify.in/"
    val name = capacityRe.replace(item, " ")
    val words = spaced(name)
    val kind = cashifyKinds.firstOrNull { it.words.containsMatchIn(words) }
        ?: return listOf(base + "buy-refurbished-gadgets/all-gadgets")
    var brand = cashifyBrands.firstOrNull { it.first.containsMatchIn(words) }?.second.orEmpty()
    var full = slug(name)
    if (brand.isNotEmpty() && !full.startsWith(brand)) full = "$brand-$full" // "iPhone 13" is listed as "apple-iphone-13"
    var list = base + kind.path
    if (kind.byBrand && brand.isNotEmpty()) {
        if (brand == "hp") brand = "hp-compaq"
        list += "/$brand"
    }
    return listOf("$base${kind.path}/renewed-$full", list)
}

// ---------- reading the pages ----------

internal data class Listing(val title: String, val url: String, val price: Double)

private val dotAll = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)

private val linkTagRe = re("""<a\b[^>]*>""")
private val h2Re = Regex("""<h2\b[^>]*>(.*?)</h2>""", dotAll)
private val markedTitleRe = Regex("""(?:data-aut-id="itemTitle"|role="heading")[^>]*>(.*?)</(?:span|div|h3|a)>""", dotAll)
private val titleRes = listOf( // most trustworthy first
    Regex("""class="[^"]*title[^"]*"[^>]*>(.*?)</(?:span|div|h3|a)>""", dotAll),
    Regex("""<h3\b[^>]*>(.*?)</h3>""", dotAll),
    Regex("""<img\b[^>]*?\balt="([^"]{8,})"""", dotAll),
    Regex("""\b(?:aria-label|title)="([^"]{8,})"""", dotAll),
)
private val cashifyNameRe = re("""-\s*(?:refurbished|unboxed)\z""")

/** The price a card leads with; for a range, the middle. */
internal fun firstPrice(text: String, region: Region): Double {
    val found = findPrices(text, region)
    return when {
        found.isEmpty() -> 0.0
        found.size > 1 && found[1].upper -> (found[0].value + found[1].value) / 2
        else -> found[0].value
    }
}

/** At most n characters, without cutting one in half. */
internal fun clip(s: String, n: Int): String = when {
    s.length <= n -> s
    s[n - 1].isHighSurrogate() -> s.substring(0, n - 1)
    else -> s.substring(0, n)
}

private class CardStart(val id: String, val href: String, val at: Int)

/**
 * Finds where each listing begins: at the site's own box marker if it has one,
 * else at the listing's first link, which changes far less often than the page
 * design does.
 */
private fun cardStarts(page: String, site: Site): List<CardStart> {
    val cards = mutableListOf<CardStart>()
    var last = ""
    fun add(id: String, href: String, at: Int) {
        if (id != last) {
            last = id
            cards.add(CardStart(id, href, at))
        }
    }
    site.box?.findAll(page)?.forEach { m ->
        val id = m.groupValues[1]
        add(id, "/dp/$id", max(0, page.lastIndexOf('<', m.range.first - 1)))
    }
    val product = site.product
    if (cards.isNotEmpty() || product == null) return cards
    for (m in linkTagRe.findAll(page)) {
        val href = hrefRe.find(m.value)?.groupValues?.get(1) ?: continue
        val id = product.find(href) ?: continue
        add(id.groupValues[1], unescapeHtml(href), m.range.first)
    }
    return cards
}

/**
 * A listing's name. A title the shop has marked as such wins. Otherwise it is
 * the heading; some shops put the brand and the model in two headings side by
 * side, so neighbours are joined. A heading further off belongs to the page,
 * not the listing.
 */
private fun cardTitle(part: String): String {
    markedTitleRe.find(part)?.let {
        val title = plain(it.groupValues[1])
        if (title.length >= 6) return title
    }
    val heads = mutableListOf<String>()
    var end = 0
    for ((i, m) in h2Re.findAll(part).take(3).withIndex()) {
        if (i > 0 && m.range.first - end > 600) break
        heads.add(plain(m.groupValues[1]))
        end = m.range.last + 1
    }
    val joined = heads.joinToString(" ")
    if (joined.length >= 6) return joined
    for (pattern in titleRes) {
        val title = pattern.find(part)?.let { plain(it.groupValues[1]) }.orEmpty()
        if (title.length >= 6) return title
    }
    return ""
}

private fun parseCards(html: String, pageUrl: String, site: Site, region: Region): List<Listing> {
    val page = hiddenRe.replace(html, " ")
    val base = parseUrl(pageUrl) ?: return emptyList()
    val cards = cardStarts(page, site)
    val out = mutableListOf<Listing>()
    val done = HashSet<String>()
    for ((i, card) in cards.withIndex()) {
        var end = min(page.length, card.at + 40_000)
        if (i + 1 < cards.size) end = min(end, cards[i + 1].at)
        if (card.id in done) continue
        val part = page.substring(card.at, end)
        val full = try {
            URL(base, card.href.replace(" ", "%20"))
        } catch (e: MalformedURLException) {
            continue
        }
        val address = full.toString().substringBefore('#').substringBefore('?') // drop tracking codes
        val text = visibleText(part)
        // Without a main offer, the only price on an Amazon card is from
        // "other sellers", which is often a used one.
        if (site.name == "Amazon" && "No featured offers" in text) continue
        val title = cardTitle(part).ifEmpty { clip(text, 200).replace('\n', ' ') }
        val price = firstPrice(clip(text, 1500), region)
        if (price > 0 && webUrl(address).isNotEmpty()) {
            done.add(card.id)
            out.add(Listing(title, address, price))
        }
    }
    return out
}

/**
 * Reads by product names, which all end "- Refurbished" or "- Unboxed",
 * because Cashify's cards often have no links.
 */
internal fun parseCashify(page: String, pageUrl: String, region: Region): List<Listing> {
    val lines = visibleText(hiddenRe.replace(page, " ")).split('\n')
    val out = mutableListOf<Listing>()
    val seen = HashSet<String>()
    for ((i, name) in lines.withIndex()) {
        if (!cashifyNameRe.containsMatchIn(name) || " + " in name || name in seen) continue
        var end = i + 1
        while (end < lines.size && end < i + 16 && !cashifyNameRe.containsMatchIn(lines[end]) && " + " !in lines[end]) end++
        val price = firstPrice(lines.subList(i + 1, end).joinToString("\n"), region)
        if (price > 0) {
            seen.add(name)
            out.add(Listing(name, pageUrl, price))
        }
    }
    return out
}

// ---------- product data that shops publish for machines ----------

private val ldRe = Regex("""<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""", dotAll)
private val metaRe = re("""<meta\b[^>]*>""")
private val attrRe = re("""\b(name|property|content)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

internal class PageOffer(val name: String, val currency: String, val condition: String, val url: String, val price: Double)

private fun ldNumber(v: Any?): Double = when (v) {
    is Number -> v.toDouble()
    is String -> v.trim().replace(",", "").toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
    else -> 0.0
}

private fun JSONObject.text(key: String) = opt(key) as? String ?: ""

private fun walk(v: Any?, depth: Int, out: MutableList<PageOffer>) {
    if (depth > 8) return
    if (v is JSONArray) {
        for (i in 0 until v.length()) walk(v.opt(i), depth + 1, out)
    } else if (v is JSONObject) {
        val name = v.text("name")
        val offers = v.opt("offers")
        if (name.isNotEmpty() && offers != null && offers != JSONObject.NULL) {
            val list = if (offers is JSONArray) (0 until offers.length()).map { offers.opt(it) } else listOf(offers)
            for (offer in list) {
                if (offer !is JSONObject) continue
                var price = ldNumber(offer.opt("price"))
                if (price == 0.0) price = ldNumber(offer.opt("lowPrice"))
                out.add(
                    PageOffer(
                        name,
                        offer.text("priceCurrency"),
                        offer.text("itemCondition").ifEmpty { v.text("itemCondition") },
                        offer.text("url").ifEmpty { v.text("url") },
                        price,
                    ),
                )
            }
        }
        for (key in v.keys()) walk(v.opt(key as String), depth + 1, out)
    }
}

/** The product offers in a page's structured data. */
internal fun structuredData(page: String): List<PageOffer> {
    val found = mutableListOf<PageOffer>()
    for (m in ldRe.findAll(page)) {
        try {
            val tokens = JSONTokener(m.groupValues[1])
            val value = tokens.nextValue()
            if (tokens.nextClean() == 0.toChar()) walk(value, 0, found)
        } catch (e: JSONException) {
            // Broken data on the page: ignore it.
        } catch (e: StackOverflowError) {
            // Data nested absurdly deep: ignore it.
        }
    }
    return found
}

/** The listings on one of this site's pages. */
internal fun Site.read(page: String, pageUrl: String, region: Region): List<Listing> {
    val out = if (name == "Cashify") parseCashify(page, pageUrl, region) else parseCards(page, pageUrl, this, region)
    if (out.isNotEmpty()) return out
    return structuredData(page)
        .filter { it.price > 0 && it.currency.equals(region.currency, ignoreCase = true) }
        .map { Listing(it.name, webUrl(it.url).ifEmpty { pageUrl }, it.price) }
}

/** Reads one listing page and returns its price for this item, or 0. */
internal fun pagePrice(web: Web, hit: Hit, q: Query, region: Region, c: Condition, stop: Stop): Double {
    val body = try {
        web.getPage(hit.url, region, stop)
    } catch (e: IOException) {
        return 0.0
    }
    fun wanted(name: String) = relevant(q, name) && !wrongItem(q, name) && !accessory(q, name)
    if (parseUrl(hit.url)?.host?.endsWith("cashify.in") == true) {
        parseCashify(body, hit.url, region).firstOrNull { wanted(it.title) }?.let { return it.price }
    }

    val found = structuredData(body)
    val prices = found.filter { o ->
        val otherCondition = "Damaged" in o.condition ||
            ("Refurbished" in o.condition && c != Condition.REFURBISHED) ||
            ("UsedCondition" in o.condition && c != Condition.USED) ||
            ("NewCondition" in o.condition && c != Condition.NEW)
        o.price > 0 && o.currency.equals(region.currency, ignoreCase = true) && wanted(o.name) && !otherCondition
    }.map { it.price }
    if (prices.isNotEmpty()) return median(prices)
    if (found.isNotEmpty()) return 0.0 // the page lists products, just not ours

    // Fall back to the page's short description.
    for (tag in metaRe.findAll(body)) {
        val a = attrRe.findAll(tag.value).associate {
            it.groupValues[1].lowercase() to unescapeHtml(it.groupValues[2] + it.groupValues[3])
        }
        val key = (a["name"].orEmpty() + a["property"].orEmpty()).lowercase()
        if (key != "description" && key != "og:description") continue
        findPrices(a["content"].orEmpty(), region).firstOrNull { !wrongItem(q, it.label) }?.let { return it.value }
    }
    return 0.0
}
