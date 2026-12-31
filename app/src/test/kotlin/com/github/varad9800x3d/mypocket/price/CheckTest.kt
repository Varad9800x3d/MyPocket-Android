package com.github.varad9800x3d.mypocket.price

import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun amazonCard(asin: String, title: String, price: String, mrp: String): String {
    val link = "/Some-Name/dp/$asin/ref=sr_1_1?keywords=x"
    return """<div data-asin="$asin" data-component-type="s-search-result"><a href="$link"><img class="s-image" alt="$title"></a>
    <a href="/dp/B0OTHERCOL/ref=swatch">+2 colours</a><a href="$link"><h2 aria-label="$title"><span>$title</span></h2></a>
    <a href="$link"><span class="a-price"><span class="a-offscreen">₹$price</span><span aria-hidden="true"><span class="a-price-symbol">₹</span><span class="a-price-whole">$price</span></span></span>
    <span>M.R.P: </span><span class="a-price a-text-price"><span class="a-offscreen">₹$mrp</span><span aria-hidden="true">₹$mrp</span></span></a></div>"""
}

private fun ebayCard(id: String, title: String, price: String) =
    """<li class="s-card"><a href="https://www.ebay.com/itm/$id?hash=abc"><div role="heading" aria-level="3" class="s-card__title"><span>$title</span></div></a>
    <div><span class="s-card__price">${'$'}$price</span></div><div>+${'$'}12.50 delivery</div></li>"""

private fun page(body: String) = Reply(body = "<html><head><script>var x = '₹1';</script></head><body>$body</body></html>")

private fun shopPage(body: String): (URL) -> Reply = { if (it.path == "/robots.txt") Reply(404) else page(body) }

/** Whole price checks against a pretend internet. */
class CheckTest {
    /** When a marketplace refuses, its listings come from search results instead. */
    @Test
    fun fallsBackToSearch() {
        val asked = mutableListOf<String>()
        val refuse = { url: URL ->
            asked.add(url.authority + url.path)
            Reply(503)
        }
        val report = check(fakeWeb(mapOf("www.amazon.in" to refuse, "www.olx.in" to refuse, "www.cashify.in" to refuse)))
        for ((i, want) in listOf(22990.0, 12000.0, 15500.0).withIndex()) {
            val c = report.column(i)
            assertEquals(report.steps(), want, c.getDouble("typical"), 0.0)
            assertTrue(c.getString("note"), "refused the request" in c.getString("note"))
            assertTrue(c.getString("note"), "web search results about " + c.getString("source") in c.getString("note"))
        }
        // A shop that says no is not asked again, not even for listing pages.
        assertEquals(listOf("www.amazon.in/robots.txt", "www.olx.in/robots.txt", "www.cashify.in/robots.txt"), asked)
    }

    @Test
    fun readsTheIndianShops() {
        val asked = mutableListOf<String>()
        fun note(body: String): (URL) -> Reply = { url ->
            if (url.path != "/robots.txt") asked.add(url.authority + url.file)
            shopPage(body)(url)
        }
        val shops = mapOf(
            "www.amazon.in" to note(
                amazonCard("B000000001", "Sony WH-1000XM4 Wireless Headphones, Black", "22,990", "29,990") +
                    amazonCard("B000000002", "Hard Case for Sony WH-1000XM4", "799", "999") +
                    amazonCard("B000000003", "Sony WH-1000XM4 Silver", "23,990", "29,990") +
                    amazonCard("B000000004", "(Renewed) Sony WH-1000XM4", "15,000", "29,990") +
                    amazonCard("B000000005", "Sony WH-1000XM5 Headphones", "29,990", "34,990") +
                    amazonCard("B000000006", "Sony WH-1000XM4 Blue", "21,990", "29,990"),
            ),
            "www.olx.in" to note(
                olxCard("11", "Sony WH-1000XM4 headphones", "12,000") + olxCard("12", "Sony wh1000xm4", "11,500") +
                    olxCard("13", "Boat headphones", "900") + olxCard("14", "Sony WH-1000XM4 with box", "13,000"),
            ),
            "www.cashify.in" to note(
                """<h1>Sony WH-1000XM4 - Refurbished</h1><div>₹15,499</div><div><s>₹29,990</s></div><div>48% off</div>
                <div>₹1,292/month EMI</div><h3>Sony WH-1000XM5 - Refurbished</h3><div>₹21,999</div>""",
            ),
        )
        val report = check(fakeWeb(shops, search = { Reply(500) }))
        val cashify = "https://www.cashify.in/buy-refurbished-audio-devices/renewed-sony-wh-1000xm4"
        val want = listOf(
            listOf("Amazon", "https://www.amazon.in/dp/B000000001", 22990.0, 3),
            listOf("OLX", "https://www.olx.in/item/audio-mp3-c1-iid-11", 12000.0, 3),
            listOf("Cashify", cashify, 15499.0, 1),
        )
        for ((i, w) in want.withIndex()) {
            val c = report.column(i)
            assertEquals(report.steps(), w, listOf(c.getString("source"), c.firstUrl(), c.getDouble("typical"), c.offerCount()))
        }
        assertFalse(report.steps(), "search" in report.steps())
        assertEquals(0, report.getJSONArray("warnings").length())
        assertEquals(
            listOf(
                "www.amazon.in/s?k=Sony+WH-1000XM4",
                "www.olx.in/items/q-sony-wh-1000xm4",
                "www.cashify.in/buy-refurbished-audio-devices/renewed-sony-wh-1000xm4",
            ),
            asked,
        )
    }

    @Test
    fun readsTheShopsAbroad() {
        val conditions = mutableListOf<String>()
        val ebay = { url: URL ->
            val condition = url.query?.substringAfter("LH_ItemCondition=").orEmpty()
            if (url.path != "/robots.txt") conditions.add(condition)
            val price = if (condition == "3000") "210.00" else "250.00"
            shopPage(ebayCard("123456", "Shop on eBay", "20.00") + ebayCard("256012345678", "Sony WH-1000XM4 Headphones", price))(url)
        }
        val report = check(fakeWeb(mapOf("www.amazon.com" to shopPage(""), "www.ebay.com" to ebay)), "US")
        val used = report.column(1)
        val refurbished = report.column(2)
        assertEquals("eBay", used.getString("source"))
        assertEquals(report.steps(), 210.0, used.getDouble("typical"), 0.0)
        assertEquals(250.0, refurbished.getDouble("typical"), 0.0)
        assertEquals("https://www.ebay.com/itm/256012345678", used.firstUrl())
        assertEquals(listOf("3000", "2000%7C2010%7C2020%7C2030%7C2500"), conditions)
    }

    /** A shop page that loads but lacks the item still lets listing pages be opened. */
    @Test
    fun opensListingPages() {
        val cashify = { url: URL ->
            if (url.path.endsWith("/77")) {
                Reply(
                    body = """<script type="application/ld+json">{"@type":"Product","name":"Sony WH-1000XM4",
                    "offers":{"price":"15,750","priceCurrency":"INR"}}</script>""",
                )
            } else {
                Reply(404)
            }
        }
        val search = ddgPage(
            Triple("Sony WH-1000XM4 - Refurbished", "https://www.cashify.in/buy-refurbished-audio-devices/renewed-sony-wh-1000xm4/77", "Warranty included"),
        )
        val report = check(fakeWeb(mapOf("www.cashify.in" to cashify), search = { Reply(body = search) }))
        assertEquals(report.steps(), 15750.0, report.column(2).getDouble("typical"), 0.0)
    }

    @Test
    fun obeysRobotsRules() {
        val file = "# comment\nUser-agent: Googlebot\nDisallow: /\n\nUser-agent: *\nDisallow: /private/\n" +
            "Allow: /private/ok\nDisallow: /*?sort=\nDisallow: /exact$\n"
        val want = mapOf(
            "/" to true, "/s?k=phone" to true, "/private/x" to false, "/private/ok" to true,
            "/list?sort=price" to false, "/exact" to false, "/exactly" to true,
        )
        for ((path, allowed) in want) assertEquals(path, allowed, robotsAllows(file, path))
        assertFalse(robotsAllows("User-agent: MyPocket\nDisallow: /\n\nUser-agent: *\nDisallow:\n", "/a"))
        // A disallowed page is never requested.
        val asked = mutableListOf<String>()
        val olx = { url: URL ->
            asked.add(url.path)
            Reply(body = "User-agent: *\nDisallow: /items/\n")
        }
        val report = check(fakeWeb(mapOf("www.olx.in" to olx)))
        assertEquals(listOf("/robots.txt"), asked)
        assertTrue(report.column(1).getString("note"), "rules do not allow" in report.column(1).getString("note"))
    }

    /** A human check is a refusal, and so is being redirected somewhere disallowed. */
    @Test
    fun takesNoForAnAnswer() {
        val asked = mutableListOf<String>()
        val olx = { url: URL ->
            asked.add(url.path)
            if (url.path == "/robots.txt") {
                Reply(body = "User-agent: *\nDisallow: /login\n")
            } else {
                Reply(302, location = "https://www.olx.in/login")
            }
        }
        val report = check(
            fakeWeb(
                mapOf(
                    "www.amazon.in" to shopPage("<h4>Enter the characters you see below</h4>"),
                    "www.olx.in" to olx,
                    "www.cashify.in" to { _ -> Reply(500) },
                ),
            ),
        )
        assertTrue(report.steps(), "refused the request" in report.column(0).getString("note"))
        assertTrue(report.steps(), "rules do not allow" in report.column(1).getString("note"))
        assertFalse("followed a redirect to a disallowed page", "/login" in asked)
        assertFalse(isBlockPage("<p>This site is protected by reCAPTCHA</p>"))
        assertFalse(isBlockPage("<p>Access denied</p>" + "<p>product</p>".repeat(500)))
    }

    @Test
    fun asksASmallLocalModel() {
        val model = { url: URL ->
            if (url.path == "/v1/models") {
                Reply(body = """{"data":[{"id":"llama3:70b"},{"id":"qwen2.5:1b"}]}""")
            } else {
                Reply(body = """{"choices":[{"message":{"content":"Here: [1, 2, 4, 5, 6, 7, 99]"}}]}""")
            }
        }
        val report = check(fakeWeb(ai = model))
        assertTrue(report.steps(), "Local AI (qwen2.5:1b) removed 1 of 7" in report.steps())
        val sizes = mapOf(
            "gemma3:270m" to true, "qwen3:0.6b" to true, "llama3.2:1b" to true, "qwen2.5:1.5b-instruct-q4_K_M" to true,
            "llama3:70b" to false, "llama3.1:8b" to false, "qwen2.5:14b" to false, "model:11b" to false, "gemma:31b" to false,
        )
        for ((name, small) in sizes) assertEquals(name, small, smallModelRe.containsMatchIn(name))
    }

    @Test
    fun warnsWhenNothingCanBeRead() {
        val report = check(fakeWeb(search = { Reply(202) }))
        assertEquals(1, report.getJSONArray("warnings").length())
        assertEquals(0.0, report.column(0).getDouble("typical"), 0.0)
        assertTrue(report.column(0).getJSONArray("links").length() > 0)
    }
}
