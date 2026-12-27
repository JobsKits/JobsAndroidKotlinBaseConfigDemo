package com.jobs.androidkotlin.demos

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.text.InputType
import com.jobs.networking.JobsNetworking
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

internal object NetworkLabs {
    private const val prefix = "JobsNetworkingListDemoVC."
    private const val rest = "YTKNetworkDemoVC."
    private val httpVerbs = setOf("GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS", "TRACE")
    val IDS = setOf("${prefix}requestAPI", "${prefix}uploadFile", "${prefix}concurrentRequests", "${prefix}downloadToLocal",
        "${prefix}generalRequest", "JobsNetworkingDemoVC", "MoyaDemoVC", "AFDemoVC", "JobsWebSocketDemoVC",
        "YTKNetworkDemoVC.CONNECT") + httpVerbs.map { "$rest$it" }

    fun render(panel: DemoPanel, id: String) {
        when (id) {
            "JobsNetworkingDemoVC" -> fixture(panel)
            "JobsWebSocketDemoVC" -> LanChatLab(panel)
            "${prefix}concurrentRequests" -> concurrency(panel)
            "${prefix}downloadToLocal" -> client(panel, "GET", download = true)
            "${prefix}uploadFile" -> client(panel, "POST", upload = true)
            "YTKNetworkDemoVC.CONNECT" -> {
                panel.title("CONNECT")
                panel.caption("CONNECT 用于代理建立隧道，普通 HTTPS 服务端请求无法使用。")
            }
            else -> client(panel, if (id.startsWith(rest)) id.substringAfterLast('.') else "GET", editable = id == "${prefix}generalRequest")
        }
    }
    private fun fixture(panel: DemoPanel) {
        val list = panel.ui.vertical()
        val status = panel.caption("本地模拟数据")
        var page = 0
        fun append() {
            page += 1
            repeat(5) { list.addView(panel.ui.text("#${(page - 1) * 5 + it + 1} · ${panel.localize("模拟记录")}")) }
            status.text = "${panel.localize("本地模拟数据")} · ${panel.format("第 %d 页", page)}"
        }
        panel.pair("刷新" to { list.removeAllViews(); page = 0; append() }, "加载更多" to { append() })
        panel.action("模拟错误") { status.text = panel.localize("模拟请求失败（503）") }
        panel.add(list)
        append()
    }
    private fun client(panel: DemoPanel, verb: String, upload: Boolean = false, download: Boolean = false, editable: Boolean = false) {
        val primary = if (upload || verb != "GET") "https://httpbin.org/anything" else "https://jsonplaceholder.typicode.com/posts/1"
        val url = panel.field("HTTPS 网址", primary).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI; isSingleLine = true }
        val method = if (editable) panel.field("HTTP 方法", verb).apply { isSingleLine = true } else null
        val body = if (verb in setOf("POST", "PUT", "PATCH") && !upload || editable) panel.field("JSON", "{\"title\":\"Jobs Kotlin Demo\"}") else null
        var selected: Uri? = null
        val state = panel.caption(if (upload) "先选取文件，再发送请求。" else verb)
        if (upload) panel.action("选取文件") {
            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }
            panel.pick(picker) { result, data ->
                if (result == Activity.RESULT_OK && data?.data != null) {
                    selected = data.data
                    state.text = selected?.lastPathSegment
                }
            }
        }
        val response = panel.ui.text("", 14).apply { setTextIsSelectable(true); typeface = android.graphics.Typeface.MONOSPACE }
        val worker = Executors.newSingleThreadExecutor()
        val network = JobsNetworking()
        panel.cleanup {
            worker.shutdownNow()
            network.close()
        }
        val operation = panel.button(if (download) "下载到本地" else "发送请求") {
            val destination = url.text.toString().trim()
            val action = (method?.text?.toString() ?: verb).trim().uppercase(java.util.Locale.ROOT)
            val content = body?.text?.toString().orEmpty()
            val file = selected
            if (upload && file == null) {
                state.text = panel.localize("请先选取文件")
                return@button
            }
            val button = panel.root.findViewWithTag<android.widget.Button>("http-send") ?: return@button
            button.isEnabled = false
            state.text = panel.localize("请求中…")
            response.text = ""
            worker.execute {
                val result = runCatching {
                    val payload = if (file != null) {
                        panel.activity.contentResolver.openInputStream(file)?.use { JobsNetworking.readLimited(it, 256 * 1024) } ?: error(panel.localize("文件不可用"))
                    } else if (action in setOf("POST", "PUT", "PATCH")) content.toByteArray() else null
                    val reply = network.request(
                        destination, action, payload,
                        if (upload) "application/octet-stream" else "application/json",
                        if (download) 4 * 1024 * 1024 else 128 * 1024
                    )
                    if (download && reply.code in 200..299) {
                        val target = File(panel.activity.filesDir, "jobs-network-download")
                        target.writeBytes(reply.body)
                        "HTTP ${reply.code}\n${target.absolutePath}\n${reply.body.size} B"
                    } else {
                        val text = reply.body.toString(Charsets.UTF_8)
                        val formatted = runCatching { JSONObject(text).toString(2) }.getOrDefault(text)
                        "HTTP ${reply.code}\n${reply.header}\n\n$formatted"
                    }
                }
                panel.activity.runOnUiThread {
                    if (!panel.active) return@runOnUiThread
                    button.isEnabled = true
                    state.text = if (result.isSuccess) panel.localize("请求结束") else panel.localize("请求失败")
                    response.text = result.getOrElse { it.localizedMessage ?: it.toString() }
                }
            }
        }.apply { tag = "http-send" }
        panel.add(operation)
        panel.add(response)
    }

    private fun concurrency(panel: DemoPanel) {
        val worker = Executors.newFixedThreadPool(3)
        val network = JobsNetworking()
        val views = (1..3).map { panel.caption("GET /posts/$it") }
        val trigger = panel.action("并发请求") {
            val button = panel.root.findViewWithTag<android.widget.Button>("parallel") ?: return@action
            button.isEnabled = false
            var outstanding = views.size
            views.forEachIndexed { index, view ->
                val resource = index + 1
                view.text = "GET /posts/$resource · …"
                worker.execute {
                    val result = runCatching {
                        network.request("https://jsonplaceholder.typicode.com/posts/$resource", limit = 4096)
                    }
                    panel.activity.runOnUiThread {
                        if (!panel.active) return@runOnUiThread
                        view.text = "GET /posts/$resource · ${result.fold({ "HTTP ${it.code} · ${it.body.size} B" }, { it.localizedMessage })}"
                        outstanding -= 1
                        button.isEnabled = outstanding == 0
                    }
                }
            }
        }.apply { tag = "parallel" }
        panel.cleanup {
            trigger.isEnabled = false
            worker.shutdownNow()
            network.close()
        }
    }
}
