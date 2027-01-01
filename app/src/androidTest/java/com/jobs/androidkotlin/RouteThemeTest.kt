package com.jobs.androidkotlin

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.ParcelFileDescriptor
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jobs.androidkotlin.shell.Catalog
import com.jobs.androidkotlin.shell.ShellAppearance
import com.jobs.androidkotlin.shell.ShellColors
import com.jobs.androidkotlin.shell.ShellTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.PrintWriter
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class RouteThemeTest {
    private val windows = RouteLanguageTest()

    // Only follow and state can change the dedicated emulator's system setting.
    private fun night(mode: String): String? {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val fd = automation.executeShellCommand("cmd uimode night$mode")
        return ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().use { it.readLine() }
    }

    private fun systemDark(activity: MainActivity) =
        (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun switchSystem(scenario: ActivityScenario<MainActivity>, dark: Boolean) {
        night(if (dark) " yes" else " no")
        var ready = false
        repeat(150) {
            scenario.onActivity { ready = systemDark(it) == dark }
            if (ready) return
            Thread.sleep(50)
        }
        fail("System theme not delivered")
    }

    private fun fill(drawable: Drawable?, inherited: Int): Int {
        val color = when (drawable) {
            is RippleDrawable -> if (drawable.numberOfLayers > 0) fill(drawable.getDrawable(0), inherited) else inherited
            is ColorDrawable -> drawable.color
            is GradientDrawable -> drawable.color?.defaultColor ?: inherited
            else -> inherited
        }
        return if (Color.alpha(color) == 255) color else inherited
    }

    private fun inspect(view: View, parent: Int, pairs: JSONArray, pages: MutableList<WebView>) {
        if (!view.isShown) return
        val background = fill(view.background, parent)
        if (view is TextView && view.text.isNotEmpty()) {
            pairs.put(JSONArray().put(view.currentTextColor).put(background))
        }
        if (view is WebView && view.settings.javaScriptEnabled) pages.add(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) inspect(view.getChildAt(i), background, pairs, pages)
        }
    }

    private fun verify(
        scenario: ActivityScenario<MainActivity>, id: String, title: String,
        dark: Boolean, open: Boolean, frame: Bitmap?, dir: File, log: PrintWriter?, index: Int
    ) {
        val labels = windows.capture(scenario, id, frame, open)
        val titleLines = title.split("@", limit = 2).filter { it.isNotBlank() }
        assertEquals(id, titleLines, labels.drop(1).take(titleLines.size))
        val pairs = JSONArray()
        val pages = mutableListOf<WebView>()
        var system = false
        scenario.onActivity { activity ->
            system = systemDark(activity)
            val expected = if (dark) ShellColors.night else ShellColors.day
            val value = TypedValue()
            assertTrue(activity.theme.resolveAttribute(android.R.attr.colorAccent, value, true))
            assertEquals(id, expected.accent, value.data)
            val content = requireNotNull(activity.findViewById<ViewGroup>(android.R.id.content))
            val root = content.getChildAt(0)
            val background = (root.background as ColorDrawable).color
            assertTrue(id, background == expected.background || background == expected.plainBackground)
            inspect(root, background, pairs, pages)
            assertEquals(id, expected.text, pairs.getJSONArray(0).getInt(0))
            assertEquals(id, expected.surface, pairs.getJSONArray(0).getInt(1))
        }
        for (page in pages) {
            val read = CountDownLatch(1)
            var result: String? = null
            scenario.onActivity {
                page.evaluateJavascript("getComputedStyle(document.documentElement).colorScheme") { value ->
                    result = value
                    read.countDown()
                }
            }
            assertTrue(id, read.await(10, TimeUnit.SECONDS))
            assertEquals(id, if (dark) "\"dark\"" else "\"light\"", result)
        }
        if (frame == null) return
        val file = if (dark) "$index-dark.jpg" else "$index-light.jpg"
        File(dir, file).outputStream().use {
            assertTrue(frame.compress(Bitmap.CompressFormat.JPEG, 85, it))
        }
        requireNotNull(log).println(JSONObject().put("id", id).put("title", title).put("index", index)
            .put("file", file).put("systemDark", system).put("dark", dark).put("afterSwitch", !open)
            .put("web", pages.size).put("pairs", pairs))
        assertFalse(log.checkError())
    }

    private fun <T : View> find(root: View, type: Class<T>): T? {
        if (type.isInstance(root)) return type.cast(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                find(root.getChildAt(i), type)?.let { return it }
            }
        }
        return null
    }

    private fun described(activity: MainActivity, label: String): View {
        val views = ArrayList<View>()
        activity.window.decorView.findViewsWithText(views, label, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
        return views.single()
    }

    private fun verifyState(scenario: ActivityScenario<MainActivity>) {
        scenario.onActivity { described(it, "侧滑菜单").performClick() }
        switchSystem(scenario, true)
        windows.capture(scenario, "drawer", null, false)
        scenario.onActivity {
            val drawer = described(it, "关闭侧滑菜单") as ViewGroup
            assertTrue(drawer.width > 0)
            val density = drawer.resources.displayMetrics.density
            assertEquals(minOf(drawer.width / 2, (360 * density + .5f).toInt()), drawer.getChildAt(0).width)
            val stage = drawer.parent as ViewGroup
            assertEquals(minOf(drawer.width, (840 * density + .5f).toInt()), stage.getChildAt(0).width)
            drawer.performClick()
        }
        switchSystem(scenario, false)
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        scenario.onActivity { activity ->
            activity.openDemo("media-grid")
            requireNotNull(find(activity.window.decorView, Switch::class.java)).isChecked = true
        }
        switchSystem(scenario, true)
        scenario.onActivity { activity ->
            assertTrue(requireNotNull(find(activity.window.decorView, Switch::class.java)).isChecked)
            activity.openDemo("JobsScreenshotProtectionDemoVC")
            val controls = ArrayList<View>()
            activity.window.decorView.findViewsWithText(controls, "切换截图保护", View.FIND_VIEWS_WITH_TEXT)
            controls.single().performClick()
            assertEquals(secure, activity.window.attributes.flags and secure)
        }
        switchSystem(scenario, false)
        scenario.onActivity { activity ->
            assertEquals(secure, activity.window.attributes.flags and secure)
            activity.openDemo("JobsStringCompressionDemoVC")
            assertEquals(0, activity.window.attributes.flags and secure)
            val field = requireNotNull(find(activity.window.decorView, EditText::class.java))
            field.setText("JobsTheme")
            field.requestFocus()
            field.setSelection(2, 5)
        }
        switchSystem(scenario, true)
        scenario.onActivity { activity ->
            val field = requireNotNull(find(activity.window.decorView, EditText::class.java))
            assertEquals("JobsTheme", field.text.toString())
            assertEquals(2, field.selectionStart)
            assertEquals(5, field.selectionEnd)
            assertTrue(field.hasFocus())
        }
    }

    @Test fun verifyRouteThemes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val mode = InstrumentationRegistry.getArguments().getString("jobsThemeAudit", "smoke")
        val live = mode == "follow" || mode == "state"
        val full = mode != "smoke"
        val themes = when (mode) {
            "follow", "state" -> listOf(ShellTheme.SYSTEM)
            "light" -> listOf(ShellTheme.LIGHT)
            "dark" -> listOf(ShellTheme.DARK)
            "smoke" -> listOf(ShellTheme.LIGHT, ShellTheme.DARK)
            else -> error("Unknown jobsThemeAudit: $mode")
        }
        if (live) assertEquals("Night mode: no", night(""))
        val prefs = ShellAppearance(context)
        val catalog = Catalog(context)
        val routes = catalog.byId.values.filterNot { it in catalog.groups }
        val original = prefs.theme
        val language = prefs.language
        val splash = prefs.launchSplash
        val state = context.getSharedPreferences("jobs.kotlin.catalog", Context.MODE_PRIVATE)
        val recent = state.getString("recent", null)
        val frame = if (full) Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888) else null
        try {
            prefs.language = "zh-Hans"
            prefs.launchSplash = false
            if (mode == "state") {
                prefs.theme = ShellTheme.SYSTEM
                ActivityScenario.launch(MainActivity::class.java).use { verifyState(it) }
                return
            }
            for (theme in themes) {
                prefs.theme = theme
                var dark = theme == ShellTheme.DARK
                val dir = File(context.filesDir, "theme-audit/$mode")
                if (full) assertTrue(dir.isDirectory || dir.mkdirs())
                val output = if (full) PrintWriter(File(dir, "routes.jsonl"), "UTF-8") else null
                output.use { log ->
                    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                        val targets = if (full) routes else routes.take(2)
                        targets.forEachIndexed { index, entry ->
                            val title = prefs.text(entry.navigationTitle.ifBlank { entry.title })
                            verify(scenario, entry.id, title, dark, true, frame, dir, log, index)
                            if (live) {
                                dark = !dark
                                switchSystem(scenario, dark)
                                verify(scenario, entry.id, title, dark, false, frame, dir, log, index)
                            }
                        }
                    }
                }
            }
        } finally {
            prefs.theme = original
            prefs.language = language
            prefs.launchSplash = splash
            state.edit().putString("recent", recent).apply()
            frame?.recycle()
            if (live) night(" no")
        }
    }
}
