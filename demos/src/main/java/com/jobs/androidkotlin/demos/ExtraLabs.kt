package com.jobs.androidkotlin.demos

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal object ExtraLabs {
    val IDS = setOf(
        "TaskCenterComponentDemoVC", "JobsMultiTimerTableDemoVC", "LuckyWheelDemoVC", "RedPacketRainDemoVC",
        "JobsLabelRotationDemoVC", "SphereDemoVC", "IrregularButtonDemoVC", "JobsDockingScrollDemoVC",
        "QRCodeDemoVC", "PDFDemoVC"
    )

    fun render(panel: DemoPanel, id: String) {
        when (id) {
            "TaskCenterComponentDemoVC" -> tasks(panel)
            "JobsMultiTimerTableDemoVC" -> timers(panel)
            "LuckyWheelDemoVC" -> wheel(panel)
            "RedPacketRainDemoVC" -> rain(panel)
            "JobsLabelRotationDemoVC" -> rotation(panel)
            "SphereDemoVC" -> sphere(panel)
            "IrregularButtonDemoVC" -> hitTest(panel)
            "JobsDockingScrollDemoVC" -> dock(panel)
            "QRCodeDemoVC" -> barcode(panel)
            "PDFDemoVC" -> document(panel)
            else -> error("Unknown extra demo $id")
        }
    }

    private fun tasks(panel: DemoPanel) {
        val handler = Handler(Looper.getMainLooper())
        val count = panel.text("心跳 0")
        var beats = 0
        var running = false
        val heartbeat = object : Runnable {
            override fun run() {
                if (!running) return
                count.text = "心跳 ${++beats}"
                handler.postDelayed(this, 1000)
            }
        }
        panel.pair("开始心跳" to {
            if (!running) {
                running = true
                handler.post(heartbeat)
            }
        }, "暂停心跳" to {
            running = false
            handler.removeCallbacks(heartbeat)
        })
        val events = panel.caption("等待任务")
        var remaining = 0
        val burst = object : Runnable {
            override fun run() {
                if (remaining <= 0) return
                events.text = "批次已执行 ${4 - remaining--}/3"
                if (remaining > 0) handler.postDelayed(this, 350)
            }
        }
        panel.pair("调度 3 次任务" to {
            handler.removeCallbacks(burst)
            remaining = 3
            events.text = "已调度"
            handler.postDelayed(burst, 350)
        }, "取消批次任务" to {
            remaining = 0
            handler.removeCallbacks(burst)
            events.text = "已取消"
        })
        panel.cleanup { handler.removeCallbacksAndMessages(null) }
    }

    private fun timers(panel: DemoPanel) {
        val handler = Handler(Looper.getMainLooper())
        var started = SystemClock.elapsedRealtime()
        panel.action("重置全部倒计时") { started = SystemClock.elapsedRealtime() }
        val cells = List(60) { panel.text("") }
        val pulse = object : Runnable {
            override fun run() {
                val elapsed = SystemClock.elapsedRealtime() - started
                cells.forEachIndexed { index, cell ->
                    val remaining = ((10 + index) * 1000L + 999 - elapsed).coerceAtLeast(0) / 1000
                    cell.text = String.format(Locale.ROOT, "第 %02d 项    %02d 秒", index + 1, remaining)
                }
                handler.postDelayed(this, 250)
            }
        }
        pulse.run()
        panel.cleanup { handler.removeCallbacks(pulse) }
    }

    private abstract class Graphic(protected val panel: DemoPanel, description: String) : View(panel.activity) {
        protected val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        protected val ui = panel.ui
        protected val palette = ui.colors

        init { contentDescription = description }

        protected fun label(canvas: Canvas, text: String, x: Float, y: Float, size: Number, color: Int) {
            brush.color = color
            brush.textAlign = Paint.Align.CENTER
            brush.textSize = ui.dp(size).toFloat()
            canvas.drawText(text, x, y, brush)
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    private fun display(panel: DemoPanel, view: View, height: Int) {
        view.layoutParams = panel.layoutParams(panel.ui.dp(height))
        panel.add(view)
    }

    private fun wheel(panel: DemoPanel) {
        val names = listOf("学习", "休息", "运动", "读书", "听歌", "继续")
        val colors = listOf(0xff2e5ea5, 0xff705198, 0xff954270, 0xffa7592b, 0xff336e52, 0xff265e76)
        val result = panel.text("点选扇区，或转动轮盘")
        var rotation = 0f
        var motion: ValueAnimator? = null
        fun showChoice() {
            val entry = Math.floorMod(floor((-90 - rotation) / 60f).toInt(), names.size)
            result.text = "当前结果  ${names[entry]}"
        }

        val scene = object : Graphic(panel, "可拖动六格轮盘") {
            private var initialRotation = 0f
            private var fingerAngle = 0f
            private var startX = 0f
            private var startY = 0f

            override fun onDraw(canvas: Canvas) {
                val r = min(width, height) * .43f
                val cx = width / 2f
                val cy = height / 2f
                val bounds = RectF(cx - r, cy - r, cx + r, cy + r)
                names.forEachIndexed { index, name ->
                    val start = rotation + index * 60
                    brush.color = colors[index].toInt()
                    canvas.drawArc(bounds, start, 60f, true, brush)
                    val center = Math.toRadians((start + 30).toDouble())
                    label(canvas, name, cx + cos(center).toFloat() * r * .64f,
                        cy + sin(center).toFloat() * r * .64f + ui.dp(4), 14, Color.WHITE)
                }
                brush.color = palette.text
                canvas.drawCircle(cx, cy - r - ui.dp(8), ui.dp(5).toFloat(), brush)
            }

            private fun direction(event: MotionEvent) =
                Math.toDegrees(atan2((event.y - height / 2f).toDouble(), (event.x - width / 2f).toDouble())).toFloat()

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        motion?.cancel()
                        parent.requestDisallowInterceptTouchEvent(true)
                        startX = event.x
                        startY = event.y
                        fingerAngle = direction(event)
                        initialRotation = rotation
                    }
                    MotionEvent.ACTION_MOVE -> rotation = initialRotation + direction(event) - fingerAngle
                    MotionEvent.ACTION_UP -> {
                        if (hypot(event.x - startX, event.y - startY) < ui.dp(6)) {
                            val picked = floor((direction(event) - rotation) / 60f)
                            rotation = -120 - picked * 60
                            performClick()
                        }
                        showChoice()
                    }
                }
                invalidate()
                return true
            }
        }
        display(panel, scene, 292)
        panel.pair("转动轮盘" to {
            motion?.cancel()
            motion = ValueAnimator.ofFloat(rotation, rotation + 1080 + Random.nextInt(360)).apply {
                duration = 3100
                interpolator = DecelerateInterpolator(1.8f)
                addUpdateListener {
                    rotation = it.animatedValue as Float
                    scene.invalidate()
                    showChoice()
                }
                start()
            }
        }, "停止" to {
            motion?.cancel()
            showChoice()
        })
        panel.cleanup { motion?.cancel() }
    }

    private data class Packet(val x: Float, val createdAt: Long)

    private fun rain(panel: DemoPanel) {
        val handler = Handler(Looper.getMainLooper())
        val packets = mutableListOf<Packet>()
        val score = panel.text("已接到 0 个")
        var caught = 0
        var producing = false
        var next = 0L
        val scene = object : Graphic(panel, "点取落下的红包") {
            private fun y(packet: Packet, now: Long) = (now - packet.createdAt) / 2450f * height

            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(palette.surface)
                val time = SystemClock.elapsedRealtime()
                for (packet in packets) {
                    val x = packet.x * width
                    val y = y(packet, time)
                    val size = ui.dp(17).toFloat()
                    brush.color = 0xffae2939.toInt()
                    canvas.drawRoundRect(x - size, y - size, x + size, y + size, size / 3, size / 3, brush)
                    label(canvas, "福", x, y + ui.dp(5), 15, Color.WHITE)
                }
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked != MotionEvent.ACTION_UP) return true
                val time = SystemClock.elapsedRealtime()
                val index = packets.indexOfLast {
                    hypot(event.x - it.x * width, event.y - y(it, time)) <= ui.dp(27)
                }
                if (index >= 0) {
                    packets.removeAt(index)
                    score.text = "已接到 ${++caught} 个"
                    performClick()
                }
                return true
            }
        }
        val animation = object : Runnable {
            override fun run() {
                val now = SystemClock.elapsedRealtime()
                if (producing && now >= next) {
                    packets.add(Packet(.12f + Random.nextFloat() * .76f, now))
                    next = now + 350
                }
                packets.removeAll { now - it.createdAt > 2600 }
                scene.invalidate()
                if (producing || packets.isNotEmpty()) handler.postDelayed(this, 24)
            }
        }
        display(panel, scene, 288)
        panel.pair("开始红包雨" to {
            if (!producing) {
                handler.removeCallbacks(animation)
                packets.clear()
                score.text = "已接到 0 个"
                caught = 0
                next = 0
                producing = true
                animation.run()
            }
        }, "停止生成" to { producing = false })
        panel.cleanup { handler.removeCallbacks(animation) }
    }

    private fun rotation(panel: DemoPanel) {
        val input = panel.field("输入文字", "Jobs")
        val preview = panel.ui.text("Jobs", 23).apply { gravity = Gravity.CENTER }
        display(panel, preview, 160)
        panel.pair(*listOf(0f, 90f, 180f, 270f).map { degree ->
            "${degree.toInt()}°" to {
                preview.text = input.text
                preview.animate().rotation(degree).setDuration(240).start()
            }
        }.toTypedArray())
        panel.cleanup { preview.animate().cancel() }
    }

    private data class Tag(val label: Int, val x: Float, val y: Float, val depth: Float)

    private fun sphere(panel: DemoPanel) {
        val selection = panel.text("拖动球面，点选标签")
        val scene = object : Graphic(panel, "可拖动的三维标签球") {
            private var tags = emptyList<Tag>()
            private var yaw = 0f
            private var pitch = 0f
            private var x = 0f
            private var y = 0f
            private var travel = 0f

            override fun onDraw(canvas: Canvas) {
                val radius = min(height, width) * .37f
                tags = List(20) { index ->
                    val longitude = PI * (3 - sqrt(5.0)) * index + yaw
                    val latitude = 1 - 2 * (index + .5) / 20
                    val ring = sqrt(1 - latitude * latitude)
                    val depth = ring * sin(longitude)
                    val vertical = latitude * cos(pitch) - depth * sin(pitch)
                    val z = depth * cos(pitch) + latitude * sin(pitch)
                    Tag(index + 1, width / 2f + (ring * cos(longitude)).toFloat() * radius,
                        height / 2f + vertical.toFloat() * radius, z.toFloat())
                }.sortedBy(Tag::depth)
                for (tag in tags) {
                    val front = tag.depth > -.1f
                    brush.color = if (front) palette.accent else palette.line
                    canvas.drawCircle(tag.x, tag.y, ui.dp(if (front) 17 else 12).toFloat(), brush)
                    label(canvas, tag.label.toString(), tag.x, tag.y + ui.dp(5),
                        if (front) 13 else 10, if (front) palette.onAccent else palette.muted)
                }
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        parent.requestDisallowInterceptTouchEvent(true)
                        x = event.x
                        y = event.y
                        travel = 0f
                    }
                    MotionEvent.ACTION_MOVE -> {
                        yaw += (event.x - x) / ui.dp(75)
                        pitch += (event.y - y) / ui.dp(75)
                        travel += abs(event.x - x) + abs(event.y - y)
                        x = event.x
                        y = event.y
                        invalidate()
                    }
                    MotionEvent.ACTION_UP -> if (travel <= ui.dp(8)) {
                        tags.lastOrNull { hypot(event.x - it.x, event.y - it.y) <= ui.dp(20) }?.let {
                            selection.text = "已选标签 ${it.label}"
                            performClick()
                        }
                    }
                }
                return true
            }
        }
        display(panel, scene, 288)
    }

    private fun hitTest(panel: DemoPanel) {
        val result = panel.text("点按图形或外侧空白")
        var hits = 0
        val scene = object : Graphic(panel, "菱形按钮") {
            private val outline = Path()
            private val hit = Region()

            override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
                outline.reset()
                outline.moveTo(w / 2f, h * .10f)
                outline.lineTo(w * .84f, h / 2f)
                outline.lineTo(w / 2f, h * .90f)
                outline.lineTo(w * .16f, h / 2f)
                outline.close()
                hit.setPath(outline, Region(0, 0, w, h))
            }

            override fun onDraw(canvas: Canvas) {
                brush.color = palette.accent
                canvas.drawPath(outline, brush)
                label(canvas, "点我", width / 2f, height / 2f + ui.dp(6), 18, palette.onAccent)
            }

            override fun performClick(): Boolean {
                result.text = "命中 ${++hits} 次"
                return super.performClick()
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    if (hit.contains(event.x.toInt(), event.y.toInt())) performClick()
                    else result.text = "未命中"
                }
                return true
            }
        }
        scene.isClickable = true
        scene.isFocusable = true
        display(panel, scene, 220)
    }

    private fun dock(panel: DemoPanel) {
        val ui = panel.ui
        val track = FrameLayout(panel.activity).apply { setBackgroundColor(ui.colors.surface) }
        val handle = ui.text("拖动吸附").apply {
            gravity = Gravity.CENTER
            setTextColor(ui.colors.onAccent)
            setBackgroundColor(ui.colors.accent)
        }
        track.addView(handle, FrameLayout.LayoutParams(-1, ui.dp(54)))
        var anchor = 0f
        var start = 0f
        fun bottom() = (track.height - handle.height).coerceAtLeast(0).toFloat()
        fun snap(target: Float) { handle.animate().translationY(target).setDuration(200).start() }
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    track.parent.requestDisallowInterceptTouchEvent(true)
                    handle.animate().cancel()
                    anchor = handle.translationY
                    start = event.rawY
                }
                MotionEvent.ACTION_MOVE -> handle.translationY = (anchor + event.rawY - start).coerceIn(0f, bottom())
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    snap(if (handle.translationY > bottom() / 2) bottom() else 0f)
                    handle.performClick()
                }
            }
            true
        }
        display(panel, track, 240)
        panel.pair("吸附顶部" to { snap(0f) }, "吸附底部" to { snap(bottom()) })
        panel.cleanup { handle.animate().cancel() }
    }

    private fun barcode(panel: DemoPanel) {
        addSymbol(panel, "https://jobs.dev/hello", BarcodeFormat.QR_CODE)
        addSymbol(panel, "https://www.google.com", BarcodeFormat.QR_CODE, withLogo = true)
        addSymbol(panel, "JOBS-2025-10-18", BarcodeFormat.CODE_128)
    }

    private fun addSymbol(panel: DemoPanel, value: String, format: BarcodeFormat, withLogo: Boolean = false) {
        val qr = format == BarcodeFormat.QR_CODE
        val bitmap = runCatching {
            val options = mutableMapOf<EncodeHintType, Any>(EncodeHintType.MARGIN to if (qr) 4 else 20)
            if (qr) options[EncodeHintType.ERROR_CORRECTION] = if (withLogo) ErrorCorrectionLevel.H else ErrorCorrectionLevel.M
            val bits = MultiFormatWriter().encode(value, format, if (qr) 360 else 520, if (qr) 360 else 164, options)
            val pixels = IntArray(bits.width * bits.height) {
                if (bits.get(it % bits.width, it / bits.width)) Color.BLACK else Color.WHITE
            }
            Bitmap.createBitmap(bits.width, bits.height, Bitmap.Config.ARGB_8888).also {
                it.setPixels(pixels, 0, bits.width, 0, 0, bits.width, bits.height)
                if (withLogo) {
                    val point = bits.width / 2f
                    val brush = Paint(Paint.ANTI_ALIAS_FLAG)
                    val canvas = Canvas(it)
                    brush.color = Color.WHITE
                    canvas.drawCircle(point, point, 32f, brush)
                    brush.color = 0xff1864bd.toInt()
                    canvas.drawCircle(point, point, 26f, brush)
                    brush.color = Color.WHITE
                    brush.textAlign = Paint.Align.CENTER
                    brush.textSize = 38f
                    canvas.drawText("J", point, point + 13f, brush)
                }
            }
        }.getOrElse {
            panel.caption("生成图码失败")
            return
        }
        val image = ImageView(panel.activity).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "复制 $value"
            setOnClickListener {
                val manager = panel.activity.getSystemService(ClipboardManager::class.java)
                manager?.setPrimaryClip(ClipData.newPlainText("Demo", value))
                Toast.makeText(panel.activity, "已复制", Toast.LENGTH_SHORT).show()
            }
        }
        display(panel, image, if (qr) 180 else 96)
        panel.caption(if (withLogo) "带中心标记的二维码" else if (qr) value else "Code128 条形码").gravity = Gravity.CENTER
    }

    private fun createPdf(panel: DemoPanel, file: File) {
        val document = PdfDocument()
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        try {
            for (index in 1..2) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(385, 520, index).create())
                brush.color = Color.BLACK
                brush.textSize = 23f
                page.canvas.drawText("Jobs Android PDF Demo", 32f, 66f, brush)
                brush.textSize = 16f
                page.canvas.drawText("Page $index of 2", 32f, 105f, brush)
                brush.color = 0xff246ab0.toInt()
                page.canvas.drawRect(32f, 138f, 320f, 148f, brush)
                document.finishPage(page)
            }
            file.outputStream().use(document::writeTo)
        } finally {
            document.close()
        }
    }

    private fun document(panel: DemoPanel) {
        val state = panel.caption("点击加载本地 PDF")
        val preview = ImageView(panel.activity).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "PDF 预览"
        }
        var reader: PdfRenderer? = null
        var page = 0
        fun update() {
            val book = reader ?: return
            book.openPage(page).use { image ->
                val drawing = Bitmap.createBitmap(image.width * 2, image.height * 2, Bitmap.Config.ARGB_8888)
                drawing.eraseColor(Color.WHITE)
                image.render(drawing, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                preview.setImageBitmap(drawing)
            }
            state.text = "第 ${page + 1} 页 / ${book.pageCount}"
        }
        panel.action("点我加载 PDF") {
            if (reader == null) {
                val file = File.createTempFile("jobs-demo-", ".pdf", panel.activity.cacheDir)
                try {
                    createPdf(panel, file)
                    val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    reader = try {
                        PdfRenderer(descriptor)
                    } catch (error: Exception) {
                        descriptor.close()
                        throw error
                    }
                    display(panel, preview, 340)
                } catch (_: Exception) {
                    state.text = "无法打开 PDF"
                } finally {
                    file.delete()
                }
            }
            update()
        }
        panel.pair("上一页" to {
            if (reader != null && page > 0) {
                page--
                update()
            }
        }, "下一页" to {
            if (page + 1 < (reader?.pageCount ?: 0)) {
                page++
                update()
            }
        })
        panel.cleanup { reader?.close() }
    }
}
