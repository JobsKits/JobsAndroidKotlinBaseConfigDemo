package com.jobs.mobiledb

import org.json.JSONObject
import java.io.File

/** Blocking offline-message example for a worker thread. */
object Demo {
    init {
        System.loadLibrary("jmdb_jni")
    }

    @JvmStatic private external fun run(input: ByteArray): ByteArray?

    fun execute(directory: File, account: String, action: String, page: Int): JSONObject {
        require(directory.isAbsolute && directory.isDirectory) { "Expected an existing app-private directory" }
        val request = JSONObject()
            .put("dir", directory.absolutePath)
            .put("account", account)
            .put("action", action)
            .put("page", page)
        val data = checkNotNull(run(request.toString().toByteArray())) {
            "Missing response. Reopen to verify the operation."
        }
        return JSONObject(data.toString(Charsets.UTF_8))
    }
}
