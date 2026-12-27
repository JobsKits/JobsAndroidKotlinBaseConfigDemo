package com.jobs.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import kotlin.math.roundToInt

/** 颜色与翻译均由宿主提供，不在组件内另存偏好。 */
class JobsUiStyle(
    val surface: Int,
    val foreground: Int,
    val secondary: Int,
    val border: Int,
    val accent: Int,
    val onAccent: Int,
    val danger: Int,
    private val translate: (String) -> String
) {
    fun text(key: String): String = translate(key)

    fun background(context: Context, color: Int, outline: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(context, radius).toFloat()
            setStroke(dp(context, 1), outline)
        }

    companion object {
        fun dp(context: Context, amount: Int): Int =
            (amount * context.resources.displayMetrics.density).roundToInt()
    }
}
