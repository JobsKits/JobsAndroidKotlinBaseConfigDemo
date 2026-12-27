package com.jobs.mediagrid

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import kotlin.math.roundToInt

internal object MediaImages {
    private val workers = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    fun load(view: ImageView, uri: Uri, video: Boolean, animated: Boolean, maximumSize: Int) {
        val token = Any()
        view.tag = token
        val context = view.context.applicationContext
        val target = WeakReference(view)
        workers.execute {
            val image = decode(context, uri, video, animated, maximumSize) ?: return@execute
            main.post {
                val current = target.get() ?: return@post
                if (current.tag !== token) return@post
                current.setImageDrawable(image)
                (image as? Animatable)?.start()
            }
        }
    }

    fun clear(view: ImageView) {
        view.tag = null
        (view.drawable as? Animatable)?.stop()
        view.setImageDrawable(null)
    }

    private fun decode(context: Context, uri: Uri, video: Boolean, animated: Boolean, maximumSize: Int): Drawable? {
        return try {
            val resolver = context.contentResolver
            if (video) {
                return frame(context, uri, maximumSize)
            }
            if (animated && Build.VERSION.SDK_INT >= 28) {
                return ImageDecoder.decodeDrawable(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                    val width = info.size.width
                    val height = info.size.height
                    val ratio = minOf(1f, maximumSize.toFloat() / maxOf(width, height))
                    decoder.setTargetSize(
                        (width * ratio).roundToInt().coerceAtLeast(1),
                        (height * ratio).roundToInt().coerceAtLeast(1)
                    )
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply {
                inSampleSize = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > maximumSize * 2L) {
                    inSampleSize *= 2
                }
            }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?.let { BitmapDrawable(context.resources, it) }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            // 宿主可能已撤销内容权限，保留原有占位图。
            null
        }
    }

    private fun frame(context: Context, uri: Uri, maximumSize: Int): Drawable? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            val bitmap = if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(0, option, maximumSize, maximumSize)
            } else {
                retriever.getFrameAtTime(0, option)
            }
            bitmap?.let { BitmapDrawable(context.resources, it) }
        } finally {
            retriever.release()
        }
    }
}
