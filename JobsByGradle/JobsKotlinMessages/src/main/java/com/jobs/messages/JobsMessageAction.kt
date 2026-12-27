package com.jobs.messages

import android.graphics.Color

/** 单个侧滑操作的标题、样式和执行动作。 */
class JobsMessageAction(val title: String) {
    internal var background = 0
        private set
    internal var tint = Color.WHITE
        private set
    internal var icon = 0
        private set
    internal var callback: ((JobsMessageItem) -> Unit)? = null
        private set

    fun byBackground(color: Int) = apply { background = color }

    fun byTint(color: Int) = apply { tint = color }

    fun byIcon(drawable: Int) = apply { icon = drawable }

    fun onTap(action: (JobsMessageItem) -> Unit) = apply { callback = action }
}
