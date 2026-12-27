package com.jobs.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ProgressBar
import kotlin.math.abs
import kotlin.math.cos

/**
 * 为已有滚动视图增加边缘刷新。leading 为 true 表示从起点拉动，false 表示从末尾拉动。
 * 回调在主线程触发，宿主完成或取消加载后调用 finishRefresh。
 */
@SuppressLint("ViewConstructor") // 由宿主传入现有内容视图，不使用 XML 创建。
class JobsEdgeRefreshLayout(
    private val content: View,
    private val style: JobsUiStyle,
    private val horizontal: Boolean,
    private val onRefresh: (leading: Boolean) -> Unit
) : FrameLayout(content.context) {
    enum class IndicatorStyle { SYSTEM, DOUBLE_DOT }

    var indicatorStyle = IndicatorStyle.SYSTEM
        set(value) {
            if (value == field) return
            field = value
            updateIndicator()
        }
    var refreshing = false
        private set

    private var startX = 0f
    private var startY = 0f
    private var atStart = false
    private var atEnd = false
    private var leading = true
    private var indicator: View? = null

    init {
        background = style.background(context, style.surface, style.border, 10)
        addView(content, LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            startX = event.x
            startY = event.y
            atStart = !canScroll(-1)
            atEnd = !canScroll(1)
            if (!horizontal) parent?.requestDisallowInterceptTouchEvent(true)
        }
        super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val dx = event.x - startX
            val dy = event.y - startY
            val distance = if (horizontal) dx else dy
            val crossAxis = if (horizontal) dy else dx
            if (abs(distance) > maxOf(dp(52).toFloat(), abs(crossAxis))) {
                if (distance > 0 && atStart) refresh(true)
                if (distance < 0 && atEnd) refresh(false)
            }
        }
        if (!horizontal && (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)) {
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    private fun canScroll(direction: Int): Boolean =
        if (horizontal) content.canScrollHorizontally(direction) else content.canScrollVertically(direction)

    fun refresh(leading: Boolean) {
        if (refreshing) return
        this.leading = leading
        refreshing = true
        updateIndicator()
        onRefresh(leading)
    }

    fun finishRefresh() {
        refreshing = false
        updateIndicator()
    }

    private fun updateIndicator() {
        indicator?.let(::removeView)
        indicator = null
        if (!refreshing) return
        val next = when (indicatorStyle) {
            IndicatorStyle.SYSTEM -> ProgressBar(context).apply {
                indeterminateTintList = ColorStateList.valueOf(style.accent)
            }
            IndicatorStyle.DOUBLE_DOT -> DoubleDotIndicator()
        }
        next.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        next.background = style.background(context, style.surface, style.border, 9)
        val gravity = if (horizontal) {
            Gravity.CENTER_VERTICAL or if (leading) Gravity.LEFT else Gravity.RIGHT
        } else {
            Gravity.CENTER_HORIZONTAL or if (leading) Gravity.TOP else Gravity.BOTTOM
        }
        indicator = next
        addView(next, LayoutParams(dp(40), dp(40), gravity).apply {
            setMargins(dp(8), dp(8), dp(8), dp(8))
        })
    }

    override fun onDetachedFromWindow() {
        finishRefresh()
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int) = JobsUiStyle.dp(context, value)

    private inner class DoubleDotIndicator : View(this@JobsEdgeRefreshLayout.context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var offset = 0f
        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 620
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                offset = cos((it.animatedValue as Float) * Math.PI * 2).toFloat()
                invalidate()
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            animator.start()
        }

        override fun onDetachedFromWindow() {
            animator.cancel()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            val centerX = width / 2f
            val centerY = height / 2f
            val radius = dp(4).toFloat()
            paint.color = style.accent
            canvas.drawCircle(centerX + offset * dp(9), centerY, radius, paint)
            paint.color = style.danger
            canvas.drawCircle(centerX - offset * dp(9), centerY, radius, paint)
        }
    }
}
