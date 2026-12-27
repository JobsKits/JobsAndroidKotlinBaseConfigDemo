package com.jobs.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JobsPDFContractTest {
    @Test
    fun rendersBothPagesRejectsInvalidIndex() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        JobsPDF.create(context.cacheDir, 80, 100, 2) { canvas, n ->
            canvas.drawColor(if (n == 1) android.graphics.Color.RED else android.graphics.Color.BLUE)
        }.use { book ->
            assertEquals(2, book.pageCount)
            assertEquals(160, book.render(0).width)
            assertEquals(android.graphics.Color.BLUE, book.render(1, 1).getPixel(20, 20))
            assertThrows(IllegalArgumentException::class.java) { book.render(2) }
        }
    }
}
