package com.jobs.androidkotlin

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jobs.androidkotlin.shell.Catalog
import com.jobs.androidkotlin.shell.ShellAppearance
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeLanguageTest {
    private fun collect(node: View, labels: MutableList<String>) {
        if (node is TextView) labels.add(node.text.toString())
        if (node is ViewGroup) {
            for (index in 0 until node.childCount) collect(node.getChildAt(index), labels)
        }
    }

    @Test fun firstGroupUsesTheSelectedLanguage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val appearance = ShellAppearance(context)
        val catalog = Catalog(context)
        val previous = appearance.language
        val splash = appearance.launchSplash
        try {
            appearance.launchSplash = false
            for (language in appearance.languages.filter { it.key != "system" }) {
                val locale = language.key
                appearance.language = locale
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    scenario.onActivity { activity ->
                        val labels = mutableListOf<String>()
                        collect(activity.window.decorView, labels)
                        val page = labels.joinToString("\n")
                        for (source in listOf("基础功能与导航容器", "九宫格", "图片、动图与视频", "朋友圈", "图文和视频预览")) {
                            val expected = appearance.text(source)
                            assertTrue("$locale $expected", page.contains(expected))
                            if (!locale.startsWith("zh")) assertFalse("$locale $source", page.contains(source))
                        }
                        for (group in catalog.groups) {
                            val name = appearance.text(group.title)
                            assertTrue("$locale $name", page.contains(name))
                        }
                        assertFalse("JobsSwiftTimer" in page || "Pods" in page)
                        if (locale == "zh-Hans") {
                            assertTrue("文本标签" in page && "计时器与动画" in page)
                        }
                        if (locale == "en") {
                            assertTrue("Media Grid" in labels && "Moments" in labels)
                            assertFalse(Regex("[\u3400-\u9fff]").containsMatchIn(page))
                            assertTrue(catalog.search("GIFs", appearance::text).any { it.id == "media-grid" })
                        }
                    }
                }
            }
        } finally {
            appearance.language = previous
            appearance.launchSplash = splash
        }
    }
}
