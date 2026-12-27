package com.jobs.photosource

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.platform.view.inspector.WindowInspectorCompat
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

class PhotoSourceTestActivity : Activity()

@RunWith(AndroidJUnit4::class)
class JobsPhotoSourceSheetTest {
    @Test
    fun replacingPageClosesSheetWithoutSelectingSource() {
        ActivityScenario.launch(PhotoSourceTestActivity::class.java).use { scenario ->
            scenario.onActivity { host ->
                host.setContentView(View(host))
                val before = WindowInspectorCompat.getGlobalWindowViews().size
                for (surface in listOf(Color.WHITE, Color.BLACK)) {
                    val foreground = if (surface == Color.WHITE) Color.BLACK else Color.WHITE
                    JobsPhotoSourceSheet.show(host, surface, foreground, "相册", "相机", "取消",
                        { fail("album") }, { fail("camera") })
                    assertEquals(before + 1, WindowInspectorCompat.getGlobalWindowViews().size)
                    host.setContentView(View(host))
                    assertEquals(before, WindowInspectorCompat.getGlobalWindowViews().size)
                }
            }
        }
    }

    private fun onMain(test: (Context) -> Unit) {
        val runner = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask {
            test(ContextThemeWrapper(runner.targetContext, android.R.style.Theme_Material_Light_NoActionBar))
        }
        runner.runOnMainSync(task)
        task.get()
    }

    @Test
    fun dismissesBeforeDispatchingOnlyTheSelectedSource() = onMain { context ->
        for ((album, camera, cancel) in listOf(Triple("相册", "照相", "取消"), Triple("Album", "Camera", "Cancel"))) {
            val events = mutableListOf<String>()
            val panel = JobsPhotoSourceSheet.panel(
                context, Color.BLACK, Color.WHITE, album, camera, cancel,
                { events += "dismiss" }, { events += album }, { events += camera }
            )
            val options = panel.getChildAt(0) as ViewGroup
            val first = options.getChildAt(0) as Button
            val second = options.getChildAt(1) as Button
            assertEquals(album, first.text.toString())
            assertEquals(camera, second.text.toString())
            assertEquals(Color.WHITE, first.currentTextColor)
            first.performClick()
            assertEquals(listOf("dismiss", album), events)
            events.clear()
            second.performClick()
            assertEquals(listOf("dismiss", camera), events)
            events.clear()
            val cancelButton = panel.getChildAt(1) as Button
            assertEquals(cancel, cancelButton.text.toString())
            cancelButton.performClick()
            assertEquals(listOf("dismiss"), events)
        }
    }
}
