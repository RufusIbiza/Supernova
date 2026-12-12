package com.supernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.TimeInterpolator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import com.supernova.launcher.databinding.ActivityLauncherBinding
import com.supernova.launcher.widget.WidgetResizeFrame
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

// Home-screen unlock transition:
// - Background fades in from black when unlocking directly from a black/AOD
//   screen; if the user spent time on the lockscreen (wallpaper already shown),
//   the black scrim is skipped so there is no black flash.
// - Widgets fade in smoothly at the same speed as the background.
// - Home screen icons fly out from the center of the screen (0 alpha & scale),
//   staggered outward, with a lively Material spring settle into their slots.
// - Dock (+ page indicator / swipe arrow) slides in from the bottom.
// - Search bar (+ search widget) slides in from the top.
class UnlockAnimator(private val binding: ActivityLauncherBinding) {

    private var staged = false
    private var fadeFromBlack = true
    private var unlockedAt = 0L
    private var running: AnimatorSet? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val dropScrimIfOnLockscreen = Runnable {
        if (staged) {
            fadeFromBlack = false
            binding.unlockScrim.alpha = 0f
            binding.unlockScrim.visibility = View.GONE
        }
    }

    private val stagedIcons = mutableListOf<View>()
    private val stagedWidgets = mutableListOf<View>()
    private val stagedBottom = mutableListOf<View>()
    private val stagedTop = mutableListOf<View>()

    val isStaged: Boolean get() = staged

    // Pre-stages the hidden/black state while the screen turns off so the first
    // visible frame on unlock has zero flash before the animation begins.
    fun stage() {
        if (staged) return
        cancelRunning()
        mainHandler.removeCallbacks(dropScrimIfOnLockscreen)
        stagedIcons.clear()
        stagedWidgets.clear()
        stagedBottom.clear()
        stagedTop.clear()

        val root = binding.root
        if (root.width == 0 || root.height == 0) return

        fadeFromBlack = true
        val scrim = binding.unlockScrim
        scrim.alpha = 1f
        scrim.visibility = View.VISIBLE

        stageCanvas(binding.workspacePager.currentWorkspaceCanvas())

        val density = root.resources.displayMetrics.density
        val bottomSlide = (binding.dockBar.height.takeIf { it > 0 }?.toFloat() ?: (DOCK_FALLBACK_DP * density)) +
            SLIDE_EXTRA_DP * density
        for (view in listOf(binding.dockBar, binding.pageIndicator, binding.dockSwipeIndicator)) {
            if (view.visibility == View.VISIBLE) {
                view.translationY = bottomSlide
                view.alpha = 0f
                stagedBottom.add(view)
            }
        }

        val topSlide = TOP_SLIDE_DP * density
        for (view in listOf(binding.desktopSearchBar, binding.desktopSearchWidget)) {
            if (view.visibility == View.VISIBLE) {
                view.translationY = -topSlide
                view.alpha = 0f
                stagedTop.add(view)
            }
        }

        staged = true
        root.invalidate()
    }

    // Called when WorkspacePagerAdapter rebinds a page while the phone is
    // locked (e.g. notification badge or dynamic icon updates). Re-stages the
    // newly created icon views immediately so they stay hidden until unlock.
    fun onPageBound(canvas: ViewGroup) {
        if (!staged) return
        if (canvas !== binding.workspacePager.currentWorkspaceCanvas()) return
        stageCanvas(canvas)
    }

    private fun stageCanvas(canvas: ViewGroup?) {
        stagedIcons.clear()
        stagedWidgets.clear()
        val root = binding.root
        if (canvas == null || root.width == 0 || root.height == 0) return

        val rootLoc = IntArray(2).also(root::getLocationOnScreen)
        val centerX = rootLoc[0] + root.width / 2f
        val centerY = rootLoc[1] + root.height / 2f
        val canvasLoc = IntArray(2).also(canvas::getLocationOnScreen)

        for (i in 0 until canvas.childCount) {
            val child = canvas.getChildAt(i)
            if (child.visibility != View.VISIBLE || child is WidgetResizeFrame) continue
            // Use layout bounds relative to canvas so already-staged views
            // (with scale=0 and non-zero translation) still compute their
            // true resting center.
            if (child.width > 0 && child.height > 0) {
                val itemCx = canvasLoc[0] + child.left + child.width / 2f
                val itemCy = canvasLoc[1] + child.top + child.height / 2f
                child.translationX = centerX - itemCx
                child.translationY = centerY - itemCy
            }
            child.scaleX = 0f
            child.scaleY = 0f
            child.alpha = 0f
            if (child is IconTileLayout) {
                stagedIcons.add(child)
            } else {
                stagedWidgets.add(child)
            }
        }
        // Sort icons closest-to-center first so they radiate outward smoothly.
        stagedIcons.sortBy { v -> hypot(v.translationX.toDouble(), v.translationY.toDouble()) }
    }

    // Called when ACTION_SCREEN_ON fires. If the user doesn't unlock within
    // LOCKSCREEN_GRACE_MS, they are viewing/interacting with the lockscreen
    // (where the wallpaper is already visible), so we drop the black scrim.
    fun onScreenOn() {
        if (!staged) return
        mainHandler.removeCallbacks(dropScrimIfOnLockscreen)
        mainHandler.postDelayed(dropScrimIfOnLockscreen, LOCKSCREEN_GRACE_MS)
    }

    fun markUnlocked() {
        mainHandler.removeCallbacks(dropScrimIfOnLockscreen)
        unlockedAt = SystemClock.uptimeMillis()
    }

    fun hasRecentUnlock(): Boolean =
        unlockedAt > 0L && SystemClock.uptimeMillis() - unlockedAt <= UNLOCK_WINDOW_MS

    fun play(speed: Float) {
        if (!staged) return
        mainHandler.removeCallbacks(dropScrimIfOnLockscreen)
        staged = false
        unlockedAt = 0L

        // Re-scan the current canvas right before animating so any icons
        // recreated while the phone was locked (and now laid out) get their
        // exact center offsets and animate alongside widgets and chrome.
        stageCanvas(binding.workspacePager.currentWorkspaceCanvas())

        val bgMs = (BG_MS * speed).toLong().coerceAtLeast(1L)
        val iconMs = (ICON_MS * speed).toLong().coerceAtLeast(1L)
        val iconAlphaMs = (iconMs * ICON_ALPHA_SHARE).toLong().coerceAtLeast(1L)
        val chromeMs = (CHROME_MS * speed).toLong().coerceAtLeast(1L)
        val chromeAlphaMs = (chromeMs * CHROME_ALPHA_SHARE).toLong().coerceAtLeast(1L)
        val animators = mutableListOf<Animator>()

        // 1. Background fades in from black only if unlocking directly from a
        //    dark/AOD screen; skipped when the lockscreen already showed the wallpaper.
        val scrim = binding.unlockScrim
        if (fadeFromBlack) {
            animators.add(
                ObjectAnimator.ofFloat(scrim, View.ALPHA, 1f, 0f).apply {
                    duration = bgMs
                    interpolator = BG_CURVE
                }
            )
        } else {
            scrim.alpha = 0f
            scrim.visibility = View.GONE
        }

        // 2. Widgets zoom out from the center with the same Material spring as icons.
        for (widget in stagedWidgets) {
            animators.add(
                AnimatorSet().apply {
                    playTogether(
                        ObjectAnimator.ofFloat(widget, View.TRANSLATION_X, widget.translationX, 0f),
                        ObjectAnimator.ofFloat(widget, View.TRANSLATION_Y, widget.translationY, 0f),
                        ObjectAnimator.ofFloat(widget, View.SCALE_X, 0f, 1f),
                        ObjectAnimator.ofFloat(widget, View.SCALE_Y, 0f, 1f)
                    )
                    duration = iconMs
                    interpolator = ICON_SPRING
                }
            )
            animators.add(
                ObjectAnimator.ofFloat(widget, View.ALPHA, 0f, 1f).apply {
                    duration = iconAlphaMs
                    interpolator = ALPHA_CURVE
                }
            )
        }

        // 3. Icons fly out from center with a lively Material spring settle.
        val count = stagedIcons.size
        val stepMs = if (count > 1) {
            minOf(ICON_STAGGER_MS, MAX_STAGGER_TOTAL_MS / (count - 1))
        } else {
            0L
        }
        stagedIcons.forEachIndexed { index, icon ->
            val delay = (index * stepMs * speed).toLong()
            val motion = AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(icon, View.TRANSLATION_X, icon.translationX, 0f),
                    ObjectAnimator.ofFloat(icon, View.TRANSLATION_Y, icon.translationY, 0f),
                    ObjectAnimator.ofFloat(icon, View.SCALE_X, 0f, 1f),
                    ObjectAnimator.ofFloat(icon, View.SCALE_Y, 0f, 1f)
                )
                startDelay = delay
                duration = iconMs
                interpolator = ICON_SPRING
            }
            val fade = ObjectAnimator.ofFloat(icon, View.ALPHA, 0f, 1f).apply {
                startDelay = delay
                duration = iconAlphaMs
                interpolator = ALPHA_CURVE
            }
            animators.add(motion)
            animators.add(fade)
        }

        // 4. Dock slides up from the bottom with a gentle spring settle.
        for (view in stagedBottom) {
            animators.add(
                ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, view.translationY, 0f).apply {
                    duration = chromeMs
                    interpolator = CHROME_CURVE
                }
            )
            animators.add(
                ObjectAnimator.ofFloat(view, View.ALPHA, 0f, 1f).apply {
                    duration = chromeAlphaMs
                    interpolator = ALPHA_CURVE
                }
            )
        }

        // 5. Search bar slides down from the top with a gentle spring settle.
        for (view in stagedTop) {
            animators.add(
                ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, view.translationY, 0f).apply {
                    duration = chromeMs
                    interpolator = CHROME_CURVE
                }
            )
            animators.add(
                ObjectAnimator.ofFloat(view, View.ALPHA, 0f, 1f).apply {
                    duration = chromeAlphaMs
                    interpolator = ALPHA_CURVE
                }
            )
        }

        val set = AnimatorSet().apply {
            playTogether(animators)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (running === animation) running = null
                    finishState()
                }
            })
        }
        running = set
        set.start()
    }

    // Restores all views immediately (e.g. if unlocked into another app or
    // animations were turned off while staged).
    fun resetImmediate() {
        mainHandler.removeCallbacks(dropScrimIfOnLockscreen)
        cancelRunning()
        staged = false
        unlockedAt = 0L
        finishState()
    }

    private fun cancelRunning() {
        running?.cancel()
        running = null
    }

    private fun finishState() {
        binding.unlockScrim.alpha = 0f
        binding.unlockScrim.visibility = View.GONE
        for (icon in stagedIcons) {
            icon.translationX = 0f
            icon.translationY = 0f
            icon.scaleX = 1f
            icon.scaleY = 1f
            icon.alpha = 1f
        }
        for (widget in stagedWidgets) {
            widget.translationX = 0f
            widget.translationY = 0f
            widget.scaleX = 1f
            widget.scaleY = 1f
            widget.alpha = 1f
        }
        for (view in stagedBottom) {
            view.translationY = 0f
            view.alpha = 1f
        }
        for (view in stagedTop) {
            view.translationY = 0f
            view.alpha = 1f
        }
        stagedIcons.clear()
        stagedWidgets.clear()
        stagedBottom.clear()
        stagedTop.clear()
    }

    private companion object {
        const val BG_MS = 480L
        const val ICON_MS = 620L
        const val ICON_ALPHA_SHARE = 0.42f
        const val CHROME_MS = 480L
        const val CHROME_ALPHA_SHARE = 0.55f
        const val ICON_STAGGER_MS = 28L
        const val MAX_STAGGER_TOTAL_MS = 280L
        const val DOCK_FALLBACK_DP = 96f
        const val SLIDE_EXTRA_DP = 40f
        const val TOP_SLIDE_DP = 110f
        const val LOCKSCREEN_GRACE_MS = 450L
        const val UNLOCK_WINDOW_MS = 1800L

        // Damped spring (~8% overshoot, crisp settle) for expressive Material motion.
        const val SPRING_DECAY = 5.2
        const val SPRING_SWING = 7.2

        val BG_CURVE = DecelerateInterpolator(1.5f)
        val ALPHA_CURVE = DecelerateInterpolator(2.0f)
        val CHROME_CURVE = OvershootInterpolator(0.55f)
        val ICON_SPRING = TimeInterpolator { t ->
            when {
                t <= 0f -> 0f
                t >= 1f -> 1f
                else -> {
                    val swing = cos(SPRING_SWING * t) + (SPRING_DECAY / SPRING_SWING) * sin(SPRING_SWING * t)
                    (1.0 - exp(-SPRING_DECAY * t) * swing).toFloat()
                }
            }
        }
    }
}
