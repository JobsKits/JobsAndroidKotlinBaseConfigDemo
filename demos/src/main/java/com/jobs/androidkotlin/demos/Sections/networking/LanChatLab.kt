package com.jobs.androidkotlin.demos

import android.content.pm.PackageManager
import android.os.Build
import android.text.InputFilter
import android.text.InputType
import com.jobs.networking.JobsWebSocket

internal class LanChatLab(private val panel: DemoPanel) {
    private val address = panel.field("WebSocket 地址", "ws://192.168.1.15:8765").apply {
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        tag = "WebSocketEndpoint"
    }
    private val draft = panel.field("输入待发送消息").apply {
        filters = arrayOf(InputFilter.LengthFilter(1800))
        tag = "WebSocketMessage"
    }
    private val status = panel.caption("等待连接").apply { tag = "WebSocketStatus" }
    private var socket: JobsWebSocket? = null
    private var generation = 0
    private var connected = false
    private val transcript = panel.ui.text("", 14).apply { setTextIsSelectable(true) }

    init {
        panel.action("连接", ::connect).tag = "WebSocketConnect"
        panel.action("发送", ::send).tag = "WebSocketSend"
        panel.action("断开") {
            disconnect()
            updateStatus("已断开")
        }.tag = "WebSocketDisconnect"
        panel.add(transcript)
        panel.caption("同一局域网内，填写电脑终端显示的地址再连接。")
        panel.cleanup(::disconnect)
    }

    private fun connect() {
        val target = address.text.toString().trim()
        val endpoint = try {
            JobsWebSocket.parse(target)
        } catch (_: IllegalArgumentException) {
            updateStatus("请输入局域网 IPv4 的 ws:// 地址或有效的 wss:// 地址")
            return
        }
        if (endpoint.local && Build.VERSION.SDK_INT >= 37 &&
            panel.activity.checkSelfPermission(lanPermission) != PackageManager.PERMISSION_GRANTED) {
            updateStatus("授予局域网权限后，请再次点击连接")
            panel.activity.requestPermissions(arrayOf(lanPermission), 8765)
            return
        }
        disconnect()
        updateStatus("正在连接")
        val source = generation
        socket = endpoint.connect(object : JobsWebSocket.Listener {
            override fun onOpen() = update(source) {
                connected = true
                updateStatus("已连接")
            }

            override fun onMessage(text: String) = update(source) {
                append("收到", text)
            }

            override fun onClosed(code: Int, reason: String) = update(source) {
                finish("已断开")
            }

            override fun onFailure(error: Throwable) = update(source) {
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
        generation++
        val old = socket
        socket = null
        connected = false
        old?.cancel()
    }

    private fun finish(value: String) {
        generation++
        socket = null
        connected = false
        updateStatus(value)
    }

    private fun update(source: Int, action: () -> Unit) {
        panel.activity.runOnUiThread {
            if (panel.active && generation == source) action()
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
    }
}
