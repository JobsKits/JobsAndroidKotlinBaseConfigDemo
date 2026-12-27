package com.jobs.androidkotlin.demos

import android.content.Context
import android.graphics.Typeface
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.text.TextUtils
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.Toast
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale

// Use the app palette for embedded content even when system night mode differs.
internal fun DemoPanel.webTheme(): String = with(ui.colors) {
    String.format(Locale.ROOT,
        "color-scheme:%s;--paper:#%06x;--ink:#%06x;--note:#%06x;--soft:#%06x;--line:#%06x;" +
            "--accent:#%06x;--on-accent:#%06x;--danger:#%06x;" +
            "color:var(--ink);background:var(--paper);accent-color:var(--accent)",
        if (dark) "dark" else "light", surface and 0xffffff, text and 0xffffff, muted and 0xffffff,
        containerSecondary and 0xffffff, line and 0xffffff,
        accent and 0xffffff, onAccent and 0xffffff, danger and 0xffffff)
}

internal object ContainerLabs {
    val IDS = setOf("JobsMicroApplicationDemoVC", "JobsMultiSessionDemoVC", "JobsMPaaSDemoVC", "JobsSandboxDemoVC", "JobsPWADemoVC")
    private const val origin = "https://jobs-kotlin-offline.invalid/"

    fun render(panel: DemoPanel, id: String) {
        when (id) {
            "JobsMicroApplicationDemoVC" -> bridge(panel)
            "JobsMultiSessionDemoVC" -> sessions(panel)
            "JobsMPaaSDemoVC" -> platform(panel)
            "JobsSandboxDemoVC" -> sandbox(panel)
            "JobsPWADemoVC" -> offline(panel)
        }
    }

    private class Lesson(private val panel: DemoPanel, summary: String) {
        private val ui = panel.ui
        private val secondary = ui.colors.containerSecondary
        private val history = ArrayDeque<String>()
        private val log = ui.text("", 13).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12))
        }

        init {
            panel.view.setBackgroundColor(ui.colors.plainBackground)
            panel.add(ui.text(panel.localize(summary), 15))
        }

        fun action(title: String, onTap: () -> Unit): Button =
            panel.button(title, onTap).apply {
                textSize = 15f
                minHeight = ui.dp(44)
                minimumHeight = ui.dp(44)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(ui.colors.text)
                stateListAnimator = null
                background = ui.ripple(secondary, 10)
            }.also(panel::add)

        fun finish(content: View, minimumHeight: Int) {
            val height = ui.dp(minimumHeight)
            val stage = FrameLayout(panel.activity).apply {
                this.minimumHeight = height
                background = ui.background(secondary, 12)
                clipToOutline = true
                val contentHeight = if (content is WebView) height else ViewGroup.LayoutParams.WRAP_CONTENT
                addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, contentHeight, Gravity.CENTER_VERTICAL))
            }
            panel.add(stage)
            panel.add(ScrollView(panel.activity).apply {
                isFillViewport = true
                background = ui.background(secondary, 12)
                clipToOutline = true
                layoutParams = panel.layoutParams(ui.dp(180))
                addView(log, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            })
        }

        fun record(message: String) {
            append(panel.localize(message))
        }

        fun append(message: String) {
            history.addFirst(message)
            if (history.size > 24) history.removeLast()
            log.text = history.joinToString("\n\n")
        }
    }

    private fun localView(panel: DemoPanel): WebView = WebView(panel.activity).apply {
        setBackgroundColor(panel.ui.colors.surface)
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.domStorageEnabled = true
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        panel.cleanup {
            (parent as? ViewGroup)?.removeView(this)
            stopLoading()
            removeJavascriptInterface("JobsDemo")
            destroy()
        }
    }

    private class Bridge(private val panel: DemoPanel, private val output: (String) -> Unit) {
        private val store = panel.activity.getSharedPreferences("jobs.demo.micro", Context.MODE_PRIVATE)
        @JavascriptInterface fun invoke(method: String, payload: String): String {
            val value = when (method) {
                "environment" -> "Android · Kotlin · ${android.os.Build.VERSION.SDK_INT}"
                "read" -> store.getString("note", "").orEmpty()
                "write" -> { store.edit().putString("note", payload.take(256)).apply(); "✓" }
                "toast" -> {
                    panel.activity.runOnUiThread {
                        if (panel.active) Toast.makeText(panel.activity, payload.take(80), Toast.LENGTH_SHORT).show()
                    }
                    "✓"
                }
                else -> return result("error", panel.localize("已拒绝 Bridge 请求"))
            }
            return result("value", value)
        }

        private fun result(key: String, value: String): String {
            panel.activity.runOnUiThread { if (panel.active) output(value) }
            return JSONObject().put(key, value).toString()
        }
    }

    private fun DemoPanel.html(key: String) = TextUtils.htmlEncode(localize(key))

    private fun bridge(panel: DemoPanel) {
        val lesson = Lesson(panel, "内置网页只可调用已注册的宿主能力；结果在网页和原生日志中显示。")
        val view = localView(panel)
        view.settings.blockNetworkLoads = true
        view.addJavascriptInterface(Bridge(panel, lesson::append), "JobsDemo")
        val page = """
            <!doctype html><html lang="${panel.locale.toLanguageTag()}" style="${panel.webTheme()}"><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
            body{font:16px system-ui;margin:12px}
            button,input{font:inherit;padding:10px;margin:3px;border-radius:8px}
            input{color:inherit;background:var(--paper);border:1px solid var(--note);box-sizing:border-box;max-width:calc(100% - 6px)}
            button{background:var(--accent);color:var(--on-accent);border:none}
            </style>
            <input id="note" value="Jobs Micro App" aria-label="${panel.html("微应用草稿")}"><br>
            <button onclick="send('environment')">${panel.html("宿主信息")}</button><button onclick="send('toast')">${panel.html("提示")}</button>
            <button onclick="send('write')">${panel.html("保存")}</button><button onclick="send('read')">${panel.html("读取")}</button><button onclick="send('unknown')">${panel.html("调用未注册能力")}</button>
            <output id="status"></output><script>
            function send(action) {
                const result=JSON.parse(JobsDemo.invoke(action, document.getElementById('note').value));
                document.getElementById('status').textContent = result.error || result.value;
            }
            </script>
        """.trimIndent()
        val reload = {
            view.loadDataWithBaseURL(null, page, "text/html", "UTF-8", null)
            lesson.record("正在载入内置微应用")
        }
        lesson.action("JS → Native：读取宿主信息") { view.evaluateJavascript("send('environment')", null) }
        lesson.action("调用未注册能力") { view.evaluateJavascript("send('unknown')", null) }
        lesson.action("重新加载业务包", reload)
        lesson.action("读取已保存草稿") { view.evaluateJavascript("send('read')", null) }
        lesson.finish(view, 275)
        reload()
    }

    private fun sessions(panel: DemoPanel) {
        val lesson = Lesson(panel, "在 A 点 +1，再切 B 点「读取」并试 −1。切回 A 比较计数和账号备注。")
        val prefs = panel.activity.getSharedPreferences("jobs.demo.sessions", Context.MODE_PRIVATE)
        var selected = "A"
        val status = panel.text("")
        val nickname = panel.input("账号备注")
        val stage = panel.ui.vertical().apply {
            val inset = panel.ui.dp(14)
            setPadding(inset, inset, inset, inset)
            addView(panel.ui.text(panel.localize("独立会话"), 16))
            addView(nickname, panel.layoutParams())
        }
        fun show(action: String) {
            status.text = "${panel.localize("账号")} $selected · ${panel.localize("本地计数")} ${prefs.getInt("count-$selected", 0)}"
            nickname.setText(prefs.getString("note-$selected", ""))
            lesson.record("${panel.localize(action)}\n${status.text}")
        }
        for (account in listOf("A", "B")) {
            lesson.action(panel.format("切换到账户 %s", account)) {
                selected = account
                show("已切换账户")
            }
        }
        for (change in listOf(1, -1)) {
            val title = if (change > 0) "写入当前账户 +1" else "写入当前账户 −1"
            lesson.action(title) {
                prefs.edit().putInt("count-$selected", prefs.getInt("count-$selected", 0) + change).apply()
                show(if (change > 0) "已写入 +1" else "已写入 −1")
            }
        }
        lesson.action("读取当前账户（验证隔离）") { show("读取当前账户") }
        lesson.action("退出当前账号并清空其数据") {
            prefs.edit().remove("count-$selected").remove("note-$selected").apply()
            show("已清空当前账户")
        }
        stage.addView(panel.button("保存") {
            prefs.edit().putString("note-$selected", nickname.text.toString()).apply()
            show("保存")
        }, panel.layoutParams())
        lesson.finish(stage, 220)
        show("当前账户数据")
    }

    private interface MiniPlatform {
        val name: String
        fun installed(): List<String>
        fun open(panel: DemoPanel, id: String)
    }
    private val localAdapter = object : MiniPlatform {
        override val name = "Android 本地适配器"
        override fun installed() = listOf("JobsMicroApplicationDemoVC", "JobsMultiSessionDemoVC", "JobsSandboxDemoVC")
        override fun open(panel: DemoPanel, id: String) { if (id in installed()) panel.open(id) }
    }
    private fun platform(panel: DemoPanel) {
        val lesson = Lesson(panel, "本地教学适配器，未接商用 mPaaS SDK。先尝试打开未登录的应用，再登录、查询目录并进入同一个微应用容器。")
        var signedIn = false
        val list = panel.ui.vertical()
        val names = listOf("微应用", "应用多开", "沙箱环境")
        val label = panel.ui.text("${panel.localize("宿主 App")}\n↓ JobsMiniPlatformAdapter\n" +
            "${panel.localize("鉴权 / 注册目录 / 离线包 / 路由")}\n↓\nWebView + ${panel.localize("白名单 Bridge")}", 15)
        list.addView(label)
        val login = lesson.action("登录教学账号") {}
        login.setOnClickListener {
            signedIn = !signedIn
            login.text = panel.localize(if (signedIn) "退出教学账号" else "登录教学账号")
            lesson.record(if (signedIn) "教学账号登录成功；仅创建本地演示身份。" else "教学账号已退出，后续打开需要重新登录。")
        }
        fun open(id: String) {
            when {
                !signedIn -> lesson.record("已拒绝打开：请先登录教学账号。")
                id !in localAdapter.installed() -> lesson.record("已拒绝打开：appId 未注册。")
                else -> localAdapter.open(panel, id)
            }
        }
        lesson.action("读取注册目录与本地包") {
            list.removeAllViews()
            list.addView(panel.ui.text(panel.localize(localAdapter.name), 15))
            localAdapter.installed().forEachIndexed { index, id ->
                list.addView(panel.button(names[index]) { open(id) }, panel.layoutParams())
            }
            lesson.record("已读取本地应用目录。")
        }
        lesson.action("打开已注册微应用") { open("JobsMicroApplicationDemoVC") }
        lesson.action("测试拒绝：未注册 appId") { open("unregistered.application") }
        val inset = panel.ui.dp(14)
        list.setPadding(inset, inset, inset, inset)
        lesson.finish(list, 220)
        lesson.record("本地适配器已装配，当前未登录。")
    }

    private class Namespace(context: Context, private val name: String) {
        private val root = File(context.filesDir, "jobs-sandbox/$name").canonicalFile
        fun open(filename: String): File {
            require(Regex("[\\w.-]{1,60}").matches(filename) && filename != "." && filename != "..") { "Invalid filename" }
            val destination = File(root, filename).canonicalFile
            require(destination.parentFile == root) { "Outside namespace" }
            check(root.isDirectory || root.mkdirs())
            return destination
        }
    }
    private fun sandbox(panel: DemoPanel) {
        val lesson = Lesson(panel, "同一 App 容器中的两个模块各有一份草稿。写入后切换读取，可清空当前模块。")
        var activeSpace = "A"
        val prefix = panel.ui.text("module-a", 14)
        val name = panel.input("文件名", "notes.txt").apply { isSingleLine = true }
        val content = panel.input("文件内容", "Jobs sandbox")
        val fields = panel.ui.vertical().apply {
            val inset = panel.ui.dp(14)
            setPadding(inset, inset, inset, inset)
            addView(prefix)
            addView(name, panel.layoutParams())
            addView(content, panel.layoutParams())
        }
        fun perform(action: (File) -> String) {
            val result = runCatching { action(Namespace(panel.activity, activeSpace).open(name.text.toString())) }
                .getOrElse { error ->
                    if (error is IllegalArgumentException) {
                        panel.localize("路径无效：请填写模块内的相对文件名。")
                    } else {
                        Log.e("ContainerLabs", "Sandbox", error)
                        panel.localize("操作被拒绝")
                    }
                }
            lesson.append(result)
        }
        val switchModule = lesson.action(panel.localize("切换到 %@").replace("%@", "module-b")) {}
        switchModule.setOnClickListener {
            activeSpace = if (activeSpace == "A") "B" else "A"
            prefix.text = "module-${activeSpace.lowercase()}"
            val next = if (activeSpace == "A") "module-b" else "module-a"
            switchModule.text = panel.localize("切换到 %@").replace("%@", next)
            lesson.record(prefix.text.toString())
        }
        lesson.action("写入当前模块草稿") {
            perform { file ->
                file.writeText(content.text.toString().take(100_000))
                "✓ ${prefix.text}/${file.name}"
            }
        }
        lesson.action("重新读取当前模块") {
            perform { if (it.isFile) it.readText() else panel.localize("文件不存在") }
        }
        lesson.action("清空当前模块草稿") {
            perform { if (it.delete()) "✓ ${prefix.text}/${it.name}" else panel.localize("文件不存在") }
        }
        lesson.finish(fields, 220)
        lesson.record(prefix.text.toString())
    }

    private fun offline(panel: DemoPanel) {
        val lesson = Lesson(panel, "内置包 · 可查看 WebView Service Worker 和缓存命中状态。")
        val view = localView(panel)
        val theme = panel.webTheme()
        val settings = ServiceWorkerController.getInstance()
        settings.setServiceWorkerClient(object : ServiceWorkerClient() {
            override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? = response(panel, request, theme)
        })
        panel.cleanup {
            settings.setServiceWorkerClient(null)
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = !request.url.toString().startsWith(origin)
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = response(panel, request, theme)
        }
        lesson.action("重新载入离线包") {
            view.reload()
            lesson.record("正在载入离线包")
        }
        lesson.action("查看离线状态") {
            view.evaluateJavascript("document.querySelector('#worker').textContent") { result ->
                if (panel.active) lesson.record(org.json.JSONTokener(result).nextValue()?.toString().orEmpty())
            }
        }
        lesson.action("重载离线资源") { view.evaluateJavascript("document.querySelector('#read').click()", null) }
        lesson.finish(view, 260)
        lesson.record("正在载入离线包")
        view.loadUrl(origin)
    }

    private fun response(panel: DemoPanel, request: WebResourceRequest, theme: String): WebResourceResponse? {
        if (!request.url.toString().startsWith(origin)) return null
        val asset = when (request.url.path) {
            "/worker.js" -> "application/javascript" to """
                const cacheName='jobs-kotlin-offline-v1';
                self.addEventListener('install', event => event.waitUntil(caches.open(cacheName).then(c=>c.add('/offline.json')).then(()=>self.skipWaiting())));
                self.addEventListener('activate', event => event.waitUntil(self.clients.claim()));
                self.addEventListener('fetch', event => {
                    if (new URL(event.request.url).pathname === '/offline.json') {
                        event.respondWith(caches.match(event.request).then(value=>value||fetch(event.request)));
                    }
                });
            """.trimIndent()
            "/offline.json" -> "application/json" to """{"title":"Jobs Offline Demo","version":1}"""
            "/" -> "text/html" to """
                <!doctype html><html lang="${panel.locale.toLanguageTag()}" style="$theme"><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1">
                <style>
                body{font:16px system-ui;margin:12px}
                button{font:inherit;padding:10px;border-radius:8px;background:var(--accent);color:var(--on-accent);border:none}
                </style>
                <p id="worker" data-ready="${panel.html("Service Worker 已就绪")}" data-local="${panel.html("本地包已就绪")}">${panel.html("正在注册 Service Worker")}</p>
                <button id="read">${panel.html("读取离线数据")}</button><pre id="result"></pre>
                <script>
                const status = document.querySelector('#worker');
                if ('serviceWorker' in navigator) {
                    navigator.serviceWorker.register('/worker.js').then(()=>navigator.serviceWorker.ready)
                      .then(()=>status.textContent=status.dataset.ready).catch(()=>status.textContent=status.dataset.local);
                } else status.textContent=status.dataset.local;
                document.querySelector('#read').onclick=async()=>{
                    const response=await fetch('/offline.json');
                    document.querySelector('#result').textContent=JSON.stringify(await response.json(),null,2);
                };
                </script>
            """.trimIndent()
            else -> return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(byteArrayOf()))
        }
        return WebResourceResponse(asset.first, "UTF-8", ByteArrayInputStream(asset.second.toByteArray(Charsets.UTF_8)))
    }
}
