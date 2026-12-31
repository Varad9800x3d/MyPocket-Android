// The price agent. For each condition it reads that marketplace's own page. If
// it cannot, it searches the web for the same marketplace's listings instead.
package com.github.varad9800x3d.mypocket.price

import com.github.varad9800x3d.mypocket.Refused
import com.github.varad9800x3d.mypocket.parseObject
import java.io.IOException
import java.time.Instant
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

private const val ENOUGH = 3 // listings per condition before the agent stops looking

internal class Column(val name: String, val source: String) {
    var note = ""
    var summary = Summary()
    var links: List<Pair<String, String>> = emptyList()
}

internal class Report(
    val item: String,
    val region: String,
    val columns: List<Column>,
    val steps: List<String>,
    val warnings: List<String>,
) {
    fun toJson(): String = JSONObject()
        .put("item", item)
        .put("region", region)
        .put("columns", array(columns) { c ->
            JSONObject()
                .put("name", c.name)
                .put("source", c.source)
                .put("note", c.note)
                .put("typical", c.summary.typical)
                .put("low", c.summary.low)
                .put("high", c.summary.high)
                .put("confidence", c.summary.confidence)
                .put("offers", array(c.summary.offers) { o ->
                    JSONObject().put("price", o.price).put("url", o.url).put("host", o.host).put("title", o.title)
                })
                .put("links", array(c.links) { (name, url) -> JSONObject().put("name", name).put("url", url) })
        })
        .put("steps", array(steps) { it })
        .put("warnings", array(warnings) { it })
        .put("checked", Instant.now().toString())
        .toString()

    private fun <T> array(list: List<T>, item: (T) -> Any) = JSONArray().also { out -> list.forEach { out.put(item(it)) } }
}

internal class Collector(val q: Query, val region: Region, val condition: Condition) {
    private val seen = HashSet<String>()
    val offers = mutableListOf<Offer>()
    val pages = mutableListOf<Hit>() // right item, but no price in the search result

    fun keep(hit: Hit, price: Double) {
        val url = parseUrl(hit.url) ?: return
        if (offers.size >= 30) return
        offers.add(Offer(price, hit.url, url.host.removePrefix("www."), hit.title))
    }

    /** Keeps the listings from a shop page that are this item. */
    fun addListings(list: List<Listing>): Int {
        val before = offers.size
        for (l in list) {
            if (l.price <= 0 || !seen.add(l.url + "|" + l.title)) continue
            if (!relevant(q, l.title) || accessory(q, l.title) || wrongItem(q, l.title) || tradeInRe.containsMatchIn(l.title)) continue
            if (condition == Condition.NEW && !fits(Condition.NEW, l.title, "")) continue
            keep(Hit(l.title, l.url, ""), l.price)
        }
        return offers.size - before
    }

    /** Judges one search result, which is less tidy than a shop's own page. */
    fun add(hit: Hit) {
        if (!seen.add(hit.url)) return
        val url = parseUrl(hit.url) ?: return
        val head = hit.title + " " + url.host + " " + readablePath(url)
        val start = clip(hit.snippet, 200)
        // The title itself must name the item: a mention in the link or further
        // down is not enough. A model code such as WH-1000XM4 can stand without
        // the brand.
        val named = if (q.models.any(::hasLetter)) q.withoutWords() else q
        if (!relevant(named, hit.title) || !relevant(q, "$head $start") || accessory(q, hit.title) || otherVariant(q, hit.title) ||
            otherCapacity(q, hit.title) || newsRe.containsMatchIn(hit.title) || tradeInRe.containsMatchIn(head) ||
            !fits(condition, head, hit.snippet)
        ) {
            return
        }
        val price = headline(q, findPrices(hit.title + "\n" + hit.snippet, region))
        if (price > 0) keep(hit, price) else pages.add(hit)
    }
}

/**
 * The first price that belongs to this item: the one a listing leads with. For
 * a range it is the middle.
 */
internal fun headline(q: Query, prices: List<PriceHit>): Double {
    var skipping = false
    for ((i, p) in prices.withIndex()) {
        // A short label says nothing new, so the last decision stands.
        if (squash(p.label).length >= 5) skipping = wrongItem(q, p.label)
        if (skipping) continue
        return if (i + 1 < prices.size && prices[i + 1].upper) (p.value + prices[i + 1].value) / 2 else p.value
    }
    return 0.0
}

private val blockPageRe = re(
    """enter the characters you see|type the characters|are you a robot|not a robot|verify (?:that )?you are (?:a )?human|access denied|pardon our interruption|unusual traffic""",
)

/**
 * Spots a "prove you are human" page sent in place of results. Such pages are
 * short; a real page may mention robots somewhere in its small print.
 */
internal fun isBlockPage(body: String): Boolean {
    val text = visibleText(hiddenRe.replace(body, " "))
    return text.length < 3000 && blockPageRe.containsMatchIn(text)
}

private class ShopResult(var problem: String) {
    var page = "" // the page that had the listings
    var loaded = false
    var refused = false
}

/** One price check from start to finish. */
private class Check(private val web: Web, private val item: String, private val region: Region, private val stop: Stop) {
    private val steps = mutableListOf<String>()
    private val step: (String) -> Unit = { steps.add(it) }
    private val searcher = web.Searcher(region, stop)

    /** Reads the marketplace's own pages. */
    private fun readShop(found: Collector, site: Site, urls: List<String>): ShopResult {
        val r = ShopResult("${site.name} had no matching listing on the page")
        for (link in urls) {
            if (stop.done) return r
            val list: List<Listing>
            try {
                val body = web.getPage(link, region, stop)
                r.loaded = true
                list = site.read(body, link, region)
                if (list.isEmpty() && isBlockPage(body)) throw Blocked()
            } catch (e: RobotsRefused) {
                r.problem = "${site.name}'s rules do not allow programs to read that page"
                step(r.problem)
                return r
            } catch (e: Blocked) {
                r.problem = "${site.name} refused the request"
                r.refused = true
                step(r.problem)
                return r
            } catch (e: NotFound) {
                step("${site.name}: no page at $link")
                continue
            } catch (e: IOException) {
                r.problem = "${site.name} could not be loaded"
                step("${site.name}: could not load $link (${e.message})")
                continue
            }
            val kept = found.addListings(list)
            step("${site.name}: read $link, $kept of ${list.size} listings are this item")
            if (kept > 0) {
                r.page = link
                return r
            }
        }
        return r
    }

    /**
     * Looks for the same shop's pages through a search site. A shop that
     * refused is not visited again.
     */
    private fun viaSearch(found: Collector, site: Site, refused: Boolean): Boolean {
        val words = "site:${site.domain} $item" + listOf(" price", " used", " refurbished")[found.condition.ordinal]
        val (hits, engine) = try {
            searcher.search(words)
        } catch (e: IOException) {
            step("${site.name}: search for \"$words\" failed (${e.message})")
            return false
        }
        val before = found.offers.size
        hits.filter { site.owns(it.url) }.forEach(found::add)
        step("${site.name}: searched $engine for \"$words\", kept ${found.offers.size - before} of ${hits.size} results")
        if (!refused && found.offers.size < ENOUGH && found.pages.isNotEmpty() && !stop.done) openPages(found, site)
        return hits.isNotEmpty()
    }

    /** Reads up to four listing pages at once. */
    private fun openPages(found: Collector, site: Site) {
        val list = found.pages.take(4)
        val prices = DoubleArray(list.size)
        list.mapIndexed { i, hit ->
            thread(isDaemon = true) {
                prices[i] = try {
                    pagePrice(web, hit, found.q, region, found.condition, stop)
                } catch (e: Throwable) { // an error left loose in a thread would close the app
                    0.0
                }
            }
        }.forEach { it.join() }
        var priced = 0
        list.forEachIndexed { i, hit ->
            if (prices[i] > 0) {
                found.keep(hit, prices[i])
                priced++
            }
        }
        step("${site.name}: listing pages opened: ${list.size}, with a usable price: $priced")
    }

    fun run(): Report {
        val q = parseQuery(item)
        val warnings = mutableListOf<String>()
        val collectors = mutableListOf<Collector>()
        val columns = mutableListOf<Column>()
        var reached = false

        for (c in Condition.values()) {
            val found = Collector(q, region, c)
            collectors.add(found)
            val site = siteFor(c, region)
            val urls = site.urls(c, item, region)
            val shop = readShop(found, site, urls)
            reached = reached || shop.loaded

            val column = Column(listOf("New", "Second hand", "Refurbished")[c.ordinal], site.name)
            if (site.name == "Cashify" && found.offers.isNotEmpty()) column.note = "Cashify's own price; storage and condition change it."
            if (found.offers.isEmpty() && !stop.done) {
                if (viaSearch(found, site, shop.refused)) reached = true
                column.note = if (found.offers.isNotEmpty()) {
                    "${shop.problem}, so these come from web search results about ${site.name}."
                } else {
                    "${shop.problem}."
                }
            }
            val words = listOf(" price", " second hand", " refurbished")[c.ordinal]
            column.links = listOf(
                site.name to shop.page.ifEmpty { urls.last() },
                "Web search" to "https://duckduckgo.com/?q=${encode(item + words)}&kl=${region.ddg}",
            )
            columns.add(column)
        }

        aiCheck(web, item, collectors, stop, step)

        var newPrice = 0.0
        collectors.forEachIndexed { i, found ->
            val isNew = found.condition == Condition.NEW
            val summary = summarise(found.offers, if (isNew) 0.0 else newPrice) // the new price limits the other two
            columns[i].summary = summary
            if (isNew && summary.offers.size >= 2) newPrice = summary.typical
        }

        if (!reached) {
            warnings.add("Nothing could be read. Check your internet connection, or wait a few minutes and try again. The shop links below still work.")
        }
        val (fresh, used, refurbished) = columns.map { it.summary.typical }
        if (fresh > 0 && (used > fresh || refurbished > fresh)) {
            warnings.add("A second-hand or refurbished price came out higher than new. Open the links before trusting these numbers.")
        }
        return Report(item, region.code, columns, steps, warnings)
    }
}

/** Answers the screen's price requests: one check at a time. */
class PriceService(private val web: Web) {
    private class Cached(val json: String, val at: Long)

    private val running = ReentrantLock() // also guards the cache
    private val cache = HashMap<String, Cached>()

    /** Takes `{"item": ..., "region": ...}` and returns the report as JSON. */
    fun check(body: ByteArray, gone: () -> Boolean): String {
        val input = (if (body.size <= 4096) parseObject(body.decodeToString()) else null) ?: throw Refused(400, "bad request")
        val item = fields(input.optString("item")).joinToString(" ")
        val region = regions[input.optString("region")]
        val letters = item.codePointCount(0, item.length)
        if (region == null || letters !in 2..80 || squash(item).isEmpty()) {
            throw Refused(400, "Enter an item name (2 to 80 letters) and pick a country.")
        }
        if (!running.tryLock()) throw Refused(429, "A price check is already running. Try again in a moment.")
        try {
            val key = region.code + "|" + item.lowercase()
            cache[key]?.let { if (System.currentTimeMillis() - it.at <= 30 * 60 * 1000) return it.json }
            val stop = Stop(100_000, gone)
            val report = Check(web, item, region, stop).run()
            val json = report.toJson()
            // A check nobody waited for may be cut short, so it is not remembered.
            if (!gone() && report.columns.any { it.summary.typical > 0 }) {
                if (cache.size > 100) cache.clear()
                cache[key] = Cached(json, System.currentTimeMillis())
            }
            return json
        } finally {
            running.unlock()
        }
    }
}
