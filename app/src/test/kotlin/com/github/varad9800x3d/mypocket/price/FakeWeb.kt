// Stands in for the internet: the search sites, the shops and a local AI model.
package com.github.varad9800x3d.mypocket.price

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import org.json.JSONObject

class Reply(val code: Int = 200, val body: String = "", val location: String? = null)

class FakeConnection(url: URL, private val answer: (FakeConnection) -> Reply) : HttpURLConnection(url) {
    val sent = ByteArrayOutputStream()
    private val reply by lazy { answer(this) }

    override fun connect() {}
    override fun disconnect() {}
    override fun usingProxy() = false
    override fun getOutputStream(): OutputStream = sent
    override fun getResponseCode() = reply.code
    override fun getInputStream(): InputStream = if (reply.code < 400) reply.body.byteInputStream() else throw IOException()
    override fun getErrorStream(): InputStream? = if (reply.code >= 400) reply.body.byteInputStream() else null
    override fun getHeaderField(name: String?): String? = if (name == "Location") reply.location else null
}

fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&#34;")

fun ddgPage(vararg results: Triple<String, String, String>) = "<html><body>" + results.joinToString("") { (title, url, snippet) ->
    """<div class="result results_links web-result"><h2 class="result__title">
<a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=${encode(url)}&amp;rut=abc">${escape(title)}</a></h2>
<a class="result__snippet" href="#">${escape(snippet)}</a></div>"""
} + "</body></html>"

/** The words searched for, without the "site:..." in front. */
fun searchedFor(c: FakeConnection): String {
    val query = c.url.query ?: c.sent.toString()
    val q = query.split('&').first { it.startsWith("q=") }.substring(2)
    return URLDecoder.decode(q, "UTF-8").replace(Regex("^site:\\S+ "), "")
}

fun usualSearch(c: FakeConnection): Reply {
    val q = searchedFor(c)
    return Reply(
        body = when {
            q.endsWith(" used") -> ddgPage(
                Triple("Sony WH-1000XM4 in Pune", "https://www.olx.in/item/audio-sony-iid-1", "Good condition, Rs 11,000"),
                Triple("Sony WH-1000XM4", "https://www.olx.in/item/audio-sony-iid-2", "Asking ₹12,500 negotiable"),
                Triple("Sony WH1000XM4 headset", "https://www.olx.in/item/audio-sony-iid-3", "₹12,000"),
                Triple("Sony WH-1000XM3", "https://www.olx.in/item/audio-sony-iid-4", "₹7,000"),
            )
            q.endsWith(" refurbished") -> ddgPage(
                Triple("Sony WH-1000XM4 - Refurbished", "https://www.cashify.in/buy-refurbished-audio-devices/renewed-sony-wh-1000xm4", "Buy at ₹15,500 with warranty"),
                Triple("Sell old Sony WH-1000XM4", "https://www.cashify.in/sell-old-audio/sony-wh-1000xm4", "Get up to ₹6,000"),
            )
            else -> ddgPage(
                Triple("Sony WH-1000XM4 Wireless", "https://www.amazon.in/dp/B000000001", "₹23,490 M.R.P: ₹29,990"),
                Triple("Sony WH-1000XM4 headphones", "https://www.amazon.in/Sony/dp/B000000002", "Buy at ₹19,990. EMI from ₹970/month"),
                Triple("Sony WH-1000XM4 Black", "https://www.amazon.in/dp/B000000003", "Deal price Rs. 22,990 (MRP ₹29,990)"),
                Triple("Case for Sony WH-1000XM4", "https://www.amazon.in/dp/B000000004", "₹799"),
                Triple("Sony WH-1000XM4 price", "https://e.example/sony", "Sony WH-1000XM4 is ₹9,999 here"),
            )
        },
    )
}

/**
 * The marketplaces refuse, unless a test gives their pages in shops (keyed by
 * host). ai answers requests to the local model.
 */
fun fakeWeb(
    shops: Map<String, (URL) -> Reply> = emptyMap(),
    search: (FakeConnection) -> Reply = ::usualSearch,
    ai: ((URL) -> Reply)? = null,
) = Web(
    ddgUrl = "http://search.test/search",
    bingUrl = "http://search.test/bing",
    searchPauseMillis = 0,
    aiAddresses = if (ai == null) emptyList() else listOf("http://127.0.0.1:11434"),
    open = { url, outside ->
        FakeConnection(url) { c ->
            when {
                outside -> shops[url.authority]?.invoke(url) ?: Reply(503)
                url.host == "127.0.0.1" -> ai!!.invoke(url)
                else -> search(c)
            }
        }
    },
)

fun check(web: Web, region: String = "IN", item: String = "Sony WH-1000XM4") = JSONObject(
    PriceService(web).check(JSONObject().put("item", item).put("region", region).toString().toByteArray()) { false },
)

fun JSONObject.column(i: Int): JSONObject = getJSONArray("columns").getJSONObject(i)
fun JSONObject.steps() = getJSONArray("steps").let { a -> (0 until a.length()).joinToString("\n") { a.getString(it) } }
fun JSONObject.offerCount() = getJSONArray("offers").length()
fun JSONObject.firstUrl(): String = getJSONArray("offers").getJSONObject(0).getString("url")
