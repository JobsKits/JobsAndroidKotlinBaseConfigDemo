package com.jobs.barcode

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.jobs.barcode.JobsBarcode.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JobsBarcodeTest {
    @Test fun qrRoundTripsUtf8() {
        roundTrip("Jobs · 二维码", Format.QR)
    }

    @Test fun markedQrToleratesCoveredCenter() {
        roundTrip("https://www.google.com", Format.QR_MARKED)
    }

    @Test fun code128RoundTrips() {
        roundTrip("JOBS-2025-10-18", Format.CODE_128)
    }

    @Test fun rejectsInvalidValues() {
        assertThrows(IllegalArgumentException::class.java) { JobsBarcode.encode("", Format.QR) }
        assertThrows(IllegalArgumentException::class.java) { JobsBarcode.encode("中文", Format.CODE_128) }
    }

    private fun roundTrip(text: String, format: Format) {
        val image = JobsBarcode.encode(text, format)
        assertEquals(if (format == Format.CODE_128) 520 else 360, image.width)
        assertEquals(if (format == Format.CODE_128) 164 else 360, image.height)
        if (format == Format.QR_MARKED) {
            // 在 JVM 测试中用实心遮罩覆盖中心标识区域，避开对 Android Canvas 的依赖。
            for (y in -32..32) {
                for (x in -32..32) {
                    if (x * x + y * y <= 32 * 32) {
                        image.colors[(180 + y) * image.width + 180 + x] = 0xffffffff.toInt()
                    }
                }
            }
        }
        val source = RGBLuminanceSource(image.width, image.height, image.colors)
        val binary = BinaryBitmap(HybridBinarizer(source))
        assertEquals(text, MultiFormatReader().decode(binary).text)
    }
}
