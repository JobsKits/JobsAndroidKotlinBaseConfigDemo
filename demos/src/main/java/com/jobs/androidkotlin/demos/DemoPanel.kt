package com.jobs.androidkotlin.demos

import com.jobs.androidkotlin.shell.ShellColorRoles
import android.app.Activity
import com.jobs.androidkotlin.shell.PageDialogs
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

public data class Colors(
    val background: Int, override val surface: Int, val text: Int, val muted: Int,
    val line: Int, val accent: Int, val onAccent: Int, val danger: Int, override val dark: Boolean
) : ShellColorRoles

public class Ui(val activity: Activity, val colors: Colors) {
    fun dp(value: Number): Int = (value.toFloat() * activity.resources.displayMetrics.density + .5f).toInt()
    fun vertical() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    fun horizontal() = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    fun text(value: String, size: Number = 16): TextView = TextView(activity).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(colors.text)
    }
    fun background(color: Int, radiusDp: Number = 12): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }
    fun border(color: Int, radiusDp: Number = 10): GradientDrawable = background(color, radiusDp).apply {
        setStroke(dp(1), this@Ui.colors.line)
    }
    fun ripple(color: Int, radiusDp: Number = 10): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(colors.panelRipple), background(color, radiusDp), null
    )
}

public interface DemoResultHost {
    fun requestDemoResult(intent: Intent, handler: (Int, Intent?) -> Unit)
}

/** 仅在同一路由刷新外观时交接数据，不持有旧页面或回调。 */
public class ThemeState(val routeId: String) {
    internal var initialSecure: Boolean? = null
    internal var mediaGrid: MediaGridLab.GridState? = null
}

public class DemoPanel(
    val activity: Activity,
    val ui: Ui,
    private val translate: (String) -> String,
    private val route: (String) -> Unit,
    val locale: java.util.Locale,
    val themeState: ThemeState = ThemeState("")
) : AutoCloseable {
    val root: LinearLayout = ui.vertical().apply {
        setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(24))
        isFocusableInTouchMode = true
    }
    val view: ScrollView = ScrollView(activity).apply {
        isFillViewport = true
        setBackgroundColor(ui.colors.background)
        addView(root, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
    var active = true
        private set
    var rebuilding = false
        private set
    private val cleanups = mutableListOf<() -> Unit>()
    var localBack: (() -> Unit)? = null

    fun handleLocalBack(): Boolean {
        if (!active) return false
        val action = localBack ?: return false
        action()
        return true
    }

    internal var standaloneContent: View? = null
    val pageContent: View get() = standaloneContent ?: view

    fun localize(text: String): String = translate(text)
    fun format(template: String, vararg args: Any) = String.format(locale, localize(template), *args)
    private val dialogs = PageDialogs()
    fun dialog() = dialogs.builder(activity, ui.colors.dark)
    fun open(id: String) { if (active) route(id) }
    fun cleanup(onClose: () -> Unit) { cleanups += onClose }
    fun pick(intent: Intent, handler: (Int, Intent?) -> Unit) {
        val host = activity as? DemoResultHost ?: return
        host.requestDemoResult(intent) { result, data -> if (active) handler(result, data) }
    }
    fun add(view: View) {
        val params = view.layoutParams as? LinearLayout.LayoutParams ?: layoutParams()
        params.topMargin = ui.dp(9)
        root.addView(view, params)
    }
    fun text(value: String): TextView = ui.text(localize(value)).also(::add)
    fun title(value: String): TextView = text(value).apply { textSize = 21f; setTypeface(typeface, Typeface.BOLD) }
    fun caption(value: String): TextView = text(value).apply {
        textSize = 13f
        setTextColor(ui.colors.muted)
        setLineSpacing(ui.dp(2).toFloat(), 1f)
    }
    fun input(hint: String, initial: String = ""): EditText = EditText(activity).apply {
        this.hint = localize(hint)
        setText(initial)
        setTextColor(ui.colors.text)
        setHintTextColor(ui.colors.muted)
        textSize = 16f
        minHeight = ui.dp(48)
        setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8))
        background = ui.border(ui.colors.surface)
    }
    fun field(hint: String, initial: String = ""): EditText = input(hint, initial).also(::add)
    fun button(title: String, onTap: () -> Unit): Button = Button(activity).apply {
        text = localize(title)
        isAllCaps = false
        minHeight = ui.dp(48)
        minimumHeight = ui.dp(48)
        setTextColor(ui.colors.onAccent)
        textSize = 15f
        setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6))
        background = ui.ripple(ui.colors.accent)
        setOnClickListener { onTap() }
    }
    fun action(title: String, onTap: () -> Unit): Button = button(title, onTap).also(::add)
    fun pair(vararg actions: Pair<String, () -> Unit>): LinearLayout = ui.horizontal().apply {
        actions.forEachIndexed { index, (title, onTap) ->
            val params = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (index != 0) marginStart = ui.dp(8)
            }
            addView(button(title, onTap), params)
        }
    }.also(::add)
    fun layoutParams(height: Int = WRAP_CONTENT) = LinearLayout.LayoutParams(MATCH_PARENT, height)

    fun closeForTheme() {
        rebuilding = true
        close()
    }

    override fun close() {
        if (!active) return
        active = false
        dialogs.dismiss()
        cleanups.asReversed().forEach { it() }
        cleanups.clear()
    }
}
