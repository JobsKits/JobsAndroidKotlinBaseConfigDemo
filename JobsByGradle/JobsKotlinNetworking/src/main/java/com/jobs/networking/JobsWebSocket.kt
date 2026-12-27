package com.jobs.networking

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URI
import java.util.concurrent.TimeUnit

/** 文本会话。事件从网络线程回调，宿主决定权限申请时机与主线程切换。 */
class JobsWebSocket private constructor(private val socket: WebSocket) {
    interface Listener {
        fun onOpen()
        fun onMessage(text: String)
        fun onClosed(code: Int, reason: String)
        fun onFailure(error: Throwable)
    }

    class Endpoint internal constructor(private val request: Request, val local: Boolean) {
        fun connect(listener: Listener): JobsWebSocket = connect(listener, client)

        internal fun connect(listener: Listener, factory: WebSocket.Factory): JobsWebSocket {
            val session = factory.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) = listener.onOpen()

                override fun onMessage(webSocket: WebSocket, text: String) = listener.onMessage(text)

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                    listener.onClosed(code, reason)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                    listener.onFailure(t)
            })
            return JobsWebSocket(session)
        }
    }

    fun send(message: String): Boolean = socket.send(message)

    fun cancel() = socket.cancel()

    companion object {
        fun parse(address: String): Endpoint {
            val uri = URI.create(address)
            val local = isPrivateAddress(uri.host)
            require(uri.host != null && uri.userInfo == null && uri.fragment == null &&
                (uri.scheme == "wss" || (uri.scheme == "ws" && local))) {
                "Expected wss:// or a local IPv4 ws:// endpoint"
            }
            return Endpoint(Request.Builder().url(address).build(), local)
        }

        private val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .followRedirects(false)
            // The Dart relay negotiates client_max_window_bits, which OkHttp 4.12 rejects.
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().removeHeader("Sec-WebSocket-Extensions").build())
            }
            .build()

        private fun isPrivateAddress(host: String?): Boolean {
            if (host == null || !host.matches(Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))) return false
            val parts = host.split('.')
            if (parts.any { it.toInt() > 255 || (it.length > 1 && it.startsWith('0')) }) return false
            val first = parts[0].toInt()
            val second = parts[1].toInt()
            return first == 10 || first == 127 || (first == 172 && second in 16..31) ||
                (first == 192 && second == 168) || (first == 169 && second == 254)
        }
    }
}
