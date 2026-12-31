package com.github.varad9800x3d.mypocket

import com.github.varad9800x3d.mypocket.price.PriceService
import com.github.varad9800x3d.mypocket.price.fakeWeb
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 1, 2, 3)

/** Saving, pictures, reset and what the screen may ask for. */
class StoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir: File get() = folder.root
    private val store by lazy { Store(dir) }
    private val routes by lazy { Routes(store, PriceService(fakeWeb())) { "screen $it".toByteArray() } }

    private fun ask(
        method: String, path: String, body: ByteArray = ByteArray(0), fromApp: Boolean = true,
        type: String = "application/json",
    ): Response = try {
        routes.handle(Request(method, path, mapOf("content-type" to type), body, fromApp) { false })
    } catch (e: Refused) {
        textResponse(e.status, e.message.orEmpty())
    }

    private fun text(r: Response) = r.body.decodeToString()

    @Test
    fun savesOnlyFromTheNewestCopy() {
        assertEquals("""{"rev":0}""", text(ask("GET", "/api/data")))
        val saved = ask("PUT", "/api/data", """{"rev":0,"balance":500,"items":[{"name":"₹ lamp"}]}""".toByteArray())
        assertEquals(1, JSONObject(text(saved)).getInt("rev"))
        assertEquals(409, ask("PUT", "/api/data", """{"rev":0,"balance":1}""".toByteArray()).status)
        assertEquals(400, ask("PUT", "/api/data", """{"rev":1} junk""".toByteArray()).status)
        val kept = JSONObject(Store(dir).read())
        assertEquals(500, kept.getInt("balance"))
        assertEquals("₹ lamp", kept.getJSONArray("items").getJSONObject(0).getString("name"))
    }

    @Test
    fun keepsADamagedFileUntouched() {
        File(dir, "data.json").writeText("""{"items":[""")
        assertEquals(500, ask("GET", "/api/data").status)
        assertEquals(500, ask("PUT", "/api/data", """{"rev":0}""".toByteArray()).status)
        assertEquals("""{"items":[""", File(dir, "data.json").readText())
    }

    @Test
    fun takesAndReturnsPictures() {
        val reply = ask("POST", "/api/picture", png, type = "image/png")
        val name = JSONObject(text(reply)).getString("name")
        assertTrue(name, isPictureName(name))
        assertEquals(403, ask("POST", "/api/picture", png, fromApp = false).status)
        assertEquals(415, ask("POST", "/api/picture", "<html><script>alert(1)</script>".toByteArray()).status)
        assertEquals(415, ask("POST", "/api/picture", """<svg xmlns="http://www.w3.org/2000/svg"/>""".toByteArray()).status)
        assertEquals(413, ask("POST", "/api/picture", png + ByteArray(MAX_PICTURE)).status)

        val back = ask("GET", "/api/picture/$name")
        assertEquals("image/png", back.type)
        assertArrayEquals(png, back.body)
        File(dir, "data.json").writeText("{}")
        for (bad in listOf("../data.json", "%2e%2e%2fdata.json", "data.json", "")) {
            assertEquals(bad, 404, ask("GET", "/api/picture/$bad").status)
        }
    }

    @Test
    fun cleansOnlyPicturesNothingUses() {
        fun name(c: Char) = c.toString().repeat(32) + ".webp"
        val used = name('a')
        val previous = name('b')
        val orphan = name('c')
        val recent = name('d')
        val pictures = File(dir, "pictures")
        val old = System.currentTimeMillis() - 48 * 60 * 60 * 1000
        for (n in listOf(used, previous, orphan, recent)) {
            store.writePicture(n, byteArrayOf(1))
            if (n != recent) File(pictures, n).setLastModified(old)
        }
        File(pictures, "mine.txt").writeText("x")
        fun left() = pictures.list()!!.size

        // Unsure means delete nothing: no data file, or a damaged one.
        store.cleanPictures()
        assertEquals(5, left())
        File(dir, "data.json").writeText("""{"items":[""")
        store.cleanPictures()
        assertEquals(5, left())

        File(dir, "data.json").writeText("""{"items":[{"name":"x","img":"$used"}]}""")
        File(dir, "data.json.bak").writeText("""{"items":[{"img":"$previous"}]}""")
        store.cleanPictures()
        assertEquals(setOf(used, previous, recent, "mine.txt"), pictures.list()!!.toSet())
    }

    @Test
    fun deletesEverythingButOthersFiles() {
        val picture = "pictures/0123456789abcdef0123456789abcdef.png"
        val mine = listOf("data.json.bak", "data.json.tmp", picture, "$picture.tmp")
        val others = listOf("notes.txt", "pictures/holiday.png")
        File(dir, "pictures").mkdirs()
        for (p in mine + others + "data.json") File(dir, p).writeText("""{"rev":7,"balance":500}""")

        assertEquals(403, ask("DELETE", "/api/data", fromApp = false).status)
        assertTrue(File(dir, picture).exists())
        assertEquals(204, ask("DELETE", "/api/data").status)
        for (p in mine) assertFalse(p, File(dir, p).exists())
        for (p in others) assertTrue(p, File(dir, p).exists())
        assertEquals("""{"rev":8}""", store.read())

        // Damaged data can be deleted too.
        File(dir, "data.json").writeText("{{{")
        assertEquals(204, ask("DELETE", "/api/data").status)
        assertEquals(1, JSONObject(store.read()).length())
    }

    @Test
    fun checksPriceRequests() {
        val good = """{"item":"phone","region":"IN"}""".toByteArray()
        assertEquals(403, ask("POST", "/api/price", good, fromApp = false).status)
        assertEquals(403, ask("POST", "/api/price", good, type = "text/plain").status)
        val bad = listOf("""{"item":"x","region":"IN"}""", """{"item":"phone","region":"ZZ"}""", """{"item":"!!!","region":"IN"}""", "[1]")
        for (body in bad) assertEquals(body, 400, ask("POST", "/api/price", body.toByteArray()).status)
    }

    @Test
    fun servesOnlyTheScreens() {
        assertEquals("screen index.html", text(ask("GET", "/")))
        assertEquals(404, ask("GET", "/data.json").status)
    }
}
