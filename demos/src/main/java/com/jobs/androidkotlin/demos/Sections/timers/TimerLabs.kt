package com.jobs.androidkotlin.demos

import android.animation.ObjectAnimator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.animation.LinearInterpolator
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object TimerLabs {
    val IDS = setOf("TimerDemoVC", "JobsWorkerDemoVC", "JobsTimerMgrDemoVC", "JobsCountdownDemoVC", "ClockDemoVC",
        "JobsImageRotationDemoVC", "AnimatedButtonNumberDemoVC", "AnimationEffectLabelDemoVC", "JobsMarqueeDemoVC",
        "JobsCountdownLayerDemoVC", "JobsSysProgressDemoVC", "JobsProgressDemoVC")

    fun render(panel: DemoPanel, id: String) {
        when (id) {
            "TimerDemoVC" -> {
                panel.title("秒表")
                stopwatch(panel)
                panel.title("倒计时")
                countdown(panel, 10)
            }
            "JobsTimerMgrDemoVC" -> manager(panel)
            "JobsCountdownDemoVC" -> countdown(panel, 7)
            "JobsCountdownLayerDemoVC" -> countdown(panel, 10)
            "JobsWorkerDemoVC" -> rateLimit(panel)
            "ClockDemoVC" -> clock(panel)
            "JobsImageRotationDemoVC" -> rotation(panel)
            "AnimatedButtonNumberDemoVC", "AnimationEffectLabelDemoVC" -> animationNumber(panel, id == "AnimatedButtonNumberDemoVC")
            "JobsMarqueeDemoVC" -> marquee(panel)
            "JobsSysProgressDemoVC", "JobsProgressDemoVC" -> progress(panel, id == "JobsProgressDemoVC")
        }
    }
    private fun tick(panel: DemoPanel, interval: Long, action: () -> Unit) {
        val handler = Handler(Looper.getMainLooper())
        val recurring = object : Runnable {
            override fun run() { if (panel.active) { action(); handler.postDelayed(this, interval) } }
        }
        handler.post(recurring)
        panel.cleanup { handler.removeCallbacks(recurring) }
    }
    private fun counter(panel: DemoPanel) = panel.text("00:00.00").apply {
        textSize = 44f
        gravity = Gravity.CENTER
        fontFeatureSettings = "tnum"
    }
    private fun stopwatch(panel: DemoPanel) {
        val display = counter(panel)
        val laps = panel.ui.vertical()
        var accumulated = 0L
        var start = 0L
        var number = 0
        fun elapsed() = accumulated + if (start == 0L) 0 else SystemClock.elapsedRealtime() - start
        fun update() {
            val value = elapsed()
            display.text = String.format(Locale.ROOT, "%02d:%02d.%02d", value / 60_000, value / 1000 % 60, value / 10 % 100)
        }
        panel.pair("开始" to { if (start == 0L) start = SystemClock.elapsedRealtime() }, "暂停" to {
            if (start != 0L) { accumulated = elapsed(); start = 0 }
            update()
        })
        panel.pair("计次" to { if (start != 0L) { update(); laps.addView(panel.ui.text("${++number}. ${display.text}"), 0) } },
            "重置" to { start = 0; accumulated = 0; number = 0; laps.removeAllViews(); update() })
        panel.add(laps)
        tick(panel, 32) { if (start != 0L) update() }
    }
    private fun countdown(panel: DemoPanel, initial: Int) {
        val field = panel.field("秒", initial.toString()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(4))
        }
        val display = counter(panel)
        val bar = ProgressBar(panel.activity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        panel.add(bar)
        var duration = initial * 1000L
        var remaining = duration
        var deadline = 0L
        var paused = false
        var startButton: android.widget.Button? = null
        fun update() {
            if (deadline != 0L) {
                remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
                if (remaining == 0L) deadline = 0
            }
            val seconds = (remaining + 999) / 1000
            display.text = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
            bar.progress = (1000 * remaining / duration).toInt()
            startButton?.isEnabled = deadline == 0L
        }
        val actions = panel.pair("开始" to start@{
            if (deadline != 0L) return@start
            if (!paused) {
                val seconds = field.text.toString().toIntOrNull()?.takeIf { it in 1..3600 }
                if (seconds == null) { field.error = panel.localize("请输入 1–3600 秒"); return@start }
                duration = seconds * 1000L
                remaining = duration
            }
            deadline = SystemClock.elapsedRealtime() + remaining
            paused = false
            update()
        }, "暂停" to {
            if (deadline != 0L) { update(); deadline = 0; paused = remaining > 0; update() }
        }, "重置" to {
            deadline = 0
            paused = false
            duration = (field.text.toString().toIntOrNull()?.coerceIn(1, 3600) ?: initial) * 1000L
            remaining = duration
            update()
        })
        startButton = actions.getChildAt(0) as? android.widget.Button
        tick(panel, 50) { if (deadline != 0L) update() }
        update()
    }
    private fun manager(panel: DemoPanel) {
        val handler = Handler(Looper.getMainLooper())
        val values = longArrayOf(0, 0)
        val running = booleanArrayOf(false, false)
        val next = longArrayOf(0, 0)
        val intervals = longArrayOf(1000, 2000)
        val labels = List(2) { panel.text("${('A' + it)} · 0") }
        val shot = panel.caption("单次任务：待启动")
        val once = Runnable { shot.text = panel.localize("单次任务：已执行") }
        fun show(i: Int) { labels[i].text = "${'A' + i} · ${values[i]} · ${panel.localize(if (running[i]) "运行" else "暂停")}" }
        fun change(i: Int, active: Boolean) {
            running[i] = active
            next[i] = SystemClock.elapsedRealtime() + intervals[i]
            show(i)
        }
        for (i in 0..1) panel.pair("启动 ${'A' + i}" to { change(i, true) }, "暂停 ${'A' + i}" to { change(i, false) })
        panel.pair("全部暂停" to { for (i in 0..1) change(i, false) }, "全部恢复" to { for (i in 0..1) change(i, true) })
        panel.pair("单次任务" to {
            handler.removeCallbacks(once)
            shot.text = panel.localize("单次任务：等待 2 秒")
            handler.postDelayed(once, 2000)
        }, "取消" to { handler.removeCallbacks(once); shot.text = panel.localize("单次任务：已取消") })
        panel.cleanup { handler.removeCallbacksAndMessages(null) }
        tick(panel, 100) {
            val now = SystemClock.elapsedRealtime()
            for (i in 0..1) if (running[i] && now >= next[i]) {
                values[i] += 1
                next[i] = now + intervals[i]
                show(i)
            }
        }
    }
    private fun rateLimit(panel: DemoPanel) {
        val handler = Handler(Looper.getMainLooper())
        var lastClick = -1000L
        var clicks = 0
        var passed = 0
        val throttle = panel.text("节流 0 / 0")
        panel.action("节流") {
            clicks += 1
            val now = SystemClock.elapsedRealtime()
            if (now - lastClick >= 800) { passed += 1; lastClick = now }
            throttle.text = "${panel.localize("节流")} $passed / $clicks"
        }
        val result = panel.caption("防抖")
        var requestCount = 0
        var executionCount = 0
        val deferred = Runnable { result.text = "${panel.localize("防抖")} ${++executionCount} / $requestCount" }
        panel.action("防抖") {
            requestCount += 1
            handler.removeCallbacks(deferred)
            handler.postDelayed(deferred, 600)
        }
        panel.cleanup { handler.removeCallbacks(deferred) }
    }
    private fun clock(panel: DemoPanel) {
        val zones = listOf("Asia/Shanghai", "America/New_York", "Europe/London", "Asia/Tokyo")
        val main = counter(panel)
        val labels = zones.map { zone -> zone to panel.text(zone) }
        fun format(zone: String) = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone(zone) }.format(Date())
        tick(panel, 1000) {
            main.text = format(TimeZone.getDefault().id)
            labels.forEach { (zone, label) -> label.text = "$zone   ${format(zone)}" }
        }
    }
    private fun rotation(panel: DemoPanel) {
        val clock = panel.text("◴").apply { textSize = 120f; gravity = Gravity.CENTER; setTextColor(panel.ui.colors.accent) }
        var animation: ObjectAnimator? = null
        fun rotate(direction: Float) {
            animation?.cancel()
            animation = ObjectAnimator.ofFloat(clock, "rotation", clock.rotation, clock.rotation + direction * 360).apply {
                duration = 2200
                repeatCount = ObjectAnimator.INFINITE
                interpolator = LinearInterpolator()
                start()
            }
        }
        panel.pair("顺时针" to { rotate(1f) }, "逆时针" to { rotate(-1f) }, "暂停" to { animation?.cancel() })
        panel.cleanup { animation?.cancel() }
    }
    private fun animationNumber(panel: DemoPanel, button: Boolean) {
        var value = 0
        val output: TextView = if (button) panel.action("0") { value += 100; animateValue(panel.root.findViewWithTag("number"), value) }
        else panel.text("0").apply { textSize = 50f; gravity = Gravity.CENTER }
        output.tag = "number"
        panel.pair("+100" to { value += 100; animateValue(output, value) }, "−100" to { value -= 100; animateValue(output, value) }, "重置" to { value = 0; animateValue(output, value) })
    }
    private fun animateValue(label: TextView, value: Int) {
        label.text = value.toString()
        label.animate().cancel()
        label.scaleX = .78f
        label.scaleY = .78f
        label.animate().scaleX(1f).scaleY(1f).setDuration(250).start()
    }
    private fun marquee(panel: DemoPanel) {
        val strip = panel.text("Jobs · 跑马灯 / 轮播图 · ${"Jobs Base Config Demo · ".repeat(6)}").apply {
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.MARQUEE
            marqueeRepeatLimit = -1
            isSelected = true
        }
        panel.action("开始 / 暂停") { strip.isSelected = !strip.isSelected }
        val slides = listOf("Jobs", "Kotlin", "Android")
        var index = 0
        val slide = panel.text(slides[index]).apply { textSize = 32f; gravity = Gravity.CENTER }
        panel.pair("上一页" to { index = (index + slides.lastIndex) % slides.size; slide.text = slides[index] },
            "下一页" to { index = (index + 1) % slides.size; slide.text = slides[index] })
    }
    private fun progress(panel: DemoPanel, custom: Boolean) {
        val title = panel.text("0%")
        val bar = ProgressBar(panel.activity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val range = SeekBar(panel.activity).apply { max = 100; contentDescription = panel.localize("进度") }
        range.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) { title.text = "$value%"; bar.progress = value }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        panel.add(bar)
        panel.add(range)
        if (custom) panel.action("切换前进方向") { bar.scaleX *= -1f }
        panel.pair("开始" to { range.progress = 100 }, "重置" to { range.progress = 0 })
    }
}
