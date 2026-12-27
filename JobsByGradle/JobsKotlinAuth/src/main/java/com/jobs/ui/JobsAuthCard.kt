package com.jobs.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.jobs.auth.R
import java.text.Normalizer

/** 组件负责校验和展示，认证、账号历史与密码保管由宿主实现。 */
@SuppressLint("ViewConstructor")
class JobsAuthCard(
    context: Context,
    private val style: JobsUiStyle,
    private val passwordMinimum: Int,
    private val host: Host
) : LinearLayout(context) {
    enum class Mode { LOGIN, REGISTER, RECOVERY }
    enum class Field { USERNAME, PASSWORD, CONFIRMATION }

    // 不使用 data class，避免默认 toString 输出凭据。
    class Submission(
        val mode: Mode,
        val username: String,
        val password: String,
        val rememberPassword: Boolean
    )

    interface Host {
        fun usernameSuggestions(query: String): List<String>
        fun submit(request: Submission, feedback: Feedback)
        fun rememberedPassword(username: String): String? = null
        fun rememberChanged(username: String, enabled: Boolean) {}
    }

    interface Feedback {
        fun reject(field: Field, message: String)
        fun accept()
    }

    private val usernamePattern = Regex("[A-Za-z0-9_]{3,32}")
    private val modeFeedback = JobsFeedback()
    private var currentMode = Mode.LOGIN
    private var revision = 0L
    private var selectingSuggestion = false
    private var settingRemember = false
    private var rememberedUsername: String? = null
    private val title = label(22, style.foreground)
    private val username = FieldRow("用户名", false)
    private val suggestions = LinearLayout(context).apply { orientation = VERTICAL }
    private val password = FieldRow("密码", true)
    private val confirmation = FieldRow("确认密码", true)
    private val remember = CheckBox(context)
    private val submitButton = button("", true, ::submit)
    private val actions = LinearLayout(context)
    private val user: String get() = username.value.trim()

    init {
        orientation = VERTICAL
        isFocusableInTouchMode = true
        setPadding(dp(15), dp(12), dp(15), dp(12))
        setFramed(true)
        setOnClickListener { dismissKeyboard() }
        remember.text = style.text("记住密码")
        remember.setTextColor(style.foreground)
        remember.setOnCheckedChangeListener { _, checked ->
            if (!settingRemember) host.rememberChanged(user, checked)
        }
        listOf(title, username, suggestions, password, confirmation, remember, submitButton, actions)
            .forEach { addView(it, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(4) }) }
        updateMode()
    }

    fun setMode(value: Mode) {
        if (value == currentMode) return
        dismissKeyboard()
        currentMode = value
        revision++
        clearPasswords()
        password.setRevealed(false)
        confirmation.setRevealed(false)
        username.clearError()
        updateMode()
        modeFeedback.play(this)
    }

    fun setUsername(value: String) {
        username.input.setText(value)
    }

    fun setFramed(framed: Boolean) {
        background = if (framed) style.background(context, style.surface, style.border, 14) else null
    }

    fun setRememberPassword(enabled: Boolean) {
        settingRemember = true
        remember.isChecked = enabled
        settingRemember = false
    }

    fun clearPasswords() {
        rememberedUsername = null
        password.input.text.clear()
        confirmation.input.text.clear()
    }

    private fun updateMode() {
        val name = when (currentMode) {
            Mode.LOGIN -> "登录"
            Mode.REGISTER -> "新用户注册"
            Mode.RECOVERY -> "找回密码"
        }
        title.text = style.text(name)
        submitButton.text = style.text(if (currentMode == Mode.REGISTER) "注册" else name)
        confirmation.visibility = if (currentMode == Mode.LOGIN) GONE else VISIBLE
        remember.visibility = if (currentMode == Mode.LOGIN) VISIBLE else GONE
        actions.removeAllViews()
        if (currentMode == Mode.LOGIN) {
            actions.addView(button("新用户注册") { setMode(Mode.REGISTER) }, LayoutParams(0, WRAP_CONTENT, 1f))
            actions.addView(button("找回密码") { setMode(Mode.RECOVERY) }, LayoutParams(0, WRAP_CONTENT, 1f))
        } else {
            val back = button("返回登录") { setMode(Mode.LOGIN) }
            back.text = resources.getString(R.string.jobs_auth_back, style.text("返回登录"))
            actions.addView(back, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        validate()
        updateSuggestions()
    }

    private fun changed(field: FieldRow) {
        revision++
        field.clearError()
        if (field === username) {
            if (rememberedUsername != null && rememberedUsername != user) {
                clearPasswords()
                setRememberPassword(false)
            }
            updateSuggestions()
        }
        validate()
    }

    private fun validate() {
        val secret = password.value
        val mismatch = currentMode != Mode.LOGIN && confirmation.value.isNotEmpty() &&
            normalize(confirmation.value) != normalize(secret)
        if (mismatch && confirmation.input.hasFocus()) {
            confirmation.error(style.text("两次输入内容不一致"), false)
        } else if (!mismatch && currentMode != Mode.LOGIN) {
            confirmation.clearError()
        }
        val allowed = currentMode == Mode.LOGIN ||
            (usernamePattern.matches(user) && validSecret(secret) && confirmation.value.isNotEmpty() && !mismatch)
        submitButton.isEnabled = allowed
        submitButton.alpha = if (allowed) 1f else 0.55f
    }

    private fun submit() {
        if (!usernamePattern.matches(user)) {
            username.error(style.text("请输入有效的用户名"), true)
            return
        }
        if (password.value.isEmpty() || (currentMode != Mode.LOGIN && !validSecret(password.value))) {
            password.error(style.text("请输入有效的密码"), true)
            return
        }
        val secret = normalize(password.value)
        if (currentMode != Mode.LOGIN && secret != normalize(confirmation.value)) {
            confirmation.error(style.text("两次输入内容不一致"), true)
            return
        }
        dismissKeyboard()
        val sent = ++revision
        val request = Submission(currentMode, user, secret, currentMode == Mode.LOGIN && remember.isChecked)
        host.submit(request, object : Feedback {
            // 旧请求的回调不能覆盖新输入，也不能在离页后重新显示错误。
            override fun reject(field: Field, message: String) {
                post {
                    if (revision != sent || !isAttachedToWindow) return@post
                    val row = when (field) {
                        Field.USERNAME -> username
                        Field.PASSWORD -> password
                        Field.CONFIRMATION -> confirmation
                    }
                    row.error(message, true)
                }
            }

            override fun accept() {
                post {
                    if (revision == sent && isAttachedToWindow) clearPasswords()
                }
            }
        })
    }

    private fun updateSuggestions() {
        suggestions.removeAllViews()
        val query = user
        if (currentMode != Mode.LOGIN || !username.input.hasFocus() || query.isEmpty() || selectingSuggestion) {
            suggestions.visibility = GONE
            return
        }
        for (candidate in host.usernameSuggestions(query)) {
            val start = candidate.indexOf(query, ignoreCase = true)
            if (start < 0) continue
            val choice = button(candidate) { choose(candidate) }
            choice.text = SpannableString(candidate).apply {
                setSpan(ForegroundColorSpan(style.foreground), start, start + query.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            choice.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            suggestions.addView(choice, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            if (suggestions.childCount == 5) break
        }
        suggestions.visibility = if (suggestions.childCount == 0) GONE else VISIBLE
    }

    private fun choose(name: String) {
        selectingSuggestion = true
        username.input.setText(name)
        username.input.setSelection(name.length)
        val saved = host.rememberedPassword(name)
        setRememberPassword(saved != null)
        password.input.setText(saved.orEmpty())
        rememberedUsername = if (saved == null) null else name
        requestFocus()
        selectingSuggestion = false
    }

    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFC)

    private fun validSecret(value: String): Boolean {
        val normalized = normalize(value)
        return normalized.codePointCount(0, normalized.length) in passwordMinimum..128 &&
            normalized.toByteArray(Charsets.UTF_8).size <= 512
    }

    private fun dismissKeyboard() {
        requestFocus()
        val token = windowToken ?: return
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(token, 0)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        modeFeedback.attach(this)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        revision++
        clearPasswords()
        modeFeedback.detach()
    }

    private fun label(size: Int, color: Int) = TextView(context).apply {
        textSize = size.toFloat()
        setTextColor(color)
    }

    private fun button(value: String, filled: Boolean = false, action: () -> Unit) = Button(context).apply {
        text = style.text(value)
        setTextColor(if (filled) style.onAccent else style.accent)
        isAllCaps = false
        minimumHeight = dp(44)
        minHeight = dp(44)
        background = style.background(context, if (filled) style.accent else style.surface, style.border, 9)
        setOnClickListener { action() }
    }

    private fun dp(value: Int) = JobsUiStyle.dp(context, value)

    private inner class FieldRow(hint: String, secret: Boolean) : LinearLayout(this@JobsAuthCard.context) {
        private val message = label(13, style.danger)
        private val border = LinearLayout(context)
        val input = EditText(context)
        val value: String get() = input.text.toString()
        private val clear = button("×") { input.text.clear() }
        private val eye = if (secret) button("◉") { setRevealed(!revealed) } else null
        private var revealed = false

        init {
            orientation = VERTICAL
            addView(message, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            border.gravity = Gravity.CENTER_VERTICAL
            addView(border, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            input.hint = style.text(hint)
            input.setTextColor(style.foreground)
            input.setHintTextColor(style.secondary)
            input.isSingleLine = true
            input.isSaveEnabled = false
            input.inputType = InputType.TYPE_CLASS_TEXT or
                if (secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            input.background = null
            input.setPadding(dp(12), dp(8), 0, dp(8))
            border.addView(input, LayoutParams(0, dp(48), 1f))
            clear.contentDescription = style.text("清除")
            border.addView(clear, LayoutParams(dp(46), dp(44)))
            if (eye != null) {
                border.addView(eye, LayoutParams(dp(46), dp(44)))
                setRevealed(false)
            }
            clearError()
            updateClear()
            input.setOnFocusChangeListener { _, _ ->
                updateClear()
                if (this === username) updateSuggestions()
            }
            input.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    updateClear()
                    changed(this@FieldRow)
                }
            })
        }

        fun setRevealed(value: Boolean) {
            if (eye == null) return
            revealed = value
            val selection = input.selectionStart
            input.transformationMethod = if (value) null else PasswordTransformationMethod.getInstance()
            input.setSelection(selection.coerceIn(0, input.length()))
            eye.text = if (value) "⊘" else "◉"
            eye.contentDescription = style.text(if (value) "隐藏密码" else "显示密码")
        }

        fun clearError() {
            message.visibility = GONE
            border.background = style.background(context, style.surface, style.border, 9)
        }

        fun error(text: String, shake: Boolean) {
            message.text = text
            message.visibility = VISIBLE
            border.background = style.background(context, style.surface, style.danger, 9)
            if (shake && ValueAnimator.areAnimatorsEnabled()) {
                val offset = dp(5).toFloat()
                ObjectAnimator.ofFloat(border, View.TRANSLATION_X, 0f, offset, -offset, dp(3).toFloat(), 0f)
                    .setDuration(225).start()
            }
        }

        private fun updateClear() {
            clear.visibility = if (input.hasFocus() && input.length() > 0) VISIBLE else GONE
        }
    }
}
