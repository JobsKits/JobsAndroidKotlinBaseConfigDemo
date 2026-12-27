package com.jobs.messages

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

/** 列表、双列网格、编辑和删除确认由弹窗管理。业务持久化由宿主回调处理。 */
class JobsMessagesDialog(
    private val host: Activity,
    private val palette: Palette,
    private val localize: (String) -> String,
    messages: List<JobsMessageItem>
) {
    data class Palette(
        val background: Int,
        val surface: Int,
        val text: Int,
        val secondary: Int,
        val border: Int,
        val accent: Int
    )

    private companion object {
        val DELETE_RED = 0xffb42335.toInt()
        val CHECK_GREEN = 0xff208345.toInt()
    }

    private val messages = messages.toMutableList()
    private val selected = linkedSetOf<String>()
    private val dialog = Dialog(host).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
    }
    private var confirmation: Dialog? = null
    private var longPressEnabled = true
    private var editing = false
    private var grid = false
    private var deleteAction: ((List<JobsMessageItem>) -> Unit)? = null
    private var pinAction: ((JobsMessageItem, Boolean) -> Unit)? = null
    private lateinit var scrolling: ScrollView
    private lateinit var rows: LinearLayout
    private lateinit var layoutButton: ImageButton
    private lateinit var editButton: ImageButton
    private lateinit var deleteButton: ImageButton

    fun byLongPressEnabled(value: Boolean) = apply { longPressEnabled = value }

    fun onDelete(action: (List<JobsMessageItem>) -> Unit) = apply { deleteAction = action }

    fun onPin(action: (JobsMessageItem, Boolean) -> Unit) = apply { pinAction = action }

    fun show() {
        if (host.isFinishing || host.isDestroyed || dialog.isShowing) return
        val panel = column()
        panel.background = shape(palette.background, 0, 18)
        panel.setPadding(dp(12), dp(12), dp(12), dp(12))
        panel.addView(toolbar(), LayoutParams(-1, -2))
        scrolling = ScrollView(host)
        rows = column()
        scrolling.addView(rows, FrameLayout.LayoutParams(-1, -2))
        panel.addView(scrolling, LayoutParams(-1, 0, 1f))
        dialog.setContentView(panel)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            val metrics = host.resources.displayMetrics
            setLayout(minOf(dp(700), metrics.widthPixels), (metrics.heightPixels * 0.86f).roundToInt())
        }
        renderRows()
    }

    fun dismiss() {
        confirmation?.dismiss()
        dialog.dismiss()
    }

    private fun toolbar(): LinearLayout {
        val bar = horizontal()
        val heading = label(localize("进阶系统消息页面"), 18, palette.text).apply {
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        bar.addView(heading, LayoutParams(0, -2, 1f))
        layoutButton = icon(android.R.drawable.ic_menu_gallery, "切换网格", palette.accent) {
            grid = !grid
            renderRows()
        }
        editButton = icon(android.R.drawable.ic_menu_edit, "编辑", palette.accent) {
            editing = !editing
            selected.clear()
            renderRows()
        }
        deleteButton = icon(R.drawable.jobs_message_delete, "删除所选", Color.WHITE, DELETE_RED) {
            confirmDelete(messages.filter { it.id in selected })
        }
        val close = icon(android.R.drawable.ic_menu_close_clear_cancel, "关闭", palette.secondary, run = ::dismiss)
        for (button in listOf(layoutButton, editButton, deleteButton, close)) {
            bar.addView(button, LayoutParams(dp(44), dp(48)).apply { marginStart = dp(2) })
        }
        return bar
    }

    private fun refreshToolbar() {
        layoutButton.setImageResource(if (grid) android.R.drawable.ic_menu_agenda else android.R.drawable.ic_menu_gallery)
        layoutButton.contentDescription = localize(if (grid) "切换列表" else "切换网格")
        editButton.setImageResource(if (editing) R.drawable.jobs_message_done else android.R.drawable.ic_menu_edit)
        editButton.contentDescription = localize(if (editing) "完成" else "编辑")
        deleteButton.visibility = if (editing) View.VISIBLE else View.GONE
        deleteButton.isEnabled = selected.isNotEmpty()
        deleteButton.alpha = if (selected.isEmpty()) 0.5f else 1f
    }

    private fun renderRows() {
        val scrollPosition = scrolling.scrollY
        refreshToolbar()
        rows.removeAllViews()
        val ordered = messages.sortedByDescending { it.isPinned }
        if (ordered.isEmpty()) {
            rows.addView(label(localize("暂无数据"), 15, palette.secondary))
        } else if (grid) {
            for (pair in ordered.chunked(2)) {
                val lane = horizontal()
                rows.addView(lane, rowLayout())
                lane.addView(row(pair.first()), rowLayout(0, 1f))
                val second = pair.getOrNull(1)?.let(::row) ?: View(host)
                lane.addView(second, rowLayout(0, 1f).apply { marginStart = dp(8) })
            }
        } else {
            ordered.forEach { rows.addView(row(it), rowLayout()) }
        }
        scrolling.post { scrolling.scrollTo(0, scrollPosition) }
    }

    private fun row(item: JobsMessageItem): View {
        val content = horizontal().apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            minimumHeight = dp(if (grid) 108 else 72)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = shape(palette.surface, palette.border, 12)
        }
        if (editing) {
            val checked = item.id in selected
            val factory = item.selectorFactory
            val selector = if (factory == null) defaultSelector(item, checked)
                else factory.create(host, item, checked)
            if (selector != null) {
                selector.setOnClickListener { toggleSelection(item) }
                content.addView(selector, LayoutParams(dp(40), dp(48)).apply { marginEnd = dp(5) })
            }
        }
        val display = item.rowFactory?.create(host, item) ?: defaultRow(item)
        content.addView(display, LayoutParams(0, -2, 1f))
        content.setOnClickListener { onRowTap(item) }
        if (editing) return content
        if (longPressEnabled) {
            content.setOnLongClickListener { anchor ->
                showRowMenu(anchor, item)
                true
            }
        }
        val actions = item.swipeActions ?: listOf(
            JobsMessageAction(localize("删除")).byBackground(DELETE_RED).onTap(::requestDelete)
        )
        return if (actions.isEmpty()) content else swipeRow(content, item, actions)
    }

    private fun swipeRow(content: View, item: JobsMessageItem, actions: List<JobsMessageAction>): View {
        val tray = HorizontalScrollView(host)
        val buttons = horizontal()
        tray.addView(buttons, FrameLayout.LayoutParams(-2, -1))
        val row = MessageSwipeRow(host, content, tray, dp(minOf(244, actions.size * 86)))
        for (entry in actions) {
            val color = entry.background.takeUnless { it == 0 } ?: DELETE_RED
            val button = action(entry.title, entry.tint, color) {
                row.closeTray()
                entry.callback?.let { callback ->
                    callback(item)
                    if (dialog.isShowing) renderRows()
                }
            }
            if (entry.icon != 0) {
                button.setCompoundDrawablesWithIntrinsicBounds(0, entry.icon, 0, 0)
                button.compoundDrawableTintList = ColorStateList.valueOf(entry.tint)
            }
            buttons.addView(button, LayoutParams(dp(86), -1))
        }
        return row
    }

    private fun defaultRow(item: JobsMessageItem) = column().apply {
        val prefix = if (item.isPinned) "📌 " else ""
        addView(label(prefix + item.title, 16, palette.text).apply { setTypeface(null, Typeface.BOLD) })
        if (item.summary.isNotEmpty()) {
            addView(label(item.summary, 14, palette.secondary).apply {
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
            })
        }
    }

    private fun defaultSelector(item: JobsMessageItem, checked: Boolean) = CheckBox(host).apply {
        isChecked = checked
        contentDescription = localize("选择") + " " + item.title
        buttonTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(CHECK_GREEN, palette.secondary)
        )
    }

    private fun toggleSelection(item: JobsMessageItem) {
        if (!selected.add(item.id)) selected.remove(item.id)
        renderRows()
    }

    private fun onRowTap(item: JobsMessageItem) {
        val tap = item.tap
        when {
            editing -> toggleSelection(item)
            tap != null -> tap(item)
            else -> Toast.makeText(host, item.summary.ifEmpty { item.title }, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRowMenu(anchor: View, item: JobsMessageItem) {
        val popup = PopupMenu(host, anchor)
        popup.menu.add(0, 1, 0, localize(if (item.isPinned) "取消置顶" else "置顶"))
        popup.menu.add(0, 2, 1, localize("删除"))
        popup.setOnMenuItemClickListener { option ->
            if (option.itemId == 1) {
                item.byPinned(!item.isPinned)
                pinAction?.invoke(item, item.isPinned)
                renderRows()
            } else {
                requestDelete(item)
            }
            true
        }
        popup.show()
    }

    fun requestDelete(message: JobsMessageItem) {
        if (dialog.isShowing && message in messages) confirmDelete(listOf(message))
    }

    private fun confirmDelete(targets: List<JobsMessageItem>) {
        if (targets.isEmpty() || confirmation != null) return
        val prompt = Dialog(host)
        confirmation = prompt
        prompt.requestWindowFeature(Window.FEATURE_NO_TITLE)
        prompt.setOnDismissListener { confirmation = null }
        val content = column().apply {
            setPadding(dp(16), dp(15), dp(16), dp(16))
            background = shape(palette.surface, 0, 14)
        }
        content.addView(label(localize("确认删除消息？"), 17, palette.text).apply {
            setTypeface(null, Typeface.BOLD)
        })
        val actions = horizontal().apply { layoutDirection = View.LAYOUT_DIRECTION_LTR }
        val deleteButton = action(localize("删除"), Color.WHITE, DELETE_RED) {
            prompt.dismiss()
            messages.removeAll(targets.toSet())
            targets.forEach { selected.remove(it.id) }
            renderRows()
            deleteAction?.invoke(targets.toList())
        }
        actions.addView(deleteButton, LayoutParams(0, dp(48), 1f))
        val cancel = action(localize("取消"), palette.text, palette.background, prompt::dismiss)
        actions.addView(cancel, LayoutParams(0, dp(48), 1f).apply { marginStart = dp(10) })
        content.addView(actions, rowLayout())
        prompt.setContentView(content)
        prompt.show()
        prompt.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(minOf(dp(320), host.resources.displayMetrics.widthPixels - dp(24)), -2)
        }
    }

    private fun dp(size: Int) = (size * host.resources.displayMetrics.density).roundToInt()

    private fun column() = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }

    private fun horizontal() = LinearLayout(host).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun rowLayout(width: Int = -1, weight: Float = 0f) =
        LayoutParams(width, -2, weight).apply { topMargin = dp(8) }

    private fun label(title: String, size: Int, color: Int) = TextView(host).apply {
        text = title
        textSize = size.toFloat()
        setTextColor(color)
    }

    private fun icon(resource: Int, label: String, color: Int, fill: Int = 0, run: () -> Unit) =
        ImageButton(host).apply {
            setImageResource(resource)
            setColorFilter(color)
            contentDescription = localize(label)
            background = shape(fill, 0, 9)
            setOnClickListener { run() }
        }

    private fun action(title: String, color: Int, fill: Int, run: () -> Unit) = Button(host).apply {
        isAllCaps = false
        text = title
        setTextColor(color)
        setPadding(dp(3), dp(2), dp(3), dp(2))
        maxLines = 2
        background = shape(fill, 0, 8)
        setOnClickListener { run() }
    }

    private fun shape(color: Int, border: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (border != 0) setStroke(dp(1), border)
    }
}
