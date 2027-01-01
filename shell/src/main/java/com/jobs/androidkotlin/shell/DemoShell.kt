package com.jobs.androidkotlin.shell

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListPopupWindow
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import java.text.DateFormat
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.min

public class DemoShell(
    private val activity: Activity,
    private val logo: Int,
    private val splash: Int,
    private val renderDemo: (CatalogNode, ShellColors, (String) -> String) -> View,
    private val leaveDemo: () -> Unit,
    private val handleDemoBack: () -> Boolean = { false },
    private val applyTheme: (Boolean) -> Unit = {}
) {
    private val dialogs = PageDialogs()
    private val catalog = Catalog(activity)
    private val appearance = ShellAppearance(activity)
    private val state = activity.getSharedPreferences("jobs.kotlin.catalog", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val stack = mutableListOf<String>()
    private val expanded = if (state.contains("expanded")) readList("expanded").toMutableSet()
        else catalog.groups.firstOrNull()?.let { mutableSetOf(it.id) } ?: mutableSetOf()
    private val pinned = readList("pinned").toMutableList()
    private val pinnedEntries = readList("pinned-entries").toMutableList()
    private val order = readList("order").toMutableList()
    private val recents = readList("recent").toMutableList()
    private val history = readList("history").toMutableList()
    private var stage: FrameLayout? = null
    private var drawer: FrameLayout? = null
    private var popup: ListPopupWindow? = null
    private var homeScroller: ScrollView? = null
    private var scrollOffset = 0
    private var query = ""
    private var focusSearch = false
    private var splashDeadline = 0L
    private var showingSplash = false
    private var settingsLanguagesExpanded = false
    private var settingsScroll: ScrollView? = null
    private var worldClockTick: Runnable? = null
    private val clockPosition = CatalogFloatingClock.Position()
    private var appliedColors = appearance.colors
    private var appliedLocale = appearance.languageKey
    private val colors get() = appearance.colors
    private val splashTicker = object : Runnable {
        override fun run() {
            if (!showingSplash) return
            val remaining = ((splashDeadline - SystemClock.elapsedRealtime() + 999) / 1000).toInt()
            if (remaining <= 0) finishSplash() else {
                stage?.findViewWithTag<TextView>("splash-skip")?.text = "${tr("跳过")} $remaining"
                handler.postDelayed(this, 200)
            }
        }
    }

    fun create(saved: Bundle?) {
        stack += saved?.getStringArrayList("route").orEmpty().filter {
            it in setOf(settings, searchRoute, recentRoute, clockRoute) || it in catalog.byId
        }
        query = saved?.getString("query").orEmpty()
        scrollOffset = saved?.getInt("scroll") ?: 0
        if (saved == null && appearance.launchSplash) showSplash() else display()
    }
    fun save(out: Bundle) {
        out.putStringArrayList("route", ArrayList(stack))
        out.putString("query", query)
        out.putInt("scroll", homeScroller?.scrollY ?: scrollOffset)
    }
    fun changedConfiguration() {
        if (appliedColors != colors || appliedLocale != appearance.languageKey) {
            val wasOpen = drawer != null
            val state = stage?.let { ThemeViewState.capture(it) }
            stashHomeScroll()
            if (showingSplash) showSplash(resume = true) else display()
            stage?.let { state?.restore(it) }
            if (wasOpen) showDrawer()
        }
    }
    fun close() {
        dialogs.dismiss()
        popup?.dismiss()
        handler.removeCallbacksAndMessages(null)
        leaveDemo()
    }
    fun back(): Boolean {
        if (popup?.isShowing == true) { popup?.dismiss(); return true }
        if (drawer != null) { closeDrawer(); return true }
        if (showingSplash) { finishSplash(); return true }
        if (handleDemoBack()) { hideKeyboard(); return true }
        if (stack.isNotEmpty()) {
            val departed = stack.removeAt(stack.lastIndex)
            if (departed == searchRoute) query = ""
            if (departed == settings) settingsLanguagesExpanded = false
            if (stack.isEmpty() && departed in catalog.byId) {
                if (appearance.returnToTop) scrollOffset = 0
                if (appearance.collapseOnReturn) {
                    expanded.clear()
                    saveList("expanded", expanded)
                }
            }
            display()
            return true
        }
        return false
    }
    fun open(id: String) {
        if (id == settings) {
            openSettings()
            return
        }
        val item = catalog.byId[id] ?: return
        if (stack.lastOrNull() == id) return
        if (stack.isEmpty()) scrollOffset = homeScroller?.scrollY ?: scrollOffset
        if (stack.lastOrNull() == searchRoute) rememberQuery()
        if (item.children.isEmpty()) {
            recents.remove(id)
            recents.add(0, id)
            while (recents.size > 30) recents.removeAt(recents.lastIndex)
            saveList("recent", recents)
        }
        hideKeyboard()
        stack += id
        display()
    }

    private fun openSettings() {
        if (stack.lastOrNull() == settings) return
        if (stack.isEmpty()) scrollOffset = homeScroller?.scrollY ?: scrollOffset
        hideKeyboard()
        stack += settings
        display()
    }

    private fun openClock() {
        if (stack.lastOrNull() == clockRoute) return
        stashHomeScroll()
        hideKeyboard()
        stack += clockRoute
        display()
    }
    val locale get() = appearance.locale
    fun localize(value: String) = appearance.text(value)
    private fun tr(value: String) = localize(value)
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density + .5f).toInt()
    private fun vertical() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private fun horizontal() = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun text(value: CharSequence, size: Float = 16f, color: Int = colors.text) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
    }
    private fun surface(color: Int, radius: Int = 12, line: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        line?.let { setStroke(dp(1), it) }
    }
    private fun label(value: String, onTap: (View) -> Unit): TextView = text(value, 14f, colors.accent).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(8), dp(2), dp(8), dp(2))
        isFocusable = true
        setOnClickListener { onTap(it) }
    }
    private fun readList(key: String): List<String> {
        val array = runCatching { JSONArray(state.getString(key, "[]")) }.getOrElse { JSONArray() }
        return List(array.length()) { array.optString(it) }.filter { it.isNotEmpty() }
    }
    private fun saveList(key: String, values: Collection<String>) { state.edit().putString(key, JSONArray(values).toString()).apply() }
    private fun hideKeyboard() {
        val focused = activity.currentFocus ?: return
        activity.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(focused.windowToken, 0)
        focused.clearFocus()
    }
    private fun rememberQuery() {
        val current = query.trim()
        if (current.isEmpty()) return
        history.remove(current)
        history.add(0, current)
        while (history.size > 20) history.removeAt(history.lastIndex)
        saveList("history", history)
    }

    private fun assemble(): LinearLayout {
        dialogs.dismiss()
        if (stage == null || appliedColors.dark != colors.dark) applyTheme(colors.dark)
        activity.window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(colors.background))
        popup?.dismiss()
        drawer = null
        settingsScroll = null
        worldClockTick?.let(handler::removeCallbacks)
        worldClockTick = null
        homeScroller = null
        val rootPage = stack.lastOrNull()
        val constrainColumn = !showingSplash && (rootPage == null || rootPage.startsWith("@"))
        val column = vertical().apply { isFocusableInTouchMode = true }
        val frame = object : FrameLayout(activity) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                if (constrainColumn) {
                    val available = View.MeasureSpec.getSize(widthSpec) - paddingLeft - paddingRight
                    column.layoutParams.width = available.coerceIn(0, dp(840))
                }
                super.onMeasure(widthSpec, heightSpec)
            }
        }.apply {
            val fill = if (!showingSplash && (rootPage == null || rootPage == searchRoute)) {
                colors.plainBackground
            } else colors.background
            setBackgroundColor(fill)
        }
        frame.addView(column, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL))
        stage = frame
        appliedColors = colors
        appliedLocale = appearance.languageKey
        activity.setContentView(frame)
        if (Build.VERSION.SDK_INT >= 30) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 35) activity.window.setDecorFitsSystemWindows(false)
            val barColors = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            frame.post { frame.windowInsetsController?.setSystemBarsAppearance(if (colors.dark) 0 else barColors, barColors) }
            frame.setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val keyboard = insets.getInsets(WindowInsets.Type.ime())
                frame.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
                insets
            }
            frame.requestApplyInsets()
        } else {
            @Suppress("DEPRECATION")
            activity.window.decorView.systemUiVisibility = if (colors.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION")
            activity.window.statusBarColor = colors.surface
            @Suppress("DEPRECATION")
            activity.window.navigationBarColor = colors.surface
        }
        return column
    }

    private fun display() {
        leaveDemo()
        val column = assemble()
        when (val current = stack.lastOrNull()) {
            null -> home(column)
            settings -> preferencePage(column)
            searchRoute -> searchPage(column)
            recentRoute -> recentPage(column)
            clockRoute -> clockPage(column)
            else -> catalog.byId[current]?.let { node ->
                toolbar(column, tr(node.navigationTitle.ifBlank { node.title }), null, false)
                if (node.children.isEmpty()) column.addView(renderDemo(node, colors, ::tr), LinearLayout.LayoutParams(-1, 0, 1f))
                else {
                    val content = scrollContent(column)
                    node.children.forEach { entry -> content.addView(entryRow(entry)) }
                }
            }
        }
    }

    private fun clockPage(column: LinearLayout) {
        toolbar(column, tr("世界时钟"), null, false)
        val content = scrollContent(column)
        val zones = listOf(ZoneId.systemDefault(), ZoneId.of("Asia/Shanghai"), ZoneId.of("Asia/Tokyo"),
            ZoneId.of("Europe/Paris"), ZoneId.of("America/New_York")).distinct()
        val names = android.icu.text.TimeZoneNames.getInstance(appearance.locale)
        val cities = zones.associateWith { zone -> names.getExemplarLocationName(zone.id) ?: zone.id }
        val labels = zones.associateWith { zone ->
            text(cities.getValue(zone), 16f).apply {
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = surface(colors.surface)
                content.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            }
        }
        val format = DateTimeFormatter.ofPattern("HH:mm:ss", appearance.locale)
        val tick = object : Runnable {
            override fun run() {
                labels.forEach { (zone, label) -> label.text = "${cities.getValue(zone)}\n${LocalDateTime.now(zone).format(format)}" }
                handler.postDelayed(this, 1000)
            }
        }
        worldClockTick = tick
        tick.run()
    }

    private fun toolbar(column: LinearLayout, title: String, subtitle: String?, home: Boolean) {
        val row = horizontal().apply {
            setPadding(dp(6), 0, dp(6), 0)
            setBackgroundColor(colors.surface)
            minimumHeight = dp(if (home) 50 else 48)
        }
        val leadIcon = if (home) R.drawable.jobs_nav_drawer else R.drawable.jobs_nav_back
        val leadColor = if (home) colors.text else colors.accent
        row.addView(navigationButton(leadIcon, tr(if (home) "侧滑菜单" else "返回"), leadColor) {
            if (home) showDrawer() else back()
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val names = if (home) listOf(title) else title.split("@", limit = 2)
        val titles = vertical().apply {
            gravity = Gravity.CENTER
            val titleRow = horizontal().apply { gravity = Gravity.CENTER }
            if (home) {
                titleRow.addView(ImageView(activity).apply {
                    setImageResource(logo)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    background = surface(colors.surface, 5)
                    clipToOutline = true
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(5) })
            }
            titleRow.addView(text(names.first(), 17f).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
                gravity = Gravity.CENTER
                maxLines = if (home) 1 else 2
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(-2, -2))
            addView(titleRow, LinearLayout.LayoutParams(-1, -2))
            val secondary = if (home) "JobsAndroidKotlinBaseConfigDemo" else names.getOrNull(1) ?: subtitle
            secondary?.takeIf { it.isNotBlank() }?.let {
                addView(text(it, 10f, colors.muted).apply {
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setSingleLine()
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(1) })
            }
        }
        row.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        if (home) {
            row.addView(navigationButton(R.drawable.jobs_nav_more, tr("功能菜单"), colors.text, ::functionMenu),
                LinearLayout.LayoutParams(dp(44), dp(44)))
        } else row.addView(View(activity), LinearLayout.LayoutParams(dp(44), 1))
        column.addView(row, LinearLayout.LayoutParams(-1, -2))
    }

    private fun navigationButton(icon: Int, description: String, color: Int, action: (View) -> Unit) =
        ImageButton(activity).apply {
            val shade = colors.pressed
            background = RippleDrawable(ColorStateList.valueOf(shade),
                surface(Color.TRANSPARENT, 22, colors.line), surface(Color.WHITE, 22))
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(icon)
            setColorFilter(color)
            contentDescription = description
            setOnClickListener(action)
        }

    private fun functionMenu(anchor: View) {
        val expanded = anyGroupsExpanded()
        val options = listOf(tr("搜索 Demo"), tr(if (expanded) "全部收缩" else "全部展开"), tr("设置"))
        val icons = intArrayOf(R.drawable.jobs_nav_search,
            if (expanded) R.drawable.jobs_nav_up else R.drawable.jobs_nav_down, R.drawable.jobs_nav_setting)
        choices(anchor, options, -1, icons) {
            when (it) {
                0 -> openSearch()
                1 -> toggleAllGroups()
                2 -> openSettings()
            }
        }
    }

    private fun scrollContent(column: LinearLayout, home: Boolean = false): LinearLayout {
        val scroll = ScrollView(activity).apply { isFillViewport = false; clipToPadding = false }
        val inset = if (home || stack.lastOrNull() == searchRoute) 26 else 16
        val content = vertical().apply { setPadding(dp(inset), dp(8), dp(inset), dp(20)) }
        scroll.addView(content, FrameLayout.LayoutParams(-1, -2))
        if (home && appearance.showClock) {
            val directory = FrameLayout(activity)
            directory.addView(scroll, FrameLayout.LayoutParams(-1, -1))
            val clock = CatalogFloatingClock(directory, clockPosition, tr("当前时间"), appearance.locale, colors, ::openClock) {
                appearance.showClock = false
                content.setPadding(dp(inset), dp(8), dp(inset), dp(20))
            }
            clock.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
                content.setPadding(dp(inset), bottom - top + dp(8), dp(inset), dp(20))
            }
            column.addView(directory, LinearLayout.LayoutParams(-1, 0, 1f))
        } else column.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        if (home) homeScroller = scroll
        return content
    }

    private fun home(column: LinearLayout) {
        toolbar(column, tr("功能实验室"), null, true)
        val content = scrollContent(column, home = true)
        val groups = orderedGroups()
        val favorites = pinnedEntries.mapNotNull(catalog.byId::get)
        var number = 0
        if (favorites.isNotEmpty()) content.addView(groupCard(tr("已置顶"), ++number, favorites, true, pinnedCard = true))
        for (group in groups) {
            val items = group.children.filterNot { it.id in pinnedEntries }
            if (items.isEmpty()) continue
            content.addView(groupCard(tr(group.title), ++number, items, group.id in expanded, onToggle = {
                stashHomeScroll()
                if (!expanded.add(group.id)) expanded.remove(group.id)
                saveList("expanded", expanded)
                display()
            }, onLongPress = { groupOptions(group) }))
        }
        val scroller = homeScroller
        scroller?.post { scroller.scrollTo(0, scrollOffset) }
    }

    private fun stashHomeScroll() {
        scrollOffset = homeScroller?.scrollY ?: scrollOffset
    }

    private fun orderedGroups(): List<CatalogNode> =
        (pinned + order + catalog.groups.map(CatalogNode::id)).distinct()
            .mapNotNull { id -> catalog.groups.find { it.id == id } }

    private fun anyGroupsExpanded() = expanded.isNotEmpty()

    private fun toggleAllGroups() {
        stashHomeScroll()
        if (anyGroupsExpanded()) expanded.clear() else expanded.addAll(catalog.groups.map(CatalogNode::id))
        saveList("expanded", expanded)
        display()
    }

    private fun openSearch() {
        stashHomeScroll()
        query = ""
        focusSearch = true
        stack += searchRoute
        display()
    }

    private fun openRecent() {
        stashHomeScroll()
        stack += recentRoute
        display()
    }

    private fun recentPage(column: LinearLayout) {
        toolbar(column, tr("最近浏览"), null, false)
        val body = scrollContent(column)
        val entries = recents.mapNotNull(catalog.byId::get)
        if (entries.isEmpty()) body.addView(section(tr("暂无记录")))
        entries.forEach { body.addView(entryRow(it)) }
    }

    private fun searchPage(column: LinearLayout) {
        val controls = horizontal().apply {
            setBackgroundColor(colors.surface)
            setPadding(dp(16), dp(5), dp(16), dp(5))
        }
        val field = EditText(activity).apply {
            hint = tr("输入关键词搜索 Demo")
            activity.getDrawable(R.drawable.jobs_nav_search)?.let { icon ->
                icon.setTint(colors.muted)
                setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
                compoundDrawablePadding = dp(8)
            }
            setText(query)
            setTextColor(colors.text)
            setHintTextColor(colors.muted)
            textSize = 16f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(12), 0, dp(12), 0)
            minHeight = dp(48)
            background = surface(colors.surface, 10, colors.line)
        }
        controls.addView(field, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(label(tr("取消")) { hideKeyboard(); back() })
        column.addView(controls)
        val content = scrollContent(column)

        fun refresh() {
            content.removeAllViews()
            if (query.isBlank()) {
                if (history.isEmpty()) {
                    content.addView(vertical().apply {
                        gravity = Gravity.CENTER
                        setPadding(0, dp(24), 0, dp(16))
                        addView(CatalogIcon(activity, "magnifyingglass", colors.muted), LinearLayout.LayoutParams(dp(30), dp(30)))
                        addView(text(tr("暂无搜索历史"), 18f).apply {
                            gravity = Gravity.CENTER
                            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        }, LinearLayout.LayoutParams(-1, -2))
                        addView(text(tr("输入关键词，查找 Demo。"), 15f, colors.accent).apply {
                            gravity = Gravity.CENTER
                        }, LinearLayout.LayoutParams(-1, -2))
                        setOnClickListener {
                            field.requestFocus()
                            activity.getSystemService(InputMethodManager::class.java)?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
                        }
                    })
                    return
                }
                val header = horizontal()
                header.addView(section(tr("搜索历史")), LinearLayout.LayoutParams(0, -2, 1f))
                header.addView(label(tr("清空")) { confirmClearSearch { refresh() } })
                content.addView(header)
                history.forEach { value ->
                    val row = horizontal()
                    row.addView(label(value) { field.setText(value) }.apply {
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                    row.addView(android.widget.ImageButton(activity).apply {
                        setImageResource(android.R.drawable.ic_menu_delete)
                        setColorFilter(colors.danger)
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        contentDescription = tr("删除") + " " + value
                        setOnClickListener {
                            history.remove(value)
                            saveList("history", history)
                            refresh()
                        }
                    }, LinearLayout.LayoutParams(dp(48), dp(48)))
                    content.addView(row)
                }
                return
            }
            val matches = catalog.search(query, ::tr).map(CatalogNode::id).toSet()
            val favorites = pinnedEntries.filter { it in matches }.mapNotNull(catalog.byId::get)
            var number = 0
            if (pinnedEntries.isNotEmpty()) {
                number++
                if (favorites.isNotEmpty()) content.addView(groupCard(tr("已置顶"), number, favorites, true, query, pinnedCard = true))
            }
            fun collect(entries: List<CatalogNode>): List<CatalogNode> = entries.flatMap {
                if (it.id in matches && it.id !in pinnedEntries) listOf(it) else collect(it.children)
            }
            for (group in orderedGroups()) {
                if (group.children.all { it.id in pinnedEntries }) continue
                number++
                val results = collect(group.children)
                if (results.isNotEmpty()) content.addView(groupCard(tr(group.title), number, results, true, query))
            }
            if (content.childCount == 0) content.addView(section(tr("没有搜索结果")))
        }

        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                query = s?.toString().orEmpty()
                refresh()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        field.setOnEditorActionListener { _, action, _ ->
            if (action != EditorInfo.IME_ACTION_SEARCH) false
            else { rememberQuery(); hideKeyboard(); true }
        }
        refresh()
        if (focusSearch) {
            focusSearch = false
            field.requestFocus()
            field.post {
                if (field.isAttachedToWindow) {
                    activity.getSystemService(InputMethodManager::class.java)?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
                }
            }
        }
    }

    private fun groupCard(
        title: String,
        number: Int,
        entries: List<CatalogNode>,
        open: Boolean,
        keyword: String = "",
        pinnedCard: Boolean = false,
        onToggle: (() -> Unit)? = null,
        onLongPress: (() -> Unit)? = null
    ): LinearLayout = vertical().apply {
        background = surface(groupBackground, 14)
        clipToOutline = true
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        val header = horizontal().apply {
            minimumHeight = dp(64)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            if (onToggle != null) {
                isFocusable = true
                setOnClickListener { onToggle() }
            }
            if (onLongPress != null) setOnLongClickListener { onLongPress(); true }
        }
        val copy = vertical()
        val headline = horizontal()
        headline.addView(text(number.toString(), 13f, colors.accent).apply {
            gravity = Gravity.CENTER
            background = surface(android.graphics.Color.TRANSPARENT, 22, colors.accent)
        }, LinearLayout.LayoutParams(dp(22), dp(22)))
        val heading = android.text.TextUtils.concat(highlight(title, keyword), "   (${entries.size})")
        headline.addView(text(heading, 17f).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        copy.addView(headline, LinearLayout.LayoutParams(-1, -2))
        val state = tr(if (pinnedCard) "已置顶" else if (open) "已展开" else "点击展开")
        val count = tr("示例数：%d").replace("%d", entries.size.toString())
        copy.addView(text("$count · $state", 13f, colors.muted).apply { setPadding(dp(30), dp(4), 0, 0) })
        header.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(text(if (open) "⌄" else "›", 22f, colors.muted).apply { setPadding(dp(12), 0, 0, 0) })
        addView(header)
        if (open) {
            var previous = ""
            entries.forEach { entry ->
                if (entry.section.isNotBlank() && entry.section != previous) {
                    previous = entry.section
                    addView(section(tr(previous)).apply { setPadding(dp(18), dp(5), 0, dp(5)) })
                }
                if (childCount > 1 && entry.section.isEmpty()) {
                    addView(View(activity).apply { setBackgroundColor(colors.line) },
                        LinearLayout.LayoutParams(-1, dp(1)).apply {
                            marginStart = dp(50)
                            marginEnd = dp(8)
                        })
                }
                addView(entryRow(entry, keyword, inGroup = true))
            }
            setPadding(0, 0, 0, dp(6))
        }
    }

    private val groupBackground get() = colors.groupBackground

    private fun highlight(label: String, keyword: String): CharSequence {
        val styled = android.text.SpannableString(label)
        for (token in java.text.Normalizer.normalize(keyword, java.text.Normalizer.Form.NFKC).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            var start = label.indexOf(token, ignoreCase = true)
            while (start >= 0) {
                val end = start + token.length
                styled.setSpan(android.text.style.BackgroundColorSpan(colors.matchBackground), start, end, 0)
                styled.setSpan(android.text.style.ForegroundColorSpan(colors.matchText), start, end, 0)
                start = label.indexOf(token, end, ignoreCase = true)
            }
        }
        return styled
    }

    private fun section(value: String) = text(value, 13f, colors.muted).apply {
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(3), dp(9), 0, dp(5))
    }

    private fun entryRow(entry: CatalogNode, keyword: String = "", inGroup: Boolean = false): View = horizontal().apply {
        minimumHeight = dp(56)
        setPadding(dp(if (inGroup) 16 else 12), dp(8), dp(if (inGroup) 16 else 12), dp(8))
        val fill = if (inGroup) groupBackground else colors.surface
        val pressed = colors.pressed
        background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(pressed), surface(fill, 0), null)
        isFocusable = true
        setOnClickListener { open(entry.id) }
        addView(CatalogIcon(activity, entry.icon, colors.accent), LinearLayout.LayoutParams(dp(22), dp(22)))
        val copy = vertical().apply {
            setPadding(dp(12), 0, dp(10), 0)
            addView(text(highlight(tr(entry.title), keyword), 17f).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            val subtitle = entry.subtitle.takeUnless { it.isBlank() || it == entry.swiftType || it == entry.id }
            subtitle?.let { addView(text(highlight(tr(it), keyword), 13f, colors.muted)) }
        }
        addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        addView(text("›", 22f, colors.muted))
        if (inGroup) setOnLongClickListener {
            val isPinned = entry.id in pinnedEntries
            dialogs.builder(activity, colors.dark)
                .setItems(arrayOf(tr(if (isPinned) "取消置顶" else "置顶"))) { _, _ ->
                    stashHomeScroll()
                    if (pinnedEntries.remove(entry.id)) {
                        catalog.groups.firstOrNull { entry in it.children }?.let { expanded.add(it.id) }
                        saveList("expanded", expanded)
                    } else {
                        pinnedEntries.add(0, entry.id)
                        if (stack.isEmpty()) scrollOffset = 0
                    }
                    saveList("pinned-entries", pinnedEntries)
                    display()
                }.show()
            true
        }
    }

    private fun groupOptions(group: CatalogNode) {
        val isPinned = group.id in pinned
        dialogs.builder(activity, colors.dark).setTitle(tr(group.title)).setItems(arrayOf(tr(if (isPinned) "取消置顶" else "置顶"), tr("上移"))) { _, option ->
            if (option == 0) {
                if (isPinned) pinned.remove(group.id) else pinned.add(0, group.id)
                saveList("pinned", pinned)
            } else {
                order.remove(group.id)
                order.add(0, group.id)
                saveList("order", order)
            }
            stashHomeScroll()
            display()
        }.show()
    }

    private fun preferencePage(column: LinearLayout) {
        toolbar(column, tr("设置"), null, false)
        val container = scrollContent(column)
        settingsScroll = container.parent as? ScrollView
        val general = settingsCard(container)
        settingRow(general, tr(if (appearance.launchSplash) "下次开屏：开" else "下次开屏：关")) {
            appearance.launchSplash = !appearance.launchSplash
            refreshSettings()
        }
        settingRow(general, tr(if (appearance.returnToTop) "返回：回顶部并刷新" else "返回：保持原样")) {
            appearance.returnToTop = !appearance.returnToTop
            refreshSettings()
        }
        settingRow(general, tr(if (appearance.showClock) "悬浮时间：开" else "悬浮时间：关")) {
            appearance.showClock = !appearance.showClock
            refreshSettings()
        }
        val theme = when (appearance.theme) {
            ShellTheme.SYSTEM -> "主题切换：跟随系统"
            ShellTheme.LIGHT -> "主题切换：白天"
            ShellTheme.DARK -> "主题切换：黑夜"
        }
        settingRow(general, tr(theme)) {
            val options = ShellTheme.entries
            appearance.theme = options[(appearance.theme.ordinal + 1) % options.size]
            refreshSettings()
        }
        settingRow(general, tr("返回首页时收缩分组"), if (appearance.collapseOnReturn) "✓" else "") {
            appearance.collapseOnReturn = !appearance.collapseOnReturn
            refreshSettings()
        }

        val language = settingsCard(container)
        val currentLanguage = appearance.languages.first { it.key == appearance.language }
        settingRow(language, tr("应用语言：%@").replace("%@", appearance.languageLabel(currentLanguage)),
            tr(if (settingsLanguagesExpanded) "收起" else "展开")) {
            settingsLanguagesExpanded = !settingsLanguagesExpanded
            refreshSettings()
        }
        if (settingsLanguagesExpanded) {
            appearance.languages.forEach { candidate ->
                settingRow(language, appearance.languageLabel(candidate), if (candidate == currentLanguage) "✓" else "") {
                    appearance.language = candidate.key
                    refreshSettings()
                }
            }
        }
        val historySettings = settingsCard(container)
        settingRow(historySettings, "${tr("清空")} · ${tr("搜索历史")}", history.size.toString()) {
            confirmClearSearch(::refreshSettings)
        }
    }

    private fun refreshSettings() {
        val offset = settingsScroll?.scrollY ?: 0
        display()
        settingsScroll?.let { view -> view.post { view.scrollTo(0, offset) } }
    }

    private fun settingsCard(container: LinearLayout): LinearLayout = vertical().apply {
        background = surface(colors.surface)
        clipToOutline = true
        container.addView(this, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(6)
            bottomMargin = dp(12)
        })
    }

    private fun confirmClearSearch(onCleared: () -> Unit) {
        if (history.isEmpty()) return
        dialogs.builder(activity, colors.dark)
            .setTitle(tr("确认清空搜索历史？"))
            .setNegativeButton(tr("清空")) { _, _ ->
                history.clear()
                saveList("history", history)
                onCleared()
            }
            .setPositiveButton(tr("取消"), null)
            .show()
    }
    private fun settingRow(card: LinearLayout, title: String, value: String = "", action: () -> Unit) {
        if (card.childCount > 0) {
            card.addView(View(activity).apply { setBackgroundColor(colors.line) },
                LinearLayout.LayoutParams(-1, 1).apply { marginStart = dp(16) })
        }
        card.addView(horizontal().apply {
            setPadding(dp(16), dp(9), dp(16), dp(9))
            minimumHeight = dp(52)
            val shade = colors.pressed
            background = RippleDrawable(ColorStateList.valueOf(shade), surface(colors.surface, 0), null)
            addView(text(title, 15f), LinearLayout.LayoutParams(0, -2, 1f))
            if (value.isNotEmpty()) {
                addView(text(value, 13f, colors.accent),
                    LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10) })
            }
            contentDescription = if (value.isEmpty()) title else "$title, $value"
            isFocusable = true
            setOnClickListener { action() }
        })
    }
    private fun choices(anchor: View, labels: List<String>, selected: Int, icons: IntArray? = null, pick: (Int) -> Unit) {
        popup?.dismiss()
        val measure = text("", 16f).paint
        val maxWidth = (stage?.width ?: activity.resources.displayMetrics.widthPixels) - dp(16)
        val width = min(kotlin.math.ceil(labels.maxOf { measure.measureText(it).toDouble() }).toInt() + dp(58), maxWidth)
        val menu = ListPopupWindow(activity).apply {
            anchorView = anchor
            setDropDownGravity(Gravity.END)
            setWidth(width)
            setBackgroundDrawable(surface(colors.surface, 12, colors.line))
            inputMethodMode = ListPopupWindow.INPUT_METHOD_NOT_NEEDED
            isModal = true
            setOnDismissListener { popup = null }
            setAdapter(object : BaseAdapter() {
                override fun getCount() = labels.size
                override fun getItem(position: Int) = labels[position]
                override fun getItemId(position: Int) = position.toLong()
                override fun getView(position: Int, reusable: View?, parent: ViewGroup): View = horizontal().apply {
                    setPadding(dp(12), dp(5), dp(12), dp(5))
                    minimumHeight = dp(44)
                    icons?.let {
                        addView(ImageView(activity).apply {
                            setImageResource(it[position])
                            setColorFilter(colors.text)
                            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(10) })
                    }
                    val chosen = position == selected
                    val title = if (chosen) "✓  ${labels[position]}" else labels[position]
                    addView(text(title, 16f, if (chosen) colors.accent else colors.text), LinearLayout.LayoutParams(-1, -2))
                }
            })
            setOnItemClickListener { _, _, index, _ ->
                dismiss()
                pick(index)
            }
        }
        popup = menu
        menu.show()
        if (selected >= 0) menu.setSelection(selected)
    }

    private fun drawerWidth(available: Int) = minOf(available / 2, dp(360))

    private fun showDrawer() {
        if (drawer != null) return
        val host = stage ?: return
        val menu = vertical().apply {
            setBackgroundColor(colors.surface)
            isClickable = true
        }
        val panel = ScrollView(activity).apply {
            isFillViewport = true
            addView(menu)
        }
        // The replacement root receives its size and insets after a theme rebuild.
        val overlay = object : FrameLayout(activity) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                panel.layoutParams.width = drawerWidth(View.MeasureSpec.getSize(widthSpec))
                super.onMeasure(widthSpec, heightSpec)
            }
        }.apply {
            setBackgroundColor(0x55000000)
            contentDescription = tr("关闭侧滑菜单")
            setOnClickListener { closeDrawer() }
        }
        val header = vertical().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(8), dp(16), dp(8), 0)
            addView(ImageView(activity).apply {
                setImageResource(logo)
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = surface(colors.surface, 12)
                clipToOutline = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(52), dp(52)))
            @Suppress("DEPRECATION")
            val installTime = activity.packageManager.getPackageInfo(activity.packageName, 0).firstInstallTime
            val date = java.text.SimpleDateFormat("yyyy.MM.dd HH:mm:ss", Locale.ROOT).format(Date(installTime))
            addView(text(date, 12f, colors.muted).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.MONOSPACE
                setSingleLine()
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        menu.addView(header, LinearLayout.LayoutParams(-1, dp(110)))
        drawerRow(menu, tr("最近浏览"), R.drawable.jobs_nav_recent, ::openRecent)
        drawerRow(menu, tr("设置"), R.drawable.jobs_nav_setting, ::openSettings)
        val width = drawerWidth(host.width - host.paddingLeft - host.paddingRight)
        overlay.addView(panel, FrameLayout.LayoutParams(0, -1, Gravity.START))
        host.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        drawer = overlay
        if (width > 0) {
            panel.translationX = -width.toFloat()
            panel.animate().translationX(0f).setDuration(210).start()
        }
    }

    private fun drawerRow(menu: LinearLayout, title: String, icon: Int, action: () -> Unit) {
        menu.addView(horizontal().apply {
            val shade = colors.pressed
            background = RippleDrawable(ColorStateList.valueOf(shade), surface(colors.surface, 0), null)
            setPadding(dp(16), dp(5), dp(12), dp(5))
            minimumHeight = dp(64)
            addView(ImageView(activity).apply {
                setImageResource(icon)
                setColorFilter(colors.accent)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(10) })
            addView(text(title, 15f), LinearLayout.LayoutParams(0, -2, 1f))
            addView(text("›", 21f, colors.muted))
            isFocusable = true
            contentDescription = title
            setOnClickListener {
                closeDrawer()
                action()
            }
        }, LinearLayout.LayoutParams(-1, -2))
    }
    private fun closeDrawer() { drawer?.let { stage?.removeView(it) }; drawer = null }
    private fun showSplash(resume: Boolean = false) {
        val frame = assemble()
        frame.gravity = Gravity.CENTER
        val host = stage ?: return
        val cover = ImageView(activity).apply { setImageResource(splash); scaleType = ImageView.ScaleType.CENTER_CROP; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        host.addView(cover, 0, FrameLayout.LayoutParams(-1, -1))
        val skip = label(tr("跳过")) { finishSplash() }.apply {
            background = surface(colors.surface)
            tag = "splash-skip"
        }
        frame.addView(FrameLayout(activity).apply { addView(skip, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)) }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(12); marginEnd = dp(16) })
        showingSplash = true
        if (!resume) splashDeadline = SystemClock.elapsedRealtime() + 3000
        handler.removeCallbacks(splashTicker)
        handler.post(splashTicker)
    }
    private fun finishSplash() { showingSplash = false; handler.removeCallbacks(splashTicker); display() }

    private companion object {
        const val settings = "@settings"
        const val searchRoute = "@search"
        const val recentRoute = "@recent"
        const val clockRoute = "@clock"
    }
}
