package com.supernova.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// Nebula: the drawer's letter column, the fast scroller's other style
// (DrawerScrollStyle.ALPHABET). The letters the list has apps under ("#"
// and the device language's alphabet) run down one edge of the list, on a
// share of the screen's height, centred. A touch anywhere on the column
// takes the list to the letter under the finger, and sliding carries it on
// letter by letter; the letters near the finger swell out over the list in
// a wave that follows it. The letter the list is at stands out in the
// highlight colour, while it scrolls too. As AlphabetLook sets: hidden
// until touched, a tick per letter, and the letter in a circle beside the
// finger, as the scrollbar's bubble.
class AlphabetScrollerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // The list's letter sections (AppDrawerAdapter.fastScrollSections).
    internal var sections: () -> List<FastScrollMath.Section> = { emptyList() }

    // A touch on the column begins: the list moves without a drag of its
    // own, so its owner hears of it here (the keyboard goes).
    internal var onDragStart: () -> Unit = {}

    // A duration under the launcher's animation settings; 0 and nothing
    // animates.
    internal var animationMs: (Long) -> Long = { it }

    // The column runs down the left edge instead of the right.
    var onLeft = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var look = AlphabetLook()
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    // The strip along the edge that takes a touch, and the letters' centre
    // line in from the edge.
    private val stripWidth = STRIP_DP * density
    private val edgeInset = EDGE_DP * density
    // How far out over the list the letter under the finger rides.
    private val waveShift = WAVE_SHIFT_DP * density
    private val maxTextSize = TEXT_SP * resources.displayMetrics.scaledDensity
    private val bubbleOffset = BUBBLE_OFFSET_DP * density
    private val bubbleRadius = BUBBLE_RADIUS_DP * density

    private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = BUBBLE_TEXT_SP * resources.displayMetrics.scaledDensity
    }

    private var list: RecyclerView? = null
    private var sectionList: List<FastScrollMath.Section> = emptyList()
    private var letters: List<String> = emptyList()
    private var targets = IntArray(0)

    // The letter the list is at, and while a finger is on the column, its
    // place there (in letters) and the letter under it.
    private var current = -1
    private var finger = 0f
    private var touched = -1
    private var touching = false
    // 0 at rest, 1 with the wave fully out.
    private var swell = 0f
    private var swellAnimator: ValueAnimator? = null

    fun attach(recycler: RecyclerView) {
        list = recycler
        recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (!touching) followList()
            }
        })
        // The list's letters change as it fills and refilters; every layout
        // pass catches that, as the scrollbar's thumb does.
        val everyLayout = ViewTreeObserver.OnGlobalLayoutListener { refresh() }
        watchTreeWhileInWindow(
            add = { addOnGlobalLayoutListener(everyLayout) },
            remove = { removeOnGlobalLayoutListener(everyLayout) }
        )
    }

    fun setColors(letter: Int, highlight: Int, bubbleText: Int) {
        letterPaint.color = letter
        highlightPaint.color = highlight
        bubblePaint.color = highlight
        bubbleTextPaint.color = bubbleText
        invalidate()
    }

    // Takes in the list's letters, when they have changed.
    fun refresh() {
        val now = sections()
        if (now == sectionList && letters.isNotEmpty()) return
        sectionList = now
        val labels = now.map { it.label }
        letters = AlphabetMath.letters(LabelSections.alphabet(), labels)
        targets = AlphabetMath.targets(letters, labels)
        followList()
        invalidate()
    }

    // The letter of the list's top row stands out.
    private fun followList() {
        val manager = list?.layoutManager as? LinearLayoutManager ?: return
        val label = FastScrollMath.label(manager.findFirstVisibleItemPosition().coerceAtLeast(0), sectionList)
        val index = letters.indexOf(label)
        if (index != current) {
            current = index
            invalidate()
        }
    }

    // The column: a share of the screen's height, centred on the track.
    private val column: FloatArray
        get() = AlphabetMath.column(
            paddingTop.toFloat(), (height - paddingBottom).toFloat(),
            resources.displayMetrics.heightPixels.toFloat(), look.heightFraction
        )
    private val centreX: Float get() = if (onLeft) edgeInset else width - edgeInset

    override fun onDraw(canvas: Canvas) {
        val count = letters.size
        val (top, bottom) = column
        if (count == 0 || bottom <= top) return
        // Hidden at rest, the column comes in with the wave.
        val alpha = ((if (look.hideAtRest) swell else 1f) * OPAQUE).toInt()
        if (alpha == 0) return
        val step = (bottom - top) / count
        val size = minOf(maxTextSize, step * TEXT_OF_STEP)
        val toward = if (onLeft) 1f else -1f
        val lit = if (touching) touched else current
        for (index in 0 until count) {
            val rise = swell * AlphabetMath.wave(index + HALF - finger)
            val paint = if (index == lit) highlightPaint else letterPaint
            paint.textSize = size * (1f + rise * WAVE_GROWTH)
            paint.alpha = alpha
            val x = centreX + toward * rise * waveShift
            val y = top + step * (index + HALF) - (paint.ascent() + paint.descent()) * HALF
            canvas.drawText(letters[index], x, y, paint)
        }
        if (look.bubble && lit >= 0 && swell > 0f) {
            // The letter in a circle out beside the finger, kept on the column.
            val x = centreX + toward * bubbleOffset
            val y = (top + finger * step).coerceIn(top + bubbleRadius, (bottom - bubbleRadius).coerceAtLeast(top))
            bubblePaint.alpha = (swell * OPAQUE).toInt()
            bubbleTextPaint.alpha = bubblePaint.alpha
            canvas.drawCircle(x, y, bubbleRadius, bubblePaint)
            val baseline = y - (bubbleTextPaint.ascent() + bubbleTextPaint.descent()) * HALF
            canvas.drawText(letters[lit], x, baseline, bubbleTextPaint)
        }
    }

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> startTouch(event)
        MotionEvent.ACTION_MOVE -> touching.also { if (it) slideTo(event.y) }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touching.also {
            if (it) {
                touching = false
                touched = -1
                animateSwell(0f)
                followList()
            }
        }
        else -> false
    }

    // A touch off the column's strip goes through to the list.
    private fun startTouch(event: MotionEvent): Boolean {
        val onStrip = if (onLeft) event.x <= stripWidth else event.x >= width - stripWidth
        if (!onStrip || letters.isEmpty() || sectionList.isEmpty()) return false
        touching = true
        // Neither the drawer sheet nor the tab swipe gets this drag.
        parent?.requestDisallowInterceptTouchEvent(true)
        onDragStart()
        list?.stopScroll()
        animateSwell(1f)
        slideTo(event.y)
        return true
    }

    private fun slideTo(y: Float) {
        val (top, bottom) = column
        finger = AlphabetMath.position(y, top, bottom, letters.size)
        val index = finger.toInt()
        invalidate()
        if (index == touched) return
        touched = index
        if (look.haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        val section = sectionList.getOrNull(targets.getOrElse(index) { -1 }) ?: return
        list?.jumpToRowOf(section.position)
    }

    private fun animateSwell(target: Float) {
        swellAnimator?.cancel()
        val duration = animationMs(SWELL_MS)
        if (duration == 0L) {
            swell = target
            invalidate()
            return
        }
        swellAnimator = ValueAnimator.ofFloat(swell, target).apply {
            this.duration = duration
            interpolator = Motion.OUT
            addUpdateListener {
                swell = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        swellAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val STRIP_DP = 32f
        const val EDGE_DP = 14f
        const val WAVE_SHIFT_DP = 40f
        const val TEXT_SP = 14f
        // The circle's centre out from the letters, its size and its letter.
        const val BUBBLE_OFFSET_DP = 84f
        const val BUBBLE_RADIUS_DP = 26f
        const val BUBBLE_TEXT_SP = 26f
        // A letter's height as a share of its slot, so a short column's
        // letters don't touch.
        const val TEXT_OF_STEP = 0.8f
        // How much bigger the letter under the finger grows.
        const val WAVE_GROWTH = 1.2f
        const val OPAQUE = 255
        const val SWELL_MS = 180L
        const val HALF = 0.5f
    }
}

// The list's row with the item at `position` at the top, or as near as the
// list's end lets it come.
private fun RecyclerView.jumpToRowOf(position: Int) {
    val layout = layoutManager
    if (layout is DrawerLayoutManager) {
        val scrollable = (computeVerticalScrollRange() - computeVerticalScrollExtent()).coerceAtLeast(0)
        layout.scrollToOffset(layout.offsetOf(position).coerceAtMost(scrollable))
    } else {
        (layout as? LinearLayoutManager)?.scrollToPositionWithOffset(position, 0)
    }
}

// Nebula: how the letter column looks and acts (the drawer's settings).
data class AlphabetLook(
    // The column's height, as a share of the screen's.
    val heightFraction: Float = DEFAULT_HEIGHT,
    // Hidden until a finger is on it.
    val hideAtRest: Boolean = false,
    // A tick as the finger reaches each letter.
    val haptics: Boolean = true,
    // The letter in a circle out beside the finger.
    val bubble: Boolean = false
) {
    private companion object {
        const val DEFAULT_HEIGHT = 0.6f
    }
}
