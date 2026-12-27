package com.jobs.mobiledb

import org.json.JSONObject
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One lease per owner. Closing is independent of the caller's future or coroutine. */
class JobsMobileDB(file: File, config: JSONObject) : AutoCloseable {
    private companion object {
        init {
            System.loadLibrary("jmdb_jni")
        }

        @JvmStatic private external fun nativeCall(utf8: ByteArray): ByteArray?

        val factory = ThreadFactory { task -> Thread(task, "JobsMobileDB").apply { isDaemon = true } }
        fun pool(size: Int) = ThreadPoolExecutor(
            size, size, 30, TimeUnit.SECONDS, ArrayBlockingQueue(64), factory
        )

        val io = pool(4)
        val cancellation = pool(1)
        val release = Executors.newSingleThreadExecutor(factory)
        val bytes = Semaphore(8 * 1024 * 1024)
    }

    @Volatile private var closed = false
    private var closing: CompletableFuture<JSONObject>? = null
    private val opening: CompletableFuture<JSONObject>

    init {
        require(file.isAbsolute) { "Expected an absolute app-private file" }
        val request = JSONObject(config.toString()).put("op", "open").put("path", file.absolutePath)
        opening = dispatch(request, io, false)
    }

    private fun dispatch(request: JSONObject, executor: Executor, checkOwner: Boolean): CompletableFuture<JSONObject> {
        val input = request.toString().toByteArray()
        require(input.size <= 1024 * 1024) { "Request exceeds 1 MiB" }
        val reserved = if (executor === release) 0 else input.size
        if (!bytes.tryAcquire(reserved)) throw RejectedExecutionException("Bridge queue full")
        try {
            return CompletableFuture.supplyAsync({
                if (checkOwner && closed) throw CancellationException()
                val output = checkNotNull(nativeCall(input)) { "No result. Resolve by operation ID." }
                JSONObject(output.toString(Charsets.UTF_8))
            }, executor).whenComplete { _, _ -> bytes.release(reserved) }
        } catch (failure: RuntimeException) {
            bytes.release(reserved)
            throw failure
        }
    }

    private fun deliver(value: JSONObject): JSONObject {
        if (closed) throw CancellationException()
        return JSONObject(value.toString())
    }

    fun ready(): CompletableFuture<JSONObject> = opening.thenApply(::deliver)

    fun call(command: JSONObject): CompletableFuture<JSONObject> {
        check(opening.isDone) { "Wait for ready() before submitting work" }
        val request = JSONObject(command.toString())
        val op = request.getString("op")
        require(op != "open" && op != "close") { "Use the constructor or closeAsync()" }
        if (closed) throw CancellationException()
        return opening.thenCompose { info ->
            if (!info.optBoolean("ok")) CompletableFuture.completedFuture(info)
            else {
                request.put("handle", info.getString("handle"))
                dispatch(request, if (op == "cancel") cancellation else io, true)
            }
        }.thenApply(::deliver)
    }

    fun cancel(request: String) = call(JSONObject().put("op", "cancel").put("request", request))

    @Synchronized
    fun closeAsync(): CompletableFuture<JSONObject> {
        closed = true
        val future = closing ?: opening.thenCompose { info ->
            if (!info.optBoolean("ok")) CompletableFuture.completedFuture(info)
            else dispatch(JSONObject().put("op", "close").put("handle", info.getString("handle")), release, false)
        }.also { closing = it }
        // A caller may cancel its copy without losing the native release.
        return future.thenApply { JSONObject(it.toString()) }
    }

    override fun close() {
        closeAsync()
    }
}
