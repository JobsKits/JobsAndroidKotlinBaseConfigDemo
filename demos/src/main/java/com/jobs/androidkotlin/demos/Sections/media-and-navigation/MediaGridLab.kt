package com.jobs.androidkotlin.demos

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.Switch
import android.widget.TextView
import com.jobs.mediagrid.JobsMediaGrid
import com.jobs.mediagriddemo.MomentsInteractions
import com.jobs.mediagrid.JobsMediaItem
import com.jobs.photosource.JobsPhotoSourceSheet
import java.io.File

internal object MediaGridLab {
    val IDS = setOf("media-grid", "media-grid-moments")

    fun render(panel: DemoPanel, id: String) {
        val host = panel.activity
        fun media(resource: Int, label: String, video: Boolean = false) =
            JobsMediaItem.local(Uri.parse("android.resource://" + host.packageName + "/" + resource), panel.localize(label), video)
        val source = listOf(
            media(R.drawable.jobs_avatar_first, "照片"),
            media(R.raw.welcome_video, "开屏视频", true),
            media(R.raw.jobs_grid_animated, "动图"),
            media(R.drawable.jobs_avatar_second, "照片"),
        )
        val grid = JobsMediaGrid(host)
        val colors = panel.ui.colors
        grid.style(colors.background, colors.text, colors.line, panel.localize("添加媒体"), panel.localize("拖动到此处进行删除"))
        if (id == "media-grid-moments") {
            moments(panel, grid)
            grid.bind(source, false, null, null, null)
            return
        }
        val drafts = mutableListOf<File>()
        panel.cleanup { drafts.forEach(File::delete) }
        var items = source
        val mode = Switch(host).apply {
            text = panel.localize("编辑模式")
            setTextColor(colors.text)
        }
        fun renderItems() {
            grid.bind(items, mode.isChecked, {
                JobsPhotoSourceSheet.show(host, colors.surface, colors.text, panel.localize("相册"),
                    panel.localize("相机"), panel.localize("取消"), {
                        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
                            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        panel.pick(pick) { result, data ->
                            if (result != Activity.RESULT_OK || data == null) return@pick
                            val uris = data.clipData?.let { clip ->
                                List(clip.itemCount) { clip.getItemAt(it).uri }
                            } ?: listOfNotNull(data.data)
                            val selected = uris.mapNotNull { uri ->
                                val mime = host.contentResolver.getType(uri).orEmpty()
                                when {
                                    mime.startsWith("video/") -> JobsMediaItem.local(uri, panel.localize("视频"), true)
                                    mime.startsWith("image/") -> JobsMediaItem.local(uri, panel.localize("照片"), false)
                                    else -> null
                                }
                            }
                            items = (items + selected).distinctBy { it.id }.take(JobsMediaGrid.LIMIT)
                            renderItems()
                        }
                    }, {
                        panel.pick(Intent(MediaStore.ACTION_IMAGE_CAPTURE)) { result, data ->
                            val image = data?.extras?.get("data") as? Bitmap
                            if (result == Activity.RESULT_OK && image != null && items.size < JobsMediaGrid.LIMIT) {
                                val file = File.createTempFile("grid-camera-", ".jpg", host.cacheDir)
                                file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                drafts.add(file)
                                items = items + JobsMediaItem.local(Uri.fromFile(file), panel.localize("照片"), false)
                                renderItems()
                            }
                        }
                    })
            }, { items = it }, null)
        }
        mode.setOnCheckedChangeListener { _, _ -> renderItems() }
        panel.add(mode)
        panel.add(grid)
        renderItems()
    }

    private fun moments(panel: DemoPanel, grid: JobsMediaGrid) {
        val host = panel.activity
        val colors = panel.ui.colors
        panel.title("林  林晴")
        val text = panel.localize("周末见了很久没见的朋友。吃过饭沿着河边散步，看见街灯倒映在水面上。我们拍了几张照片，也录了一段视频。临别的时候聊起了以前没能一起去的地方，约好了等下一次有空再去走走。")
        val body = panel.text(text)
        MomentsInteractions.bindBody(body, text, panel.localize("显示"), panel.localize("收起"), colors.accent)
        panel.add(grid)
        val footer = panel.ui.horizontal()
        footer.addView(panel.ui.text("10:09", 13).apply { setTextColor(colors.muted) },
            LinearLayout.LayoutParams(0, -2, 1f))
        val more = panel.ui.text("⋯", 23).apply {
            contentDescription = panel.localize("更多操作")
            setPadding(panel.ui.dp(12), panel.ui.dp(4), panel.ui.dp(12), panel.ui.dp(4))
        }
        footer.addView(more)
        panel.add(footer)
        val comments = panel.text("").apply { visibility = View.GONE }
        val editor = panel.field("写一条评论").apply { visibility = View.GONE; isSingleLine = true }
        val send = panel.action("发送") {
            val comment = editor.text.toString().trim()
            if (comment.isNotEmpty()) {
                comments.append((if (comments.text.isEmpty()) "" else "\n") + comment)
                comments.visibility = View.VISIBLE
                editor.text.clear()
            }
            (host.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(editor.windowToken, 0)
            editor.visibility = View.GONE
        }.apply { visibility = View.GONE }
        var liked = false
        var popup: PopupWindow? = null
        more.setOnClickListener {
            popup?.dismiss()
            popup = MomentsInteractions.showMenu(
                more, colors.surface, colors.text, colors.line,
                panel.localize(if (liked) "取消" else "点赞"), panel.localize("评论"),
                {
                    liked = !liked
                    more.text = if (liked) "♥ 1  ⋯" else "⋯"
                },
                {
                    editor.visibility = View.VISIBLE
                    send.visibility = View.VISIBLE
                    editor.requestFocus()
                    (host.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                        .showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT)
                },
            )
        }
        panel.cleanup { popup?.dismiss() }
    }
}
