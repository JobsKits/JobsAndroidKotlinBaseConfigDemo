package com.jobs.clipboard

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JobsClipboardContractTest {
    @Test
    fun missingServiceReturnsNoText() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val missing = object : android.content.ContextWrapper(context) {
            override fun getSystemService(name: String) = null
        }
        assertNull(JobsClipboard.read(missing))
        assertFalse(JobsClipboard.copy(missing, "test", "private"))
    }
}
