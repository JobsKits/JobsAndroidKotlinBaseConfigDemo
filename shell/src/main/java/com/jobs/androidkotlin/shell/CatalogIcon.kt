package com.jobs.androidkotlin.shell

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.widget.ImageView

/** 目录使用同一份符号名清单，常用符号由原生画布绘制。 */
class CatalogIcon(context: Context, private val symbol: String, color: Int) : ImageView(context) {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = 1.55f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        val resource = when {
            symbol.startsWith("person") -> android.R.drawable.ic_menu_myplaces
            "text" in symbol || "doc" in symbol -> android.R.drawable.ic_menu_agenda
            "photo" in symbol || "camera" in symbol -> android.R.drawable.ic_menu_camera
            "clock" in symbol || "timer" in symbol -> android.R.drawable.ic_lock_idle_alarm
            "network" in symbol || "antenna" in symbol -> android.R.drawable.ic_menu_share
            "arrow" in symbol -> android.R.drawable.ic_menu_rotate
            "location" in symbol || "map" in symbol -> android.R.drawable.ic_menu_mylocation
            "play" in symbol || "video" in symbol -> android.R.drawable.ic_media_play
            "paint" in symbol || "pencil" in symbol -> android.R.drawable.ic_menu_edit
            "folder" in symbol || "rectangle" in symbol -> android.R.drawable.ic_menu_sort_by_size
            "magnifyingglass" in symbol -> android.R.drawable.ic_menu_search
            else -> android.R.drawable.ic_menu_view
        }
        setImageResource(resource)
        setColorFilter(color)
        scaleType = ScaleType.FIT_CENTER
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.scale(width / 24f, height / 24f)
        when (symbol) {
            "iphone" -> {
                canvas.drawRoundRect(6f, 2f, 18f, 22f, 2.5f, 2.5f, stroke)
                canvas.drawLine(10f, 19f, 14f, 19f, stroke)
            }
            "person.2" -> {
                canvas.drawCircle(9f, 7f, 3f, stroke)
                canvas.drawCircle(17f, 8f, 2.5f, stroke)
                canvas.drawArc(2f, 12f, 16f, 24f, 180f, 180f, false, stroke)
                canvas.drawArc(13f, 13f, 23f, 23f, 235f, 125f, false, stroke)
            }
            "square.grid.2x2" -> {
                canvas.drawRoundRect(3f, 3f, 10f, 10f, 1.4f, 1.4f, stroke)
                canvas.drawRoundRect(14f, 3f, 21f, 10f, 1.4f, 1.4f, stroke)
                canvas.drawRoundRect(3f, 14f, 10f, 21f, 1.4f, 1.4f, stroke)
                canvas.drawRoundRect(14f, 14f, 21f, 21f, 1.4f, 1.4f, stroke)
            }
            "lock.shield" -> {
                path.reset()
                path.moveTo(12f, 2f)
                path.lineTo(20f, 5f)
                path.cubicTo(20f, 13f, 18f, 18f, 12f, 22f)
                path.cubicTo(6f, 18f, 4f, 13f, 4f, 5f)
                path.close()
                canvas.drawPath(path, stroke)
                canvas.drawRoundRect(9f, 10f, 15f, 16f, 1f, 1f, stroke)
                canvas.drawArc(10f, 6f, 14f, 11f, 180f, 180f, false, stroke)
            }
            "safari" -> {
                canvas.drawCircle(12f, 12f, 9f, stroke)
                path.reset()
                path.moveTo(7f, 17f)
                path.lineTo(10f, 10f)
                path.lineTo(17f, 7f)
                path.lineTo(14f, 14f)
                path.close()
                canvas.drawPath(path, stroke)
            }
            else -> {
                if (symbol.startsWith("cylinder") || symbol == "externaldrive" || symbol == "shippingbox") {
                    canvas.drawOval(4f, 3f, 20f, 10f, stroke)
                    canvas.drawLine(4f, 6.5f, 4f, 17f, stroke)
                    canvas.drawLine(20f, 6.5f, 20f, 17f, stroke)
                    canvas.drawArc(4f, 10f, 20f, 17f, 0f, 180f, false, stroke)
                    canvas.drawArc(4f, 13f, 20f, 21f, 0f, 180f, false, stroke)
                } else {
                    canvas.restore()
                    super.onDraw(canvas)
                    return
                }
            }
        }
        canvas.restore()
    }
}
