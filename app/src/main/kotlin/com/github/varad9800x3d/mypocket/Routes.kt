package com.github.varad9800x3d.mypocket

import com.github.varad9800x3d.mypocket.price.PriceService
import org.json.JSONObject
import java.io.IOException

private val pages = mapOf(
    "/" to ("index.html" to "text/html; charset=utf-8"),
    "/themes.css" to ("themes.css" to "text/css; charset=utf-8"),
    "/layouts.css" to ("layouts.css" to "text/css; charset=utf-8"),
    "/chart.js" to ("chart.js" to "text/javascript; charset=utf-8"),
    "/stickers.js" to ("stickers.js" to "text/javascript; charset=utf-8"),
    "/camera.js" to ("camera.js" to "text/javascript; charset=utf-8"),
    "/icon.svg" to ("icon.svg" to "image/svg+xml"),
)

private fun json(text: String) = Response(200, "application/json", text.toByteArray())

/** The app's screens and the requests they make. */
class Routes(
    private val store: Store,
    private val prices: PriceService,
    private val asset: (String) -> ByteArray,
) {
    fun handle(r: Request): Response {
        val page = pages[r.path]
        return when {
            page != null && r.method == "GET" ->
                Response(200, page.second, asset(page.first), mapOf("Cache-Control" to "no-store"))
            r.path == "/api/data" -> data(r)
            r.path == "/api/picture" -> newPicture(r)
            r.path.startsWith("/api/picture/") && r.method == "GET" -> picture(r.path.removePrefix("/api/picture/"))
            r.path == "/api/price" -> price(r)
            else -> textResponse(404, "not found")
        }
    }

    /** Anything that changes something must come from the app's own pages. */
    private fun checkSender(r: Request, contentType: String? = null) {
        if (!r.fromApp || (contentType != null && r.header("Content-Type") != contentType)) {
            throw Refused(403, "forbidden")
        }
    }

    private fun data(r: Request): Response = when (r.method) {
        "GET" -> json(store.read())
        "PUT" -> {
            checkSender(r, "application/json")
            json(JSONObject().put("rev", store.save(String(r.body))).toString())
        }
        "DELETE" -> {
            checkSender(r) // works even when the data cannot be read
            try {
                store.deleteEverything()
            } catch (e: IOException) {
                throw Refused(500, "Not everything could be deleted: ${e.message}")
            }
            // Also drop what the window itself remembers, such as cached pictures.
            Response(204, headers = mapOf("Clear-Site-Data" to "\"cache\", \"storage\""))
        }
        else -> textResponse(405, "not allowed")
    }

    private fun newPicture(r: Request): Response {
        if (r.method != "POST") return textResponse(405, "not allowed")
        checkSender(r)
        return json(JSONObject().put("name", store.addPicture(r.body)).toString())
    }

    private fun picture(name: String): Response {
        val bytes = store.picture(name) ?: return textResponse(404, "not found")
        val type = when (pictureKind(bytes)) {
            ".jpg" -> "image/jpeg"
            ".png" -> "image/png"
            ".webp" -> "image/webp"
            else -> "application/octet-stream"
        }
        return Response(
            200, type, bytes,
            // A name never changes its picture.
            mapOf("X-Content-Type-Options" to "nosniff", "Cache-Control" to "private, max-age=31536000, immutable"),
        )
    }

    private fun price(r: Request): Response {
        if (r.method != "POST") return textResponse(405, "not allowed")
        checkSender(r, "application/json")
        return json(prices.check(r.body, r.gone))
    }
}
