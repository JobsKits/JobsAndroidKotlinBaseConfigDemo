package com.jobs.timer

import org.junit.Assert.*
import org.junit.Test

class JobsTimerTest {
    private var now = 0L
    private val tasks = ArrayDeque<() -> Unit>()
    private val queue = JobsTimer.Queue { _, action ->
        tasks.add(action)
        JobsTimer.Task { tasks.remove(action) }
    }

    @Test fun stopwatchExcludesPausedTimeAndIgnoresRepeatedStart() {
        val watch = JobsTimer.Stopwatch { now }
        watch.start()
        now = 50
        watch.start()
        now = 100
        watch.pause()
        now = 200
        assertEquals(100L, watch.elapsed())
        watch.start()
        now = 350
        assertEquals(250L, watch.elapsed())
        watch.reset()
        assertEquals(0L, watch.elapsed())
        assertFalse(watch.running())
    }

    @Test fun countdownResumesClampsAndResets() {
        val timer = JobsTimer.Countdown(7000) { now }
        timer.start()
        now = 2500
        timer.pause()
        now = 8500
        assertEquals(4500L, timer.remaining())
        timer.start()
        now = 14000
        assertEquals(0L, timer.remaining())
        assertFalse(timer.running())
        timer.reset(10000)
        assertEquals(10000L, timer.remaining())
        assertFalse(timer.running())
    }

    @Test fun throttleAcceptsBoundary() {
        val throttle = JobsTimer.Throttle(800) { now }
        assertTrue(throttle.allow())
        now = 799
        assertFalse(throttle.allow())
        now = 800
        assertTrue(throttle.allow())
    }

    @Test fun debounceReplacesPendingActionAndCancels() {
        val debounce = JobsTimer.Debouncer(600, queue)
        debounce.submit { fail("Superseded action ran") }
        debounce.submit { now++ }
        assertEquals(1, tasks.size)
        tasks.removeFirst().invoke()
        assertEquals(1L, now)
        debounce.submit { fail("Cancelled action ran") }
        debounce.cancel()
        assertTrue(tasks.isEmpty())
    }

    @Test fun tickCanBeCancelledFromItsOwnCallback() {
        lateinit var handle: JobsTimer.Task
        handle = JobsTimer.tick(100, true, { if (++now == 2L) handle.cancel() }, queue)
        assertEquals(1L, now)
        tasks.removeFirst().invoke()
        assertEquals(2L, now)
        assertTrue(tasks.isEmpty())
        val deferred = JobsTimer.tick(100, false, { fail("Cancelled tick ran") }, queue)
        deferred.cancel()
        assertTrue(tasks.isEmpty())
    }

    @Test fun rejectsInvalidDuration() {
        assertThrows(IllegalArgumentException::class.java) { JobsTimer.Countdown(0) { now } }
        assertThrows(IllegalArgumentException::class.java) { JobsTimer.tick(-1, true, {}, queue) }
    }
}
