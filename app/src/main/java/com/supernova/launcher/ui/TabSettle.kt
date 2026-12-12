package com.supernova.launcher.ui

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import androidx.core.animation.doOnEnd

// The drawer list's settle after a tab swipe's lift (TabSwipeDrag), which a
// press can hurry (DrawerController.holdTouch): the rest of the way in a few
// frames, then the press goes on. Ending it outright jumped the list the
// rest of the way, which jittered on quick swipes in a row; letting it run
// its slow tail held the press off the list until it ended.
internal class TabSettle(private val move: (Float) -> Unit) {

    private var animator: ValueAnimator? = null
    private var target = 0f
    private var done: (() -> Unit)? = null
    private val after = mutableListOf<() -> Unit>()

    fun start(from: Float, target: Float, durationMs: Long, interpolator: TimeInterpolator, done: () -> Unit) {
        this.target = target
        this.done = done
        run(from, durationMs, interpolator)
    }

    // The rest of the way in at most maxMs, then `then`. False when no
    // settle runs.
    fun hurry(maxMs: Long, then: () -> Unit): Boolean {
        val running = animator ?: return false
        after += then
        if (running.duration - running.currentPlayTime > maxMs) {
            run(running.animatedValue as Float, maxMs, DecelerateInterpolator())
        }
        return true
    }

    // Lands at once.
    fun end() {
        animator?.end()
    }

    private fun run(from: Float, durationMs: Long, interpolator: TimeInterpolator) {
        val replaced = animator
        val next = ValueAnimator.ofFloat(from, target).apply {
            duration = durationMs
            this.interpolator = interpolator
            addUpdateListener { move(it.animatedValue as Float) }
            // On end or cancel alike, unless a hurry has taken over.
            doOnEnd { if (animator === it) finish() }
        }
        animator = next
        replaced?.cancel()
        next.start()
    }

    private fun finish() {
        animator = null
        move(target)
        done?.also { done = null }?.invoke()
        val then = after.toList()
        after.clear()
        then.forEach { it() }
    }
}
