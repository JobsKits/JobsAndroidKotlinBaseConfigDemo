package com.jobs.timer

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** 时长单位为毫秒。调度和取消在主线程执行，页面销毁时取消持有的任务。 */
object JobsTimer {
    fun interface Task {
        fun cancel()
    }

    internal fun interface Queue {
        fun post(delay: Long, action: () -> Unit): Task
    }

    private fun mainQueue(): Queue {
        val handler = Handler(Looper.getMainLooper())
        return Queue { delay, action ->
            val runnable = Runnable(action)
            handler.postDelayed(runnable, delay)
            Task { handler.removeCallbacks(runnable) }
        }
    }

    private fun positive(value: Long): Long {
        require(value > 0) { "Duration must be positive" }
        return value
    }

    class Stopwatch internal constructor(private val now: () -> Long) {
        constructor() : this(SystemClock::elapsedRealtime)

        private var accumulated = 0L
        private var started = -1L

        fun running() = started >= 0

        fun elapsed() = if (running()) accumulated + (now() - started) else accumulated

        fun start() {
            if (!running()) started = now()
        }

        fun pause() {
            accumulated = elapsed()
            started = -1
        }

        fun reset() {
            accumulated = 0
            started = -1
        }
    }

    class Countdown internal constructor(durationMs: Long, now: () -> Long) {
        constructor(durationMs: Long) : this(durationMs, SystemClock::elapsedRealtime)

        private val watch = Stopwatch(now)
        var duration = positive(durationMs)
            private set

        fun remaining() = (duration - watch.elapsed()).coerceAtLeast(0)

        fun running() = watch.running() && remaining() > 0

        fun start() {
            if (remaining() > 0) watch.start()
        }

        fun pause() = watch.pause()

        fun reset(durationMs: Long = duration) {
            duration = positive(durationMs)
            watch.reset()
        }
    }

    class Throttle internal constructor(windowMs: Long, private val now: () -> Long) {
        constructor(windowMs: Long) : this(windowMs, SystemClock::elapsedRealtime)

        private val window = positive(windowMs)
        private var last = -1L

        fun allow(): Boolean {
            val current = now()
            if (last >= 0 && current - last < window) return false
            last = current
            return true
        }
    }

    class Debouncer internal constructor(delayMs: Long, private val queue: Queue) : Task {
        constructor(delayMs: Long) : this(delayMs, mainQueue())

        private val delay = positive(delayMs)
        private var pending: Task? = null

        fun submit(action: () -> Unit) {
            cancel()
            pending = queue.post(delay) {
                pending = null
                action()
            }
        }

        override fun cancel() {
            pending?.cancel()
            pending = null
        }
    }

    /** immediate 为 true 时立即调用一次，否则在主线程下一次调度时开始。 */
    fun tick(periodMs: Long, immediate: Boolean, action: () -> Unit): Task =
        tick(periodMs, immediate, action, mainQueue())

    internal fun tick(periodMs: Long, immediate: Boolean, action: () -> Unit, queue: Queue): Task {
        positive(periodMs)
        var cancelled = false
        var pending: Task? = null
        fun run() {
            if (cancelled) return
            action()
            if (!cancelled) pending = queue.post(periodMs, ::run)
        }
        if (immediate) run() else pending = queue.post(0, ::run)
        return Task {
            cancelled = true
            pending?.cancel()
            pending = null
        }
    }
}
