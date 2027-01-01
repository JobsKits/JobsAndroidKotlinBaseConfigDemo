package com.jobs.androidkotlin.shell

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextView
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

class CatalogFloatingClock(
    private val host: FrameLayout,
    private val position: Position,
    label: String,
    locale: Locale,
    colors: ShellColors,
    open: () -> Unit,
    hide: () -> Unit
) : TextView(host.context) {
    class Position {
        internal var atEnd = false
        internal var yFraction = 0f
    }

    private val inset = dp(8)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val formatter = DateTimeFormatter.ofPattern("HH:mm:ss", locale)
    private var startX = 0f
    private var startY = 0f
    private var baseX = 0f
    private var baseY = 0f
    private var dragging = false
    private var tracking = false
    private val hostLayoutListener = OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (!dragging) place()
    }
    private val tick = object : Runnable {
        override fun run() {
            text = label + "\n" + LocalTime.now().format(formatter)
            if (isAttachedToWindow && windowVisibility == VISIBLE) postDelayed(this, 1000)
        }
    }

    init {
        background = GradientDrawable().apply {
            setColor(colors.accent)
            cornerRadius = dp(10).toFloat()
        }
        setTextColor(colors.onAccent)
        textSize = 17f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setPadding(dp(15), dp(7), dp(15), dp(7))
        isFocusable = true
        setOnClickListener { open() }
        setOnLongClickListener {
            hide()
            host.removeView(this)
            true
        }
        tick.run()
        addOnLayoutChangeListener(hostLayoutListener)
        host.addView(this, FrameLayout.LayoutParams(-2, -2))
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val limit = (MeasureSpec.getSize(widthSpec) * 0.68f).roundToInt()
        super.onMeasure(MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST), heightSpec)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        host.addOnLayoutChangeListener(hostLayoutListener)
        updateTicker(windowVisibility)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateTicker(visibility)
    }

    override fun onDetachedFromWindow() {
        host.removeOnLayoutChangeListener(hostLayoutListener)
        tracking = false
        dragging = false
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    private fun updateTicker(visibility: Int) {
        if (!isAttachedToWindow) return
        removeCallbacks(tick)
        if (visibility == VISIBLE) tick.run()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private fun place() {
        x = (if (position.atEnd) maxOf(inset, host.width - width - inset) else inset).toFloat()
        y = maxOf(0, host.height - height - inset) * position.yFraction
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracking = true
                dragging = false
                startX = event.rawX
                startY = event.rawY
                baseX = x
                baseY = y
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                if (!tracking) return true
                val dx = event.rawX - startX
                val dy = event.rawY - startY
                // 越过拖动阈值后即使回到原位，也不执行长按关闭。
                if (hypot(dx, dy) > touchSlop) dragging = true
                if (dragging) {
                    x = (baseX + dx).coerceIn(0f, maxOf(0, host.width - width).toFloat())
                    y = (baseY + dy).coerceIn(0f, maxOf(0, host.height - height - inset).toFloat())
                }
                if (event.actionMasked != MotionEvent.ACTION_UP) return true
                tracking = false
                if (!dragging) {
                    val held = event.eventTime - event.downTime
                    return if (held >= ViewConfiguration.getLongPressTimeout()) performLongClick() else performClick()
                }
                position.atEnd = x + width / 2f > host.width / 2f
                position.yFraction = y / maxOf(1, host.height - height - inset)
                dragging = false
                place()
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                tracking = false
                dragging = false
                place()
            }
        }
        return true
    }
}
