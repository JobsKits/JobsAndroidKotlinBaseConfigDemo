package com.jobs.messages

import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import kotlin.math.abs
import kotlin.math.roundToInt

/** 只拦截从内容区发起的横滑，让已展开的按钮栏独立滚动。 */
internal class MessageSwipeRow(
    context: Context,
    private val content: View,
    private val tray: HorizontalScrollView,
    private val maximumReveal: Int
) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var tracking = false
    private var downX = 0f
    private var downY = 0f
    private var startReveal = 0f
    private val revealLimit get() = minOf(maximumReveal, (width * 0.84f).roundToInt())

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
        tray.overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        tray.isFillViewport = true
        addView(tray, LayoutParams(maximumReveal, LayoutParams.MATCH_PARENT, Gravity.END))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        closeTray()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (tray.layoutParams.width != revealLimit) {
            tray.layoutParams = tray.layoutParams.apply { width = revealLimit }
            if (content.translationX != 0f) setReveal(revealLimit.toFloat())
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = event.x
            downY = event.y
            startReveal = -content.translationX
            tracking = downX < width - startReveal
        }
        if (tracking && event.actionMasked == MotionEvent.ACTION_MOVE) {
            val dx = event.x - downX
            val dy = event.y - downY
            if (abs(dx) > slop && abs(dx) > abs(dy) && (dx < 0 || startReveal > 0)) {
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!tracking) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> setReveal((startReveal + downX - event.x).coerceIn(0f, revealLimit.toFloat()))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val reveal = when {
                    event.actionMasked == MotionEvent.ACTION_CANCEL -> startReveal
                    -content.translationX >= revealLimit / 2f -> revealLimit.toFloat()
                    else -> 0f
                }
                setReveal(reveal)
                parent?.requestDisallowInterceptTouchEvent(false)
                tracking = false
            }
        }
        return true
    }

    fun closeTray() = setReveal(0f)

    private fun setReveal(offset: Float) {
        content.translationX = -offset
        tray.visibility = if (offset > 0) VISIBLE else INVISIBLE
    }
}
