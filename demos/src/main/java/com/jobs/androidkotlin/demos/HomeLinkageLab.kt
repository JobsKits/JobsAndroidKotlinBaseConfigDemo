package com.jobs.androidkotlin.demos

import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

internal object HomeLinkageLab {
    private const val LINKAGE = "HomeLinkageDemoListVC.linkageMenu"
    val IDS = setOf("HomeLinkageDemoListVC.cashback", LINKAGE, "CashbackRootVC")

    fun render(panel: DemoPanel, id: String) {
        val screen = HomeLinkageScreen(panel)
        panel.standaloneContent = if (id == LINKAGE) screen.linkage() else screen.cashback()
    }
}

private class HomeLinkageScreen(private val panel: DemoPanel) {
    private val activity = panel.activity
    private val ui = panel.ui
    private val colors = ui.colors
    private val accent = if (colors.dark) 0xffffc58e.toInt() else 0xff853c00.toInt()
    private val selection = if (colors.dark) 0xff482d1b.toInt() else 0xfffff1df.toInt()
    private val cardColor = if (colors.dark) 0xff302639.toInt() else 0xfff4ecfa.toInt()
    private val supporting = if (colors.dark) 0xffd0c4d8.toInt() else 0xff594b65.toInt()
    private val tabs = listOf("活动", "任务", "VIP", "利息宝", "返水")
    private val menu = listOf("日常", "新人", "电子", "体育", "棋牌", "真人", "捕鱼", "钱包教程")
    private val modes = listOf("菜单固定", "内容固定", "比例")

    private fun dp(value: Int) = ui.dp(value)
    private fun tr(value: String) = panel.localize(value)

    fun cashback(): View = ui.vertical().apply {
        setBackgroundColor(colors.surface)
        setPadding(0, dp(10), 0, 0)
        val tabRow = ui.horizontal()
        addView(tabRow, LinearLayout.LayoutParams(-1, -2))
        val titles = mutableListOf<TextView>()
        val indicators = mutableListOf<View>()
        val pages = ui.horizontal()
        val pager = Pager(pages) { selected ->
            titles.forEachIndexed { index, title ->
                val active = index == selected
                title.setTextColor(if (active) accent else colors.text)
                title.setTypeface(Typeface.DEFAULT, if (active) Typeface.BOLD else Typeface.NORMAL)
                (title.parent as View).isSelected = active
                indicators[index].visibility = if (active) View.VISIBLE else View.INVISIBLE
            }
        }
        tabs.forEachIndexed { index, heading ->
            val tab = ui.vertical().apply {
                gravity = Gravity.CENTER
                setPadding(dp(3), 0, dp(3), dp(3))
                background = ui.ripple(colors.surface, 0)
            }
            val title = ui.text(tr(heading), 16).apply {
                gravity = Gravity.CENTER
                minHeight = dp(38)
            }
            tab.addView(title, LinearLayout.LayoutParams(-1, -2))
            val indicator = View(activity).apply { background = ui.background(accent, 2) }
            tab.addView(indicator, LinearLayout.LayoutParams(dp(28), dp(3)))
            tab.isFocusable = true
            tab.contentDescription = title.text
            tab.setOnClickListener { pager.show(index, true) }
            tabRow.addView(tab, LinearLayout.LayoutParams(0, -2, 1f))
            titles += title
            indicators += indicator
            val page = if (index == tabs.lastIndex) SplitMenu(true) else placeholder(heading)
            pages.addView(page, LinearLayout.LayoutParams(0, -1))
        }
        addView(View(activity).apply { setBackgroundColor(colors.line) }, LinearLayout.LayoutParams(-1, 1))
        addView(pager, LinearLayout.LayoutParams(-1, 0, 1f))
        pager.show(tabs.lastIndex, false)
    }

    private fun placeholder(title: String) = FrameLayout(activity).apply {
        setBackgroundColor(colors.surface)
        val message = ui.text(tr("这里是「%@」示例页面").replace("%@", tr(title)), 17).apply {
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(16), dp(24), dp(16))
        }
        addView(message, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
    }

    fun linkage(): View = ui.vertical().apply {
        setBackgroundColor(colors.surface)
        setPadding(0, dp(12), 0, 0)
        val modeRow = ui.horizontal().apply { background = ui.background(colors.background, 9) }
        addView(modeRow, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), 0, dp(16), dp(8)) })
        val status = ui.text("", 14).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        addView(status, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), 0, dp(16), dp(8)) })
        val split = SplitMenu(false).apply { this.status = status }
        addView(split, LinearLayout.LayoutParams(-1, 0, 1f))
        val buttons = modes.mapIndexed { index, title ->
            ui.text(tr(title), 14).apply {
                gravity = Gravity.CENTER
                minimumHeight = dp(36)
                setPadding(dp(4), dp(4), dp(4), dp(4))
                isFocusable = true
                modeRow.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
                isSelected = index == 0
            }
        }
        buttons.forEachIndexed { index, button ->
            button.setOnClickListener {
                split.mode = index
                split.requestLayout()
                split.select(0, false)
                split.menuScroll.scrollTo(0, 0)
                markMode(buttons, index)
            }
        }
        markMode(buttons, 0)
        split.select(0, false)
    }

    private fun markMode(buttons: List<TextView>, selected: Int) {
        buttons.forEachIndexed { index, button ->
            val active = index == selected
            button.isSelected = active
            button.background = ui.ripple(if (active) colors.surface else colors.background, 8)
            button.setTypeface(Typeface.DEFAULT, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private inner class SplitMenu(private val rebate: Boolean) : LinearLayout(activity) {
        val menuScroll = ScrollView(activity)
        private val listScroll = ScrollView(activity)
        private val cards = ui.vertical()
        private val menuLabels = mutableListOf<TextView>()
        private val markers = mutableListOf<View>()
        var status: TextView? = null
        var mode: Int = 0

        init {
            orientation = HORIZONTAL
            setPadding(0, if (rebate) dp(8) else 0, 0, 0)
            val rail = ui.vertical().apply { setBackgroundColor(colors.surface) }
            menuScroll.isVerticalScrollBarEnabled = false
            menuScroll.isFillViewport = true
            menuScroll.addView(rail, FrameLayout.LayoutParams(-1, -2))
            addView(menuScroll, LayoutParams(dp(if (rebate) 108 else 96), -1))
            addView(View(activity).apply { setBackgroundColor(colors.line) }, LayoutParams(1, -1))
            listScroll.setBackgroundColor(colors.background)
            listScroll.isFillViewport = true
            cards.setPadding(dp(12), dp(8), dp(12), dp(12))
            listScroll.addView(cards, FrameLayout.LayoutParams(-1, -2))
            addView(listScroll, LayoutParams(0, -1, 1f))
            menu.indices.forEach { index ->
                val row = FrameLayout(activity)
                val title = ui.text("", 14).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                    minHeight = dp(when {
                        index == 4 && !rebate -> 96
                        rebate -> 66
                        else -> 78
                    })
                }
                row.addView(title, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
                val marker = View(activity).apply { background = ui.background(accent, 2) }
                row.addView(marker, FrameLayout.LayoutParams(dp(4), dp(56), Gravity.START or Gravity.CENTER_VERTICAL))
                row.contentDescription = menuTitle(index)
                row.isFocusable = true
                row.setOnClickListener { select(index, true) }
                rail.addView(row, LayoutParams(-1, -2))
                menuLabels += title
                markers += marker
            }
            select(if (rebate) 4 else 0, false)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val ideal = if (rebate) dp(108) else when (mode) {
                1 -> width - dp(260)
                2 -> (width * .26f).roundToInt()
                else -> dp(96)
            }
            menuScroll.layoutParams.width = minOf(maxOf(dp(88), ideal), width / 2)
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        private fun menuTitle(index: Int) = tr(menu[index] + if (rebate) ".5" else ".1")

        fun select(index: Int, interactive: Boolean) {
            menuLabels.forEachIndexed { offset, title ->
                val active = offset == index
                title.text = (if (active) "★" else "☆") + "\n" + menuTitle(offset)
                title.setTextColor(if (active) accent else colors.text)
                (title.parent as View).apply {
                    background = ui.ripple(if (active) selection else colors.surface, 0)
                    isSelected = active
                }
                markers[offset].visibility = if (active) VISIBLE else INVISIBLE
            }
            val title = menuTitle(index)
            status?.text = tr("当前菜单：%@").replace("%@", title)
            cards.removeAllViews()
            if (rebate || index < menu.lastIndex) {
                val section = tr(if (rebate) "返水" else "活动")
                val activityTitle = tr("活动")
                for (item in 1..5) {
                    cards.addView(card("$section - $title $activityTitle $item"), LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
                }
            } else if (interactive) {
                val notice = tr("点击了没有内容区的菜单：%@").replace("%@", title)
                Toast.makeText(activity, notice, Toast.LENGTH_SHORT).show()
            }
            listScroll.scrollTo(0, 0)
        }
    }

    private fun card(headline: String): View = ui.horizontal().apply {
        minimumHeight = dp(64)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = ui.background(cardColor, 16)
        val badge = ui.text("✉", 20).apply {
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setTextColor(accent)
            background = ui.background(selection, 9)
        }
        addView(badge, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(10) })
        addView(ui.vertical().apply {
            addView(ui.text(headline, 16).apply { setTypeface(Typeface.DEFAULT, Typeface.BOLD) })
            addView(ui.text(tr("神秘彩金等你来拿"), 14).apply { setTextColor(supporting) },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        }, LinearLayout.LayoutParams(0, -2, 1f))
    }

    private inner class Pager(private val pages: LinearLayout, private val onSelect: (Int) -> Unit) :
        HorizontalScrollView(activity) {
        private var selected = 0

        init {
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            addView(pages, FrameLayout.LayoutParams(-2, -1))
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val pageWidth = MeasureSpec.getSize(widthMeasureSpec)
            for (index in 0 until pages.childCount) pages.getChildAt(index).layoutParams.width = pageWidth
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
            super.onSizeChanged(width, height, oldWidth, oldHeight)
            post { scrollTo(selected * this.width, 0) }
        }

        override fun onTouchEvent(motion: MotionEvent): Boolean {
            val handled = super.onTouchEvent(motion)
            when (motion.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    val delta = scrollX - selected * width
                    val threshold = minOf(dp(48), width / 5)
                    show(if (abs(delta) > threshold) selected + delta.sign else selected, true)
                }
                MotionEvent.ACTION_CANCEL -> show(selected, true)
            }
            return handled
        }

        override fun fling(velocityX: Int) {
            // Release snaps to one page so the selected tab and the content stay coupled.
        }

        fun show(index: Int, animated: Boolean) {
            selected = index.coerceIn(0, pages.childCount - 1)
            onSelect(selected)
            if (animated) smoothScrollTo(selected * width, 0) else scrollTo(selected * width, 0)
        }
    }
}
