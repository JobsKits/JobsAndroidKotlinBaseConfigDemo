package com.jobs.mediagrid

import android.app.Activity
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 测试宿主只进入测试 APK，不需要相机或相册权限。 */
class MediaGridTestActivity : Activity()

@RunWith(AndroidJUnit4::class)
class JobsMediaGridContractTest {
    private fun JobsMediaGrid.tile(index: Int): View =
        (getChildAt(index / 3) as ViewGroup).getChildAt(index % 3)

    @Test
    fun capsAtNineUniqueItemsAndMovesAddButtonAfterDeletion() {
        ActivityScenario.launch(MediaGridTestActivity::class.java).use { scenario ->
            scenario.onActivity { host ->
                val grid = JobsMediaGrid(host)
                host.setContentView(grid)
                val items = (1..10).map { JobsMediaItem(it.toString(), "媒体 $it") }
                val results = mutableListOf<List<String>>()
                var additions = 0
                grid.bind(
                    listOf(items.first()) + items, true,
                    addAction = { additions++ },
                    change = { list -> results.add(list.map { it.id }) }
                )
                assertEquals(3, grid.childCount)
                assertEquals("媒体 2", grid.tile(1).contentDescription)
                assertEquals("媒体 9", grid.tile(8).contentDescription)
                grid.applyDrop("1", "2")
                grid.applyDrop("1", null)
                assertEquals(listOf("2", "1", "3", "4", "5", "6", "7", "8", "9"), results.first())
                assertEquals(listOf("2", "3", "4", "5", "6", "7", "8", "9"), results.last())
                val add = (grid.tile(8) as ViewGroup).getChildAt(0)
                assertEquals("添加媒体", add.contentDescription)
                assertTrue(add.performClick())
                assertEquals(1, additions)
                grid.bind(items, false, change = { results.clear() })
                grid.applyDrop("1", null)
                assertEquals(2, results.size)
            }
        }
    }

    @Test
    fun detachingReadOnlyGridCancelsPreviewAndRejectsLateResult() {
        ActivityScenario.launch(MediaGridTestActivity::class.java).use { scenario ->
            var cancellations = 0
            var resolve: ((Uri?) -> Unit)? = null
            scenario.onActivity { host ->
                val grid = JobsMediaGrid(host)
                host.setContentView(grid)
                grid.bind(listOf(JobsMediaItem("remote", "封面")), false, resolver = { item, done ->
                    assertEquals("remote", item.id)
                    resolve = done
                    { cancellations++ }
                })
                assertTrue(grid.tile(0).performLongClick())
                host.setContentView(View(host))
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertEquals(1, cancellations)
            checkNotNull(resolve).invoke(null)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertEquals(1, cancellations)
        }
    }

    @Test
    fun emptySlotsDoNotStretchTheLastRow() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val grid = JobsMediaGrid(context)
            grid.bind(listOf(JobsMediaItem("photo", "Photo")), false)
            grid.measure(
                View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST)
            )
            assertTrue(grid.tile(0).measuredHeight > 0)
            assertTrue(grid.measuredHeight <= grid.tile(0).measuredHeight + 1)
        }
    }
}
