package com.supernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.graphics.Outline
import android.transition.TransitionValues
import android.transition.Visibility
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.PopupWindow
import androidx.core.view.doOnPreDraw
import com.supernova.launcher.R
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

// How a popup window leaves: its exit transition, playing [animator].
// PopupWindow counts as closed as soon as it is dismissed, whatever closed
// it - its listener has run, and its window takes no more touches or keys -
// so only the picture is left on screen until the animation ends. It runs on
// the main thread: where something slow to build follows, skip it
// (dismiss, below).
//
// The animator starts from where the views are, which may be half way
// through opening, or hidden under a drag that left the window.
class PopupExit(
    // A view in the window under the popup's. That window going away (a
    // recreate) ends the animation, or the popup's would
    // leak. Its content is what is watched: a recreate keeps the rest.
    below: View,
    private val animator: () -> Animator
) : Visibility() {

    private val host: View = below.rootView.let { it.findViewById(android.R.id.content) ?: it }

    init {
        mode = MODE_OUT
    }

    override fun onDisappear(
        sceneRoot: ViewGroup,
        view: View,
        startValues: TransitionValues?,
        endValues: TransitionValues?
    ): Animator = animator().also(::endWithHost)

    private fun endWithHost(animator: Animator) {
        val gone = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) = animator.end()
        }
        host.addOnAttachStateChangeListener(gone)
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = host.removeOnAttachStateChangeListener(gone)
        })
    }
}

// A menu grows out of the point it was opened from and goes back into it.
//
// It grows in its own views, and leaves as a window animation, which the
// system runs: a row's action often builds a whole sheet or screen, and an
// exit on this thread (PopupExit) kept the menu up, untouched, until that
// was done. A window animation can't be given a point, so it goes to the
// corner nearest it, which at this scale is a few pixels off.
object MenuMotion {

    private const val SPRING_FROM = 0.28f
    private const val SPRING_TO_CANCEL = 0.25f
    private const val SPRING_MS = 340L
    private const val SPRING_ALPHA_MS = 140L
    private const val SLIDE_DP = 28f
    private const val SLIDE_FROM_SCALE = 0.94f
    private const val SLIDE_OPEN_MS = 210L
    private const val EXIT_CANCEL_MS = 175L
    private const val EXIT_PICK_MS = 175L
    private const val SPRING_DECAY = 5.4
    private const val SPRING_SWING = 7.6

    private val ALPHA_CURVE = DecelerateInterpolator(2.0f)
    private val SLIDE_OPEN_CURVE = DecelerateInterpolator(2.2f)
    private val CANCEL_INERTIA = AccelerateInterpolator(1.8f)
    private val PICK_CLIP_CURVE = DecelerateInterpolator(1.8f)
    private val SPRING_CURVE = TimeInterpolator { t ->
        when {
            t <= 0f -> 0f
            t >= 1f -> 1f
            else -> {
                val swing = cos(SPRING_SWING * t) + (SPRING_DECAY / SPRING_SWING) * sin(SPRING_SWING * t)
                (1.0 - exp(-SPRING_DECAY * t) * swing).toFloat()
            }
        }
    }

    // Last raw screen touch recorded by the host activity so outside-tap
    // cancels (where Android zeroes ACTION_OUTSIDE coords) still scale the
    // menu toward the exact cancel-tap location.
    private var lastTouchRawX = Float.NaN
    private var lastTouchRawY = Float.NaN

    fun recordTouch(ev: android.view.MotionEvent) {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            lastTouchRawX = ev.rawX
            lastTouchRawY = ev.rawY
        }
    }

    // Holds the open geometry so dismiss() can animate the live popup views
    // BEFORE PopupWindow.dismiss() tears down the window (keeping SamsungBlur
    // live and attached through every frame of the exit animation).
    class Handle(
        private val popup: PopupWindow,
        private val content: View,
        private val card: View,
        private val cornerPx: Float,
        private val pivotX: Float,
        private val pivotY: Float,
        private val slidePx: Float,
        private val speed: Float,
        private val style: PopupAnimStyle?
    ) {
        private var dismissing = false

        fun dismiss(
            tappedBand: IntRange? = null,
            cancelRawX: Float? = null,
            cancelRawY: Float? = null,
            onFinished: (() -> Unit)? = null
        ) {
            if (dismissing) return
            dismissing = true
            if (!popup.isShowing) {
                onFinished?.invoke()
                return
            }
            val animate = speed > 0f && style != null
            if (!animate) {
                popup.dismiss()
                onFinished?.invoke()
                return
            }
            // Stop further taps while animating out.
            popup.isTouchable = false
            content.animate().cancel()
            val (exitPivotX, exitPivotY) = resolveCancelPivot(cancelRawX, cancelRawY)
            val anim = buildExitAnimator(
                content, card, cornerPx, exitPivotX, exitPivotY, slidePx, speed, style, tappedBand
            )
            anim.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (popup.isShowing) popup.dismiss()
                    onFinished?.invoke()
                }
            })
            anim.start()
        }

        private fun resolveCancelPivot(rawX: Float?, rawY: Float?): Pair<Float, Float> {
            val rx = rawX?.takeIf { !it.isNaN() } ?: lastTouchRawX.takeIf { !it.isNaN() }
                ?: return pivotX to pivotY
            val ry = rawY?.takeIf { !it.isNaN() } ?: lastTouchRawY.takeIf { !it.isNaN() }
                ?: return pivotX to pivotY
            val loc = IntArray(2).also(content::getLocationOnScreen)
            val w = content.width.coerceAtLeast(1).toFloat()
            val h = content.height.coerceAtLeast(1).toFloat()
            val px = (rx - loc[0]).coerceIn(-w * 0.5f, w * 1.5f)
            val py = (ry - loc[1]).coerceIn(-h * 0.5f, h * 1.5f)
            return px to py
        }
    }

    // show: puts the window up. Its size is set by then. pivotX and pivotY:
    // the point, in the menu's content. speed: Animations.factor; 0 or style == null
    // disables menu animation. Returns a Handle whose dismiss() plays the exit
    // animation while the window (and its live blur) is still attached.
    fun show(
        popup: PopupWindow,
        card: View,
        cornerPx: Float,
        pivotX: Float,
        pivotY: Float,
        fromAbove: Boolean,
        speed: Float,
        style: PopupAnimStyle?,
        show: () -> Unit
    ): Handle {
        val animate = speed > 0f && style != null
        // 0, not the -1 default, keeps the system's own popup animation out;
        // we run custom open & exit animations on the popup's own views while
        // the window is still live.
        popup.animationStyle = 0
        popup.exitTransition = null
        val content = popup.contentView
        val slidePx = SLIDE_DP * content.resources.displayMetrics.density * (if (fromAbove) 1f else -1f)
        val handle = Handle(popup, content, card, cornerPx, pivotX, pivotY, slidePx, speed, style)
        show()
        if (!animate) return handle

        content.pivotX = pivotX
        content.pivotY = pivotY
        content.alpha = 0f
        when (style) {
            PopupAnimStyle.SPRING -> {
                content.scaleX = SPRING_FROM
                content.scaleY = SPRING_FROM
            }
            PopupAnimStyle.SLIDE -> {
                content.translationY = slidePx
                content.scaleX = SLIDE_FROM_SCALE
                content.scaleY = SLIDE_FROM_SCALE
            }
        }
        content.doOnPreDraw {
            when (style) {
                PopupAnimStyle.SPRING -> {
                    val scale = AnimatorSet().apply {
                        playTogether(
                            ObjectAnimator.ofFloat(content, View.SCALE_X, SPRING_FROM, 1f),
                            ObjectAnimator.ofFloat(content, View.SCALE_Y, SPRING_FROM, 1f)
                        )
                        duration = (SPRING_MS * speed).toLong().coerceAtLeast(1L)
                        interpolator = SPRING_CURVE
                    }
                    val fade = ObjectAnimator.ofFloat(content, View.ALPHA, 0f, 1f).apply {
                        duration = (SPRING_ALPHA_MS * speed).toLong().coerceAtLeast(1L)
                        interpolator = ALPHA_CURVE
                    }
                    AnimatorSet().apply {
                        playTogether(scale, fade)
                        start()
                    }
                }
                PopupAnimStyle.SLIDE -> {
                    AnimatorSet().apply {
                        playTogether(
                            ObjectAnimator.ofFloat(content, View.TRANSLATION_Y, slidePx, 0f),
                            ObjectAnimator.ofFloat(content, View.SCALE_X, SLIDE_FROM_SCALE, 1f),
                            ObjectAnimator.ofFloat(content, View.SCALE_Y, SLIDE_FROM_SCALE, 1f),
                            ObjectAnimator.ofFloat(content, View.ALPHA, 0f, 1f)
                        )
                        duration = (SLIDE_OPEN_MS * speed).toLong().coerceAtLeast(1L)
                        interpolator = SLIDE_OPEN_CURVE
                        start()
                    }
                }
            }
        }
        return handle
    }

    private fun buildExitAnimator(
        content: View,
        card: View,
        cornerPx: Float,
        pivotX: Float,
        pivotY: Float,
        slidePx: Float,
        speed: Float,
        style: PopupAnimStyle,
        band: IntRange?
    ): Animator {
        // Item tapped: clip card from top & bottom with rounded corners towards
        // the tapped option while fading out.
        if (band != null && card.width > 0 && card.height > 0) {
            val fullH = card.height
            val targetTop = band.first.coerceIn(0, fullH)
            val targetBottom = band.last.coerceIn(targetTop, fullH)
            val clipAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = (EXIT_PICK_MS * speed).toLong().coerceAtLeast(1L)
                interpolator = PICK_CLIP_CURVE
                addUpdateListener { anim ->
                    val f = anim.animatedValue as Float
                    val top = (targetTop * f).roundToInt()
                    val bottom = (fullH - (fullH - targetBottom) * f).roundToInt().coerceAtLeast(top + 1)
                    card.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setRoundRect(0, top, view.width, bottom, cornerPx)
                            outline.alpha = 1f - f
                        }
                    }
                    card.clipToOutline = true
                    card.invalidateOutline()
                }
            }
            val fade = ObjectAnimator.ofFloat(content, View.ALPHA, content.alpha, 0f).apply {
                duration = (EXIT_PICK_MS * speed).toLong().coerceAtLeast(1L)
                interpolator = CANCEL_INERTIA
            }
            return AnimatorSet().apply { playTogether(clipAnim, fade) }
        }

        // Cancelled (tap outside / Back): scale or slide back towards the
        // tapped location with inertia.
        content.pivotX = pivotX
        content.pivotY = pivotY
        val exitMs = (EXIT_CANCEL_MS * speed).toLong().coerceAtLeast(1L)
        return when (style) {
            PopupAnimStyle.SPRING -> AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(content, View.SCALE_X, content.scaleX, SPRING_TO_CANCEL),
                    ObjectAnimator.ofFloat(content, View.SCALE_Y, content.scaleY, SPRING_TO_CANCEL),
                    ObjectAnimator.ofFloat(content, View.ALPHA, content.alpha, 0f)
                )
                duration = exitMs
                interpolator = CANCEL_INERTIA
            }
            PopupAnimStyle.SLIDE -> AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(content, View.TRANSLATION_Y, content.translationY, slidePx),
                    ObjectAnimator.ofFloat(content, View.SCALE_X, content.scaleX, SLIDE_FROM_SCALE),
                    ObjectAnimator.ofFloat(content, View.SCALE_Y, content.scaleY, SLIDE_FROM_SCALE),
                    ObjectAnimator.ofFloat(content, View.ALPHA, content.alpha, 0f)
                )
                duration = exitMs
                interpolator = CANCEL_INERTIA
            }
        }
    }
}

// animate = false: no exit, the window is gone by the time this returns. For one
// that isn't being drawn, which can't play its exit and would still be there
// when the screen came back, and for one a slow screen takes over from.
fun PopupWindow.dismiss(animate: Boolean) {
    if (!animate) exitTransition = null
    dismiss()
}
