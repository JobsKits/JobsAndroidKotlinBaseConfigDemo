package com.jobs.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.jobs.photosource.JobsPhotoSourceSheet
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs
import kotlin.math.roundToInt

/** 头像历史。展开时播放当前视频，集合含视频时关闭自动翻页。 */
@SuppressLint("ViewConstructor")
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class JobsAvatarHistoryView(context: Context, private val style: JobsUiStyle) : LinearLayout(context) {
    data class Media(
        val uri: Uri?,
        val video: Boolean,
        val thumbnail: Int,
        val bitmap: Bitmap? = null
    ) {
        companion object {
            fun photo(bitmap: Bitmap): Media = Media(null, false, 0, bitmap)
        }
    }

    private val collapsedHeight = dp(105)
    private val expandedHeight = dp(280)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val frame = FrameLayout(context)
    private val image = ImageView(context)
    private val video = PlayerView(context)
    private val mute = ImageButton(context)
    private val page = TextView(context)
    private val controls = LinearLayout(context)
    private val feedback = JobsFeedback()
    private val autoPage = Runnable { move(1) }
    private var media: List<Media> = emptyList()
    private var selected = 0
    private var imageLoad: Future<*>? = null
    private var imageRevision = 0L
    private var player: ExoPlayer? = null
    private var chooseSource: (() -> Unit)? = null
    private var expanded = false
    private var autoEnabled = true
    private var active = true
    private var muted = true
    private var gesture = false
    private var axis: Axis? = null
    private var downX = 0f
    private var downY = 0f
    private var initialized = false

    private enum class Axis { HORIZONTAL, VERTICAL }

    init {
        orientation = VERTICAL
        background = style.background(context, style.surface, style.border, 14)
        frame.contentDescription = style.text("头像历史")
        frame.background = style.background(context, style.surface, style.border, 14)
        frame.clipToOutline = true
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        frame.addView(image, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER))
        video.useController = false
        video.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        video.setShutterBackgroundColor(Color.TRANSPARENT)
        video.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        video.isClickable = false
        frame.addView(video, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER))
        frame.setOnClickListener {
            val choose = chooseSource
            if (choose == null) setExpanded(!expanded, true) else if (!expanded) choose()
        }
        mute.background = style.background(context, 0xcc191919.toInt(), Color.TRANSPARENT, 22)
        mute.setColorFilter(Color.WHITE)
        mute.setOnClickListener {
            muted = !muted
            updateVolume()
        }
        frame.addView(mute, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.END).apply {
            setMargins(dp(8), dp(8), dp(8), 0)
        })
        addView(frame, LayoutParams(MATCH_PARENT, collapsedHeight))
        page.gravity = Gravity.CENTER
        page.setTextColor(style.secondary)
        addView(page, LayoutParams(MATCH_PARENT, dp(24)))
        addView(controls, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        button("上一张") { move(-1) }
        button("下一张") { move(1) }
        initialized = true
        render()
    }

    fun setPhotoSourceActions(host: Activity, album: () -> Unit, camera: () -> Unit) {
        chooseSource = {
            JobsPhotoSourceSheet.show(
                host, style.surface, style.foreground, style.text("相册"),
                style.text("照相"), style.text("取消"), album, camera
            )
        }
    }

    fun addPhoto(photo: Media) {
        media = listOf(photo) + media
        selected = 0
        muted = true
        render()
    }

    fun setMedia(items: List<Media>) {
        val current = media.getOrNull(selected)
        media = items.toList()
        val retained = current?.let(media::indexOf) ?: -1
        selected = if (retained >= 0) retained else selected.coerceIn(0, maxOf(0, media.lastIndex))
        muted = true
        render()
    }

    fun setAutoPagingEnabled(enabled: Boolean) {
        autoEnabled = enabled
        schedule()
    }

    fun isAutoPagingAllowed(): Boolean = autoEnabled && media.size > 1 && media.none { it.video }

    fun setActive(value: Boolean) {
        active = value
        render()
    }

    fun isExpanded(): Boolean = expanded

    private fun move(amount: Int) {
        if (media.size < 2) return
        selected = Math.floorMod(selected + amount, media.size)
        muted = true
        render()
    }

    private fun setExpanded(open: Boolean, fromUser: Boolean) {
        resize(if (open) expandedHeight else collapsedHeight)
        if (expanded == open) {
            schedule()
            return
        }
        expanded = open
        render()
        if (open && fromUser) feedback.play(this)
    }

    private fun resize(requested: Int) {
        val layout = frame.layoutParams
        val height = requested.coerceIn(collapsedHeight, expandedHeight)
        if (height == layout.height) return
        layout.height = height
        frame.layoutParams = layout
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            gesture = event.y < frame.bottom
            axis = null
            downX = event.x
            downY = event.y
            if (gesture) {
                parent?.requestDisallowInterceptTouchEvent(true)
                removeCallbacks(autoPage)
            }
        }
        if (!gesture) return super.dispatchTouchEvent(event)
        val dx = event.x - downX
        val dy = event.y - downY
        if (action == MotionEvent.ACTION_MOVE) {
            if (axis == null && maxOf(abs(dx), abs(dy)) > touchSlop) {
                axis = if (abs(dy) >= abs(dx)) Axis.VERTICAL else Axis.HORIZONTAL
                val cancelled = MotionEvent.obtain(event)
                try {
                    cancelled.action = MotionEvent.ACTION_CANCEL
                    super.dispatchTouchEvent(cancelled)
                } finally {
                    cancelled.recycle()
                }
            }
            if (axis == Axis.VERTICAL) {
                resize((if (expanded) expandedHeight else collapsedHeight) + dy.roundToInt())
            }
            if (axis != null) return true
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            gesture = false
            parent?.requestDisallowInterceptTouchEvent(false)
            val accepted = action == MotionEvent.ACTION_UP
            when (axis) {
                Axis.VERTICAL -> {
                    val open = if (expanded) dy > -dp(46) else dy > dp(46)
                    setExpanded(if (accepted) open else expanded, accepted)
                    return true
                }
                Axis.HORIZONTAL -> {
                    if (accepted && expanded && abs(dx) > dp(32)) move(if (dx < 0) 1 else -1)
                    else schedule()
                    return true
                }
                null -> schedule()
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private fun render() {
        stopPlayback()
        val item = media.getOrNull(selected)
        controls.visibility = if (expanded) VISIBLE else GONE
        page.text = if (item == null) style.text("暂无头像") else "${selected + 1} / ${media.size}"
        val videoUri = item?.takeIf { it.video && expanded && visible() }?.uri
        mute.visibility = if (videoUri != null) VISIBLE else GONE
        updateVolume()
        showImage(item)
        if (videoUri != null) playVideo(videoUri, preferSoftware = false)
        schedule()
    }

    private fun cancelImageLoad() {
        imageRevision++
        imageLoad?.cancel(true)
        imageLoad = null
        if (Build.VERSION.SDK_INT >= 28) (image.drawable as? AnimatedImageDrawable)?.stop()
    }

    private fun showImage(item: Media?) {
        cancelImageLoad()
        image.visibility = VISIBLE
        image.setImageDrawable(null)
        if (item == null) return
        if (item.bitmap != null) {
            image.setImageBitmap(item.bitmap)
            return
        }
        if (item.thumbnail != 0) image.setImageResource(item.thumbnail)
        val uri = item.uri ?: return
        if (item.video || !visible()) return
        val revision = imageRevision
        val app = context.applicationContext
        imageLoad = imageWorker.submit {
            val result = try {
                decodeImage(app, uri)
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: SecurityException) {
                null
            } ?: return@submit
            post {
                if (revision != imageRevision || !visible()) return@post
                image.setImageDrawable(result)
                if (Build.VERSION.SDK_INT >= 28 && result is AnimatedImageDrawable) result.start()
            }
        }
    }

    private fun stopPlayback() {
        val current = player
        player = null
        video.player = null
        current?.release()
        video.visibility = GONE
    }

    private fun playVideo(uri: Uri, preferSoftware: Boolean) {
        val renderers = DefaultRenderersFactory(context)
        if (preferSoftware) {
            renderers.setMediaCodecSelector { mime, secure, tunneled ->
                val decoders = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneled)
                if (mime.startsWith("video/")) decoders.sortedBy { !it.softwareOnly } else decoders
            }
        }
        val current = ExoPlayer.Builder(context, renderers).build()
        player = current
        current.setMediaItem(MediaItem.fromUri(uri))
        current.repeatMode = Player.REPEAT_MODE_ONE
        current.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (player === current) image.visibility = INVISIBLE
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player !== current) return
                stopPlayback()
                image.visibility = VISIBLE
                if (!preferSoftware && error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED &&
                    expanded && visible()
                ) {
                    playVideo(uri, preferSoftware = true)
                } else {
                    mute.visibility = GONE
                }
            }
        })
        updateVolume()
        video.visibility = VISIBLE
        video.player = current
        current.prepare()
        current.play()
    }

    private fun updateVolume() {
        player?.volume = if (muted) 0f else 1f
        mute.setImageResource(
            if (muted) android.R.drawable.ic_lock_silent_mode else android.R.drawable.ic_lock_silent_mode_off
        )
        mute.contentDescription = style.text(if (muted) "开启声音" else "关闭声音")
    }

    private fun visible() = active && isAttachedToWindow && isShown && windowVisibility == VISIBLE

    private fun schedule() {
        removeCallbacks(autoPage)
        if (expanded && visible() && !gesture && isAutoPagingAllowed()) postDelayed(autoPage, 3200)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        feedback.attach(this)
        render()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (initialized) render()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(autoPage)
        cancelImageLoad()
        stopPlayback()
        feedback.detach()
    }

    private fun button(key: String, action: () -> Unit) {
        val button = Button(context).apply {
            text = style.text(key)
            setTextColor(style.accent)
            isAllCaps = false
            background = style.background(context, style.surface, style.border, 8)
            setOnClickListener { action() }
        }
        controls.addView(button, LayoutParams(0, dp(45), 1f).apply {
            setMargins(dp(3), 0, dp(3), dp(4))
        })
    }

    private fun dp(value: Int) = JobsUiStyle.dp(context, value)

    private companion object {
        val imageWorker = Executors.newSingleThreadExecutor()

        fun decodeImage(context: Context, uri: Uri): Drawable? {
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= 28) {
                return ImageDecoder.decodeDrawable(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > 960) decoder.setTargetSampleSize((longest + 959) / 960)
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply { inSampleSize = 1 }
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / options.inSampleSize > 960) options.inSampleSize *= 2
            val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            return bitmap?.let { BitmapDrawable(context.resources, it) }
        }
    }
}
