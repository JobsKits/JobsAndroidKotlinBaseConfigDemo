package com.jobs.androidkotlin.demos

import com.jobs.clipboard.JobsClipboard
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt
import kotlin.random.Random

internal object ControlLabs {
    val IDS = setOf("JobsButtonDemoVC", "UIButtonDemoVC", "UIButtonBackgroundColorDemoVC", "UITextFieldDemoVC", "UITextViewDemoVC",
        "JobsHandwritingDemoVC", "EmptyTableViewDemoVC", "UITableViewCellCornerDemoVC", "EmptyCollectionViewDemoVC",
        "JobsSwiftSearcherDemoVC", "JobsContextMenuDemoVC", "JobsButtonCoverCellDemoListVC.tableView", "JobsButtonCoverCellDemoListVC.collectionView",
        "KeyboardDemoVC", "JobsControlEventsDemoVC", "JobsSwiftNumberStepperDemoVC", "JobsSwiftGraphicCaptchaDemoVC", "ToastDemoVC",
        "UIAlertDemoVC", "JobsClipboardCueDemoVC", "UILabelScrollingDemoVC", "JobsLabelBehaviorDemoVC", "JobsInteractiveLabelDemoVC", "JobsBulletTextDemoVC",
        "JobsViewPushDemoVC", "JobsNavigationDemoVC", "JobsSideDrawerDemoVC", "SafetyPushDemoVC", "SafetyPresentDemoVC", "JobsScreenshotProtectionDemoVC")

    fun render(panel: DemoPanel, id: String) {
        when (id) {
            "JobsButtonDemoVC", "UIButtonDemoVC", "UIButtonBackgroundColorDemoVC", "JobsControlEventsDemoVC" -> buttons(panel)
            "UITextFieldDemoVC", "UITextViewDemoVC", "KeyboardDemoVC" -> inputs(panel, id)
            "JobsHandwritingDemoVC" -> draw(panel)
            "EmptyTableViewDemoVC", "UITableViewCellCornerDemoVC", "EmptyCollectionViewDemoVC",
            "JobsButtonCoverCellDemoListVC.tableView", "JobsButtonCoverCellDemoListVC.collectionView" -> lists(panel, id)
            "JobsSwiftSearcherDemoVC" -> search(panel)
            "JobsContextMenuDemoVC", "JobsInteractiveLabelDemoVC" -> context(panel, id)
            "JobsSwiftNumberStepperDemoVC" -> stepper(panel)
            "JobsSwiftGraphicCaptchaDemoVC" -> captcha(panel)
            "ToastDemoVC", "UIAlertDemoVC" -> dialogs(panel, id)
            "JobsClipboardCueDemoVC" -> clipboard(panel)
            "UILabelScrollingDemoVC", "JobsLabelBehaviorDemoVC", "JobsBulletTextDemoVC" -> labels(panel, id)
            "JobsViewPushDemoVC", "JobsNavigationDemoVC", "JobsSideDrawerDemoVC", "SafetyPushDemoVC", "SafetyPresentDemoVC" -> navigation(panel, id)
            "JobsScreenshotProtectionDemoVC" -> screenshotGuard(panel)
        }
    }
    private fun listen(input: EditText, changed: (String) -> Unit) {
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = changed(s?.toString().orEmpty())
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }
    private fun buttons(panel: DemoPanel) {
        val state = panel.caption("事件")
        var active = false
        var count = 0
        val sample = panel.action("点击示例按钮") { state.text = "${panel.localize("短按")} · ${++count}" }
        sample.setOnLongClickListener { state.text = panel.localize("长按"); true }
        sample.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) state.text = panel.localize("按下")
            false
        }
        panel.pair("切换选中状态" to {
            active = !active
            sample.background = panel.ui.ripple(if (active) panel.ui.colors.danger else panel.ui.colors.accent)
            state.text = panel.localize(if (active) "已选中" else "未选中")
        }, "启用 / 禁用" to {
            sample.isEnabled = !sample.isEnabled
            sample.alpha = if (sample.isEnabled) 1f else .55f
            state.text = panel.localize(if (sample.isEnabled) "已启用" else "已禁用")
        })
    }
    private fun inputs(panel: DemoPanel, id: String) {
        val multiline = id == "UITextViewDemoVC"
        val normal = panel.field("输入文本").apply {
            inputType = InputType.TYPE_CLASS_TEXT or if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0
            if (multiline) { minLines = 4; gravity = Gravity.START or Gravity.TOP }
            filters = arrayOf(InputFilter.LengthFilter(if (multiline) 200 else 50))
        }
        val status = panel.caption("${panel.localize("字符数")} 0")
        listen(normal) { status.text = "${panel.localize("字符数")} ${it.length}" }
        if (!multiline) {
            panel.field("电子邮件").inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            panel.field("数字").inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        panel.pair("清空输入" to { normal.setText("") }, "收起键盘" to {
            panel.activity.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(normal.windowToken, 0)
            normal.clearFocus()
        })
    }
    private class Drawing(private val panel: DemoPanel) : View(panel.activity) {
        private val strokes = mutableListOf<Path>()
        private var current: Path? = null
        private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = panel.ui.colors.accent
            style = Paint.Style.STROKE
            strokeWidth = panel.ui.dp(4).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        init { background = panel.ui.border(panel.ui.colors.surface); contentDescription = panel.localize("手写区域") }
        override fun onDraw(canvas: Canvas) { super.onDraw(canvas); strokes.forEach { canvas.drawPath(it, brush) }; current?.let { canvas.drawPath(it, brush) } }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    current = Path().apply { moveTo(event.x, event.y); lineTo(event.x + .1f, event.y) }
                }
                MotionEvent.ACTION_MOVE -> current?.lineTo(event.x, event.y)
                MotionEvent.ACTION_UP -> { current?.let(strokes::add); current = null; performClick() }
                MotionEvent.ACTION_CANCEL -> current = null
                else -> return false
            }
            invalidate()
            return true
        }
        override fun performClick(): Boolean { super.performClick(); return true }
        fun undo() { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex); invalidate() }
        fun clear() { strokes.clear(); current = null; invalidate() }
    }
    private fun draw(panel: DemoPanel) {
        val sheet = Drawing(panel)
        sheet.layoutParams = panel.layoutParams(panel.ui.dp(270))
        panel.add(sheet)
        panel.pair("撤销" to { sheet.undo() }, "清空" to { sheet.clear() })
    }
    private fun lists(panel: DemoPanel, id: String) {
        val grid = id.contains("Collection", true)
        val corner = id == "UITableViewCellCornerDemoVC"
        val group = panel.ui.vertical()
        val choice = panel.caption("暂无数据")
        panel.pair("加载示例数据" to {
            group.removeAllViews()
            choice.text = panel.localize("9 条记录")
            val labels = (1..9).map { "${panel.localize("示例")} $it" }
            for (chunk in labels.chunked(if (grid) 3 else 1)) {
                val row = panel.ui.horizontal()
                chunk.forEach { label -> row.addView(panel.button(label) { choice.text = label }.apply {
                    if (corner) background = panel.ui.ripple(panel.ui.colors.accent, 18)
                }, android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = panel.ui.dp(4); topMargin = panel.ui.dp(4) }) }
                group.addView(row)
            }
        }, "清空" to { group.removeAllViews(); choice.text = panel.localize("暂无数据") })
        panel.add(group)
    }
    private fun search(panel: DemoPanel) {
        val input = panel.field("输入关键词搜索")
        val output = panel.ui.vertical()
        val examples = listOf("Android", "SQLite", "Kotlin", "Jobs", "定时器", "Swift", "控件", "本地化")
        fun filter(value: String) {
            output.removeAllViews()
            val keyword = value.trim()
            val matches = examples.filter {
                it.contains(keyword, true) || panel.localize(it).contains(keyword, true)
            }
            if (matches.isEmpty()) output.addView(panel.ui.text(panel.localize("暂无数据")))
            matches.forEach { output.addView(panel.button(it) { input.setText(panel.localize(it)) }, panel.layoutParams()) }
        }
        listen(input, ::filter)
        panel.action("清空输入") { input.setText("") }
        panel.add(output)
        filter("")
    }
    private fun context(panel: DemoPanel, id: String) {
        val sample = panel.text(if (id == "JobsInteractiveLabelDemoVC") "短按、长按、复制 · Jobs" else "长按打开菜单 · Jobs").apply {
            setPadding(panel.ui.dp(14), panel.ui.dp(16), panel.ui.dp(14), panel.ui.dp(16))
            background = panel.ui.border(panel.ui.colors.surface)
        }
        val result = panel.caption("事件")
        sample.setOnClickListener { result.text = panel.localize("短按") }
        val menu = PopupMenu(panel.activity, sample)
        panel.cleanup(menu::dismiss)
        listOf("复制", "删除").forEachIndexed { index, title -> menu.menu.add(0, index, index, panel.localize(title)) }
        menu.setOnMenuItemClickListener { item ->
            if (item.itemId == 0) {
                val copied = JobsClipboard.copy(panel.activity, "Jobs", sample.text)
                result.text = panel.localize(if (copied) "复制成功" else "复制失败")
            } else sample.text = panel.localize("已删除")
            true
        }
        sample.setOnLongClickListener {
            menu.show()
            true
        }
    }
    private fun stepper(panel: DemoPanel) {
        var value = 0
        val display = panel.text("0").apply { textSize = 38f; gravity = Gravity.CENTER }
        fun set(next: Int) { value = next.coerceIn(0, 100); display.text = value.toString() }
        panel.pair("−" to { set(value - 1) }, "+" to { set(value + 1) }, "重置" to { set(0) })
    }
    private fun captcha(panel: DemoPanel) {
        val choices = "ACDEFGHJKLMNPRTUVWXY23456789"
        var word = ""
        val graphic = object : View(panel.activity) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                canvas.drawColor(panel.ui.colors.surface)
                paint.color = panel.ui.colors.line
                paint.strokeWidth = 3f
                val generator = Random(word.hashCode())
                repeat(18) { canvas.drawLine(generator.nextFloat() * width, generator.nextFloat() * height, generator.nextFloat() * width, generator.nextFloat() * height, paint) }
                paint.color = panel.ui.colors.accent
                paint.textSize = panel.ui.dp(32).toFloat()
                paint.typeface = Typeface.MONOSPACE
                word.forEachIndexed { index, char ->
                    val x = width * (index + 1) / 5f
                    canvas.save()
                    canvas.rotate(generator.nextFloat() * 24 - 12, x, height * .66f)
                    canvas.drawText(char.toString(), x, height * .66f, paint)
                    canvas.restore()
                }
            }
        }.apply { layoutParams = panel.layoutParams(panel.ui.dp(84)); contentDescription = panel.localize("图形验证码") }
        val input = panel.field("输入验证码").apply { isSingleLine = true }
        panel.add(graphic)
        val state = panel.caption("")
        fun regenerate() { word = (1..4).map { choices.random() }.joinToString(""); graphic.invalidate() }
        panel.pair("更换验证码" to { regenerate(); input.setText(""); state.text = "" }, "校验" to {
            state.text = panel.localize(if (input.text.toString().trim().equals(word, true)) "校验通过" else "验证码不匹配")
        })
        regenerate()
    }
    private fun dialogs(panel: DemoPanel, id: String) {
        val value = panel.field("提示内容", "Jobs Android Demo")
        val response = panel.caption("")
        panel.action(if (id == "ToastDemoVC") "显示 Toast" else "打开确认弹窗") {
            if (id == "ToastDemoVC") Toast.makeText(panel.activity, value.text, Toast.LENGTH_SHORT).show()
            else panel.dialog().setMessage(value.text).setNegativeButton(panel.localize("取消")) { _, _ -> response.text = panel.localize("已取消") }
                .setPositiveButton(panel.localize("确定")) { _, _ -> response.text = panel.localize("已确认") }.show()
        }
    }
    private fun clipboard(panel: DemoPanel) {
        val input = panel.field("文本", "Jobs Android Demo")
        val result = panel.caption("")
        panel.pair("复制" to {
            val copied = JobsClipboard.copy(panel.activity, "Jobs", input.text)
            result.text = panel.localize(if (copied) "复制成功" else "复制失败")
        }, "粘贴" to {
            result.text = JobsClipboard.read(panel.activity) ?: panel.localize("暂无数据")
        })
    }
    private fun labels(panel: DemoPanel, id: String) {
        if (id == "JobsBulletTextDemoVC") {
            listOf("文字左对齐", "文字居中", "文字右对齐").forEachIndexed { index, source ->
                panel.text("•  ${panel.localize(source)}").gravity = listOf(Gravity.START, Gravity.CENTER, Gravity.END)[index]
            }
            return
        }
        val source = "Jobs · ${panel.localize("原生文字控件")} · " + "Android TextView · ".repeat(8)
        val sample = panel.text(source).apply { setSingleLine(true); isSelected = true }
        panel.pair("滚动" to { sample.maxLines = 1; sample.ellipsize = TextUtils.TruncateAt.MARQUEE; sample.isSelected = true },
            "截断" to { sample.maxLines = 1; sample.ellipsize = TextUtils.TruncateAt.END },
            "换行" to { sample.setSingleLine(false); sample.maxLines = 4; sample.ellipsize = null })
        if (id == "JobsLabelBehaviorDemoVC") panel.action("尺寸 +") { sample.textSize = (sample.textSize / panel.activity.resources.displayMetrics.scaledDensity + 2).coerceAtMost(42f) }
    }
    private fun navigation(panel: DemoPanel, id: String) {
        if (id == "SafetyPresentDemoVC" || id == "JobsSideDrawerDemoVC") {
            var showing = false
            panel.action(if (id == "JobsSideDrawerDemoVC") "打开菜单" else "打开确认弹窗") {
                if (!showing) {
                    showing = true
                    val dialog = panel.dialog().setTitle(panel.localize("选择功能"))
                        .setItems(arrayOf(panel.localize("设置"), panel.localize("时钟"))) { _, selected ->
                            panel.open(if (selected == 0) "@settings" else "ClockDemoVC")
                        }.setNegativeButton(panel.localize("取消"), null).create()
                    dialog.setOnDismissListener { showing = false }
                    dialog.show()
                }
            }
        } else panel.pair("打开计时器" to { panel.open("TimerDemoVC") }, "打开时钟" to { panel.open("ClockDemoVC") })
    }
    private fun screenshotGuard(panel: DemoPanel) {
        val window = panel.activity.window
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        var enabled = window.attributes.flags and flag != 0
        if (panel.themeState.initialSecure == null) panel.themeState.initialSecure = enabled
        val content = panel.text("").apply { textSize = 30f }
        val status = panel.caption("")
        fun refresh() {
            content.text = if (enabled) "•••• · •••• · 9012" else "1234 · 5678 · 9012"
            status.text = panel.localize(if (enabled) "已启用截图保护" else "截图保护关闭")
        }
        refresh()
        panel.action("切换截图保护") {
            enabled = !enabled
            if (enabled) window.addFlags(flag) else window.clearFlags(flag)
            refresh()
        }
        panel.cleanup {
            if (!panel.rebuilding) {
                if (panel.themeState.initialSecure == true) window.addFlags(flag) else window.clearFlags(flag)
            }
        }
    }
}
