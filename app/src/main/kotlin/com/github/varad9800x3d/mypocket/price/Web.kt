// Getting information from the internet: shop pages, and two search sites (no
// account or key needed) for when a shop cannot be read directly.
package com.github.varad9800x3d.mypocket.price

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.MalformedURLException
import java.net.Proxy
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import kotlin.math.max
import kotlin.math.min

/** The app says honestly what it is. Sites that refuse it are skipped. */
internal const val USER_AGENT = "Mozilla/5.0 (compatible; MyPocket/1.1; +https://github.com/Varad9800x3d/Pocket-Tracker)"

internal class Blocked : IOException("refused the automated request")
internal class RobotsRefused : IOException("the site's robots rules do not allow programs to read this page")
internal class NotFound : IOException("page not found")

/** Ends a price check that has run too long, or that nobody is waiting for. */
internal class Stop(millis: Long, private val gone: () -> Boolean) {
    private val end = System.nanoTime() + millis * 1_000_000

    fun remaining(): Long = max(0L, (end - System.nanoTime()) / 1_000_000)

    val done: Boolean get() = remaining() == 0L || gone()

    fun check() {
        if (done) throw IOException("the check was stopped")
    }

    fun pause(millis: Long) {
        val until = System.nanoTime() + millis * 1_000_000
        while (System.nanoTime() < until) {
            check()
            Thread.sleep(max(1L, min(100L, (until - System.nanoTime()) / 1_000_000)))
        }
    }
}

internal class Hit(val title: String, val url: String, val snippet: String)

private class Fetched(val code: Int, val body: String, val location: String?)

private class Rules(val text: String, val read: Long)

private val ddgLinkRe = Regex("""(<a\b[^>]*class="[^"]*\bresult__a\b[^"]*"[^>]*>)(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
private val ddgSnipRe = Regex("""class="[^"]*\bresult__snippet\b[^"]*"[^>]*>(.*?)</(?:a|div)>""", RegexOption.DOT_MATCHES_ALL)
private val bingLinkRe = Regex("""<h2[^>]*>\s*(<a\b[^>]*>)(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
private val bingSnipRe = Regex("""<p\b[^>]*>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL)

/**
 * Everything the price check reads from outside goes through here. The
 * settings exist so that the tests can stand in for the real sites.
 */
class Web(
    private val ddgUrl: String = "https://html.duckduckgo.com/html/",
    private val bingUrl: String = "https://www.bing.com/search",
    private val searchPauseMillis: Long = 900,
    internal val aiAddresses: List<String> = listOf("http://127.0.0.1:11434", "http://127.0.0.1:8080"), // Ollama, llama-server
    internal val open: (url: URL, outside: Boolean) -> HttpURLConnection = ::direct,
) {
    private val robots = HashMap<String, Rules>()

    private fun fetch(url: URL, region: Region, limit: Int, stop: Stop, outside: Boolean, form: String?): Fetched {
        stop.check()
        val left = max(1L, min(12_000L, stop.remaining()))
        val end = System.nanoTime() + left * 1_000_000
        val connection = open(url, outside)
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = min(5_000L, left).toInt()
            connection.readTimeout = left.toInt()
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")
            connection.setRequestProperty("Accept-Language", "${region.lang},en;q=0.7")
            if (form != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                connection.outputStream.use { it.write(form.toByteArray()) }
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val body = stream?.use { readLimited(it, limit, end) }.orEmpty()
            return Fetched(code, body, connection.getHeaderField("Location"))
        } finally {
            connection.disconnect()
        }
    }

    /** Like [fetch], following redirects; [allowed] vets every new address. */
    private fun follow(
        start: URL, region: Region, limit: Int, stop: Stop, outside: Boolean,
        form: String? = null, redirects: Int = 8, allowed: (URL) -> Unit = {},
    ): Fetched {
        var url = start
        var send = form
        var hops = 0
        while (true) {
            val r = fetch(url, region, limit, stop, outside, send)
            if (r.code !in listOf(301, 302, 303, 307, 308) || r.location == null) return r
            if (++hops > redirects) throw IOException("too many redirects")
            url = resolve(url, r.location) ?: throw IOException("redirected to a strange address")
            if (r.code < 307) send = null
            allowed(url)
        }
    }

    // ---------- search sites ----------

    private fun searchDdg(q: String, region: Region, stop: Stop): List<Hit> {
        val form = "kl=${encode(region.ddg)}&q=${encode(q)}"
        val r = follow(URL(ddgUrl), region, 1_500_000, stop, outside = false, form = form)
        if (r.code != 200 || "anomaly-modal" in r.body || "challenge-form" in r.body) throw Blocked()
        return parseResults(r.body, ddgLinkRe, ddgSnipRe)
    }

    private fun searchBing(q: String, region: Region, stop: Stop): List<Hit> {
        val url = URL("$bingUrl?cc=${encode(region.code)}&q=${encode(q)}&setlang=${encode(region.lang)}")
        val r = follow(url, region, 1_500_000, stop, outside = false)
        val hits = parseResults(r.body, bingLinkRe, bingSnipRe)
        if (r.code != 200 || (hits.isEmpty() && "captcha" in r.body.lowercase())) throw Blocked()
        return hits
    }

    /** Tries each search site in turn and stops asking one that refuses. */
    internal inner class Searcher(private val region: Region, private val stop: Stop) {
        private val refused = HashSet<String>()
        private var asked = false

        fun search(q: String): Pair<List<Hit>, String> {
            var failure: IOException? = Blocked()
            var engine = ""
            val engines = listOf("DuckDuckGo" to ::searchDdg, "Bing" to ::searchBing)
            for ((name, run) in engines) {
                if (name in refused) continue
                if (asked) stop.pause(searchPauseMillis) // go gently, so the sites do not block us
                asked = true
                try {
                    val hits = run(q, region, stop)
                    if (hits.isNotEmpty()) return hits to name
                    failure = null
                    engine = name
                } catch (e: IOException) {
                    if (e is Blocked) refused.add(name)
                    failure = e
                }
            }
            if (failure != null) throw failure
            return emptyList<Hit>() to engine
        }
    }

    // ---------- shop pages ----------

    private fun checkRobots(url: URL, region: Region, stop: Stop) {
        val origin = "${url.protocol}://${url.authority}"
        val rules = synchronized(robots) {
            val known = robots[origin]
            if (known != null && System.currentTimeMillis() - known.read <= 24 * 60 * 60 * 1000) {
                known
            } else {
                val r = follow(URL("$origin/robots.txt"), region, 500_000, stop, outside = true)
                if (r.code >= 500) throw Blocked() // cannot tell what is allowed, so read nothing
                // Anything but 200 means no rules are published.
                Rules(if (r.code == 200) r.body else "", System.currentTimeMillis()).also { robots[origin] = it }
            }
        }
        var path = url.path.ifEmpty { "/" }
        if (!url.query.isNullOrEmpty()) path += "?" + url.query
        if (!robotsAllows(rules.text, path)) throw RobotsRefused()
    }

    /**
     * Loads a shop page, if its rules allow, including the rules for any
     * address it is redirected to. A refusal is final: the app does not
     * disguise itself or try another way in.
     */
    internal fun getPage(link: String, region: Region, stop: Stop): String {
        val url = parseUrl(link) ?: throw IOException("not a web address")
        checkRobots(url, region, stop)
        val r = follow(url, region, 4_000_000, stop, outside = true, redirects = 5) { checkRobots(it, region, stop) }
        when {
            r.code == 404 || r.code == 410 -> throw NotFound()
            r.code >= 500 && r.code != 503 -> throw IOException("HTTP ${r.code}") // a fault, not a refusal
            r.code != 200 -> throw Blocked()
        }
        return r.body
    }
}

// ---------- addresses ----------

/** Opens a connection from this phone. */
private fun direct(url: URL, outside: Boolean): HttpURLConnection {
    // Links come from search results, so never let one reach this phone or the home network.
    if (outside && !InetAddress.getAllByName(url.host).all(::isPublic)) throw IOException("not a public address")
    val connection = if (url.host == "127.0.0.1") url.openConnection(Proxy.NO_PROXY) else url.openConnection()
    return connection as HttpURLConnection
}

internal fun isPublic(a: InetAddress): Boolean {
    if (a.isLoopbackAddress || a.isAnyLocalAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return false
    val bytes = a.address
    val first = bytes[0].toInt() and 0xff
    if (a is Inet6Address) return first and 0xfe != 0xfc // fc00::/7 is private
    return first != 0 && !bytes.all { it == 0xff.toByte() }
}

internal fun readLimited(input: InputStream, limit: Int, end: Long): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (out.size() < limit) {
        if (System.nanoTime() > end) throw IOException("took too long")
        val n = input.read(buffer, 0, min(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray().decodeToString()
}

internal fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

internal fun parseUrl(s: String): URL? = try {
    URL(s)
} catch (e: MalformedURLException) {
    null
}

private fun resolve(base: URL, link: String): URL? {
    val url = try {
        URL(base, link.replace(" ", "%20"))
    } catch (e: MalformedURLException) {
        return null
    }
    return url.takeIf { it.protocol == "http" || it.protocol == "https" }
}

/** The address if it is a usable web address, else "". */
internal fun webUrl(s: String): String {
    val clean = s.trim().replace(" ", "%20")
    if (clean.any { it.code < 32 || it.code == 127 }) return ""
    val url = parseUrl(clean) ?: return ""
    if ((url.protocol != "http" && url.protocol != "https") || url.host.isEmpty()) return ""
    return url.toString()
}

private fun decode(s: String): String? = try {
    URLDecoder.decode(s, "UTF-8")
} catch (e: IllegalArgumentException) {
    null
}

/** The path as a reader sees it, with %20 and friends turned back. */
internal fun readablePath(url: URL): String = decode(url.path.replace("+", "%2B")) ?: url.path

private fun queryValue(url: URL, name: String): String {
    for (pair in url.query.orEmpty().split('&')) {
        if (decode(pair.substringBefore('=')) == name) return decode(pair.substringAfter('=', "")).orEmpty()
    }
    return ""
}

/** Unwraps the redirect links that search sites use. */
internal fun realUrl(link: String): String {
    var href = unescapeHtml(link)
    if (href.startsWith("//")) href = "https:$href"
    val url = parseUrl(href.replace(" ", "%20")) ?: return ""
    if (url.host.endsWith("duckduckgo.com")) {
        return if (url.path == "/y.js") "" else webUrl(queryValue(url, "uddg")) // y.js is an advert
    }
    if (url.host.endsWith("bing.com") && url.path == "/ck/a") {
        val packed = queryValue(url, "u")
        if (packed.length < 3) return ""
        return try {
            webUrl(Base64.getUrlDecoder().decode(packed.substring(2).trimEnd('=')).decodeToString())
        } catch (e: IllegalArgumentException) {
            ""
        }
    }
    return webUrl(href)
}

internal fun parseResults(page: String, linkRe: Regex, snipRe: Regex): List<Hit> {
    val links = linkRe.findAll(page).toList()
    return links.mapIndexedNotNull { i, m ->
        val end = if (i + 1 < links.size) links[i + 1].range.first else page.length
        val href = hrefRe.find(m.groupValues[1]) ?: return@mapIndexedNotNull null
        val url = realUrl(href.groupValues[1])
        if (url.isEmpty()) return@mapIndexedNotNull null
        val snippet = snipRe.find(page.substring(m.range.last + 1, end))
        Hit(plain(m.groupValues[2]), url, snippet?.let { plain(it.groupValues[1]) }.orEmpty())
    }
}
