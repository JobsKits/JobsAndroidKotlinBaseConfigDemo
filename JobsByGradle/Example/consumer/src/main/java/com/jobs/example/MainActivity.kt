package com.jobs.example

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.jobs.barcode.JobsBarcode
import com.jobs.clipboard.JobsClipboard
import com.jobs.mediagrid.JobsMediaGrid
import com.jobs.messages.JobsMessageItem
import com.jobs.mobiledb.JobsMobileDB
import com.jobs.networking.JobsWebSocket
import com.jobs.pdf.JobsPDF
import com.jobs.photosource.JobsPhotoSourceSheet
import com.jobs.timer.JobsTimer
import com.jobs.ui.JobsAuthCard
import com.jobs.ui.JobsAvatarHistoryView
import com.jobs.ui.JobsEdgeRefreshLayout
import com.jobs.ui.JobsUiStyle
import org.json.JSONObject
import java.io.File

/** 单页接入示例。仅解析本地地址，不连接服务器、不保存凭据。 */
class MainActivity : Activity() {
    private val address = "ws://127.0.0.1:8765"
    private lateinit var style: JobsUiStyle
    private lateinit var refresh: JobsEdgeRefreshLayout
    private lateinit var avatar: JobsAvatarHistoryView
    private lateinit var status: TextView
    private var database: JobsMobileDB? = null
    private var revision = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val strings = resources.getStringArray(R.array.keys).zip(resources.getStringArray(R.array.labels)).toMap()
        style = JobsUiStyle(
            getColor(R.color.surface), getColor(R.color.ink), getColor(R.color.muted),
            getColor(R.color.outline), getColor(R.color.accent), getColor(R.color.on_accent), getColor(R.color.danger)
        ) { strings[it] ?: it }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = JobsUiStyle.dp(context, 16)
            setPadding(inset, inset, inset, inset)
        }
        val scroll = ScrollView(this).apply { addView(content) }
        refresh = JobsEdgeRefreshLayout(scroll, style, false) {
            status.text = style.text("已刷新") + " · " + ++revision
            refresh.finishRefresh()
        }
        refresh.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(refresh)

        val message = JobsMessageItem("local", "JobsByGradle · Kotlin")
            .bySummary(style.text(if (JobsWebSocket.parse(address).local) "本地地址" else "远程地址"))
        content.addView(label(message.title()).apply { textSize = 24f })
        content.addView(label(message.summary() + " · " + address))
        status = label(style.text("离线示例"))
        status.accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
        content.addView(status)

        val watch = JobsTimer.Stopwatch()
        watch.start()
        val qr = JobsBarcode.render(address, JobsBarcode.Format.QR)
        watch.pause()
        val preview = ImageView(this).apply {
            setImageBitmap(qr)
            contentDescription = address
        }
        content.addView(preview, -1, JobsUiStyle.dp(this, 170))
        content.addView(label("QR · ${watch.elapsed()} ms"))
        content.addView(action("复制地址") {
            val copied = JobsClipboard.copy(this, "WebSocket", address)
            status.text = style.text(if (copied) "已复制" else "复制失败")
        })
        content.addView(action("预览 PDF") {
            runCatching {
                JobsPDF.create(cacheDir, 420, 420, 1) { canvas, _ ->
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(qr, 30f, 30f, null)
                }.use { pdf ->
                    preview.setImageBitmap(pdf.render(0, 1))
                    status.text = "PDF · 1 / ${pdf.pageCount}"
                }
            }.onFailure { status.text = style.text("预览失败") }
        })
        content.addView(action("检查数据库", ::checkDatabase))

        avatar = JobsAvatarHistoryView(this, style)
        avatar.setAutoPagingEnabled(false)
        avatar.addPhoto(icon(android.R.drawable.ic_menu_gallery))
        content.addView(avatar)
        content.addView(label(style.text("点击加号选择示例图标")))
        val grid = JobsMediaGrid(this, style::text)
        grid.style(style.surface, style.foreground, style.border, style.text("添加媒体"), style.text("删除"))
        grid.bind(emptyList(), true, addAction = {
            JobsPhotoSourceSheet.show(this, style.surface, style.foreground,
                style.text("相册"), style.text("照相"), style.text("取消"),
                { avatar.addPhoto(icon(android.R.drawable.ic_menu_gallery)) },
                { avatar.addPhoto(icon(android.R.drawable.ic_menu_camera)) })
        })
        content.addView(grid)
        content.addView(label(style.text("仅演示表单，请勿输入真实密码")))
        content.addView(JobsAuthCard(this, style, 8, object : JobsAuthCard.Host {
            override fun usernameSuggestions(query: String) = emptyList<String>()

            override fun submit(request: JobsAuthCard.Submission, feedback: JobsAuthCard.Feedback) {
                feedback.reject(JobsAuthCard.Field.USERNAME, style.text("离线示例"))
            }
        }))
    }

    private fun icon(resource: Int): JobsAvatarHistoryView.Media {
        val image = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888)
        getDrawable(resource)?.mutate()?.apply {
            setTint(style.accent)
            setBounds(185, 65, 295, 175)
            draw(Canvas(image))
        }
        return JobsAvatarHistoryView.Media.photo(image)
    }

    private fun checkDatabase() {
        runCatching {
            if (database == null) {
                val config = resources.openRawResource(R.raw.database).bufferedReader().use { it.readText() }
                database = JobsMobileDB(File(filesDir, "example.db"), JSONObject(config))
            }
            database?.ready()?.whenComplete { reply, error ->
                runOnUiThread {
                    if (isDestroyed || isFinishing) return@runOnUiThread
                    val ok = error == null && reply?.optBoolean("ok") == true
                    status.text = style.text(if (ok) "数据库已打开" else "数据库打开失败")
                }
            }
        }.onFailure { status.text = style.text("数据库打开失败") }
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 16f
        setTextColor(style.foreground)
        gravity = Gravity.CENTER
        val inset = JobsUiStyle.dp(context, 6)
        setPadding(0, inset, 0, inset)
    }

    private fun action(key: String, run: () -> Unit) = Button(this).apply {
        text = style.text(key)
        setOnClickListener { run() }
    }

    override fun onDestroy() {
        avatar.setActive(false)
        database?.closeAsync()
        super.onDestroy()
    }
}
