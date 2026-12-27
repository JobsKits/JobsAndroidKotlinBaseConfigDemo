package com.jobs.ui

import android.content.Context
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.View
import kotlin.math.roundToInt
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class JobsUiStyleTest {
    private fun onMain(test: (Context) -> Unit) {
        val runner = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask {
            test(ContextThemeWrapper(runner.targetContext, android.R.style.Theme_Material_Light_NoActionBar))
        }
        runner.runOnMainSync(task)
        task.get()
    }

    @Test
    fun convertsUnitsAndKeepsPaletteLocalToEachHost() = onMain { context ->
        val key = "登录"
        val day = JobsUiStyle(Color.WHITE, Color.BLACK, Color.GRAY, Color.LTGRAY, Color.BLUE, Color.WHITE, Color.RED) { it }
        val night = JobsUiStyle(Color.BLACK, Color.WHITE, Color.LTGRAY, Color.DKGRAY, Color.CYAN, Color.BLACK, Color.RED) {
            if (it == key) "Sign in" else it
        }
        assertEquals(key, day.text(key))
        assertEquals("Sign in", night.text(key))
        val lightCard = day.background(context, day.surface, day.border, 14)
        val darkCard = night.background(context, night.surface, night.border, 14)
        assertEquals(Color.WHITE, lightCard.color?.defaultColor)
        assertEquals(Color.BLACK, darkCard.color?.defaultColor)
        assertEquals((14 * context.resources.displayMetrics.density).roundToInt().toFloat(), lightCard.cornerRadius, 0f)
    }

    @Test
    fun feedbackCanDetachAndReattachWithoutPlayingAudio() = onMain { context ->
        val view = View(context)
        val feedback = JobsFeedback()
        repeat(2) {
            feedback.attach(view)
            feedback.detach()
            feedback.detach()
        }
        context.resources.openRawResource(R.raw.jobs_feedback_whoosh).use { assertTrue(it.read() >= 0) }
    }
}
