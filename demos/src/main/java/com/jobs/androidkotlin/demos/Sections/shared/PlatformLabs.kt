package com.jobs.androidkotlin.demos

import android.app.Activity
import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.icu.util.ChineseCalendar
import android.net.Uri
import android.os.Build
import android.text.Html
import android.text.InputType
import android.text.TextUtils
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Calendar.DAY_OF_MONTH
import java.util.Calendar.MONTH
import java.util.Calendar.YEAR
import java.util.Locale
import kotlin.random.Random

internal object PlatformLabs {
    val IDS = setOf("JobsStringCompressionDemoVC", "RichTextDemoVC", "JobsTextDemoVC", "JobsMarkdownDocumentsDemoVC",
        "CoreTextLearningDemoVC", "SafeCodableDemoVC", "SnowflakeDemoVC", "CNIDDemoVC", "JobsSwiftCalendarDemoVC", "BRPickerDemoVC",
        "LunarDemoVC", "JobsRandomNumberDemoVC", "BaseWebViewDemoVC", "JobsAppJumpDemoVC", "JobsOpenDemoVC", "PhotoAlbumDemoVC",
        "JobsDeviceGuardDemoVC", "JobsLandscapeSwitchDemoVC")

    fun render(panel: DemoPanel, id: String) {
        when (id) {
            "JobsStringCompressionDemoVC" -> compression(panel)
            "RichTextDemoVC", "JobsTextDemoVC", "JobsMarkdownDocumentsDemoVC", "CoreTextLearningDemoVC" -> formattedText(panel, id)
            "SafeCodableDemoVC" -> schema(panel)
            "SnowflakeDemoVC" -> snowflake(panel)
            "CNIDDemoVC" -> identity(panel)
            "JobsSwiftCalendarDemoVC", "BRPickerDemoVC", "LunarDemoVC" -> calendar(panel, id)
            "JobsRandomNumberDemoVC" -> randomNumbers(panel)
            "BaseWebViewDemoVC" -> web(panel)
            "JobsAppJumpDemoVC", "JobsOpenDemoVC" -> appJump(panel, id)
            "PhotoAlbumDemoVC" -> photo(panel)
            "JobsDeviceGuardDemoVC" -> device(panel)
            "JobsLandscapeSwitchDemoVC" -> orientation(panel)
        }
    }
    private fun compression(panel: DemoPanel) {
        var encode = true
        val input = panel.field("输入文本", "Jobs Android Kotlin · ${panel.localize("这是一个需要压缩的字符串")}").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
        }
        val output = panel.caption("").apply { setTextIsSelectable(true) }
        var latestArchive: String? = null
        val run = panel.button("开始压缩") {
            output.text = runCatching {
                val value = input.text.toString()
                if (encode) TextArchive.encode(value).also { latestArchive = it } else TextArchive.decode(value)
            }.getOrElse { panel.localize("处理失败") }
        }
        panel.pair("压缩" to {
            encode = true
            run.text = panel.localize("开始压缩")
        }, "解压" to {
            encode = false
            latestArchive?.let(input::setText)
            run.text = panel.localize("开始解压")
        })
        panel.add(run)
    }
    private fun formattedText(panel: DemoPanel, id: String) {
        val forMarkdown = id == "JobsMarkdownDocumentsDemoVC"
        val sample = if (forMarkdown) "# Jobs Demo\n\n- Kotlin\n- Android\n\n**Markdown**" else "Jobs Android Kotlin · ${panel.localize("粗体")} / ${panel.localize("斜体")}"
        val input = panel.field("输入文本", sample).apply { minLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
        val output = panel.text("").apply { setTextIsSelectable(true); setLineSpacing(panel.ui.dp(4).toFloat(), 1f) }
        var mode = 0
        fun render() {
            val source = TextUtils.htmlEncode(input.text.toString())
            val rich = when {
                forMarkdown -> source.lineSequence().joinToString("<br>") { row ->
                    when {
                        row.startsWith("# ") -> "<big><b>${row.drop(2)}</b></big>"
                        row.startsWith("- ") -> "• ${row.drop(2)}"
                        else -> Regex("\\*\\*([^*]+)\\*\\*").replace(row) { "<b>${it.groupValues[1]}</b>" }
                    }
                }
                mode == 1 -> "<b>$source</b>"
                mode == 2 -> "<i>$source</i>"
                else -> source
            }
            output.text = Html.fromHtml(rich, Html.FROM_HTML_MODE_COMPACT)
        }
        if (forMarkdown) panel.pair("预览" to { render() }, "打开文档" to {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "text/*" }
            panel.pick(intent) { code, data ->
                if (code == Activity.RESULT_OK) data?.data?.let { uri ->
                    runCatching { panel.activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val buffer = CharArray(100_001)
                        val length = reader.read(buffer).coerceAtLeast(0)
                        require(length <= 100_000) { panel.localize("文档过长") }
                        input.setText(String(buffer, 0, length)); render()
                    } }.onFailure { output.text = panel.localize(if (it is IllegalArgumentException) "文档过长" else "文档读取失败") }
                }
            }
        }) else panel.pair("正常" to { mode = 0; render() }, "粗体" to { mode = 1; render() }, "斜体" to { mode = 2; render() })
        render()
    }
    private fun schema(panel: DemoPanel) {
        val input = panel.field("JSON", "{\"name\":\"Jobs\",\"age\":\"18\",\"active\":1}").apply { minLines = 3 }
        val output = panel.caption("").apply { setTextIsSelectable(true) }
        panel.action("解析") {
            output.text = runCatching {
                val source = JSONObject(input.text.toString())
                val active = source.opt("active")?.toString()?.lowercase(Locale.ROOT) in listOf("1", "true")
                val result = JSONObject().put("name", source.optString("name", ""))
                    .put("age", source.optString("age").toIntOrNull() ?: 0).put("active", active)
                result.toString(2)
            }.getOrElse { panel.localize("解析失败") }
        }
    }
    private fun snowflake(panel: DemoPanel) {
        var timestamp = 0L
        var sequence = 0L
        val result = panel.caption("").apply { setTextIsSelectable(true) }
        panel.action("生成 ID") {
            val now = maxOf(timestamp, System.currentTimeMillis())
            if (now == timestamp) sequence = (sequence + 1) and 4095 else sequence = 0
            timestamp = if (now == timestamp && sequence == 0L) now + 1 else now
            val value = ((timestamp - 1_735_689_600_000) shl 22) or (1L shl 12) or sequence
            result.text = "$value\n${panel.localize("时间戳")} $timestamp · ${panel.localize("节点")} 1 · ${panel.localize("序号")} $sequence"
        }
    }
    private fun identity(panel: DemoPanel) {
        val input = panel.field("18 位身份证号码").apply { isSingleLine = true }
        val result = panel.caption("")
        panel.action("校验") {
            val text = input.text.toString().trim().uppercase(Locale.ROOT)
            val valid = Regex("[1-9][0-9]{16}[0-9X]").matches(text) && runCatching {
                LocalDate.parse(text.substring(6, 14), DateTimeFormatter.BASIC_ISO_DATE)
                val weights = intArrayOf(7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2)
                "10X98765432"[weights.indices.sumOf { text[it].digitToInt() * weights[it] } % 11] == text.last()
            }.getOrDefault(false)
            result.text = panel.localize(if (valid) "格式和校验位正确" else "格式或校验位错误")
        }
    }
    private fun calendar(panel: DemoPanel, id: String) {
        var chosen = Calendar.getInstance()
        val result = panel.text("")
        fun render() {
            val base = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, panel.locale).format(chosen.time)
            result.text = if (id == "LunarDemoVC") {
                val lunar = ChineseCalendar().apply { timeInMillis = chosen.timeInMillis }
                "$base · ${panel.localize("农历")} ${lunar.get(ChineseCalendar.MONTH) + 1} / ${lunar.get(ChineseCalendar.DAY_OF_MONTH)}"
            } else base
        }
        datePicker(panel, "选择年月日", initial = { chosen }) { year, month, day ->
            chosen.set(year, month, day)
            render()
        }
        panel.action("今天") { chosen = Calendar.getInstance(); render() }
        render()
    }
    fun datePicker(
        panel: DemoPanel,
        title: String,
        limitToToday: Boolean = false,
        initial: () -> Calendar,
        select: (Int, Int, Int) -> Unit
    ) {
        var active: DatePickerDialog? = null
        panel.cleanup { active?.dismiss() }
        panel.action(title) {
            if (active?.isShowing == true) return@action
            val date = initial()
            val theme = if (panel.ui.colors.dark) android.R.style.Theme_Material_Dialog_Alert
                else android.R.style.Theme_Material_Light_Dialog_Alert
            val dialog = DatePickerDialog(panel.activity, theme, { _, year, month, day ->
                select(year, month, day)
            }, date.get(YEAR), date.get(MONTH), date.get(DAY_OF_MONTH))
            if (limitToToday) dialog.datePicker.maxDate = System.currentTimeMillis()
            active = dialog
            dialog.setOnDismissListener { if (active === it) active = null }
            dialog.show()
        }
    }

    private fun randomNumbers(panel: DemoPanel) {
        val low = panel.field("最小值", "1").apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED }
        val high = panel.field("最大值", "100").apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED }
        val output = panel.text("").apply { textSize = 35f }
        panel.action("生成") {
            val first = low.text.toString().toIntOrNull()
            val last = high.text.toString().toIntOrNull()
            output.text = if (first != null && last != null && first <= last) Random.nextLong(first.toLong(), last.toLong() + 1).toString()
            else panel.localize("请输入有效范围")
        }
    }
    private fun web(panel: DemoPanel) {
        val field = panel.field("HTTPS 网址", "https://developer.android.com/").apply { isSingleLine = true }
        fun address() = Uri.parse(field.text.toString().trim()).takeIf { it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null }
        val page = WebView(panel.activity).apply {
            setBackgroundColor(panel.ui.colors.surface)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptEnabled = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https"
            }
            layoutParams = panel.layoutParams(panel.ui.dp(480))
        }
        panel.pair("打开" to { val url = address(); if (url == null) field.error = panel.localize("请输入完整的 HTTPS 网址。") else page.loadUrl(url.toString()) },
            "返回" to { if (page.canGoBack()) page.goBack() }, "刷新" to { page.reload() })
        panel.add(page)
        panel.cleanup { page.stopLoading(); page.destroy() }
    }
    private fun appJump(panel: DemoPanel, id: String) {
        val status = panel.caption("")
        fun start(intent: Intent) {
            try { panel.activity.startActivity(intent) }
            catch (_: ActivityNotFoundException) { status.text = panel.localize("没有可用的系统应用") }
        }
        panel.action("在浏览器打开") { start(Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.android.com/"))) }
        panel.action("打开 Android 设置") { start(Intent(android.provider.Settings.ACTION_SETTINGS)) }
        if (id == "JobsOpenDemoVC") panel.action("打开计时器") { panel.open("TimerDemoVC") }
        else panel.action("打开拨号盘") { start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))) }
    }
    private fun photo(panel: DemoPanel) {
        val preview = ImageView(panel.activity).apply { layoutParams = panel.layoutParams(panel.ui.dp(260)); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = panel.localize("图片预览") }
        val status = panel.caption("")
        panel.action("选择图片") {
            val request = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }
            panel.pick(request) { result, data ->
                if (result == Activity.RESULT_OK && data?.data != null) {
                    runCatching { preview.setImageURI(data.data); status.text = data.data?.lastPathSegment }
                        .onFailure { status.text = panel.localize("无法打开图片") }
                }
            }
        }
        panel.add(preview)
    }
    private fun device(panel: DemoPanel) {
        val status = panel.caption("")
        panel.action("读取设备信息") {
            val tags = Build.TAGS.orEmpty()
            val buildInfo = listOf(Build.FINGERPRINT, Build.MODEL, Build.PRODUCT).joinToString(" ").lowercase(Locale.ROOT)
            val emulator = listOf("generic", "emulator", "sdk_gphone").any(buildInfo::contains)
            fun flag(value: Boolean) = panel.localize(if (value) "是" else "否")
            status.text = "Android ${Build.VERSION.RELEASE} · SDK ${Build.VERSION.SDK_INT}\n${Build.MODEL}" +
                "\n${panel.localize("构建标签")} · $tags" +
                "\n${panel.localize("模拟器信号")} · ${flag(emulator)}" +
                "\n${panel.localize("测试签名信号")} · ${flag(tags.contains("test-keys"))}"
        }
    }
    private fun orientation(panel: DemoPanel) {
        panel.pair("竖屏" to { panel.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT },
            "横屏" to { panel.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE },
            "跟随系统" to { panel.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED })
        panel.cleanup { panel.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}
