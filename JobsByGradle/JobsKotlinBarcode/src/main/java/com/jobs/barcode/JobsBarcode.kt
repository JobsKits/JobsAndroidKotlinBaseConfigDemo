package com.jobs.barcode

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object JobsBarcode {
    enum class Format { QR, QR_MARKED, CODE_128 }

    /** 生成可直接显示的位图，空内容或无法编码时抛出 IllegalArgumentException。 */
    fun render(value: String, format: Format): Bitmap {
        val image = encode(value, format)
        return Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).also {
            it.setPixels(image.colors, 0, image.width, 0, 0, image.width, image.height)
            if (format == Format.QR_MARKED) drawMark(it)
        }
    }

    internal class Pixels(val width: Int, val height: Int, val colors: IntArray)

    internal fun encode(value: String, format: Format): Pixels {
        require(value.isNotEmpty()) { "Empty barcode content" }
        val qr = format != Format.CODE_128
        val hints = mutableMapOf<EncodeHintType, Any>(EncodeHintType.MARGIN to if (qr) 4 else 20)
        if (qr) {
            hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
            hints[EncodeHintType.ERROR_CORRECTION] =
                if (format == Format.QR_MARKED) ErrorCorrectionLevel.H else ErrorCorrectionLevel.M
        }
        val bits = try {
            MultiFormatWriter().encode(
                value, if (qr) BarcodeFormat.QR_CODE else BarcodeFormat.CODE_128,
                if (qr) 360 else 520, if (qr) 360 else 164, hints
            )
        } catch (error: WriterException) {
            throw IllegalArgumentException("Cannot encode $format", error)
        }
        val colors = IntArray(bits.width * bits.height) {
            if (bits.get(it % bits.width, it / bits.width)) 0xff000000.toInt() else 0xffffffff.toInt()
        }
        return Pixels(bits.width, bits.height, colors)
    }

    private fun drawMark(bitmap: Bitmap) {
        val center = bitmap.width / 2f
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        val canvas = Canvas(bitmap)
        brush.color = Color.WHITE
        canvas.drawCircle(center, center, 32f, brush)
        brush.color = 0xff1864bd.toInt()
        canvas.drawCircle(center, center, 26f, brush)
        brush.color = Color.WHITE
        brush.textAlign = Paint.Align.CENTER
        brush.textSize = 38f
        canvas.drawText("J", center, center + 13f, brush)
    }
}
