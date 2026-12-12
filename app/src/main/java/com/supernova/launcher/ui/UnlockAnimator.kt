package com.supernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import com.supernova.launcher.data.SettingEnumSerializer
import com.supernova.launcher.databinding.ActivityLauncherBinding
import com.supernova.launcher.widget.WidgetResizeFrame
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

@kotlinx.serialization.Serializable(with = UnlockAnimStyle.Names::class)
enum class UnlockAnimStyle {
    STAGGERED_CENTER,
    STAGGERED_FINGERPRINT,
    WAVE_BOTTOM,
    WAVE_TOP,
    WAVE_CENTER,
    WAVE_FINGERPRINT,
    WAVE_OUTER,
    WAVE_INNER;

    val fliesFromOrigin: Boolean
        get() = this == STAGGERED_CENTER || this == STAGGERED_FINGERPRINT

    object Names : SettingEnumSerializer<UnlockAnimStyle>("UnlockAnimStyle", entries, STAGGERED_CENTER)
}

// Home-screen unlock transition:
// - Background fades in from black over 5s when unlocking directly from a
//   black/AOD screen; if the user spent time on the lockscreen (wallpaper
//   already shown), the black scrim is skipped so there is no black flash.
// - Icons and widgets are treated uniformly as workspace items, animating in
//   according to the chosen UnlockAnimStyle with a lively Material spring.
// - Dock (+ page indicator / swipe arrow) slides in from the bottom.
// - Search bar (+ search widget) slides in from the top.
class UnlockAnimator(private val binding: ActivityLauncherBinding) {

    private var staged = false
    private var fadeFromBlack = true
    private var unlockedAt = 0L
    private var running: AnimatorSet? = null
    private var stagedStyle: UnlockAnimStyle = UnlockAnimStyle.STAGGERED_CENTER
    private val mainHandler = Handler(Looper.getMainLooper())
    private val dropScrimIfOnLockscreen = Runnable {
        if (staged) {
            fadeFromBlack = false
            binding.unlockScrim.progress = 1f
            binding.unlockScrim.visibility = View.GONE
        }
    }

    private data class StagedItem(val view: View, val score: Double)

    private val stagedItems = mutableListOf<StagedItem>()
    private val stagedBottom = mutableListOf<View>()
    private val stagedTop = mutableListOf<View>()

    val isStaged: Boolean get() = staged

    // Pre-stages the hidden/black state while the screen turns off so the first
    // visible frame on unlock has zero flash before the animation begins.
    fun stage(style: UnlockAnimStyle = UnlockAnimStyle.STAGGERED_CENTER) {
        if (staged) return
        cancelRunning()
        mainHandler.removeCallbacks(dropScrimIfOnLockscreen)
        stagedItems.clear()
        stagedBottom.clear()
        stagedTop.clear()

        val root = binding.root
        if (root.width == 0 || root.height == 0) return

        stagedStyle = style
        fadeFromBlack = true
        val scrim = binding.unlockScrim
        scrim.style = style
        scrim.progress = 0f
        scrim.alpha = 1f
        scrim.visibility = View.VISIBLE

        stageCanvas(binding.workspacePager.currentWorkspaceCanvas(), style)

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
        stageCanvas(canvas, stagedStyle)
    }

    private fun stageCanvas(canvas: ViewGroup?, style: UnlockAnimStyle) {
        stagedItems.clear()
        val root = binding.root
        if (canvas == null || root.width == 0 || root.height == 0) return

        val rootLoc = IntArray(2).also(root::getLocationOnScreen)
        val rootW = root.width.toFloat()
        val rootH = root.height.toFloat()
        val centerX = rootLoc[0] + rootW / 2f
        val centerY = rootLoc[1] + rootH / 2f
        val fpX = rootLoc[0] + rootW * FINGERPRINT_X_FRACTION
        val fpY = rootLoc[1] + rootH * FINGERPRINT_Y_FRACTION
        val canvasLoc = IntArray(2).also(canvas::getLocationOnScreen)

        val originX = if (style == UnlockAnimStyle.STAGGERED_FINGERPRINT) fpX else centerX
        val originY = if (style == UnlockAnimStyle.STAGGERED_FINGERPRINT) fpY else centerY

        for (i in 0 until canvas.childCount) {
            val child = canvas.getChildAt(i)
            if (child.visibility != View.VISIBLE || child is WidgetResizeFrame) continue

            // Use layout bounds relative to canvas so already-staged views
            // (with scale=0 and non-zero translation) still compute their
            // true resting center.
            val itemCx = if (child.width > 0) canvasLoc[0] + child.left + child.width / 2f else centerX
            val itemCy = if (child.height > 0) canvasLoc[1] + child.top + child.height / 2f else centerY

            if (style.fliesFromOrigin) {
                child.translationX = originX - itemCx
                child.translationY = originY - itemCy
            } else {
                child.translationX = 0f
                child.translationY = 0f
            }
            if (child.width > 0 && child.height > 0) {
                child.pivotX = child.width / 2f
                child.pivotY = child.height / 2f
            }
            child.scaleX = 0f
            child.scaleY = 0f
            child.alpha = 0f

            val score = waveScore(style, itemCx, itemCy, centerX, centerY, fpX, fpY)
            stagedItems.add(StagedItem(child, score))
        }
        stagedItems.sortBy { it.score }
    }

    private fun waveScore(
        style: UnlockAnimStyle,
        x: Float,
        y: Float,
        centerX: Float,
        centerY: Float,
        fpX: Float,
        fpY: Float
    ): Double = when (style) {
        UnlockAnimStyle.STAGGERED_CENTER,
        UnlockAnimStyle.WAVE_CENTER,
        UnlockAnimStyle.WAVE_INNER ->
            hypot((x - centerX).toDouble(), (y - centerY).toDouble())
        UnlockAnimStyle.STAGGERED_FINGERPRINT,
        UnlockAnimStyle.WAVE_FINGERPRINT ->
            hypot((x - fpX).toDouble(), (y - fpY).toDouble())
        UnlockAnimStyle.WAVE_BOTTOM -> -y.toDouble()
        UnlockAnimStyle.WAVE_TOP -> y.toDouble()
        UnlockAnimStyle.WAVE_OUTER ->
            -hypot((x - centerX).toDouble(), (y - centerY).toDouble())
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

    fun play(speed: Float, style: UnlockAnimStyle = stagedStyle) {
        if (!staged) return
        mainHandler.removeCallbacks(dropScrimIfOnLockscreen)
        staged = false
        unlockedAt = 0L

        // Re-scan the current canvas right before animating so any icons
        // recreated while the phone was locked (and now laid out) get their
        // exact positions/offsets and animate alongside widgets and chrome.
        stageCanvas(binding.workspacePager.currentWorkspaceCanvas(), style)

        val bgMs = (BG_MS * speed).toLong().coerceAtLeast(1L)
        val iconMs = (ICON_MS * speed).toLong().coerceAtLeast(1L)
        val iconAlphaMs = (iconMs * ICON_ALPHA_SHARE).toLong().coerceAtLeast(1L)
        val chromeMs = (CHROME_MS * speed).toLong().coerceAtLeast(1L)
        val chromeAlphaMs = (chromeMs * CHROME_ALPHA_SHARE).toLong().coerceAtLeast(1L)
        val animators = mutableListOf<Animator>()

        // 1. Background reveals from black over 5s with a blurred radial/linear
        //    mask originating from the chosen style's focal point; skipped when
        //    the lockscreen already showed the wallpaper.
        val scrim = binding.unlockScrim
        scrim.style = style
        if (fadeFromBlack) {
            scrim.progress = 0f
            scrim.visibility = View.VISIBLE
            animators.add(
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = bgMs
                    interpolator = BG_CURVE
                    addUpdateListener { scrim.progress = it.animatedValue as Float }
                }
            )
        } else {
            scrim.progress = 1f
            scrim.visibility = View.GONE
        }

        // 2. Icons and widgets enter uniformly with the chosen style + spring.
        val count = stagedItems.size
        val minScore = stagedItems.firstOrNull()?.score ?: 0.0
        val maxScore = stagedItems.lastOrNull()?.score ?: 0.0
        val scoreSpan = (maxScore - minScore).takeIf { it > 1.0 } ?: 1.0
        val stepMs = if (count > 1) {
            minOf(ICON_STAGGER_MS, MAX_STAGGER_TOTAL_MS / (count - 1))
        } else {
            0L
        }
        stagedItems.forEachIndexed { index, item ->
            val delay = if (style.fliesFromOrigin) {
                (index * stepMs * speed).toLong()
            } else {
                // Wave modes stagger proportionally by spatial coordinate so
                // items in the same row or concentric ring pop in together.
                val fraction = ((item.score - minScore) / scoreSpan).coerceIn(0.0, 1.0)
                (fraction * WAVE_STAGGER_TOTAL_MS * speed).toLong()
            }
            val view = item.view
            val motion = AnimatorSet().apply {
                if (style.fliesFromOrigin) {
                    playTogether(
                        ObjectAnimator.ofFloat(view, View.TRANSLATION_X, view.translationX, 0f),
                        ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, view.translationY, 0f),
                        ObjectAnimator.ofFloat(view, View.SCALE_X, 0f, 1f),
                        ObjectAnimator.ofFloat(view, View.SCALE_Y, 0f, 1f)
                    )
                } else {
                    playTogether(
                        ObjectAnimator.ofFloat(view, View.SCALE_X, 0f, 1f),
                        ObjectAnimator.ofFloat(view, View.SCALE_Y, 0f, 1f)
                    )
                }
                startDelay = delay
                duration = iconMs
                interpolator = ICON_SPRING
            }
            val fade = ObjectAnimator.ofFloat(view, View.ALPHA, 0f, 1f).apply {
                startDelay = delay
                duration = iconAlphaMs
                interpolator = ALPHA_CURVE
            }
            animators.add(motion)
            animators.add(fade)
        }

        // 3. Dock slides up from the bottom with a gentle spring settle.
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

        // 4. Search bar slides down from the top with a gentle spring settle.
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
        binding.unlockScrim.progress = 1f
        binding.unlockScrim.visibility = View.GONE
        for (item in stagedItems) {
            val view = item.view
            view.translationX = 0f
            view.translationY = 0f
            view.scaleX = 1f
            view.scaleY = 1f
            view.alpha = 1f
        }
        for (view in stagedBottom) {
            view.translationY = 0f
            view.alpha = 1f
        }
        for (view in stagedTop) {
            view.translationY = 0f
            view.alpha = 1f
        }
        stagedItems.clear()
        stagedBottom.clear()
        stagedTop.clear()
    }

    internal companion object {
        private const val BG_MS = 5000L
        private const val ICON_MS = 620L
        private const val ICON_ALPHA_SHARE = 0.42f
        private const val CHROME_MS = 480L
        private const val CHROME_ALPHA_SHARE = 0.55f
        private const val ICON_STAGGER_MS = 28L
        private const val MAX_STAGGER_TOTAL_MS = 280L
        private const val WAVE_STAGGER_TOTAL_MS = 320L
        private const val DOCK_FALLBACK_DP = 96f
        private const val SLIDE_EXTRA_DP = 40f
        private const val TOP_SLIDE_DP = 110f
        private const val LOCKSCREEN_GRACE_MS = 450L
        private const val UNLOCK_WINDOW_MS = 1800L

        // Under-display fingerprint reader position (centered horizontally,
        // just above the dock).
        const val FINGERPRINT_X_FRACTION = 0.5f
        const val FINGERPRINT_Y_FRACTION = 0.80f

        // Damped spring (~8% overshoot, crisp settle) for expressive Material motion.
        private const val SPRING_DECAY = 5.2
        private const val SPRING_SWING = 7.2

        private val BG_CURVE = DecelerateInterpolator(1.35f)
        private val ALPHA_CURVE = DecelerateInterpolator(2.0f)
        private val CHROME_CURVE = OvershootInterpolator(0.55f)
        private val ICON_SPRING = TimeInterpolator { t ->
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
