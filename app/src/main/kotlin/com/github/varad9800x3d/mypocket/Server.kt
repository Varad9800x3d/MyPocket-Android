package com.github.varad9800x3d.mypocket

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val MAX_HEAD = 16 * 1024
private const val MAX_BODY = 20L shl 20

class Request(
    val method: String,
    val path: String,
    private val headers: Map<String, String>,
    val body: ByteArray,
    /** True when the request says it comes from the app's own pages. */
    val fromApp: Boolean,
    /** True once the screen has stopped waiting for the answer. */
    val gone: () -> Boolean,
) {
    fun header(name: String) = headers[name.lowercase()] ?: ""
}

class Response(
    val status: Int,
    val type: String? = null,
    val body: ByteArray = ByteArray(0),
    val headers: Map<String, String> = emptyMap(),
)

fun textResponse(status: Int, text: String) = Response(status, "text/plain; charset=utf-8", text.toByteArray())

/**
 * A very small web server for the app's own screens. It listens only inside
 * this phone (127.0.0.1). Other apps on the phone can reach that address too,
 * so it answers only requests carrying a secret that only our window is given.
 */
class Server(port: Int = 47615, private val handler: (Request) -> Response) : Closeable {
    private val socket = bind(port)
    private val host = "127.0.0.1:${socket.localPort}"
    val origin = "http://$host"
    private val token = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    /** The address to open. It hands the window its secret. */
    val url = "$origin/?k=$token"

    private val pool = Executors.newCachedThreadPool { Thread(it, "mypocket").apply { isDaemon = true } }

    init {
        pool.execute(::accept)
    }

    private fun bind(port: Int): ServerSocket {
        val local = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        return try {
            ServerSocket(port, 50, local)
        } catch (e: IOException) {
            ServerSocket(0, 50, local) // taken, so use any free port
        }
    }

    private fun accept() {
        while (!socket.isClosed) {
            try {
                val client = socket.accept()
                pool.execute {
                    try {
                        client.use(::serve)
                    } catch (e: IOException) {
                        // The window went away mid-request. Nothing to do.
                    }
                }
            } catch (e: IOException) {
                if (!socket.isClosed) Thread.sleep(100)
            }
        }
    }

    private fun serve(client: Socket) {
        client.soTimeout = 30_000
        val input = BufferedInputStream(client.getInputStream())
        val lines = readHead(input)?.split("\r\n") ?: return
        val first = lines[0].split(' ')
        if (first.size != 3) return send(client, textResponse(400, "bad request"))
        val headers = lines.drop(1).filter { ':' in it }
            .associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }

        val length = headers["content-length"]?.let { it.toLongOrNull() ?: -1 } ?: 0
        if (length < 0 || "transfer-encoding" in headers) return send(client, textResponse(400, "bad request"))
        if (length > MAX_BODY) return send(client, textResponse(413, "too large"))

        // The host check stops web pages that point a name of theirs at this phone.
        if (headers["host"] != host) return send(client, textResponse(403, "forbidden"))
        val path = first[1].substringBefore('?')
        val opening = first[1].substringAfter('?', "").split('&').any { isSecret(it) }
        val known = headers["cookie"].orEmpty().split(';').any { isSecret(it.trim()) }
        if (!opening && !known) return send(client, textResponse(403, "forbidden"))

        val body = ByteArray(length.toInt())
        DataInputStream(input).readFully(body)
        client.soTimeout = 0

        val request = Request(first[0], path, headers, body, headers["origin"] == origin, watch(input))
        var response = try {
            handler(request)
        } catch (e: Refused) {
            textResponse(e.status, e.message.orEmpty())
        } catch (e: Throwable) { // an Error left loose here would close the whole app
            textResponse(500, e.message ?: "something went wrong")
        }
        if (opening) {
            val cookie = "k=$token; Path=/; HttpOnly; SameSite=Strict"
            response = Response(response.status, response.type, response.body, response.headers + ("Set-Cookie" to cookie))
        }
        send(client, response)
    }

    private fun isSecret(pair: String) = MessageDigest.isEqual(pair.toByteArray(), "k=$token".toByteArray())

    /** Notices the window closing the connection, but only if someone asks. */
    private fun watch(input: InputStream): () -> Boolean {
        val watching = AtomicBoolean()
        val gone = AtomicBoolean()
        return {
            if (watching.compareAndSet(false, true)) {
                pool.execute {
                    try {
                        if (input.read() < 0) gone.set(true)
                    } catch (e: IOException) {
                        gone.set(true)
                    }
                }
            }
            gone.get()
        }
    }

    private fun readHead(input: InputStream): String? {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val c = input.read()
            if (c < 0 || head.length >= MAX_HEAD) return null
            head.append(c.toChar())
        }
        return head.substring(0, head.length - 4)
    }

    private fun send(client: Socket, r: Response) {
        val reason = when (r.status) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            409 -> "Conflict"
            413 -> "Payload Too Large"
            415 -> "Unsupported Media Type"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val head = StringBuilder("HTTP/1.1 ${r.status} $reason\r\n")
        r.type?.let { head.append("Content-Type: $it\r\n") }
        r.headers.forEach { (name, value) -> head.append("$name: $value\r\n") }
        if (r.status != 204) head.append("Content-Length: ${r.body.size}\r\n")
        head.append("Connection: close\r\n\r\n")
        val out = client.getOutputStream()
        out.write(head.toString().toByteArray(Charsets.ISO_8859_1))
        out.write(r.body)
        out.flush()
        client.shutdownOutput()
    }

    override fun close() {
        socket.close()
        pool.shutdownNow()
    }
}
