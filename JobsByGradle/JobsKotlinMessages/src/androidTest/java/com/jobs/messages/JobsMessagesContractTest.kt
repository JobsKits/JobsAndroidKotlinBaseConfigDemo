package com.jobs.messages

import android.app.Activity
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 测试宿主只进入测试 APK，所有消息均为内存样本。 */
class MessagesTestActivity : Activity()

@RunWith(AndroidJUnit4::class)
class JobsMessagesContractTest {
    private val palette = JobsMessagesDialog.Palette(
        Color.WHITE, Color.WHITE, Color.BLACK, Color.DKGRAY, Color.GRAY, Color.BLUE
    )

    @Test
    fun customRowsFollowPinOrderAndDismissalDoesNotConfirmDelete() {
        ActivityScenario.launch(MessagesTestActivity::class.java).use { scenario ->
            scenario.onActivity { host ->
                val order = mutableListOf<String>()
                var tapped: JobsMessageItem? = null
                var deletions = 0
                lateinit var customRow: View
                val factory = JobsMessageItem.RowFactory { context, message ->
                    order += message.id
                    TextView(context).also {
                        it.text = message.title
                        if (message.id == "a") customRow = it
                    }
                }
                val first = JobsMessageItem("a", "A").byRow(factory).onTap { tapped = it }
                val pinned = JobsMessageItem("b", "B").byRow(factory).byPinned(true)
                val dialog = JobsMessagesDialog(host, palette, { it }, listOf(first, pinned))
                    .byLongPressEnabled(false)
                    .onDelete { deletions += it.size }
                try {
                    dialog.show()
                    assertEquals(listOf("b", "a"), order)
                    val row = customRow.parent as View
                    assertFalse(row.isLongClickable)
                    assertTrue(row.performClick())
                    assertSame(first, tapped)
                    dialog.requestDelete(first)
                    assertEquals(0, deletions)
                } finally {
                    dialog.dismiss()
                }
                assertEquals(0, deletions)
            }
        }
    }

    @Test
    fun swipeRevealsActionsAndCancelRestoresOpenTray() {
        ActivityScenario.launch(MessagesTestActivity::class.java).use { scenario ->
            scenario.onActivity { host ->
                val content = Button(host)
                val tray = HorizontalScrollView(host)
                val row = MessageSwipeRow(host, content, tray, 160)
                host.setContentView(row)
                val width = View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY)
                val height = View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY)
                row.measure(width, height)
                row.layout(0, 0, 400, 120)
                fun send(action: Int, x: Float) {
                    val event = MotionEvent.obtain(0L, 1L, action, x, 50f, 0)
                    try {
                        if (action == MotionEvent.ACTION_DOWN) row.onInterceptTouchEvent(event)
                        else assertTrue(row.onTouchEvent(event))
                    } finally {
                        event.recycle()
                    }
                }
                send(MotionEvent.ACTION_DOWN, 300f)
                send(MotionEvent.ACTION_MOVE, 100f)
                send(MotionEvent.ACTION_UP, 100f)
                assertEquals(View.VISIBLE, tray.visibility)
                assertEquals(-160f, content.translationX, 0f)
                send(MotionEvent.ACTION_DOWN, 100f)
                send(MotionEvent.ACTION_MOVE, 300f)
                send(MotionEvent.ACTION_CANCEL, 300f)
                assertEquals(-160f, content.translationX, 0f)
                row.closeTray()
                assertEquals(View.INVISIBLE, tray.visibility)
                assertEquals(0f, content.translationX, 0f)
            }
        }
    }

    @Test
    fun swipeActionsUseSnapshotAndInvokeConfiguredHandler() {
        val message = JobsMessageItem("fixed", "通知")
        val clear = JobsMessageAction("读过").onTap { it.bySummary("已读") }
        val actions = mutableListOf(clear)
        message.bySwipeActions(actions)
        actions.clear()
        checkNotNull(message.swipeActions?.single()?.callback).invoke(message)
        assertEquals("已读", message.summary)
        message.bySwipeActions(emptyList())
        assertTrue(checkNotNull(message.swipeActions).isEmpty())
    }
}
