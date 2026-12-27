package com.jobs.androidkotlin

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.jobs.androidkotlin.demos.DemoRoutes
import com.jobs.androidkotlin.shell.Catalog
import com.jobs.androidkotlin.shell.ShellAppearance
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@LargeTest
@RunWith(AndroidJUnit4::class)
class RouteLanguageTest {
    private val main = Handler(Looper.getMainLooper())

    private fun collect(view: View, labels: MutableList<String>, pages: MutableList<WebView>) {
        if (!view.isShown) return
        fun add(value: CharSequence?) {
            if (!value.isNullOrEmpty()) labels.add(value.toString())
        }
        if (view is TextView) {
            add(view.text)
            add(view.hint)
        }
        add(view.contentDescription)
        if (view is WebView) pages.add(view)
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) collect(view.getChildAt(index), labels, pages)
        }
    }

    internal fun capture(scenario: ActivityScenario<MainActivity>, id: String, frame: Bitmap?, open: Boolean = true): List<String> {
        // Let the newly selected page submit its first frame before copying the window.
        val ready = CountDownLatch(1)
        scenario.onActivity { activity ->
            if (open) activity.openDemo(id)
            val root = activity.window.decorView
            root.postOnAnimation { root.postOnAnimation { ready.countDown() } }
        }
        assertTrue(id, ready.await(30, TimeUnit.SECONDS))
        val labels = mutableListOf<String>()
        val pages = mutableListOf<WebView>()
        scenario.onActivity { collect(it.window.decorView, labels, pages) }
        for (web in pages) {
            // The HTTPS browser starts empty and loads only after a user action.
            if (id == "BaseWebViewDemoVC") {
                scenario.onActivity { assertTrue(id, web.url.isNullOrEmpty() || web.url == "about:blank") }
                continue
            }
            var value = ""
            for (attempt in 1..100) {
                val read = CountDownLatch(1)
                main.post {
                    web.evaluateJavascript("document.readyState === 'complete' && document.body && !document.querySelector('#primary:disabled') ? document.body.innerText : ''") {
                        if (!it.isNullOrEmpty() && it != "null" && it != "\"\"") value = it
                        read.countDown()
                    }
                }
                assertTrue(id, read.await(10, TimeUnit.SECONDS))
                if (value.isNotEmpty()) break
                Thread.sleep(100)
            }
            assertTrue("$id missing WebView text", value.isNotEmpty())
            labels.add(JSONArray("[$value]").getString(0))
            val painted = CountDownLatch(1)
            main.post {
                web.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        web.postOnAnimation { web.postOnAnimation { painted.countDown() } }
                    }
                })
            }
            assertTrue(id, painted.await(15, TimeUnit.SECONDS))
        }
        if (frame != null) {
            var result = -1
            for (attempt in 1..3) {
                val copied = CountDownLatch(1)
                scenario.onActivity { activity ->
                    PixelCopy.request(activity.window, frame, {
                        result = it
                        copied.countDown()
                    }, main)
                }
                assertTrue(id, copied.await(30, TimeUnit.SECONDS))
                if (result != PixelCopy.ERROR_TIMEOUT && result != PixelCopy.ERROR_SOURCE_NO_DATA) break
                Thread.sleep(150)
            }
            assertEquals(id, PixelCopy.SUCCESS, result)
        }
        return labels
    }

    @Test fun verifyRouteWindows() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val args = InstrumentationRegistry.getArguments()
        val prefs = ShellAppearance(context)
        val catalog = Catalog(context)
        val routes = catalog.byId.values.filterNot { it in catalog.groups }
        val language = prefs.language
        val splash = prefs.launchSplash
        val state = context.getSharedPreferences("jobs.kotlin.catalog", Context.MODE_PRIVATE)
        val recent = state.getString("recent", null)
        val errors = mutableListOf<String>()
        val evidence = args.getString("jobsEvidence", "false") == "true"
        val frame = if (evidence) Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888) else null
        try {
            prefs.launchSplash = false
            for (key in args.getString("jobsLocales", "en").split(',')) {
                require(prefs.languages.any { it.key == key && key != "system" })
                prefs.language = key
                val dir = File(context.filesDir, "route-audit/$key")
                if (evidence) assertTrue(dir.isDirectory || dir.mkdirs())
                val output = if (evidence) File(dir, "routes.jsonl").bufferedWriter() else null
                output.use { writer ->
                    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                        routes.forEachIndexed { index, entry ->
                            val labels = capture(scenario, entry.id, frame)
                            val expected = prefs.text(entry.navigationTitle.ifBlank { entry.title })
                            val pending = entry.children.isEmpty() && entry.id !in DemoRoutes.implemented
                            val titleLines = expected.split("@", limit = 2).filter { it.isNotBlank() }
                            val scriptMatches = key.startsWith("zh") || key == "ja" ||
                                labels.none { text -> text.any { it in '\u3400'..'\u9fff' } }
                            val matched = scriptMatches && labels.drop(1).take(titleLines.size) == titleLines &&
                                pending == (prefs.text("此 Demo 待移植") in labels)
                            if (!matched) errors.add("$key/${entry.id}")
                            if (frame != null && writer != null) {
                                File(dir, "$index.jpg").outputStream().use {
                                    assertTrue(frame.compress(Bitmap.CompressFormat.JPEG, 82, it))
                                }
                                writer.appendLine(JSONObject().put("index", index).put("id", entry.id)
                                    .put("pending", pending).put("matched", matched).put("title", expected)
                                    .put("labels", JSONArray(labels)).toString())
                                writer.flush()
                            }
                        }
                    }
                }
            }
        } finally {
            prefs.launchSplash = splash
            prefs.language = language
            state.edit().putString("recent", recent).apply()
            frame?.recycle()
        }
        assertTrue(errors.toString(), errors.isEmpty())
    }
}

