package com.jobs.ui

import android.content.Context
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.ProgressBar
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class JobsEdgeRefreshLayoutTest {
    private fun onMain(test: (Context) -> Unit) {
        val runner = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask {
            test(ContextThemeWrapper(runner.targetContext, android.R.style.Theme_Material_Light_NoActionBar))
        }
        runner.runOnMainSync(task)
        task.get()
    }

    private val style = JobsUiStyle(Color.WHITE, Color.BLACK, Color.GRAY, Color.LTGRAY, Color.BLUE, Color.WHITE, Color.RED) { it }

    @Test
    fun suppressesDuplicateLoadingAndSwitchesIndicatorsInPlace() = onMain { context ->
        val events = mutableListOf<Boolean>()
        val layout = JobsEdgeRefreshLayout(View(context), style, false) { events += it }
        layout.refresh(true)
        layout.refresh(false)
        assertEquals(listOf(true), events)
        assertTrue(layout.refreshing)
        assertTrue(layout.getChildAt(1) is ProgressBar)
        layout.indicatorStyle = JobsEdgeRefreshLayout.IndicatorStyle.DOUBLE_DOT
        assertEquals(2, layout.childCount)
        assertFalse(layout.getChildAt(1) is ProgressBar)
        layout.finishRefresh()
        assertFalse(layout.refreshing)
        assertEquals(1, layout.childCount)
        layout.refresh(false)
        assertEquals(listOf(true, false), events)
        layout.finishRefresh()
    }

    @Test
    fun handlesBothEdgesAndDiscardsShortCancelledAndOffAxisGestures() = onMain { context ->
        for (horizontal in listOf(true, false)) {
            val events = mutableListOf<Boolean>()
            val layout = JobsEdgeRefreshLayout(View(context), style, horizontal) { events += it }
            fun drag(distance: Int, cross: Int, end: Int) {
                val start = SystemClock.uptimeMillis()
                val dx = JobsUiStyle.dp(context, if (horizontal) distance else cross).toFloat()
                val dy = JobsUiStyle.dp(context, if (horizontal) cross else distance).toFloat()
                for (action in listOf(MotionEvent.ACTION_DOWN, end)) {
                    val atStart = action == MotionEvent.ACTION_DOWN
                    val event = MotionEvent.obtain(start, start, action, if (atStart) 0f else dx, if (atStart) 0f else dy, 0)
                    layout.dispatchTouchEvent(event)
                    event.recycle()
                }
                layout.finishRefresh()
            }
            drag(20, 0, MotionEvent.ACTION_UP)
            drag(80, 100, MotionEvent.ACTION_UP)
            drag(80, 0, MotionEvent.ACTION_CANCEL)
            assertTrue(events.isEmpty())
            drag(80, 0, MotionEvent.ACTION_UP)
            drag(-80, 0, MotionEvent.ACTION_UP)
            assertEquals(listOf(true, false), events)
        }
    }
}
