package com.github.varad9800x3d.mypocket

import java.net.Socket
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who the little web server inside the app answers. */
class ServerTest {
    private val server = Server(0) { textResponse(200, "${it.path} ${it.fromApp} ${it.body.decodeToString()}") }
    private val host = server.origin.removePrefix("http://")
    private val secret = server.url.substringAfter("?k=")

    @After
    fun close() = server.close()

    private fun send(path: String, vararg headers: String, body: String = ""): String {
        val request = "POST $path HTTP/1.1\r\n" + headers.joinToString("") { "$it\r\n" } +
            "Content-Length: ${body.toByteArray().size}\r\n\r\n$body"
        return Socket("127.0.0.1", host.substringAfter(':').toInt()).use {
            it.getOutputStream().write(request.toByteArray())
            it.getInputStream().readBytes().decodeToString()
        }
    }

    private fun status(answer: String) = answer.split(' ')[1].toInt()

    @Test
    fun needsTheSecret() {
        assertEquals(403, status(send("/", "Host: $host")))
        assertEquals(403, status(send("/?k=wrong", "Host: $host")))
        assertEquals(403, status(send("/", "Host: $host", "Cookie: k=wrong")))
        val first = send("/?k=$secret", "Host: $host")
        assertEquals(200, status(first))
        assertTrue(first, "Set-Cookie: k=$secret; Path=/; HttpOnly; SameSite=Strict" in first)
        val later = send("/api/data", "Host: $host", "Cookie: other=1; k=$secret")
        assertEquals(200, status(later))
        assertFalse(later, "Set-Cookie" in later)
    }

    @Test
    fun refusesOtherNames() {
        assertEquals(403, status(send("/?k=$secret", "Host: evil.example")))
    }

    @Test
    fun knowsItsOwnPages() {
        val own = send("/x", "Host: $host", "Cookie: k=$secret", "Origin: ${server.origin}", body = "héllo ₹")
        assertTrue(own, own.endsWith("/x true héllo ₹"))
        val other = send("/x", "Host: $host", "Cookie: k=$secret", "Origin: https://evil.example")
        assertTrue(other, other.endsWith("/x false "))
    }
}
