package com.jobs.androidkotlin.demos

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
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
            "JobsWebSocketDemoVC" -> socket(panel)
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
            status.text = "${panel.localize("本地模拟数据")} · ${panel.localize("第 %d 页").replace("%d", page.toString())}"
        }
        panel.pair("刷新" to { list.removeAllViews(); page = 0; append() }, "加载更多" to { append() })
        panel.action("模拟错误") { status.text = panel.localize("模拟请求失败（503）") }
        panel.add(list)
        append()
    }
    private fun client(panel: DemoPanel, verb: String, upload: Boolean = false, download: Boolean = false, editable: Boolean = false) {
        val primary = if (upload || verb != "GET") "https://httpbin.org/anything" else "https://jsonplaceholder.typicode.com/posts/1"
        val url = panel.field("HTTPS URL", primary).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI; isSingleLine = true }
        val method = if (editable) panel.field("HTTP Method", verb).apply { isSingleLine = true } else null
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
        panel.cleanup { worker.shutdownNow() }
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
                        panel.activity.contentResolver.openInputStream(file)?.use { readLimit(it, 256 * 1024) } ?: error("File unavailable")
                    } else if (action in setOf("POST", "PUT", "PATCH")) content.toByteArray() else null
                    val reply = request(destination, action, payload, if (upload) "application/octet-stream" else "application/json", if (download) 4 * 1024 * 1024 else 128 * 1024)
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
        val views = (1..3).map { panel.caption("GET /posts/$it") }
        val trigger = panel.action("并发请求") {
            val button = panel.root.findViewWithTag<android.widget.Button>("parallel") ?: return@action
            button.isEnabled = false
            var outstanding = views.size
            views.forEachIndexed { index, view ->
                val resource = index + 1
                view.text = "GET /posts/$resource · …"
                worker.execute {
                    val result = runCatching { request("https://jsonplaceholder.typicode.com/posts/$resource", "GET", null, null, 4096) }
                    panel.activity.runOnUiThread {
                        if (!panel.active) return@runOnUiThread
                        view.text = "GET /posts/$resource · ${result.fold({ "HTTP ${it.code} · ${it.body.size} B" }, { it.localizedMessage })}"
                        outstanding -= 1
                        button.isEnabled = outstanding == 0
                    }
                }
            }
        }.apply { tag = "parallel" }
        panel.cleanup { trigger.isEnabled = false; worker.shutdownNow() }
    }
    private data class Reply(val code: Int, val body: ByteArray, val header: String)

    private class SocketOutput(private val panel: DemoPanel, private val output: TextView) {
        @JavascriptInterface fun event(value: String) {
            panel.activity.runOnUiThread {
                if (panel.active) output.text = "${output.text.takeLast(3000)}\n${value.take(1024)}"
            }
        }
    }

    private fun socket(panel: DemoPanel) {
        val endpoint = panel.field("wss://", "wss://ws.postman-echo.com/raw").apply { isSingleLine = true }
        val message = panel.field("发送内容", "Hello Jobs")
        val output = panel.ui.text(panel.localize("等待连接"), 14).apply { setTextIsSelectable(true) }
        val browser = WebView(panel.activity).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            }
            addJavascriptInterface(SocketOutput(panel, output), "JobsSocket")
        }
        panel.root.addView(browser, LinearLayout.LayoutParams(1, 1))
        browser.loadDataWithBaseURL("https://jobs-kotlin-socket.invalid/", """
            <!doctype html><meta charset="UTF-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; connect-src wss:">
            <script>
            let active;
            const log = line => JobsSocket.event(line);
            function connect(url) {
                if (active) active.close(1000);
                try {
                    const current = new WebSocket(url);
                    active = current;
                    current.onopen = () => { if (active === current) log('Connected'); };
                    current.onclose = e => { if (active === current) log('Disconnected · ' + e.code); };
                    current.onmessage = e => { if (active === current) log('Received · ' + e.data); };
                    current.onerror = () => { if (active === current) log('Connection error'); };
                } catch (e) { log(e.message); }
            }
            function send(line) {
                if (!active || active.readyState !== WebSocket.OPEN) { log('Connect first'); return; }
                active.send(line);
                log('Sent · ' + line);
            }
            function disconnect() { if (active) active.close(1000); }
            </script>
        """.trimIndent(), "text/html", "UTF-8", null)
        panel.pair("连接" to {
            val address = Uri.parse(endpoint.text.toString().trim())
            if (address.scheme != "wss" || address.host.isNullOrBlank() || address.userInfo != null || address.fragment != null) {
                endpoint.error = panel.localize("请输入有效的 wss:// 地址")
            } else {
                output.text = panel.localize("正在连接")
                browser.evaluateJavascript("connect(" + JSONObject.quote(address.toString()) + ")", null)
            }
        }, "发送" to { browser.evaluateJavascript("send(" + JSONObject.quote(message.text.toString().take(4096)) + ")", null) },
            "断开" to { browser.evaluateJavascript("disconnect()", null) })
        panel.add(output)
        panel.cleanup {
            panel.root.removeView(browser)
            browser.removeJavascriptInterface("JobsSocket")
            browser.stopLoading()
            browser.destroy()
        }
    }

    private fun request(address: String, method: String, body: ByteArray?, type: String?, limit: Int): Reply {
        require(method in httpVerbs) { "Unsupported HTTP method: $method" }
        val url = URL(address)
        require(url.protocol.equals("https", true) && url.userInfo == null && url.host.isNotBlank()) { "Use an HTTPS URL" }
        val client = url.openConnection() as HttpURLConnection
        try {
            client.instanceFollowRedirects = false
            client.connectTimeout = 7500
            client.readTimeout = 7500
            client.requestMethod = method
            client.setRequestProperty("Accept", "application/json, */*")
            if (body != null) {
                client.doOutput = true
                type?.let { client.setRequestProperty("Content-Type", it) }
                client.setFixedLengthStreamingMode(body.size)
                client.outputStream.use { it.write(body) }
            }
            val code = client.responseCode
            val stream = if (code in 200..399) client.inputStream else client.errorStream
            return Reply(code, stream?.use { readLimit(it, limit) } ?: byteArrayOf(), client.contentType.orEmpty())
        } finally { client.disconnect() }
    }
    private fun readLimit(input: InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val size = input.read(buffer)
            if (size < 0) break
            check(output.size() + size <= limit) { "Maximum size: $limit B" }
            output.write(buffer, 0, size)
        }
        return output.toByteArray()
    }
}
