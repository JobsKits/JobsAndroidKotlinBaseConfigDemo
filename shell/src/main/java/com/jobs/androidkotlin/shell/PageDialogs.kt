package com.jobs.androidkotlin.shell

import android.app.Activity
import android.app.AlertDialog
import java.util.Collections
import java.util.WeakHashMap

/** A dialog must not outlive the page whose controls its callbacks reference. */
class PageDialogs {
    private val open = Collections.newSetFromMap(WeakHashMap<AlertDialog, Boolean>())

    fun builder(activity: Activity, dark: Boolean): AlertDialog.Builder {
        val theme = if (dark) android.R.style.Theme_Material_Dialog_Alert
                    else android.R.style.Theme_Material_Light_Dialog_Alert
        return object : AlertDialog.Builder(activity, theme) {
            override fun create(): AlertDialog = super.create().also { open.add(it) }
        }
    }

    fun dismiss() {
        open.filter { it.isShowing }.forEach { it.dismiss() }
        open.clear()
    }
}
