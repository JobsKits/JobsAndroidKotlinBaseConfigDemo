package com.jobs.networking

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL

/** 同步 HTTPS 客户端，传输应在工作线程执行。每个页面可独立持有并关闭自己的客户端。 */
class JobsNetworking internal constructor(
    private val timeoutMs: Int,
    private val userAgent: String?,
    private val open: (URL) -> HttpURLConnection
) : Closeable {
    constructor(timeoutMs: Int = 7500, userAgent: String? = null) :
        this(timeoutMs, userAgent, { it.openConnection() as HttpURLConnection })

    init {
        require(timeoutMs > 0) { "Timeout must be positive" }
    }

    class Reply internal constructor(val code: Int, val body: ByteArray, val header: String, val message: String)

    class LimitExceeded internal constructor(limit: Int) : IOException("Maximum size: $limit B")

    private val active = mutableSetOf<HttpURLConnection>()
    private var closed = false

    /** 超过响应上限即失败，适用于下载等需要完整数据的场景。 */
    fun request(
        address: String,
        method: String = "GET",
        body: ByteArray? = null,
        type: String? = null,
        limit: Int = 128 * 1024
    ): Reply = execute(address, method, body, type, limit, truncate = false)

    /** 仅返回前 limit 字节，适用于展示响应摘要。 */
    fun preview(
        address: String,
        method: String = "GET",
        body: ByteArray? = null,
        type: String? = null,
        limit: Int = 16 * 1024
    ): Reply = execute(address, method, body, type, limit, truncate = true)

    private fun execute(
        address: String, method: String, body: ByteArray?, type: String?, limit: Int, truncate: Boolean
    ): Reply {
        require(limit > 0) { "Limit must be positive" }
        require(method in methods) { "Unsupported HTTP method: $method" }
        val url = URL(address)
        require(url.protocol.equals("https", true) && url.userInfo == null && url.host.isNotBlank()) {
            "Use an HTTPS URL"
        }
        val connection = synchronized(active) {
            if (closed) throw IOException("Client closed")
            checkInterrupted()
            open(url).also { active.add(it) }
        }
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.requestMethod = method
            connection.setRequestProperty("Accept", "application/json, */*")
            userAgent?.let { connection.setRequestProperty("User-Agent", it) }
            if (body != null) {
                connection.doOutput = true
                type?.let { connection.setRequestProperty("Content-Type", it) }
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = when {
                method == "HEAD" -> null
                code in 200..399 -> connection.inputStream
                else -> connection.errorStream
            }
            val bytes = stream?.use { read(it, limit, truncate) } ?: byteArrayOf()
            val header = connection.contentType.orEmpty()
            val message = connection.responseMessage.orEmpty()
            synchronized(active) {
                if (connection !in active) throw InterruptedIOException("Request cancelled")
            }
            checkInterrupted()
            return Reply(code, bytes, header, message)
        } finally {
            synchronized(active) { active.remove(connection) }
            connection.disconnect()
        }
    }

    fun cancelAll() {
        val connections = synchronized(active) { active.toList().also { active.clear() } }
        connections.forEach { it.disconnect() }
    }

    override fun close() {
        synchronized(active) { closed = true }
        cancelAll()
    }

    companion object {
        private val methods = setOf("GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS", "TRACE")

        private fun checkInterrupted() {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException("Request cancelled")
        }

        /** 调用方持有流并负责关闭。 */
        fun readLimited(input: InputStream, limit: Int): ByteArray {
            require(limit > 0) { "Limit must be positive" }
            return read(input, limit, truncate = false)
        }

        private fun read(input: InputStream, limit: Int, truncate: Boolean): ByteArray {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (output.size() < limit) {
                checkInterrupted()
                val count = input.read(buffer, 0, minOf(buffer.size, limit - output.size()))
                if (count == -1) return output.toByteArray()
                output.write(buffer, 0, count)
            }
            if (!truncate && input.read() != -1) throw LimitExceeded(limit)
            return output.toByteArray()
        }
    }
}
