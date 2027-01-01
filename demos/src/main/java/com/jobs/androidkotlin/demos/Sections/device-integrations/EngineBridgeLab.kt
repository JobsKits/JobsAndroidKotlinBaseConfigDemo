package com.jobs.androidkotlin.demos

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.io.IOException

internal object EngineBridgeLab {
    val IDS = setOf("UnityDemoVC", "FlutterDemoVC")
    private const val ORIGIN = "https://jobs-bridge.invalid/"
    private val messagePattern = Regex("jobs:([1-9][0-9]{0,8}):(web|unity|flutter):(click|reply)")

    // Only the bundled main document receives the channel. No Java object is exposed to child frames.
    private const val bootstrap = """
        <script>
        (() => {
          let port, queued
          window.JobsBridge = { postMessage(value) {
            if (port) port.postMessage(value)
            else queued = value
          }}
          window.addEventListener('message', event => {
            if (port || event.data !== 'jobs-port' || event.ports.length !== 1) return
            port = event.ports[0]
            if (queued) port.postMessage(queued)
          })
        })()
        </script>
    """

    @SuppressLint("SetJavaScriptEnabled")
    fun render(panel: DemoPanel, id: String) {
        val html = try {
            panel.activity.assets.open("jobs_bridge.html").bufferedReader().use { it.readText() }
        } catch (_: IOException) {
            panel.text("无法加载内置微应用")
            return
        }
        val tab = if (id == "UnityDemoVC") "unity" else "flutter"
        val theme = if (panel.ui.colors.dark) "dark" else "light"
        val locale = JSONObject.quote(panel.locale.toLanguageTag())
        val page = WebView(panel.activity).apply {
            setBackgroundColor(panel.ui.colors.surface)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptEnabled = true
            webViewClient = object : WebViewClient() {
                private var attached = false

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.isForMainFrame

                override fun onPageFinished(view: WebView, url: String) {
                    if (!panel.active || attached || url != ORIGIN) return
                    attached = true
                    val ports = view.createWebMessageChannel()
                    panel.cleanup { ports[0].close() }
                    ports[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                        private var count = 0

                        override fun onMessage(port: WebMessagePort, message: WebMessage) {
                            val text = message.data ?: return
                            if (!panel.active || text.length > 32) return
                            val serial = messagePattern.matchEntire(text)?.groupValues?.get(1)?.toInt() ?: return
                            count++
                            view.evaluateJavascript("window.jobsHostAck($serial,$count)", null)
                        }
                    })
                    view.postWebMessage(WebMessage("jobs-port", arrayOf(ports[1])), Uri.parse(ORIGIN))
                    view.evaluateJavascript("window.jobsAppearance($locale,'$theme');window.jobsSelect('$tab')", null)
                }
            }
        }
        panel.standaloneContent = page
        panel.cleanup {
            (page.parent as? ViewGroup)?.removeView(page)
            page.stopLoading()
            page.destroy()
        }
        page.loadDataWithBaseURL(ORIGIN, html.replace("</head>", "$bootstrap</head>"), "text/html", "UTF-8", null)
    }
}
