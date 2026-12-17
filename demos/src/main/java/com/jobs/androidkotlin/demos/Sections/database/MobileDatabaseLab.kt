package com.jobs.androidkotlin.demos

import android.widget.Button
import android.widget.LinearLayout
import com.jobs.mobiledb.Demo
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Executors

internal class MobileDatabaseLab(private val panel: DemoPanel) {
    companion object {
        const val ID = "JobsMobileDBDemo"
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val controls = mutableListOf<Button>()
    private val version = panel.caption("JobsMobileDB")
    private val stats = panel.text("")
    private val result = panel.caption("")
    private var account = "A"
    private var page = 0
    private var count = 0
    private val send = action("离线发送", "send")
    private val ack = action("重复确认", "ack")
    private val previous = button("上一页") { run("page", "上一页", account, page - 1) }
    private val next = button("下一页") { run("page", "下一页", account, page + 1) }
    private val messages = panel.ui.text("")

    fun render() {
        panel.cleanup(worker::shutdown)
        pair(action("写入 1,000 条", "seed"), send)
        pair(action("重开校验", "reopen"), ack)
        pair(action("回滚校验", "rollback"), button("切换账号") {
            run("status", "切换账号", if (account == "A") "B" else "A")
        })
        pair(action("万条测速", "bench"), button("清空本账号") {
            panel.dialog().setTitle(panel.localize("清空本账号") + " · " + account + "？")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ -> run("reset", "清空本账号") }
                .show()
        })
        pair(previous, next)
        panel.add(messages)
        run("status", "离线消息与回执")
    }

    private fun action(title: String, operation: String) = button(title) { run(operation, title) }

    private fun button(title: String, onTap: () -> Unit) = panel.button(title, onTap).also { controls.add(it) }

    private fun pair(left: Button, right: Button) {
        panel.add(panel.ui.horizontal().apply {
            addView(left, LinearLayout.LayoutParams(0, -2, 1f))
            addView(right, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = panel.ui.dp(8) })
        })
    }

    private fun enable(ready: Boolean) {
        controls.forEach { button ->
            val allowed = ready && when (button) {
                previous -> page > 0
                next -> (page + 1) * 50 < count
                send -> count >= 1000
                ack -> count == 1001
                else -> true
            }
            button.isEnabled = allowed
            button.alpha = if (allowed) 1f else .45f
        }
    }

    private fun run(action: String, title: String, target: String = account, index: Int = 0) {
        if (!panel.active) return
        enable(false)
        val progress = panel.localize(title) + "…"
        result.text = progress
        worker.execute {
            val data = try {
                Demo.execute(panel.activity.filesDir, target, action, index)
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                null
            }
            panel.activity.runOnUiThread {
                if (panel.active) {
                    update(data, target, action, title)
                    enable(true)
                }
            }
        }
    }

    private fun update(data: JSONObject?, target: String, action: String, title: String) {
        if (data == null || !data.optBoolean("verified")) {
            val error = panel.localize("校验失败") + " · " + (data?.optString("error") ?: "JNI")
            result.text = error
            return
        }
        val timing = String.format(Locale.ROOT, "✓ %s · %.2f ms", panel.localize(title), data.getDouble("elapsedMs"))
        result.text = timing
        // 测速在独立库完成，保留当前账号的页码和消息。
        if (action == "bench") return
        account = target
        count = data.getInt("count")
        page = data.getInt("page")
        val build = "JobsMobileDB " + data.getString("version") + " · SQLite " + data.getString("engine")
        val summary = panel.localize("账号") + " " + account + "   ·   " + panel.localize("消息") + " " + count +
            "   ·   " + (page + 1) + "/" + maxOf(1, (count + 49) / 50) +
            "\n" + panel.localize("待发送") + " " + data.getInt("pending") +
            "   ·   " + panel.localize("已发送") + " " + data.getInt("sent")
        version.text = build
        stats.text = summary
        val rows = data.getJSONArray("rows")
        messages.text = if (count == 0) panel.localize("请先写入消息") else
            (0 until rows.length()).joinToString("\n\n") { index ->
                val row = rows.getJSONObject(index)
                row.getString("body") + when (row.getString("state")) {
                    "sent" -> "   ·   " + panel.localize("已发送")
                    "pending" -> "   ·   " + panel.localize("待发送")
                    else -> ""
                }
            }
    }
}
