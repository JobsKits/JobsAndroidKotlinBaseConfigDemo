package com.jobs.mediagrid

import android.net.Uri

/** id 用于去重和拖拽定位，缺少原图时由宿主按需解析。 */
data class JobsMediaItem(
    val id: String,
    val label: String,
    val thumbnail: Uri? = null,
    val source: Uri? = null,
    val video: Boolean = false
) {
    companion object {
        fun local(source: Uri, label: String, video: Boolean = false) =
            JobsMediaItem(source.toString(), label, source = source, video = video)
    }
}
