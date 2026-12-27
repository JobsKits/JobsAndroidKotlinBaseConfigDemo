package com.jobs.androidkotlin.demos

import android.annotation.SuppressLint
import android.text.TextUtils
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
        // Translations are HTML text and data attributes, never executable script.
        val localized = Regex("""\{\{([^{}]+)\}\}""").replace(html) {
            val value = when (val key = it.groupValues[1]) {
                "lang" -> panel.locale.toLanguageTag()
                "theme" -> panel.webTheme()
                else -> panel.localize(key)
            }
            TextUtils.htmlEncode(value)
        }
        val page = WebView(panel.activity).apply {
            setBackgroundColor(panel.ui.colors.surface)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            settings.javaScriptEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            }
            loadDataWithBaseURL(null, localized, "text/html", "UTF-8", null)
        }
        panel.standaloneContent = page
        panel.cleanup {
            (page.parent as? ViewGroup)?.removeView(page)
            page.stopLoading()
            page.destroy()
        }
    }
}
