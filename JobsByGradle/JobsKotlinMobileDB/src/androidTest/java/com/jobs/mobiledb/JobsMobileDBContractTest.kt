package com.jobs.mobiledb

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JobsMobileDBContractTest {
    @Test
    fun reopensAndAcknowledgesTheSameOfflineMessage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "queue").toFile()
        for (action in listOf("seed", "send", "reopen", "ack")) {
            val reply = Demo.execute(dir, "A", action, 0)
            assertTrue(reply.toString(), reply.getBoolean("ok") && reply.getBoolean("verified"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            JobsMobileDB(java.io.File("relative"), org.json.JSONObject())
        }
    }
}
