package com.jobs.ui

import android.content.Context
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class JobsAuthCardTest {
    private fun onMain(test: (Context) -> Unit) {
        val runner = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask {
            test(ContextThemeWrapper(runner.targetContext, android.R.style.Theme_Material_Light_NoActionBar))
        }
        runner.runOnMainSync(task)
        task.get()
    }

    private class RecordingHost : JobsAuthCard.Host {
        val requests = mutableListOf<JobsAuthCard.Submission>()
        override fun usernameSuggestions(query: String) = emptyList<String>()

        override fun submit(request: JobsAuthCard.Submission, feedback: JobsAuthCard.Feedback) {
            requests += request
        }
    }

    private val style = JobsUiStyle(Color.WHITE, Color.BLACK, Color.GRAY, Color.LTGRAY, Color.BLUE, Color.WHITE, Color.RED) { it }

    private fun View.descendants(): Sequence<View> = sequence {
        yield(this@descendants)
        if (this@descendants is ViewGroup) {
            for (index in 0 until childCount) yieldAll(getChildAt(index).descendants())
        }
    }

    @Test
    fun registrationValidatesNormalizedPasswordsAndClearsOnModeChange() = onMain { context ->
        val host = RecordingHost()
        val card = JobsAuthCard(context, style, 6, host)
        card.setMode(JobsAuthCard.Mode.REGISTER)
        card.setUsername(" Jobs_1 ")
        val fields = card.descendants().filterIsInstance<EditText>().toList()
        val register = card.descendants().filterIsInstance<Button>().first { it.text.toString() == style.text("注册") }
        fields[1].setText("abcde" + "e\u0301")
        fields[2].setText("wrong")
        assertFalse(register.isEnabled)
        fields[2].setText("abcdeé")
        assertTrue(register.isEnabled)
        register.performClick()
        val request = host.requests.single()
        assertEquals("Jobs_1", request.username)
        assertEquals("abcdeé", request.password)
        assertEquals(JobsAuthCard.Mode.REGISTER, request.mode)
        assertFalse(request.rememberPassword)
        card.setMode(JobsAuthCard.Mode.LOGIN)
        assertTrue(fields[1].text.isEmpty() && fields[2].text.isEmpty())
        assertTrue(fields[1].transformationMethod is PasswordTransformationMethod)
    }

    @Test
    fun invalidLoginRemainsLocalAndValidLoginForwardsRememberFlag() = onMain { context ->
        val host = RecordingHost()
        val card = JobsAuthCard(context, style, 6, host)
        val login = card.descendants().filterIsInstance<Button>().first { it.text.toString() == style.text("登录") }
        card.setUsername("x")
        login.performClick()
        assertTrue(host.requests.isEmpty())
        assertTrue(card.descendants().filterIsInstance<TextView>().any {
            it.visibility == View.VISIBLE && it.text.toString() == style.text("请输入有效的用户名")
        })
        card.setUsername("Jobs")
        card.setRememberPassword(true)
        card.descendants().filterIsInstance<EditText>().elementAt(1).setText("sample")
        login.performClick()
        assertTrue(host.requests.single().rememberPassword)
    }
}
