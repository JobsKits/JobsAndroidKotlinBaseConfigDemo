package com.jobs.mediagriddemo

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.icu.text.BreakIterator
import android.os.Build
import android.text.SpannableString
import android.text.StaticLayout
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.roundToInt

/** 朋友圈的正文折叠与操作菜单由演示页持有。 */
internal object MomentsInteractions {
    fun bindBody(view: TextView, content: String, more: String, less: String, linkColor: Int) {
        view.setTextIsSelectable(false)
        view.movementMethod = LinkMovementMethod.getInstance()
        var expanded = false
        var lastWidth = 0

        fun update() {
            val width = view.width - view.compoundPaddingLeft - view.compoundPaddingRight
            if (width <= 0) {
                view.text = content
                return
            }
            lastWidth = width
            val full = layout(view, content, width)
            if (full.lineCount <= 3) {
                view.text = content
                return
            }
            val action = if (expanded) less else more
            val display = if (expanded) {
                content + "\u00a0" + action
            } else {
                val cluster = BreakIterator.getCharacterInstance().apply { setText(content) }
                var end = cluster.preceding(minOf(content.length, full.getLineEnd(2) + 1)).coerceAtLeast(0)
                var result = content.take(end).trim() + "…" + action
                while (end > 0 && layout(view, result, width).lineCount > 3) {
                    end = cluster.preceding(end).coerceAtLeast(0)
                    result = content.take(end).trim() + "…" + action
                }
                result
            }
            val toggle = object : ClickableSpan() {
                override fun onClick(widget: View) {
                    expanded = !expanded
                    update()
                }

                override fun updateDrawState(ds: TextPaint) {
                    ds.color = linkColor
                }
            }
            view.text = SpannableString(display).apply {
                setSpan(toggle, display.length - action.length, display.length, 0)
            }
        }

        view.addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            val width = right - left - view.compoundPaddingLeft - view.compoundPaddingRight
            if (width > 0 && lastWidth != width) view.post(::update)
        }
        view.post(::update)
    }

    private fun layout(view: TextView, value: String, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(value, 0, value.length, view.paint, width)
            .setIncludePad(view.includeFontPadding)
            .setBreakStrategy(view.breakStrategy)
            .setHyphenationFrequency(view.hyphenationFrequency)
            .build()

    fun showMenu(
        anchor: View,
        surface: Int,
        textColor: Int,
        lineColor: Int,
        like: String,
        comment: String,
        onLike: () -> Unit,
        onComment: () -> Unit
    ): PopupWindow {
        val panel = FrameLayout(anchor.context)
        val popup = PopupWindow(panel, -2, -2, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            if (Build.VERSION.SDK_INT >= 29) isTouchModal = false
        }
        val row = LinearLayout(anchor.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadius = anchor.dp(8).toFloat()
            }
        }
        panel.addView(row, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        fun addAction(icon: String, title: String, action: () -> Unit) {
            val button = TextView(row.context).apply {
                text = "$icon  $title"
                contentDescription = title
                minHeight = dp(48)
                setPadding(dp(6), dp(4), dp(6), dp(4))
                setTextColor(textColor)
                gravity = Gravity.CENTER
                isFocusable = true
                setOnClickListener {
                    popup.dismiss()
                    action()
                }
            }
            row.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
        }
        addAction("♡", like, onLike)
        val separator = View(anchor.context).apply { setBackgroundColor(lineColor) }
        row.addView(separator, LinearLayout.LayoutParams(anchor.dp(1), anchor.dp(16)))
        addAction("▢", comment, onComment)

        // 按实际译文和字号测量，窄屏下允许按钮换行。
        val position = IntArray(2)
        anchor.getLocationInWindow(position)
        val available = maxOf(anchor.dp(96), position[0] - anchor.dp(12))
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        row.measure(free, free)
        val width = minOf(available, maxOf(anchor.dp(207), row.measuredWidth))
        row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), free)
        val height = row.measuredHeight
        popup.width = width
        popup.height = height

        val observer = anchor.viewTreeObserver
        val close = ViewTreeObserver.OnScrollChangedListener { popup.dismiss() }
        observer.addOnScrollChangedListener(close)
        popup.setOnDismissListener {
            if (observer.isAlive) observer.removeOnScrollChangedListener(close)
        }
        popup.showAsDropDown(anchor, -width - anchor.dp(4), -(anchor.height + height) / 2)
        return popup
    }

    private fun View.dp(points: Int) = (points * resources.displayMetrics.density).roundToInt()
}
