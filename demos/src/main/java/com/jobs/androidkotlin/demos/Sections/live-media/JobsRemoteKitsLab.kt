package com.jobs.androidkotlin.demos

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.IOException

internal object JobsRemoteKitsLab {
    const val ID = "JobsRemoteKitsDemo"

    @SuppressLint("SetJavaScriptEnabled")
    fun render(panel: DemoPanel) {
        val html = try {
            panel.activity.assets.open("jobsremote.html").bufferedReader().use { it.readText() }
        } catch (_: IOException) {
            panel.text("无法加载内置微应用")
            return
        }
        // The exercise embeds the Wasm engine and needs neither a native bridge nor network access.
        val page = WebView(panel.activity).apply {
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            settings.javaScriptEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            }
            loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
        panel.standaloneContent = page
        panel.cleanup {
            (page.parent as? ViewGroup)?.removeView(page)
            page.stopLoading()
            page.destroy()
        }
    }
}
