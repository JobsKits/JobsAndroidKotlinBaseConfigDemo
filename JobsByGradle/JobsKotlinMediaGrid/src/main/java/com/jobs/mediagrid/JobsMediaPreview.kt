package com.jobs.mediagrid

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.VideoView
import kotlin.math.abs
import kotlin.math.roundToInt

internal class JobsMediaPreview(
    private val context: Context,
    private val items: List<JobsMediaItem>,
    private val resolver: JobsMediaGrid.PreviewResolver?,
    private val localize: (String) -> String
) {
    private val dialog = Dialog(context, android.R.style.Theme_Material_NoActionBar)
    private val panel = object : FrameLayout(context) {
        override fun dispatchTouchEvent(event: MotionEvent): Boolean =
            super.dispatchTouchEvent(event) || touch(event)
    }
    private val content = FrameLayout(context)
    private val volume = control("◌", "开启声音")
    private val dots = LinearLayout(context)
    private var current = 0
    private var ticket = 0
    private var muted = true
    private var player: MediaPlayer? = null
    private var videoView: VideoView? = null
    private var image: ImageView? = null
    private var cancel: (() -> Unit)? = null
    private var startX = 0f
    private var startY = 0f
    private var zoom = 1f
    private var scaling = false
    private var lastX = 0f
    private var lastY = 0f
    private val detector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val view = image ?: return false
            zoom = (zoom * detector.scaleFactor).coerceIn(1f, 4f)
            view.scaleX = zoom
            view.scaleY = zoom
            if (zoom == 1f) {
                view.translationX = 0f
                view.translationY = 0f
            }
            return true
        }
    })

    init {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        panel.setBackgroundColor(Color.BLACK)
        panel.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val edges = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(edges.left, edges.top, edges.right, edges.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        panel.addView(content, FrameLayout.LayoutParams(-1, -1))
        val back = control("×", "关闭").apply { setOnClickListener { close() } }
        panel.addView(back, FrameLayout.LayoutParams(dp(52), dp(48), Gravity.TOP or Gravity.START))
        volume.setOnClickListener {
            muted = !muted
            updateVolume()
        }
        panel.addView(volume, FrameLayout.LayoutParams(dp(52), dp(48), Gravity.TOP or Gravity.END))
        dots.gravity = Gravity.CENTER
        panel.addView(dots, FrameLayout.LayoutParams(-1, dp(42), Gravity.BOTTOM))
        dialog.setContentView(panel)
        dialog.setOnDismissListener { stopPage() }
    }

    private fun control(title: String, label: String) = TextView(context).apply {
        text = title
        textSize = 26f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setBackgroundColor(0x66000000)
        contentDescription = localize(label)
        isFocusable = true
    }

    fun show(index: Int) {
        dialog.show()
        dialog.window?.apply {
            setLayout(-1, -1)
            setBackgroundDrawable(ColorDrawable(Color.BLACK))
            if (Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                statusBarColor = Color.BLACK
                @Suppress("DEPRECATION")
                navigationBarColor = Color.BLACK
            }
        }
        select(index)
    }

    fun close() {
        dialog.dismiss()
    }

    private fun select(index: Int) {
        stopPage()
        current = index
        zoom = 1f
        content.translationX = 0f
        content.translationY = 0f
        content.removeAllViews()
        val item = items[index]
        volume.visibility = if (item.video) View.VISIBLE else View.GONE
        updateVolume()
        dots.removeAllViews()
        for (position in items.indices) {
            dots.addView(TextView(context).apply {
                text = if (position == index) "●" else "○"
                setTextColor(Color.WHITE)
                setPadding(dp(3), 0, dp(3), 0)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
        }
        dots.contentDescription = "${index + 1} / ${items.size}"
        dots.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        if (item.source != null || resolver == null) {
            render(item, item.source)
            return
        }
        content.addView(ProgressBar(context), FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER))
        // 切页时宿主任务可能仍在回调，令牌阻止旧请求替换当前内容。
        val accepted = ticket
        cancel = resolver.resolve(item) { uri ->
            panel.post {
                if (!dialog.isShowing || accepted != ticket) return@post
                content.removeAllViews()
                render(item, uri)
            }
        }
    }

    private fun render(item: JobsMediaItem, uri: Uri?) {
        when {
            uri == null -> {
                val unavailable = control(localize("无法载入媒体"), "无法载入媒体").apply { textSize = 16f }
                content.addView(unavailable, FrameLayout.LayoutParams(-1, -1))
            }
            item.video -> {
                val view = VideoView(context)
                videoView = view
                content.addView(view, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
                view.setOnPreparedListener { media ->
                    if (videoView === view && dialog.isShowing) {
                        player = media
                        updateVolume()
                        view.start()
                    }
                }
                view.setOnErrorListener { _, _, _ ->
                    if (videoView === view) {
                        player = null
                        videoView = null
                        view.stopPlayback()
                        content.removeView(view)
                        render(item, null)
                    }
                    true
                }
                view.setVideoURI(uri)
            }
            else -> {
                val view = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = item.label
                }
                image = view
                content.addView(view, FrameLayout.LayoutParams(-1, -1))
                MediaImages.load(view, uri, video = false, animated = true, maximumSize = 2048)
            }
        }
    }

    private fun touch(event: MotionEvent): Boolean {
        detector.onTouchEvent(event)
        val x = event.x
        val y = event.y
        val dx = x - startX
        val dy = y - startY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = x
                lastX = x
                startY = y
                lastY = y
                scaling = zoom > 1f
            }
            MotionEvent.ACTION_POINTER_DOWN -> scaling = true
            MotionEvent.ACTION_MOVE -> {
                val view = image
                if (view != null && zoom > 1f && event.pointerCount == 1) {
                    val maximumX = view.width * (zoom - 1f) / 2
                    val maximumY = view.height * (zoom - 1f) / 2
                    view.translationX = (view.translationX + x - lastX).coerceIn(-maximumX, maximumX)
                    view.translationY = (view.translationY + y - lastY).coerceIn(-maximumY, maximumY)
                } else if (!scaling) {
                    if (abs(dx) > abs(dy)) content.translationX = dx / 2
                    else content.translationY = dy / 2
                }
                lastX = x
                lastY = y
            }
            MotionEvent.ACTION_UP -> {
                if (!scaling) {
                    when {
                        abs(dy) > abs(dx) && abs(dy) > dp(68) -> {
                            close()
                            return true
                        }
                        abs(dx) > abs(dy) && abs(dx) > dp(45) -> {
                            val next = current + if (dx < 0) 1 else -1
                            if (next in items.indices) select(next)
                        }
                        abs(dx) < dp(6) && abs(dy) < dp(6) -> videoView?.let {
                            if (it.isPlaying) it.pause() else it.start()
                        }
                    }
                }
                content.animate().translationX(0f).translationY(0f).setDuration(160)
            }
            MotionEvent.ACTION_CANCEL -> {
                content.translationX = 0f
                content.translationY = 0f
            }
        }
        return true
    }

    private fun stopPage() {
        ticket++
        image?.let(MediaImages::clear)
        image = null
        player = null
        val video = videoView
        videoView = null
        video?.stopPlayback()
        val cancelRequest = cancel
        cancel = null
        cancelRequest?.invoke()
    }

    private fun updateVolume() {
        volume.text = if (muted) "◌" else "◖"
        volume.contentDescription = localize(if (muted) "开启声音" else "关闭声音")
        val level = if (muted) 0f else 1f
        player?.setVolume(level, level)
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
}
