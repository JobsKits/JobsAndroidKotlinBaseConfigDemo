package com.jobs.messages

import android.content.Context
import android.view.View

/** 单条消息由稳定 id 标识。行视图和选择控件均可由宿主提供。 */
class JobsMessageItem(val id: String, val title: String) {
    fun interface RowFactory {
        fun create(context: Context, message: JobsMessageItem): View
    }

    fun interface SelectorFactory {
        fun create(context: Context, message: JobsMessageItem, selected: Boolean): View?
    }

    var summary = ""
        private set
    var isPinned = false
        private set
    internal var rowFactory: RowFactory? = null
        private set
    internal var selectorFactory: SelectorFactory? = null
        private set
    internal var tap: ((JobsMessageItem) -> Unit)? = null
        private set
    internal var swipeActions: List<JobsMessageAction>? = null
        private set

    fun id() = id

    fun title() = title

    fun summary() = summary

    fun bySummary(value: String) = apply { summary = value }

    fun byRow(factory: RowFactory) = apply { rowFactory = factory }

    fun bySelector(factory: SelectorFactory) = apply { selectorFactory = factory }

    fun onTap(action: (JobsMessageItem) -> Unit) = apply { tap = action }

    /** 未配置时默认允许删除，传入空列表可禁用侧滑。 */
    fun bySwipeActions(actions: List<JobsMessageAction>) = apply { swipeActions = actions.toList() }

    fun byPinned(value: Boolean) = apply { isPinned = value }
}
