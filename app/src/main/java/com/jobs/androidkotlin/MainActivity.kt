package com.jobs.androidkotlin

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.Toast
import com.jobs.androidkotlin.demos.Colors
import com.jobs.androidkotlin.demos.DemoPanel
import com.jobs.androidkotlin.demos.DemoResultHost
import com.jobs.androidkotlin.demos.DemoRoutes
import com.jobs.androidkotlin.demos.ThemeState
import com.jobs.androidkotlin.demos.Ui
import com.jobs.androidkotlin.shell.DemoShell

public class MainActivity : Activity(), DemoResultHost {
    private lateinit var shell: DemoShell
    private var current: DemoPanel? = null
    private var handoff: ThemeState? = null
    private var documentResult: ((Int, Intent?) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shell = DemoShell(this, R.drawable.jobs_logo, R.drawable.jobs_splash, { node, palette, translate ->
            val colors = Colors(palette.background, palette.surface, palette.text, palette.muted, palette.line,
                palette.accent, palette.onAccent, palette.danger, palette.dark)
            val state = handoff?.takeIf { it.routeId == node.id } ?: ThemeState(node.id)
            handoff = null
            val panel = DemoPanel(this, Ui(this, colors), translate, ::openDemo, shell.locale, state)
            current = panel
            if (!DemoRoutes.render(node.id, panel)) {
                panel.title("此 Demo 待移植")
                panel.caption(node.swiftType.ifBlank { node.id })
                if (node.source.isNotBlank()) {
                    panel.action("源文件路径") {
                        panel.dialog().setTitle(panel.localize("源文件路径"))
                            .setMessage(node.source)
                            .setPositiveButton(panel.localize("关闭"), null).show()
                    }
                }
            }
            panel.pageContent
        }, ::closeCurrent, { current?.handleLocalBack() == true }) { dark ->
            setTheme(if (dark) R.style.JobsAppThemeNight else R.style.JobsAppThemeDay)
        }
        shell.create(savedInstanceState)
    }

    internal fun openDemo(id: String) = shell.open(id)

    override fun onSaveInstanceState(outState: Bundle) {
        shell.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (documentResult == null) refreshAppearance()
    }

    private fun refreshAppearance() {
        handoff = current?.themeState
        try {
            shell.changedConfiguration()
        } finally {
            handoff = null
        }
    }

    @Deprecated("Called by the platform legacy back dispatcher")
    override fun onBackPressed() {
        if (!shell.back()) super.onBackPressed()
    }

    override fun onDestroy() {
        shell.close()
        documentResult = null
        super.onDestroy()
    }

    private fun closeCurrent() {
        current?.let { panel ->
            if (panel.themeState === handoff) panel.closeForTheme() else panel.close()
        }
        current = null
    }

    override fun requestDemoResult(intent: Intent, handler: (Int, Intent?) -> Unit) {
        if (documentResult != null) return
        documentResult = handler
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, documentRequest)
        } catch (_: ActivityNotFoundException) {
            documentResult = null
            Toast.makeText(this, shell.localize("没有可用的系统应用"), Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Receives the platform Storage Access Framework result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != documentRequest) return
        val callback = documentResult ?: return
        documentResult = null
        // 先将选择结果交给发起请求的页面，再应用等待期间的主题变化。
        callback(resultCode, data)
        if (documentResult == null) refreshAppearance()
    }

    private companion object { const val documentRequest = 921 }
}
