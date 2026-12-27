package com.jobs.ui

import android.media.AudioAttributes
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import android.view.View

/** 每个使用者独立持有，在 View 进入及离开窗口时配对调用 attach 和 detach。 */
class JobsFeedback {
    private var pool: SoundPool? = null
    private var sample = 0
    private var loaded = false

    fun attach(view: View) {
        if (pool != null) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val current = SoundPool.Builder()
            .setMaxStreams(1)
            .setAudioAttributes(attributes)
            .build()
        pool = current
        current.setOnLoadCompleteListener { sender, id, status ->
            if (sender === pool && id == sample) loaded = status == 0
        }
        sample = current.load(view.context, R.raw.jobs_feedback_whoosh, 1)
    }

    fun play(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (loaded) pool?.play(sample, 0.45f, 0.45f, 1, 0, 1f)
    }

    fun detach() {
        pool?.release()
        pool = null
        loaded = false
    }
}
