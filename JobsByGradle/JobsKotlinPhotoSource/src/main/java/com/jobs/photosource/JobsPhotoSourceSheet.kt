package com.jobs.photosource

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.widget.Button
import android.widget.LinearLayout
import kotlin.math.roundToInt

/** 仅选择照片来源。权限、系统选择器及选取结果由宿主处理。 */
object JobsPhotoSourceSheet {
    fun show(
        host: Activity,
        surface: Int,
        text: Int,
        albumTitle: String,
        cameraTitle: String,
        cancelTitle: String,
        onAlbum: () -> Unit,
        onCamera: () -> Unit
    ) {
        if (host.isFinishing || host.isDestroyed) return
        val dialog = Dialog(host)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(
            panel(host, surface, text, albumTitle, cameraTitle, cancelTitle, dialog::dismiss, onAlbum, onCamera)
        )
        val window = dialog.window ?: return
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        window.setWindowAnimations(android.R.style.Animation_InputMethod)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        // 主题变化可能只替换页面，Activity 的窗口仍然挂载。
        val page = host.findViewById<ViewGroup>(android.R.id.content)?.getChildAt(0) ?: host.window.decorView
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit

            override fun onViewDetachedFromWindow(view: View) {
                view.removeOnAttachStateChangeListener(this)
                dialog.dismiss()
            }
        }
        page.addOnAttachStateChangeListener(listener)
        dialog.setOnDismissListener { page.removeOnAttachStateChangeListener(listener) }
        window.setLayout(minOf(host.resources.displayMetrics.widthPixels, host.dp(544)), WRAP_CONTENT)
    }

    internal fun panel(
        context: Context,
        surface: Int,
        foreground: Int,
        albumTitle: String,
        cameraTitle: String,
        cancelTitle: String,
        dismiss: () -> Unit,
        onAlbum: () -> Unit,
        onCamera: () -> Unit
    ): LinearLayout {
        val options = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = context.rounded(surface)
            clipToOutline = true
            addView(context.action(albumTitle, android.R.drawable.ic_menu_gallery, foreground) {
                dismiss()
                onAlbum()
            })
            addView(context.action(cameraTitle, android.R.drawable.ic_menu_camera, foreground) {
                dismiss()
                onCamera()
            })
        }
        val cancel = context.action(cancelTitle, 0, Color.WHITE, dismiss).apply {
            background = RippleDrawable(
                ColorStateList.valueOf(0x36ffffff), context.rounded(0xffb61f30.toInt()), null
            )
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(12), 0, context.dp(12), context.dp(10))
            addView(options, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(cancel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = context.dp(10)
            })
        }
    }

    private fun Context.action(title: String, icon: Int, color: Int, action: () -> Unit) =
        Button(this).apply {
            text = title
            setTextColor(color)
            isAllCaps = false
            minHeight = dp(52)
            background = RippleDrawable(ColorStateList.valueOf(0x24000000), null, ColorDrawable(Color.WHITE))
            if (icon != 0) {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
                compoundDrawableTintList = ColorStateList.valueOf(color)
                compoundDrawablePadding = dp(12)
            }
            setPaddingRelative(dp(20), dp(8), dp(20), dp(8))
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            setOnClickListener { action() }
        }

    private fun Context.rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(16).toFloat()
    }

    private fun Context.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
