package com.jobs.androidkotlin.demos

import android.content.pm.PackageManager
import android.os.Build
import android.text.InputFilter
import android.text.InputType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URI
import java.util.concurrent.TimeUnit

internal class LanChatLab(private val panel: DemoPanel) {
    private val address = panel.field("WebSocket 地址", "ws://192.168.1.15:8765").apply {
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        contentDescription = "WebSocketEndpoint"
    }
    private val draft = panel.field("输入待发送消息").apply {
        filters = arrayOf(InputFilter.LengthFilter(1800))
        contentDescription = "WebSocketMessage"
    }
    private val status = panel.caption("等待连接").apply { contentDescription = "WebSocketStatus" }
    private var socket: WebSocket? = null
    private var connected = false
    private val transcript = panel.ui.text("", 14).apply { setTextIsSelectable(true) }

    init {
        panel.action("连接", ::connect).contentDescription = "WebSocketConnect"
        panel.action("发送", ::send).contentDescription = "WebSocketSend"
        panel.action("断开") {
            disconnect()
            updateStatus("已断开")
        }.contentDescription = "WebSocketDisconnect"
        panel.add(transcript)
        panel.caption("同一局域网内，填写电脑终端显示的地址再连接。")
        panel.cleanup(::disconnect)
    }

    private fun connect() {
        val target = address.text.toString().trim()
        val (request, local) = try {
            val uri = URI.create(target)
            val isLocal = isPrivateAddress(uri.host)
            require(uri.host != null && uri.userInfo == null && uri.fragment == null &&
                (uri.scheme == "wss" || (uri.scheme == "ws" && isLocal)))
            Request.Builder().url(target).build() to isLocal
        } catch (_: IllegalArgumentException) {
            updateStatus("请输入局域网 IPv4 的 ws:// 地址或有效的 wss:// 地址")
            return
        }
        if (local && Build.VERSION.SDK_INT >= 37 &&
            panel.activity.checkSelfPermission(lanPermission) != PackageManager.PERMISSION_GRANTED) {
            updateStatus("授予局域网权限后，请再次点击连接")
            panel.activity.requestPermissions(arrayOf(lanPermission), 8765)
            return
        }
        disconnect()
        updateStatus("正在连接")
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = update(webSocket) {
                connected = true
                updateStatus("已连接")
            }

            override fun onMessage(webSocket: WebSocket, text: String) = update(webSocket) {
                append("收到", text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                update(webSocket) { finish("已断开") }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = update(webSocket) {
                finish("连接失败")
            }
        })
    }

    private fun send() {
        val current = socket
        val message = draft.text.toString()
        if (!connected || current == null) {
            updateStatus("请先连接")
            return
        }
        if (message.isBlank()) return
        if (current.send(message)) {
            append("发送", message)
            draft.setText("")
        } else {
            updateStatus("发送失败")
        }
    }

    private fun disconnect() {
        val old = socket
        socket = null
        connected = false
        old?.cancel()
    }

    private fun finish(value: String) {
        socket = null
        connected = false
        updateStatus(value)
    }

    private fun update(source: WebSocket, action: () -> Unit) {
        panel.activity.runOnUiThread {
            if (panel.active && socket === source) action()
        }
    }

    private fun updateStatus(value: String) {
        status.text = panel.localize(value)
    }

    private fun append(direction: String, message: String) {
        val previous = transcript.text.takeLast(3000).toString()
        val line = "${panel.localize(direction)} · ${message.take(1800)}"
        transcript.text = if (previous.isEmpty()) line else "$previous\n$line"
    }

    companion object {
        private const val lanPermission = "android.permission.ACCESS_LOCAL_NETWORK"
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
