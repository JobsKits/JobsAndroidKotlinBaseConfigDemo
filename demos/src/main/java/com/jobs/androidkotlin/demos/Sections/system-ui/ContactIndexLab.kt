package com.jobs.androidkotlin.demos

import android.graphics.Color
import android.graphics.Typeface
import android.icu.text.BreakIterator
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

internal object ContactIndexLab {
    const val ID = "JobsContactIndexDemoVC"
    private const val indexLetters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ#"
    private val palette = intArrayOf(
        0xa33549, 0xa45225, 0x8b6416, 0x397348, 0x216f6d,
        0x236b9b, 0x4859a4, 0x6a4b94, 0x8d4779, 0x546580
    )
    private val contacts = listOf(
        "Alice Lin", "Amelia Zheng", "Benjamin Wu", "Beatrice Lou", "Caroline Zhao", "Christopher Lau",
        "Daisy Young", "Dylan Xu", "Eleanor Han", "Ethan Sun", "Faye Wang", "Felix Chen",
        "Grace Fang", "George Ho", "Hannah Lee", "Henry Du", "Iris Yu", "Isaac Zhou",
        "Julia Song", "Jonah Wei", "Katherine Yuan", "Kevin Cao", "Lena Hu", "Lucas Bai",
        "Mia Gu", "Miles Li", "Nina Luo", "Noah Qiu", "Olivia Ma", "Owen Pan",
        "Penny Wu", "Peter Huang", "Quinn Tian", "Quentin Jin", "Rita Mu", "Ryan Mo",
        "Sarah Gao", "Samuel Wen", "Tina Shi", "Theo Yun", "Uma Tong", "Uriah Zhu",
        "Vera Fang", "Victor Cai", "Wendy Pan", "William Lu", "Xavier Chen", "Xenia Xu",
        "Yara Zou", "Yvonne Du", "Zoe Liu", "Zion Lam", "王小明", "陈小雨", "李梅", "张悦",
        "123 Studio", "👩🏽‍💻 Studio"
    )
    private val pinyin = mapOf("王小明" to "Wang Xiaoming", "陈小雨" to "Chen Xiaoyu", "李梅" to "Li Mei", "张悦" to "Zhang Yue")
    private data class Row(val section: Char, val name: String?)

    fun render(panel: DemoPanel) {
        val order = Collator.getInstance(Locale.ENGLISH)
        val sections = contacts.sortedWith { first, second -> order.compare(latin(first), latin(second)) }
            .groupBy(::sectionForName)
        val headings = mutableMapOf<Char, Int>()
        val rows = buildList {
            for (section in indexLetters) {
                headings[section] = size
                add(Row(section, null))
                sections[section].orEmpty().forEach { name ->
                    add(Row(section, if (panel.locale.language == "zh") name else latin(name)))
                }
            }
        }
        val list = ListView(panel.activity).apply {
            adapter = ContactAdapter(panel, rows)
            divider = null
            isVerticalScrollBarEnabled = false
            setOnItemClickListener { _, _, position, _ ->
                rows[position].name?.let { Toast.makeText(panel.activity, it, Toast.LENGTH_SHORT).show() }
            }
        }
        val indicator = panel.ui.text("", 28).apply {
            gravity = Gravity.CENTER
            setTextColor(panel.ui.colors.onAccent)
            background = panel.ui.background(panel.ui.colors.accent, 14)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            visibility = View.INVISIBLE
        }
        val rail = LetterRail(panel, indicator) { section -> list.setSelectionFromTop(headings.getValue(section), 0) }
        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            private var state = AbsListView.OnScrollListener.SCROLL_STATE_IDLE

            override fun onScrollStateChanged(view: AbsListView, scrollState: Int) {
                state = scrollState
            }

            override fun onScroll(view: AbsListView, first: Int, visible: Int, total: Int) {
                if (state != AbsListView.OnScrollListener.SCROLL_STATE_IDLE && visible > 0) rail.select(rows[first].section)
            }
        })
        panel.standaloneContent = FrameLayout(panel.activity).apply {
            setBackgroundColor(panel.ui.colors.surface)
            val railWidth = panel.ui.dp(44)
            addView(list, FrameLayout.LayoutParams(-1, -1).apply { marginEnd = railWidth })
            val bubbleSize = panel.ui.dp(52)
            addView(indicator, FrameLayout.LayoutParams(bubbleSize, bubbleSize, Gravity.END or Gravity.TOP).apply {
                marginEnd = panel.ui.dp(48)
            })
            addView(rail, FrameLayout.LayoutParams(railWidth, -1, Gravity.END or Gravity.CENTER_VERTICAL))
        }
    }

    private fun latin(name: String): String = pinyin[name] ?: name

    private fun sectionForName(name: String): Char {
        val first = Normalizer.normalize(latin(name), Normalizer.Form.NFD).uppercase(Locale.ROOT).first()
        return if (first in 'A'..'Z') first else '#'
    }

    private fun avatarForName(name: String): String {
        val graphemes = BreakIterator.getCharacterInstance(Locale.ROOT)
        graphemes.setText(name)
        val first = name.substring(0, graphemes.next())
        val uppercase = first.uppercase(Locale.ROOT)
        graphemes.setText(uppercase)
        return if (graphemes.next() == uppercase.length) uppercase else first
    }

    private fun avatarColor(name: String): Int {
        var hash = 0x811c9dc5u
        val bytes = Normalizer.normalize(name, Normalizer.Form.NFKC).lowercase(Locale.ROOT).toByteArray()
        for (value in bytes) hash = (hash xor value.toUByte().toUInt()) * 0x01000193u
        return palette[(hash % palette.size.toUInt()).toInt()] or (0xff shl 24)
    }

    private class ContactAdapter(private val panel: DemoPanel, private val rows: List<Row>) : BaseAdapter() {
        override fun getCount(): Int = rows.size
        override fun getItem(position: Int): Row = rows[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getViewTypeCount(): Int = 2
        override fun getItemViewType(position: Int): Int = if (isEnabled(position)) 1 else 0
        override fun areAllItemsEnabled(): Boolean = false
        override fun isEnabled(position: Int): Boolean = getItem(position).name != null

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = getItem(position)
            val name = row.name ?: return (convertView as? TextView ?: panel.ui.text("", 14).apply {
                typeface = Typeface.DEFAULT_BOLD
                setBackgroundColor(panel.ui.colors.background)
                val horizontal = panel.ui.dp(16)
                val vertical = panel.ui.dp(5)
                setPadding(horizontal, vertical, horizontal, vertical)
                if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
            }).apply { text = row.section.toString() }
            return (convertView as? ContactRow ?: ContactRow(panel)).apply {
                this.name.text = name
                avatar.text = avatarForName(name)
                avatar.background = panel.ui.background(avatarColor(name), 19)
            }
        }
    }

    private class ContactRow(panel: DemoPanel) : LinearLayout(panel.activity) {
        val avatar = panel.ui.text("", 15).apply {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val name = panel.ui.text("", 17)

        init {
            gravity = Gravity.CENTER_VERTICAL
            val horizontal = panel.ui.dp(16)
            val vertical = panel.ui.dp(9)
            setPadding(horizontal, vertical, horizontal, vertical)
            val avatarSize = panel.ui.dp(38)
            addView(avatar, LayoutParams(avatarSize, avatarSize))
            addView(name, LayoutParams(0, -2, 1f).apply { marginStart = panel.ui.dp(12) })
        }
    }

    private class LetterRail(
        private val panel: DemoPanel,
        private val indicator: TextView,
        private val navigate: (Char) -> Unit
    ) : LinearLayout(panel.activity) {
        private var selected: Char? = null
        private var tracking: Char? = null

        init {
            orientation = VERTICAL
            contentDescription = panel.localize("联系人索引")
            for (section in indexLetters) {
                addView(panel.ui.text(section.toString(), 12).apply {
                    setTextColor(panel.ui.colors.accent)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setOnClickListener { go(section) }
                }, LayoutParams(-1, 0, 1f))
            }
            select('A')
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val height = minOf(MeasureSpec.getSize(heightMeasureSpec), panel.ui.dp(14 * indexLetters.length))
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean = event.actionMasked == MotionEvent.ACTION_DOWN

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE) {
                val row = (event.y * indexLetters.length / height).toInt().coerceIn(indexLetters.indices)
                val section = indexLetters[row]
                if (section != tracking) {
                    tracking = section
                    go(section)
                    indicator.text = section.toString()
                    val center = top + (row + 0.5f) * height / indexLetters.length
                    val bottom = ((parent as View).height - indicator.height).coerceAtLeast(0)
                    indicator.translationY = (center - indicator.height / 2f).coerceIn(0f, bottom.toFloat())
                    indicator.visibility = View.VISIBLE
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            } else if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                tracking = null
                indicator.visibility = View.INVISIBLE
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
            return true
        }

        override fun performClick(): Boolean = super.performClick()

        fun select(section: Char) {
            if (section == selected) return
            selected?.let { updateLetter(it, false) }
            selected = section
            updateLetter(section, true)
        }

        private fun go(section: Char) {
            select(section)
            navigate(section)
        }

        private fun updateLetter(section: Char, active: Boolean) {
            val colors = panel.ui.colors
            val letter = getChildAt(indexLetters.indexOf(section)) as TextView
            letter.setTextColor(if (active) colors.onAccent else colors.accent)
            letter.background = if (active) panel.ui.background(colors.accent, 8) else null
            letter.isSelected = active
        }
    }
}
