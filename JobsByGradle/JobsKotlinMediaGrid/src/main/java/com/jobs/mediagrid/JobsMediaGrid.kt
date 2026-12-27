package com.jobs.mediagrid

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Collections
import kotlin.math.roundToInt

/** 三列媒体网格。宿主负责授权、文件与编辑结果持久化。 */
class JobsMediaGrid(context: Context, private val localize: (String) -> String = { it }) : LinearLayout(context) {
    companion object {
        const val LIMIT = 9
    }

    fun interface PreviewResolver {
        /** 异步返回预览地址，返回的取消动作会在切页或退出时执行。 */
        fun resolve(item: JobsMediaItem, done: (Uri?) -> Unit): (() -> Unit)?
    }

    private data class Style(
        val surface: Int = 0xffe4e8f1.toInt(),
        val foreground: Int = 0xff252a37.toInt(),
        val border: Int = 0xff7a8495.toInt(),
        val addLabel: String = "添加媒体",
        val deleteLabel: String = "拖动到此处进行删除"
    )

    private class Drag(val source: String)

    private val items = mutableListOf<JobsMediaItem>()
    private val visibleTiles = linkedMapOf<String?, View>()
    private var editable = false
    private var style = Style(addLabel = localize("添加媒体"), deleteLabel = localize("拖动到此处进行删除"))
    private var addAction: (() -> Unit)? = null
    private var change: ((List<JobsMediaItem>) -> Unit)? = null
    private var resolver: PreviewResolver? = null
    private var deleteTarget: View? = null
    private var preview: JobsMediaPreview? = null
    private var drag: Drag? = null

    init {
        orientation = VERTICAL
    }

    fun style(surface: Int, foreground: Int, border: Int, addLabel: String, deleteLabel: String) {
        val next = Style(surface, foreground, border, addLabel, deleteLabel)
        if (next == style) return
        endDrag()
        style = next
        redraw()
    }

    fun bind(
        media: List<JobsMediaItem>,
        editable: Boolean,
        addAction: (() -> Unit)? = null,
        change: ((List<JobsMediaItem>) -> Unit)? = null,
        resolver: PreviewResolver? = null
    ) {
        this.addAction = addAction
        this.change = change
        this.resolver = resolver
        val normalized = media.asSequence().distinctBy { it.id }.take(LIMIT).toList()
        if (this.editable == editable && items == normalized) return
        endDrag()
        this.editable = editable
        items.clear()
        items.addAll(normalized)
        redraw()
    }

    private fun redraw(oldPositions: Map<String?, IntArray>? = null) {
        removeAllViews()
        visibleTiles.clear()
        val count = items.size + if (editable && items.size < LIMIT) 1 else 0
        for (offset in 0 until count step 3) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                if (offset > 0) topMargin = dp(4)
            })
            repeat(3) { column ->
                val index = offset + column
                val tile = when {
                    index < items.size -> {
                        val item = items[index]
                        resourceTile(item).also { visibleTiles[item.id] = it }
                    }
                    index < count -> addTile().also { visibleTiles[null] = it }
                    else -> square()
                }
                row.addView(tile, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (column > 0) marginStart = dp(4)
                })
            }
        }
        if (oldPositions != null && visibleTiles.isNotEmpty() && ValueAnimator.areAnimatorsEnabled()) {
            animatePositions(oldPositions)
        }
    }

    private fun animatePositions(previous: Map<String?, IntArray>) {
        viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                viewTreeObserver.removeOnPreDrawListener(this)
                val interpolator = AnimationUtils.loadInterpolator(context, android.R.interpolator.fast_out_slow_in)
                for ((id, tile) in visibleTiles) {
                    val old = previous[id] ?: continue
                    val current = IntArray(2)
                    tile.getLocationOnScreen(current)
                    tile.translationX = (old[0] - current[0]).toFloat()
                    tile.translationY = (old[1] - current[1]).toFloat()
                    tile.animate().translationX(0f).translationY(0f).setDuration(190).interpolator = interpolator
                }
                return true
            }
        })
    }

    private fun addTile() = square().apply {
        val button = label("+", 30, style.foreground).apply {
            contentDescription = style.addLabel
            background = shape(style.surface, style.border)
            setOnClickListener { addAction?.invoke() }
            isFocusable = true
        }
        addView(button, FrameLayout.LayoutParams(-1, -1))
    }

    private fun resourceTile(item: JobsMediaItem) = square().apply {
        background = shape(style.surface, 0)
        clipToOutline = true
        contentDescription = item.label
        setOnClickListener { open(item) }
        setOnLongClickListener { tile ->
            if (editable) beginDrag(tile, item) else open(item)
            true
        }
        isFocusable = true
        val image = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            setImageResource(if (item.video) android.R.drawable.ic_media_play else android.R.drawable.ic_menu_gallery)
        }
        addView(image, FrameLayout.LayoutParams(-1, -1))
        (item.thumbnail ?: item.source)?.let {
            MediaImages.load(image, it, item.thumbnail == null && item.video, false, 420)
        }
        if (item.video) {
            val play = label("▶", 15, Color.WHITE).apply {
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                background = shape(0xcc101318.toInt(), 0)
            }
            addView(play, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.BOTTOM or Gravity.END).apply {
                val margin = dp(5)
                setMargins(margin, margin, margin, margin)
            })
        }
        if (editable) setOnDragListener { _, event -> handleDrag(event, item.id) }
    }

    private fun open(item: JobsMediaItem) {
        val index = items.indexOf(item)
        if (index < 0) return
        preview?.close()
        preview = JobsMediaPreview(context, items.toList(), resolver, localize).also { it.show(index) }
    }

    private fun beginDrag(tile: View, item: JobsMediaItem) {
        if (drag != null) return
        val overlay = rootView.findViewById<View>(android.R.id.content) as? FrameLayout ?: return
        val target = label(style.deleteLabel, 16, Color.WHITE).apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_delete, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
            compoundDrawablePadding = dp(8)
            setBackgroundColor(0xffbb2533.toInt())
            contentDescription = style.deleteLabel
            setPadding(dp(12), 0, dp(12), dp(16))
            setOnDragListener { _, event -> handleDrag(event, null) }
        }
        deleteTarget = target
        overlay.addView(target, FrameLayout.LayoutParams(-1, dp(68), Gravity.BOTTOM))
        drag = Drag(item.id)
        if (!tile.startDragAndDrop(ClipData.newPlainText("", ""), DragShadowBuilder(tile), drag, 0)) {
            endDrag()
        } else if (ValueAnimator.areAnimatorsEnabled()) {
            for ((index, media) in items.withIndex()) {
                val view = visibleTiles[media.id] ?: continue
                val jitter = ObjectAnimator.ofFloat(view, View.ROTATION, -2f, 2f).apply {
                    duration = 100 + (index % 3) * 25L
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                }
                view.tag = jitter
                jitter.start()
            }
        }
    }

    private fun handleDrag(event: DragEvent, destination: String?): Boolean {
        val transfer = drag ?: return false
        if (event.localState !== transfer) return false
        when (event.action) {
            DragEvent.ACTION_DROP -> post {
                if (drag === transfer) applyDrop(transfer.source, destination)
            }
            DragEvent.ACTION_DRAG_ENDED -> post {
                if (drag === transfer) endDrag()
            }
        }
        return true
    }

    internal fun applyDrop(source: String, destination: String?) {
        if (!editable || source == destination) return
        val from = items.indexOfFirst { it.id == source }
        val to = items.indexOfFirst { it.id == destination }
        if (from < 0 || destination != null && to < 0) return
        val positions = visibleTiles.mapValues { (_, tile) ->
            IntArray(2).also(tile::getLocationOnScreen)
        }
        if (destination == null) items.removeAt(from) else Collections.swap(items, from, to)
        endDrag()
        redraw(positions)
        change?.invoke(items.toList())
    }

    private fun endDrag() {
        drag = null
        deleteTarget?.let { (it.parent as? FrameLayout)?.removeView(it) }
        deleteTarget = null
        for (tile in visibleTiles.values) {
            val animator = tile.tag as? ObjectAnimator ?: continue
            animator.cancel()
            tile.tag = null
            tile.rotation = 0f
        }
    }

    override fun onDetachedFromWindow() {
        endDrag()
        preview?.close()
        preview = null
        super.onDetachedFromWindow()
    }

    private fun square(): FrameLayout = object : FrameLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val size = MeasureSpec.getSize(widthMeasureSpec)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY))
        }
    }

    private fun label(title: String, size: Int, color: Int) = TextView(context).apply {
        text = title
        textSize = size.toFloat()
        gravity = Gravity.CENTER
        setTextColor(color)
    }

    private fun shape(color: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(7).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).roundToInt()
}
