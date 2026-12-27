package com.jobs.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.jobs.refresh.R
import com.jobs.ui.JobsEdgeRefreshLayout.IndicatorStyle

/** 四向刷新示例。数据增减和延迟只在示例中模拟。 */
@SuppressLint("ViewConstructor") // 由宿主传入样式及翻译，不使用 XML 创建。
class JobsRefreshDemoView(context: Context, private val style: JobsUiStyle) : LinearLayout(context) {
    private val animations = listOf("系统菊花", "双球动画")
    private val choices = RadioGroup(context)
    private val animationToggle = button("动画插件") {
        choices.visibility = if (choices.visibility == VISIBLE) GONE else VISIBLE
        updateAnimationLabel()
    }
    private var animationIndex = 0
    private var cardCount = 12
    private var rowCount = 0
    private val cardStatus = label("", 13, style.secondary)
    private val rowStatus = label("暂无数据", 13, style.secondary)
    private val cards = LinearLayout(context)
    private val carousel = HorizontalScrollView(context)
    private val rows = LinearLayout(context).apply { orientation = VERTICAL }
    private val list = ScrollView(context)
    private val horizontal = JobsEdgeRefreshLayout(carousel, style, true, ::loadCards)
    private val vertical = JobsEdgeRefreshLayout(list, style, false, ::loadRows)
    private var cardTask: Runnable? = null
    private var rowTask: Runnable? = null

    init {
        orientation = VERTICAL
        addView(label("左右侧拉可回退或添加卡片。下拉刷新列表，上拉加载更多。", 14, style.secondary))
        addSpaced(animationToggle)
        for (name in animations) {
            choices.addView(RadioButton(context).apply {
                id = generateViewId()
                text = style.text(name)
                setTextColor(style.foreground)
                buttonTintList = ColorStateList.valueOf(style.accent)
            })
        }
        choices.check(choices.getChildAt(0).id)
        choices.visibility = GONE
        addView(choices)
        updateAnimationLabel()
        choices.setOnCheckedChangeListener { group, checkedId ->
            val index = (0 until group.childCount).firstOrNull { group.getChildAt(it).id == checkedId }
                ?: return@setOnCheckedChangeListener
            animationIndex = index
            updateAnimationLabel()
            horizontal.indicatorStyle = IndicatorStyle.entries[index]
            vertical.indicatorStyle = IndicatorStyle.entries[index]
        }

        addSpaced(label("横向刷新", 16, style.foreground))
        addView(cardStatus)
        carousel.isHorizontalScrollBarEnabled = false
        carousel.addView(cards, FrameLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
        addSpaced(horizontal, dp(84))
        renderCards()

        addSpaced(label("竖向刷新", 16, style.foreground))
        addView(rowStatus)
        list.isFillViewport = true
        list.addView(rows, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addSpaced(vertical, dp(192))
        val controls = LinearLayout(context)
        controls.addView(button("重新加载") { vertical.refresh(true) }, LayoutParams(0, WRAP_CONTENT, 1f))
        controls.addView(button("加载更多") { vertical.refresh(false) }, LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginStart = dp(8)
        })
        addSpaced(controls)
        addSpaced(button("模拟加载失败") {
            if (!vertical.refreshing) rowStatus.text = style.text("加载失败，保留当前显示的数据。")
        })
    }

    private fun updateAnimationLabel() {
        val expanded = choices.visibility == VISIBLE
        animationToggle.text = resources.getString(
            R.string.jobs_refresh_choice, if (expanded) "⌄" else "›",
            style.text("动画插件"), style.text(animations[animationIndex])
        )
        if (Build.VERSION.SDK_INT >= 30) {
            animationToggle.stateDescription = style.text(if (expanded) "已展开" else "已折叠")
        }
    }

    private fun loadCards(leading: Boolean) {
        cardStatus.text = style.text("加载中")
        val task = Runnable {
            cardTask = null
            horizontal.finishRefresh()
            cardCount = if (leading) maxOf(8, cardCount - 1) else cardCount + 1
            renderCards()
            if (!leading) carousel.post { carousel.fullScroll(FOCUS_RIGHT) }
        }
        cardTask = task
        postDelayed(task, 650)
    }

    private fun loadRows(reset: Boolean) {
        rowStatus.text = style.text("加载中")
        val task = Runnable {
            rowTask = null
            vertical.finishRefresh()
            val previous = rowCount
            rowCount = if (reset) 4 else minOf(20, rowCount + 4)
            if (reset) rows.removeAllViews()
            for (next in (if (reset) 1 else previous + 1)..rowCount) {
                val item = style.text("示例条目") + " " + next
                val row = button(item) { Toast.makeText(context, item, Toast.LENGTH_SHORT).show() }
                rows.addView(row, LayoutParams(MATCH_PARENT, dp(44)))
            }
            rowStatus.text = countLabel(if (reset) "刷新完成" else "已加载", rowCount)
        }
        rowTask = task
        postDelayed(task, 650)
    }

    private fun countLabel(key: String, count: Int) =
        resources.getString(R.string.jobs_refresh_count, style.text(key), count)

    private fun renderCards() {
        cards.removeAllViews()
        for (number in 1..cardCount) {
            val card = label(style.text("卡片") + " " + number, 16, style.foreground)
            card.gravity = Gravity.CENTER
            card.background = style.background(context, style.surface, style.border, 10)
            cards.addView(card, LayoutParams(dp(92), MATCH_PARENT).apply {
                setMargins(dp(6), dp(7), 0, dp(7))
            })
        }
        cardStatus.text = countLabel("卡片", cardCount)
    }

    override fun onDetachedFromWindow() {
        cardTask?.let {
            removeCallbacks(it)
            cardStatus.text = countLabel("卡片", cardCount)
        }
        rowTask?.let {
            removeCallbacks(it)
            rowStatus.text = if (rowCount == 0) style.text("暂无数据") else countLabel("已加载", rowCount)
        }
        cardTask = null
        rowTask = null
        super.onDetachedFromWindow()
    }

    private fun label(title: String, size: Int, color: Int) = TextView(context).apply {
        text = style.text(title)
        textSize = size.toFloat()
        setTextColor(color)
    }

    private fun button(title: String, action: () -> Unit) = Button(context).apply {
        text = style.text(title)
        setTextColor(style.accent)
        isAllCaps = false
        background = style.background(context, style.surface, style.border, 8)
        setOnClickListener { action() }
    }

    private fun addSpaced(child: View, height: Int = WRAP_CONTENT) {
        addView(child, LayoutParams(MATCH_PARENT, height).apply { topMargin = dp(8) })
    }

    private fun dp(value: Int) = JobsUiStyle.dp(context, value)
}
