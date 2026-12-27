package com.jobs.networking

import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL

class JobsNetworkingTest {
    private val address = "https://example.invalid/resource"
    private val data = "abcd".toByteArray()
    private lateinit var connection: FakeConnection
    private val client = JobsNetworking(7500, "JobsTest") { url ->
        FakeConnection(url).also { connection = it }
    }

    @Test fun postRoundTripsBytesAndClosesConnection() {
        val reply = client.request(address, "POST", data, "text/plain", 4)
        assertEquals(200, reply.code)
        assertEquals("text/plain", reply.header)
        assertEquals("POST", connection.requestMethod)
        assertEquals("text/plain", connection.getRequestProperty("Content-Type"))
        assertFalse(connection.instanceFollowRedirects)
        assertArrayEquals(data, connection.sent.toByteArray())
        assertArrayEquals(data, reply.body)
        assertTrue(connection.disconnected)
    }

    @Test fun headSkipsBodyAndErrorsUseErrorStream() {
        assertEquals(0, client.request(address, "HEAD", limit = 1).body.size)
        val failing = JobsNetworking(7500, null) { url -> FakeConnection(url).apply { status = 503 } }
        val reply = failing.request(address, limit = 4)
        assertEquals(503, reply.code)
        assertArrayEquals(byteArrayOf(42), reply.body)
    }

    @Test fun previewCanTruncateButDownloadsMustBeComplete() {
        assertArrayEquals(byteArrayOf(97, 98), client.preview(address, limit = 2).body)
        assertThrows(JobsNetworking.LimitExceeded::class.java) { client.request(address, limit = 3) }
        assertTrue(connection.disconnected)
        assertThrows(JobsNetworking.LimitExceeded::class.java) {
            JobsNetworking.readLimited(data.inputStream(), 3)
        }
    }

    @Test fun rejectsInvalidInputBeforeOpeningConnection() {
        assertThrows(IllegalArgumentException::class.java) { client.request("http://example.invalid") }
        assertThrows(IllegalArgumentException::class.java) { client.request("https://user@example.invalid") }
        assertThrows(IllegalArgumentException::class.java) { client.request(address, "CONNECT") }
        assertThrows(IllegalArgumentException::class.java) { client.request(address, limit = 0) }
        assertFalse(::connection.isInitialized)
    }

    @Test fun cancelledRequestCannotPublishResultAndClosedClientCannotReopen() {
        lateinit var cancelling: JobsNetworking
        cancelling = JobsNetworking(7500, null) { url ->
            FakeConnection(url).also {
                it.onRead = cancelling::cancelAll
                connection = it
            }
        }
        assertThrows(InterruptedIOException::class.java) { cancelling.request(address) }
        assertTrue(connection.disconnected)
        val previous = connection
        cancelling.close()
        assertThrows(IOException::class.java) { cancelling.request(address) }
        assertSame(previous, connection)
    }

    @Test fun acceptsSecureOrLocalEndpointsOnly() {
        assertTrue(JobsWebSocket.parse("ws://192.168.1.15:8765").local)
        assertTrue(JobsWebSocket.parse("wss://172.31.0.1").local)
        assertFalse(JobsWebSocket.parse("wss://example.invalid").local)
        val invalid = listOf(
            "ws://example.invalid", "ws://172.32.0.1", "ws://192.168.001.2",
            "wss://user@example.invalid", "wss://example.invalid/#fragment", "https://example.invalid"
        )
        invalid.forEach { value ->
            assertThrows(IllegalArgumentException::class.java) { JobsWebSocket.parse(value) }
        }
    }

    @Test fun socketForwardsTextCloseAndCancellation() {
        val fake = FakeSocket()
        val events = StringBuilder()
        val session = JobsWebSocket.parse("wss://example.invalid").connect(object : JobsWebSocket.Listener {
            override fun onOpen() { events.append("opened") }
            override fun onMessage(text: String) { events.append(text) }
            override fun onClosed(code: Int, reason: String) { events.append(code) }
            override fun onFailure(error: Throwable) { events.append(error.message) }
        }, fake)
        assertTrue(session.send("out"))
        assertEquals("out", fake.last)
        fake.listener.onMessage(fake, "in")
        fake.listener.onClosing(fake, 1000, "")
        assertEquals("in1000", events.toString())
        assertTrue(fake.closed)
        session.cancel()
        assertTrue(fake.cancelled)
    }

    private inner class FakeConnection(url: URL) : HttpURLConnection(url) {
        val sent = ByteArrayOutputStream()
        var disconnected = false
        var status = 200
        var onRead: () -> Unit = { }

        override fun connect() { }
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getResponseMessage() = "Test"
        override fun getContentType() = "text/plain"
        override fun getOutputStream() = sent
        override fun getInputStream(): InputStream {
            onRead()
            return ByteArrayInputStream(data)
        }
        override fun getErrorStream() = byteArrayOf(42).inputStream()
    }

    private class FakeSocket : WebSocket.Factory, WebSocket {
        private lateinit var target: Request
        lateinit var listener: WebSocketListener
        var last = ""
        var closed = false
        var cancelled = false

        override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket {
            target = request
            this.listener = listener
            return this
        }

        override fun request() = target
        override fun queueSize() = 0L
        override fun send(text: String): Boolean {
            last = text
            return true
        }
        override fun send(bytes: ByteString) = false
        override fun close(code: Int, reason: String?): Boolean {
            closed = true
            return true
        }
        override fun cancel() { cancelled = true }
    }
}
