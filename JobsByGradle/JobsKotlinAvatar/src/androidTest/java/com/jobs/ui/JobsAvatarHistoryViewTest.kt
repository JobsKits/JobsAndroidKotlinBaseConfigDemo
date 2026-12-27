package com.jobs.ui

import android.content.Context
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class JobsAvatarHistoryViewTest {
    private fun onMain(test: (Context) -> Unit) {
        val runner = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask {
            test(ContextThemeWrapper(runner.targetContext, android.R.style.Theme_Material_Light_NoActionBar))
        }
        runner.runOnMainSync(task)
        task.get()
    }

    private val style = JobsUiStyle(Color.WHITE, Color.BLACK, Color.GRAY, Color.LTGRAY, Color.BLUE, Color.WHITE, Color.RED) { it }
    private val first = JobsAvatarHistoryView.Media(Uri.EMPTY, false, 0)
    private val second = JobsAvatarHistoryView.Media(Uri.parse("content://example/photo"), false, 0)

    @Test
    fun suppressesAutoPagingForSingleItemVideoAndOptOut() = onMain { context ->
        val view = JobsAvatarHistoryView(context, style)
        assertFalse(view.isExpanded())
        view.setMedia(listOf(first))
        assertFalse(view.isAutoPagingAllowed())
        view.setMedia(listOf(first, second))
        assertTrue(view.isAutoPagingAllowed())
        view.setMedia(listOf(first, second.copy(video = true)))
        assertFalse(view.isAutoPagingAllowed())
        view.setAutoPagingEnabled(false)
        view.setMedia(listOf(first, second))
        assertFalse(view.isAutoPagingAllowed())
        view.setAutoPagingEnabled(true)
        assertTrue(view.isAutoPagingAllowed())
    }

    @Test
    fun keepsCurrentPhotoAcrossReorderAndPrependsCameraImage() = onMain { context ->
        val view = JobsAvatarHistoryView(context, style)
        val page = view.getChildAt(1) as TextView
        assertEquals(style.text("暂无头像"), page.text.toString())
        view.setMedia(listOf(first, second))
        view.setMedia(listOf(second, first))
        assertEquals("2 / 2", page.text.toString())
        view.addPhoto(JobsAvatarHistoryView.Media.photo(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)))
        assertEquals("1 / 3", page.text.toString())
        view.setMedia(emptyList())
        assertEquals(style.text("暂无头像"), page.text.toString())
        view.setActive(false)
    }
}
