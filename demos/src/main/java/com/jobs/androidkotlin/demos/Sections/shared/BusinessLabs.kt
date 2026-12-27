package com.jobs.androidkotlin.demos

import com.jobs.clipboard.JobsClipboard
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.MediaController
import android.widget.Switch
import android.widget.VideoView
import com.jobs.messages.JobsMessageAction
import com.jobs.messages.JobsMessageItem
import com.jobs.messages.JobsMessagesDialog
import com.jobs.ui.JobsAuthCard
import com.jobs.ui.JobsAvatarHistoryView
import com.jobs.ui.JobsUiStyle
import org.json.JSONArray
import java.util.Calendar
import java.util.Locale

internal object BusinessLabs {
    val IDS = setOf("JobsPostDraftDemoVC", "LGOEditProfileDemoVC", "JobsAppDoorDemoVC",
        "JobsAvatarHistoryDemoVC", "MessageListDemoVC", "JobsSwiftCommentDemoVC")

    fun render(panel: DemoPanel, id: String) {
        when (id) {
            "JobsPostDraftDemoVC" -> draft(panel)
            "LGOEditProfileDemoVC" -> profile(panel)
            "JobsAppDoorDemoVC" -> account(panel)
            "JobsAvatarHistoryDemoVC" -> avatarHistory(panel)
            "MessageListDemoVC" -> messages(panel)
            "JobsSwiftCommentDemoVC" -> comments(panel)
        }
    }
    private fun prefs(panel: DemoPanel, name: String): SharedPreferences = panel.activity.getSharedPreferences("jobs.demo.$name", Context.MODE_PRIVATE)
    private fun chooseMedia(panel: DemoPanel, mime: String, selected: (Uri) -> Unit) {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        panel.pick(pick) { code, data ->
            val uri = data?.data
            if (code != Activity.RESULT_OK || uri == null) return@pick
            runCatching { panel.activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            selected(uri)
        }
    }
    private fun image(panel: DemoPanel, view: ImageView, uri: Uri?) {
        if (uri == null) { view.setImageDrawable(null); return }
        val resolver = panel.activity.contentResolver
        val bitmap = runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            var sample = 1
            while (maxOf(options.outWidth, options.outHeight) / sample > 720) sample *= 2
            val scaled = BitmapFactory.Options().apply { inSampleSize = sample }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, scaled) }
        }.getOrNull()
        view.setImageBitmap(bitmap)
    }
    private fun draft(panel: DemoPanel) {
        val storage = prefs(panel, "draft")
        val input = panel.field("分享此刻的想法", storage.getString("text", "").orEmpty()).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            gravity = Gravity.TOP or Gravity.START
            minLines = 5
            filters = arrayOf(InputFilter.LengthFilter(500))
        }
        var imageUri = storage.getString("image", null)?.let(Uri::parse)
        var videoUri = storage.getString("video", null)?.let(Uri::parse)
        val preview = ImageView(panel.activity).apply {
            layoutParams = panel.layoutParams(panel.ui.dp(155))
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = panel.localize("图片预览")
        }
        panel.add(preview)
        val play = panel.button("播放视频") {
            val uri = videoUri ?: return@button
            val video = VideoView(panel.activity).apply {
                setVideoURI(uri)
                val playback = this
                setMediaController(MediaController(panel.activity).apply { setAnchorView(playback) })
                setOnPreparedListener { start() }
            }
            val dialog = panel.dialog().setView(video).setPositiveButton(panel.localize("关闭"), null).create()
            dialog.setOnDismissListener { video.stopPlayback() }
            dialog.show()
        }
        panel.add(play)
        val feedback = panel.caption("")
        fun refresh() {
            preview.visibility = if (imageUri != null) android.view.View.VISIBLE else android.view.View.GONE
            play.visibility = if (videoUri != null) android.view.View.VISIBLE else android.view.View.GONE
            image(panel, preview, imageUri)
        }
        fun save() {
            storage.edit().putString("text", input.text.toString()).putString("image", imageUri?.toString()).putString("video", videoUri?.toString()).apply()
            refresh()
            feedback.text = panel.localize("已保存草稿")
        }
        fun discard(message: String) {
            storage.edit().clear().apply()
            input.setText("")
            imageUri = null
            videoUri = null
            refresh()
            feedback.text = panel.localize(message)
        }
        panel.pair("选择图片" to { chooseMedia(panel, "image/*") { imageUri = it; save() } },
            "选择视频" to { chooseMedia(panel, "video/*") { videoUri = it; save() } })
        panel.pair("保存草稿" to { save() }, "清空" to {
            panel.dialog().setTitle(panel.localize("清空草稿"))
                .setNegativeButton(panel.localize("取消"), null).setPositiveButton(panel.localize("确定")) { _, _ -> discard("已清空草稿") }.show()
        })
        panel.action("发布") {
            if (input.text.isBlank() && imageUri == null && videoUri == null) feedback.text = panel.localize("请输入内容或选择媒体")
            else discard("已完成本地发布演示")
        }
        refresh()
    }
    private fun profile(panel: DemoPanel) {
        val storage = prefs(panel, "profile")
        val preview = ImageView(panel.activity).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            background = panel.ui.border(panel.ui.colors.surface)
            layoutParams = panel.layoutParams(panel.ui.dp(128))
            contentDescription = panel.localize("头像")
        }
        panel.add(preview)
        image(panel, preview, storage.getString("avatar", null)?.let(Uri::parse))
        panel.action("选择头像") {
            chooseMedia(panel, "image/*") { avatar ->
                storage.edit().putString("avatar", avatar.toString()).apply()
                image(panel, preview, avatar)
            }
        }
        val nickname = panel.field("昵称", storage.getString("nickname", "Jobs").orEmpty()).apply { isSingleLine = true }
        val gender = panel.text("${panel.localize("性别")} · ${panel.localize(storage.getString("gender", "未设置").orEmpty())}")
        panel.action("选择性别") {
            val options = listOf("男", "女", "未设置")
            panel.dialog().setTitle(panel.localize("性别")).setItems(options.map(panel::localize).toTypedArray()) { _, index ->
                storage.edit().putString("gender", options[index]).apply()
                gender.text = "${panel.localize("性别")} · ${panel.localize(options[index])}"
            }.show()
        }
        val dateFormat = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
            .withLocale(panel.locale)
        fun birthdayLabel(value: String?): String {
            val date = value?.let { runCatching { java.time.LocalDate.parse(it).format(dateFormat) }.getOrNull() }
            return "${panel.localize("生日")} · ${date ?: "—"}"
        }
        val birthday = panel.text(birthdayLabel(storage.getString("birthday", null)))
        PlatformLabs.datePicker(panel, "选择生日", limitToToday = true, initial = {
            Calendar.getInstance().apply {
                val stored = storage.getString("birthday", null)?.split('-')?.mapNotNull(String::toIntOrNull)
                if (stored?.size == 3) set(stored[0], stored[1] - 1, stored[2])
            }
        }) { year, month, day ->
            val formatted = String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day)
            storage.edit().putString("birthday", formatted).apply()
            birthday.text = birthdayLabel(formatted)
        }
        val status = panel.caption("")
        panel.action("保存") {
            val name = nickname.text.toString().trim()
            if (name.isEmpty()) nickname.error = panel.localize("请输入昵称") else {
                storage.edit().putString("nickname", name).apply()
                status.text = panel.localize("已保存")
            }
        }
    }
    private fun account(panel: DemoPanel) {
        val storage = prefs(panel, "account-gate")
        val accounts = mutableMapOf("Jobs" to "123456")
        val remembered = mutableMapOf<String, String>()
        val history = storage.getStringSet("history", emptySet())?.toMutableSet() ?: mutableSetOf()
        val status = panel.ui.text("", 15)
        lateinit var card: JobsAuthCard
        lateinit var signOut: View
        signOut = panel.button("退出登录") {
            storage.edit().remove("user").apply()
            status.text = ""
            card.setUsername("")
            card.clearPasswords()
            card.visibility = View.VISIBLE
            status.visibility = View.GONE
            signOut.visibility = View.GONE
        }
        card = JobsAuthCard(panel.activity, reusableStyle(panel), 6, object : JobsAuthCard.Host {
            override fun usernameSuggestions(query: String): List<String> = history.toList()
            override fun rememberedPassword(username: String): String? = remembered[username]
            override fun rememberChanged(username: String, enabled: Boolean) {
                if (!enabled) remembered.remove(username)
            }
            override fun submit(request: JobsAuthCard.Submission, feedback: JobsAuthCard.Feedback) {
                val name = request.username
                val old = accounts[name]
                when {
                    request.mode == JobsAuthCard.Mode.REGISTER && old != null ->
                        feedback.reject(JobsAuthCard.Field.USERNAME, panel.localize("用户名已经被注册"))
                    request.mode != JobsAuthCard.Mode.REGISTER && old == null ->
                        feedback.reject(JobsAuthCard.Field.USERNAME, panel.localize("用户名不存在"))
                    request.mode == JobsAuthCard.Mode.LOGIN && request.password != old ->
                        feedback.reject(JobsAuthCard.Field.PASSWORD, panel.localize("密码错误"))
                    request.mode == JobsAuthCard.Mode.LOGIN -> {
                        history.add(name)
                        storage.edit().putStringSet("history", history.toSet()).putString("user", name).apply()
                        if (request.rememberPassword) remembered[name] = request.password
                        feedback.accept()
                        card.clearPasswords()
                        card.visibility = View.GONE
                        status.text = "${panel.localize("已登录")} · $name"
                        status.visibility = View.VISIBLE
                        signOut.visibility = View.VISIBLE
                    }
                    else -> {
                        accounts[name] = request.password
                        remembered.remove(name)
                        feedback.accept()
                        card.setMode(JobsAuthCard.Mode.LOGIN)
                    }
                }
            }
        })
        panel.caption("演示账号 Jobs，密码 123456")
        panel.pair("JobsAppDoor 1" to { card.setFramed(false) }, "JobsAppDoor 2" to { card.setFramed(true) })
        panel.add(card)
        panel.add(status)
        panel.add(signOut)
        val active = storage.getString("user", "").orEmpty()
        if (active.isNotEmpty()) {
            status.text = "${panel.localize("已登录")} · $active"
        }
        card.visibility = if (active.isEmpty()) View.VISIBLE else View.GONE
        status.visibility = if (active.isEmpty()) View.GONE else View.VISIBLE
        signOut.visibility = status.visibility
        panel.cleanup { remembered.clear() }
    }

    private fun avatarHistory(panel: DemoPanel) {
        val view = JobsAvatarHistoryView(panel.activity, reusableStyle(panel))
        fun media(resource: Int, video: Boolean = false, thumbnail: Int = resource): JobsAvatarHistoryView.Media {
            val uri = Uri.parse("android.resource://${panel.activity.packageName}/$resource")
            return JobsAvatarHistoryView.Media(uri, video, thumbnail)
        }
        val first = media(R.drawable.jobs_avatar_first)
        val second = media(R.drawable.jobs_avatar_second)
        val video = media(R.raw.jobs_avatar_example, video = true, thumbnail = R.drawable.jobs_avatar_first)
        view.setMedia(listOf(first, video, second))
        view.setPhotoSourceActions(panel.activity, {
            val album = Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
            panel.pick(album) { result, data ->
                if (result == Activity.RESULT_OK) {
                    data?.data?.let { view.addPhoto(JobsAvatarHistoryView.Media(it, false, 0)) }
                }
            }
        }, {
            val camera = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
            panel.pick(camera) { result, data ->
                if (result == Activity.RESULT_OK) {
                    val photo = data?.extras?.get("data") as? android.graphics.Bitmap
                    if (photo != null) view.addPhoto(JobsAvatarHistoryView.Media.photo(photo))
                }
            }
        })
        panel.add(view)
        panel.action("加入视频") { view.setMedia(listOf(first, video, second)) }
        panel.action("移除视频") { view.setMedia(listOf(first, second)) }
        panel.action("替换图片顺序") { view.setMedia(listOf(second, first)) }
        val auto = Switch(panel.activity).apply {
            text = panel.localize("自动翻页")
            setTextColor(panel.ui.colors.text)
            isChecked = true
            setOnCheckedChangeListener { _, checked -> view.setAutoPagingEnabled(checked) }
        }
        panel.add(auto)
        panel.cleanup { view.setActive(false) }
    }

    private fun reusableStyle(panel: DemoPanel): JobsUiStyle {
        val colors = panel.ui.colors
        return JobsUiStyle(colors.surface, colors.text, colors.muted, colors.line,
            colors.accent, colors.onAccent, colors.danger, panel::localize)
    }
    private fun messages(panel: DemoPanel) {
        var current: JobsMessagesDialog? = null
        panel.cleanup { current?.dismiss() }
        fun showMenu() {
            panel.localBack = null
            panel.root.removeAllViews()
            fun cell(title: String, onClick: () -> Unit) = panel.button(title, onClick).apply {
                background = panel.ui.border(panel.ui.colors.surface)
                setTextColor(panel.ui.colors.text)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(panel.ui.dp(12), 0, panel.ui.dp(12), 0)
            }
            panel.add(cell("一般站内信消息") {
                panel.root.removeAllViews()
                ordinaryMessages(panel)
                panel.localBack = ::showMenu
            })
            panel.add(cell("进阶系统消息页面") {
                current = advancedMessages(panel).also { it.show() }
            })
        }
        showMenu()
    }

    private fun advancedMessages(panel: DemoPanel): JobsMessagesDialog {
        fun quickAction(title: String) = JobsMessageAction(panel.localize(title))
            .byBackground(panel.ui.colors.accent)
            .byTint(panel.ui.colors.onAccent)
            .onTap { message ->
                when (title) {
                    "详情" -> panel.dialog().setTitle(message.title()).setMessage(message.summary())
                        .setPositiveButton(panel.localize("关闭"), null).show()
                    "标为已读" -> if (!message.summary().contains("✓ ")) {
                        message.bySummary("✓ " + message.summary())
                    }
                    "收藏" -> if (!message.summary().contains("★ ")) {
                        message.bySummary("★ " + message.summary())
                    }
                    "复制标题" -> JobsClipboard.copy(panel.activity, message.title(), message.title())
                    else -> android.widget.Toast.makeText(panel.activity, message.summary(),
                        android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        val reminder = JobsMessageItem("notification", panel.localize("系统通知"))
            .bySummary("${panel.localize("这是消息正文示例")} #1")
        val update = JobsMessageItem("update", panel.localize("更新消息"))
            .bySummary("${panel.localize("这是消息正文示例")} #2")
            .bySwipeActions(listOf("详情", "标为已读", "收藏", "复制标题", "查看摘要").map(::quickAction))
        val security = JobsMessageItem("security", panel.localize("安全提醒"))
            .bySummary("${panel.localize("这是消息正文示例")} #3")
            .byRow { _, message ->
                panel.ui.vertical().apply {
                    addView(panel.ui.text((if (message.isPinned) "📌 " else "") + message.title()).apply {
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                    })
                    addView(panel.ui.text(message.summary(), 14))
                }
            }
            .onTap { message ->
                panel.dialog().setTitle(message.title()).setMessage(message.summary())
                    .setPositiveButton(panel.localize("关闭"), null).show()
            }
        val colors = panel.ui.colors
        return JobsMessagesDialog(panel.activity, JobsMessagesDialog.Palette(
            colors.background, colors.surface, colors.text, colors.muted, colors.line, colors.accent),
            panel::localize, listOf(reminder, update, security))
    }

    private fun ordinaryMessages(panel: DemoPanel) {
        val storage = prefs(panel, "messages")
        val read = storage.getStringSet("read", emptySet())?.toMutableSet() ?: mutableSetOf()
        val removed = storage.getStringSet("removed", emptySet())?.toMutableSet() ?: mutableSetOf()
        val selected = mutableSetOf<String>()
        val list = panel.ui.vertical()
        var editing = false
        var maximum = 12
        fun draw() {
            list.removeAllViews()
            for (number in 1..maximum) {
                val id = number.toString()
                if (id in removed) continue
                val badge = if (editing) { if (id in selected) "✓" else "○" } else if (id in read) "" else "●"
                list.addView(panel.button("$badge ${panel.localize("消息")} $number") {
                    if (editing) {
                        if (!selected.add(id)) selected.remove(id)
                        draw()
                    } else {
                        read += id
                        storage.edit().putStringSet("read", read.toSet()).apply()
                        draw()
                        panel.dialog().setTitle("${panel.localize("消息")} $number")
                            .setMessage("${panel.localize("这是消息正文示例")} #$number")
                            .setPositiveButton(panel.localize("关闭"), null).show()
                    }
                }, panel.layoutParams().apply { topMargin = panel.ui.dp(5) })
            }
            if (list.childCount == 0) list.addView(panel.ui.text(panel.localize("暂无数据")))
        }
        panel.pair("编辑" to { editing = !editing; selected.clear(); draw() }, "删除" to {
            if (selected.isNotEmpty()) panel.dialog().setTitle("${panel.localize("删除")} ${selected.size}")
                .setNegativeButton(panel.localize("取消"), null).setPositiveButton(panel.localize("确定")) { _, _ ->
                    removed += selected
                    selected.clear()
                    storage.edit().putStringSet("removed", removed.toSet()).apply()
                    draw()
                }.show()
        }, "加载更多" to { maximum = (maximum + 8).coerceAtMost(60); draw() })
        panel.add(list)
        draw()
    }
    private fun comments(panel: DemoPanel) {
        data class Thread(val content: String, val replies: MutableList<String>, var liked: Boolean = false, var expanded: Boolean = false)
        val threads = mutableListOf(Thread("Jobs · ${panel.localize("欢迎留言")}", mutableListOf("Lily · Android", "Alex · Kotlin")),
            Thread("Kelly · ${panel.localize("第一条评论")}", mutableListOf()))
        val modes = listOf("普通模式", "抖音模式", "嵌套模式")
        var mode = modes.first()
        var replyTo: Thread? = null
        val list = panel.ui.vertical()
        val input = panel.input("评论")
        val status = panel.ui.text("", 13)
        fun draw() {
            list.removeAllViews()
            for (thread in threads) {
                val card = panel.ui.vertical().apply { background = panel.ui.border(panel.ui.colors.surface); setPadding(panel.ui.dp(9), panel.ui.dp(8), panel.ui.dp(9), panel.ui.dp(8)) }
                card.addView(panel.ui.text(thread.content))
                val actions = panel.ui.horizontal()
                actions.addView(panel.button(if (thread.liked) "♥" else "♡") {
                    thread.liked = !thread.liked
                    draw()
                }.apply { contentDescription = panel.localize(if (thread.liked) "取消点赞" else "点赞") })
                actions.addView(panel.button("${panel.localize("回复")} ${thread.replies.size}") {
                    replyTo = thread
                    thread.expanded = true
                    status.text = "${panel.localize("回复")} ${thread.content.substringBefore('·').trim()}"
                    input.requestFocus()
                    draw()
                })
                actions.addView(panel.button(if (thread.expanded) "收起" else "展开") { thread.expanded = !thread.expanded; draw() })
                card.addView(actions)
                if (thread.expanded || mode == "嵌套模式") {
                    thread.replies.forEach { card.addView(panel.ui.text("     ↳ $it", 14)) }
                }
                list.addView(card, panel.layoutParams().apply { topMargin = panel.ui.dp(8) })
            }
        }
        panel.pair(*modes.map { option -> option to { mode = option; threads.forEach { it.expanded = false }; draw() } }.toTypedArray())
        panel.add(list)
        panel.add(input)
        panel.add(status)
        panel.pair("发送" to {
            val value = input.text.toString().trim()
            if (value.isNotEmpty()) {
                val parent = replyTo
                if (parent != null) parent.replies += "Jobs · $value" else threads.add(0, Thread("Jobs · $value", mutableListOf()))
                input.setText("")
                replyTo = null
                status.text = ""
                draw()
            }
        }, "取消回复" to { replyTo = null; status.text = "" })
        draw()
    }
}
