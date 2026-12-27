package com.jobs.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/** Read only on a user gesture. Never retain the Activity or clipboard contents. */
object JobsClipboard {
    fun copy(context: Context, label: String, text: CharSequence): Boolean {
        val service = context.getSystemService(ClipboardManager::class.java) ?: return false
        return try {
            service.setPrimaryClip(ClipData.newPlainText(label, text.toString()))
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun read(context: Context): CharSequence? = try {
        context.getSystemService(ClipboardManager::class.java)?.primaryClip
            ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
    } catch (_: SecurityException) {
        null
    }
}
