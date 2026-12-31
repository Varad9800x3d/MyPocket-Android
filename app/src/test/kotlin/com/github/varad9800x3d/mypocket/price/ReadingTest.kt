package com.github.varad9800x3d.mypocket.price

import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading prices and titles, without any network. */
class ReadingTest {
    @Test
    fun findsPrices() {
        val cases = listOf(
            Triple("IN", "₹ 26,999 ₹ 69,900", listOf(26999.0, 69900.0)),
            Triple("IN", "Easy EMI starting from ₹831 /month", emptyList()),
            Triple("IN", "The price has increased by ₹163 in one month", emptyList()),
            Triple("IN", "MRP: ₹29,990", emptyList()),
            Triple("IN", "Original launch price (128GB): ₹59,900", emptyList()),
            Triple("IN", "Original price was: ₹29,990.00.Current price is: ₹18,990.00.", listOf(18990.0)),
            Triple("IN", "launched in India for ₹29,990 (~\$410)", emptyList()),
            Triple("IN", "usually Rs 22,990, now getting a Rs 3,000 price cut", listOf(22990.0)),
            Triple("IN", "Combo Price -53%₹28,928 (₹27,599 + ₹1,329) Extra ₹70 combo savings", listOf(28928.0, 27599.0)),
            Triple("IN", "₹1,200 off. Best headphones under Rs 10,000", emptyList()),
            Triple("IN", "₹1.2 lakh, Rs 20500/- or INR 29,990 or 15999 INR", listOf(120000.0, 20500.0, 29990.0, 15999.0)),
            Triple("IN", "iPhone 15 Pro ₹1,29,900", listOf(129900.0)),
            Triple("IN", "4 years 5000 mAh, \$410", emptyList()),
            Triple("IN", "Limited offer ₹36,299₹61,66741% OFF You save ₹25,368", listOf(36299.0)),
            Triple("IN", "₹ 26,999 ₹ 69,900 You save ₹42,901 (61% OFF)", listOf(26999.0)),
            Triple("IN", "Regular price: Rs 22,990, sale price: Rs 19,990 (13% discount)", listOf(19990.0)),
            Triple("IN", "You are saving anywhere between ₹20,000 to ₹30,000", emptyList()),
            Triple("IN", "it'll cost an additional Rs 10,000", emptyList()),
            Triple("US", "\$499.99 or US\$450, C\$600, HK\$900", listOf(499.99, 450.0)),
            Triple("CA", "C\$600 and CAD 620", listOf(600.0, 620.0)),
            Triple("DE", "1.299,50 € oder € 399, EUR 1.100", listOf(1299.5, 399.0, 1100.0)),
            Triple("FR", "1\u202f299 €", listOf(1299.0)),
            Triple("GB", "£249 was £329", listOf(249.0)),
        )
        for ((region, text, want) in cases) {
            assertEquals("$region $text", want, findPrices(text, regions.getValue(region)).map { it.value })
        }
    }

    @Test
    fun tellsTheRightItem() {
        val cases = listOf(
            Triple("iPhone 13", "Apple iPhone 13 128GB (Refurbished)", true),
            Triple("iPhone 13", "Apple iPhone13 (Renewed)", true),
            Triple("iPhone 13", "Apple iPhone 14 128GB, runs iOS 13", false),
            Triple("iPhone 13", "Apple iPhone 13 Pro Max 128GB", false),
            Triple("iPhone 13", "iPhone 13 mini refurbished", false),
            Triple("iPhone 13 Pro", "Apple iPhone 13 128GB", false),
            Triple("iPhone 13 Pro", "Apple iPhone 13 Pro 128GB", true),
            Triple("iPhone 13 Pro", "Apple iPhone 13 Pro Max", false),
            Triple("iPhone 13 128GB", "Apple iPhone 13 256GB", false),
            Triple("Sony WH-1000XM4", "SONY WH1000XM4/BMIN Bluetooth", true),
            Triple("Sony WH-1000XM4", "Sony WH-1000XM4 price in India", true),
            Triple("Sony WH-1000XM4", "Sony WF-1000XM4 True Wireless Earbuds", false),
            Triple("Sony WH-1000XM4", "Sony WH-1000XM3 headphones", false),
            Triple("Sony WH-1000XM4", "Earpads cushion for Sony WH-1000XM4", false),
            Triple("Sony WH-1000XM4", "Sony WH-1000XM4 2020 edition, 30 hour battery", true),
            Triple("iPhone 13", "iPhone 13 2021 model", true),
            Triple("iPhone 13", "iPhone 130 toy", false),
            Triple("Galaxy S23", "Samsung Galaxy S23 5G 128GB", true),
            Triple("Galaxy S23", "Samsung Galaxy S22", false),
            Triple("Galaxy S23", "Samsung Galaxy S23 Ultra", false),
            Triple("Redmi Note 12", "Redmi Note 13", false),
            Triple("iPhone 13", "Used iPhone 13 with box and charger", true),
            Triple("iPhone 13", "iPhone 13 battery health 90%", true),
            Triple("iPhone 13", "Apple iPhone 13 - Refurbished + Compatible 20W Charging Adaptor", true),
            Triple("iPhone 13", "Battery for iPhone 13", false),
            Triple("iPhone 13", "Silicone case with stand for iPhone 13", false),
            Triple("LG 1.5 ton AC", "LG 1.5 Ton 3 Star Split AC", true),
            Triple("LG 1.5 ton AC", "LG 2 Ton Split AC", false),
            Triple("AirPods Pro 2", "Apple AirPods Pro (2nd Gen) with MagSafe case", true),
            Triple("PlayStation 5", "Sony PlayStation 4 console", false),
            Triple("cricket bat", "SS Kashmir Willow Cricket Bat", true),
            Triple("cricket bat", "Cricket ball pack", false),
            Triple("comic books", "Old comic book lot", true),
        )
        for ((item, title, want) in cases) {
            val q = parseQuery(item)
            assertEquals("$item / $title", want, relevant(q, title) && !wrongItem(q, title) && !accessory(q, title))
        }
    }

    @Test
    fun noticesSiblingModels() {
        assertTrue(otherModel(parseQuery("Galaxy S23"), "Galaxy S22 –"))
        assertTrue(otherModel(parseQuery("Sony WH-1000XM4"), "WH-1000XM3 for"))
        assertFalse(otherModel(parseQuery("Sony WH-1000XM4"), "WH-1000XM4 2020 at"))
        assertFalse(otherModel(parseQuery("Galaxy S23"), "it's 5 star rated"))
    }

    /** A price list that names several models must only give up the wanted one. */
    @Test
    fun picksFromAMixedList() {
        val found = Collector(parseQuery("iPhone 13"), regions.getValue("IN"), Condition.REFURBISHED)
        found.add(
            Hit(
                "Refurbished iPhone 13 price list", "https://shop.example/iphone-13",
                "• iPhone 13 Pro Max – ₹40,999 • iPhone 13 Pro – ₹39,999 • iPhone 13 (128GB) – ₹26,999–₹27,999 • iPhone 13 mini – ₹25,999 • iPhone 14 – ₹35,000–₹40,000",
            ),
        )
        assertEquals(listOf(27499.0), found.offers.map { it.price })
    }

    @Test
    fun sortsByCondition() {
        val cases = mapOf(
            "Sony WH-1000XM4 price in India shop.example /sony" to listOf(true, false, false),
            "Second hand Sony WH-1000XM4 olx.in /item" to listOf(false, true, false),
            "Used Sony WH-1000XM4 shop.example /x" to listOf(false, true, false),
            "Certified Pre-Owned Sony shop.example /x" to listOf(false, false, true),
            "Sony WH-1000XM4 Unboxed shop.example /x" to listOf(false, false, true),
        )
        for ((head, want) in cases) assertEquals(head, want, Condition.values().map { fits(it, head, "") })
    }

    @Test
    fun summarisesPrices() {
        fun offer(price: Double) = Offer(price, "", "amazon.in", "")
        val s = summarise(listOf(12000.0, 13000.0, 14000.0, 99.0, 69900.0, 13500.0).map(::offer), 23000.0)
        assertEquals(4, s.offers.size)
        assertEquals(13250.0, s.typical, 0.0)
        assertEquals(12000.0, s.low, 0.0)
        assertEquals(14000.0, s.high, 0.0)
        assertEquals("fair", s.confidence)
        // Many listings from one marketplace that agree are good evidence.
        val levels = mapOf(
            "good" to listOf(100.0, 102.0, 103.0, 105.0, 108.0),
            "fair" to listOf(100.0, 120.0, 150.0),
            "rough" to listOf(100.0, 180.0),
        )
        for ((want, prices) in levels) assertEquals(want, summarise(prices.map(::offer), 0.0).confidence)
    }

    @Test
    fun neverReachesHomeAddresses() {
        for (a in listOf("127.0.0.1", "192.168.1.1", "10.0.0.5", "172.20.0.1", "169.254.169.254", "::1", "0.0.0.0", "fd00::1")) {
            assertFalse(a, isPublic(InetAddress.getByName(a)))
        }
        assertTrue(isPublic(InetAddress.getByName("93.184.216.34")))
    }

    @Test
    fun readsSearchResults() {
        val ddg = ddgPage(Triple("A & B", "https://shop.example/a?x=1&y=2", "Rs 500 <today>"))
        val linkRe = Regex("""(<a\b[^>]*class="[^"]*\bresult__a\b[^"]*"[^>]*>)(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
        val snipRe = Regex("""class="[^"]*\bresult__snippet\b[^"]*"[^>]*>(.*?)</(?:a|div)>""", RegexOption.DOT_MATCHES_ALL)
        val hit = parseResults(ddg, linkRe, snipRe).single()
        assertEquals("A & B", hit.title)
        assertEquals("https://shop.example/a?x=1&y=2", hit.url)
        assertEquals("Rs 500 <today>", hit.snippet)

        val bing = """https://www.bing.com/ck/a?!&amp;u=a1aHR0cHM6Ly9zaG9wLmV4YW1wbGUvYg&amp;ntb=1"""
        assertEquals("https://shop.example/b", realUrl(bing))
        assertEquals("", realUrl("javascript:alert(1)"))
        assertEquals("", realUrl("//duckduckgo.com/y.js?ad=1"))
        assertEquals("₹ 1 & é", unescapeHtml("&#8377; 1 &amp; &eacute;"))
    }

    @Test
    fun choosesTheMarketplaces() {
        val want = mapOf(
            "IN" to "Amazon amazon.in, OLX olx.in, Cashify cashify.in",
            "US" to "Amazon amazon.com, eBay ebay.com, eBay ebay.com",
            "GB" to "Amazon amazon.co.uk, eBay ebay.co.uk, eBay ebay.co.uk",
        )
        for ((code, sites) in want) {
            val got = Condition.values().joinToString(", ") { siteFor(it, regions.getValue(code)).let { s -> "${s.name} ${s.domain}" } }
            assertEquals(code, sites, got)
        }
        val pages = mapOf(
            "iPhone 13 128GB" to listOf("mobile-phones/renewed-apple-iphone-13", "mobile-phones/apple"),
            "Samsung Galaxy S23" to listOf("mobile-phones/renewed-samsung-galaxy-s23", "mobile-phones/samsung"),
            "Galaxy Watch 4" to listOf("smart-watches/renewed-samsung-galaxy-watch-4", "smart-watches"),
            "MacBook Air M1" to listOf("laptops/renewed-apple-macbook-air-m1", "laptops/apple"),
            "Sony WH-1000XM4" to listOf("audio-devices/renewed-sony-wh-1000xm4", "audio-devices"),
            "cricket bat" to listOf("gadgets/all-gadgets"),
        )
        for ((item, paths) in pages) {
            assertEquals(item, paths.map { "https://www.cashify.in/buy-refurbished-$it" }, cashifyPages(item))
        }
    }

    @Test
    fun avoidsCardTraps() {
        val us = regions.getValue("US")
        val amazon = siteFor(Condition.NEW, us).read(
            """<div data-asin="B000000001"><h2><span>Sony</span></h2><a href="/dp/B000000001"><h2><span>WH-1000XM4</span></h2></a>
            <span>No featured offers available</span><span>$180.00</span><span>(12 used &amp; new offers)</span></div>
            <div data-asin="B000000002"><h2><span>Sony</span></h2><a href="/dp/B000000002"><h2><span>WH-1000XM4</span></h2></a><span>$248.00</span></div>""",
            "https://www.amazon.com/s?k=x", us,
        )
        assertEquals(listOf("Sony WH-1000XM4=248.0"), amazon.map { "${it.title}=${it.price}" })
        // The page's own headings after the last card are not its title.
        val india = regions.getValue("IN")
        for (card in listOf(olxCard("11", "Sony WH-1000XM4", "12,000"), """<a href="/item/x-iid-11"><h2>Sony WH-1000XM4</h2><span>₹ 12,000</span></a>""")) {
            val olx = siteFor(Condition.USED, india)
                .read(card + "<div></div>".repeat(100) + "<h2>Popular Locations</h2>", "https://www.olx.in/items/q-x", india)
            assertEquals(listOf("Sony WH-1000XM4"), olx.map { it.title })
        }
    }

    @Test
    fun judgesSearchResultTitles() {
        class Case(val item: String, val title: String, val path: String, val snippet: String, val kept: Int)
        val cases = listOf(
            Case("Sony PlayStation 4", "Sony WH-1000XM4 - Refurbished", "renewed-sony-playstation-4", "₹16,249", 0),
            Case("iPhone 13", "Apple iPhone 14 - Refurbished", "renewed-apple-iphone-14", "Upgrade from iPhone 13. ₹35,000", 0),
            Case("Sony WH-1000XM4", "WH-1000XM4 headphones - Refurbished", "renewed-sony-wh-1000xm4", "₹15,499", 1),
        )
        for (c in cases) {
            val found = Collector(parseQuery(c.item), regions.getValue("IN"), Condition.REFURBISHED)
            found.add(Hit(c.title, "https://www.cashify.in/buy-refurbished-x/${c.path}", c.snippet))
            assertEquals(c.title, c.kept, found.offers.size)
        }
    }

    /** Cashify's list cards often have no links, only names and prices. */
    @Test
    fun readsCashifyLists() {
        val list = """<div>₹13,500 OFF</div><div><img alt="x"><div>Apple iPhone 13 - Refurbished</div><span>₹28,999</span><span>₹59,900</span><span>₹27,831</span>(after offers)</div>
            <div><div>Apple iPhone 13 Pro - Refurbished</div><span>₹39,999</span></div>
            <div><div>Apple iPhone 12 - Refurbished</div><span>-70%</span><span>₹7,499</span><span>₹24,999</span></div>"""
        val got = parseCashify(list, "https://www.cashify.in/x", regions.getValue("IN")).map { "${it.title}=${it.price}" }
        assertEquals(
            listOf("Apple iPhone 13 - Refurbished=28999.0", "Apple iPhone 13 Pro - Refurbished=39999.0", "Apple iPhone 12 - Refurbished=7499.0"),
            got,
        )
    }
}

fun olxCard(id: String, title: String, price: String) =
    """<li data-aut-id="itemBox"><a href="/item/audio-mp3-c1-iid-$id"><figure><img src="x.jpg" alt="$title"></figure>
    <div><span data-aut-id="itemPrice">₹ $price</span><span>DEC 20</span><span data-aut-id="itemTitle">$title</span><span>Kothrud, Pune</span></div></a></li>"""
