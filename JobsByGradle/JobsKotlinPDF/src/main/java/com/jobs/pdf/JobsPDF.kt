package com.jobs.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

/** Drawing uses one-based numbers, reading uses zero-based indices. */
class JobsPDF private constructor(private val renderer: PdfRenderer) : AutoCloseable {
    companion object {
        fun open(file: File): JobsPDF {
            val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return try {
                JobsPDF(PdfRenderer(fd))
            } catch (error: Exception) {
                fd.close()
                throw error
            }
        }

        fun create(cache: File, width: Int, height: Int, pages: Int, draw: (Canvas, Int) -> Unit): JobsPDF {
            require(width > 0 && height > 0 && pages > 0) { "Invalid page geometry" }
            val file = File.createTempFile("jobs-", ".pdf", cache)
            try {
                val book = PdfDocument()
                try {
                    for (number in 1..pages) {
                        val page = book.startPage(PdfDocument.PageInfo.Builder(width, height, number).create())
                        try {
                            draw(page.canvas, number)
                        } finally {
                            book.finishPage(page)
                        }
                    }
                    file.outputStream().use(book::writeTo)
                } finally {
                    book.close()
                }
                return open(file)
            } finally {
                // The renderer keeps the descriptor after the private scratch file is unlinked.
                file.delete()
            }
        }
    }

    val pageCount: Int get() = renderer.pageCount

    fun render(index: Int, scale: Int = 2): Bitmap {
        require(index in 0 until pageCount && scale > 0) { "Invalid page or scale" }
        return renderer.openPage(index).use { page ->
            val width = Math.multiplyExact(page.width, scale)
            val height = Math.multiplyExact(page.height, scale)
            require(width.toLong() * height <= 16_000_000) { "Page too large" }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

    override fun close() = renderer.close()
}
