package com.jobs.androidkotlin.demos

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.SeekBar
import com.jobs.ui.JobsRefreshDemoView
import com.jobs.ui.JobsUiStyle

internal object InteractionLabs {
    val IDS = setOf("JobsSwiftRefresherDemoVC", "FTDashboadDemoVC")

    fun render(panel: DemoPanel, id: String) {
        if (id == "FTDashboadDemoVC") gauge(panel) else refresh(panel)
    }

    private fun refresh(panel: DemoPanel) {
        val colors = panel.ui.colors
        val style = JobsUiStyle(colors.surface, colors.text, colors.muted, colors.line,
            colors.accent, colors.onAccent, colors.danger, panel::localize)
        panel.add(JobsRefreshDemoView(panel.activity, style))
    }

    private fun gauge(panel: DemoPanel) {
        val tint = panel.ui.colors
        val caption = panel.text("0%").apply { textSize = 32f; gravity = android.view.Gravity.CENTER }
        var progress = 0
        val dial = object : View(panel.activity) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = panel.ui.dp(13).toFloat()
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val radius = minOf(width.toFloat() * .39f, height.toFloat() * .43f)
                val centerX = width / 2f
                val centerY = height / 2f
                paint.color = tint.line
                canvas.drawArc(centerX - radius, centerY - radius, centerX + radius, centerY + radius, 144f, 252f, false, paint)
                paint.color = tint.accent
                if (progress > 0) canvas.drawArc(centerX - radius, centerY - radius, centerX + radius, centerY + radius, 144f, 252f * progress / 100f, false, paint)
            }
        }.apply { layoutParams = panel.layoutParams(panel.ui.dp(190)) }
        panel.add(dial)
        var running: ValueAnimator? = null
        val range = SeekBar(panel.activity).apply { max = 100 }
        range.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                if (fromUser) running?.cancel()
                progress = value
                caption.text = "$value%"
                dial.invalidate()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        panel.add(range)
        panel.pair("播放进度动画" to {
            running?.cancel()
            running = ValueAnimator.ofInt(0, 100).apply { duration = 1900; addUpdateListener { range.progress = it.animatedValue as Int }; start() }
        }, "归零" to { running?.cancel(); range.progress = 0 })
        panel.cleanup { running?.cancel() }
    }
}
