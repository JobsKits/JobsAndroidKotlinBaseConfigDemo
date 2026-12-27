package com.jobs.androidkotlin.shell

import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ScrollView

/** One synchronous page rebuild only. Never persist field values or copy password fields. */
internal class ThemeViewState private constructor() {
    private val actions = mutableMapOf<String, (View) -> Unit>()

    companion object {
        fun capture(root: View) = ThemeViewState().apply { walk(root, "", true) }
    }

    fun restore(root: View) {
        walk(root, "", false)
        actions.clear()
    }

    private fun walk(view: View, path: String, saving: Boolean) {
        if (view.visibility != View.VISIBLE) return
        val key = "$path/${view.javaClass.name}"
        if (!saving) {
            actions[key]?.invoke(view)
        } else if (view is EditText && !password(view)) {
            val text = view.text.toString()
            val hint = view.hint?.toString()
            val type = view.inputType
            val start = view.selectionStart
            val end = view.selectionEnd
            val focused = view.hasFocus()
            actions[key] = { target ->
                val input = target as EditText
                if (input.inputType == type && input.hint?.toString() == hint) {
                    if (input.text.toString() != text) input.setText(text)
                    if (focused) input.requestFocus()
                    if (start >= 0 && end >= 0 && maxOf(start, end) <= input.length()) {
                        input.setSelection(start, end)
                    }
                }
            }
        } else if (view is ScrollView && view.scrollY > 0) {
            val y = view.scrollY
            actions[key] = { target -> target.post { target.scrollTo(0, y) } }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) walk(view.getChildAt(i), key + i, saving)
        }
    }

    private fun password(input: EditText): Boolean {
        if (input.transformationMethod is PasswordTransformationMethod) return true
        val variation = input.inputType and InputType.TYPE_MASK_VARIATION
        return if ((input.inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER) {
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        } else {
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        }
    }
}

