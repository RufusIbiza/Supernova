package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.hypot

// Full-screen black reveal scrim over the wallpaper for the unlock transition.
// Drives a soft, feathered mask (blurred radial circle or linear wipe) from the
// chosen UnlockAnimStyle's origin as `progress` animates from 0f (solid black)
// to 1f (fully revealed wallpaper).
class UnlockScrimView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    var style: UnlockAnimStyle = UnlockAnimStyle.STAGGERED_CENTER
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var progress: Float = 1f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || progress >= 1f) return
        if (progress <= 0f) {
            canvas.drawColor(Color.BLACK)
            return
        }

        when (style) {
            UnlockAnimStyle.STAGGERED_CENTER,
            UnlockAnimStyle.WAVE_CENTER,
            UnlockAnimStyle.WAVE_INNER ->
                drawExpandingCircle(canvas, w, h, w * 0.5f, h * 0.5f, progress)

            UnlockAnimStyle.STAGGERED_FINGERPRINT,
            UnlockAnimStyle.WAVE_FINGERPRINT ->
                drawExpandingCircle(
                    canvas,
                    w,
                    h,
                    w * UnlockAnimator.FINGERPRINT_X_FRACTION,
                    h * UnlockAnimator.FINGERPRINT_Y_FRACTION,
                    progress
                )

            UnlockAnimStyle.WAVE_OUTER ->
                drawContractingCircle(canvas, w, h, w * 0.5f, h * 0.5f, progress)

            UnlockAnimStyle.WAVE_BOTTOM ->
                drawLinearWipe(canvas, w, h, fromBottom = true, progress = progress)

            UnlockAnimStyle.WAVE_TOP ->
                drawLinearWipe(canvas, w, h, fromBottom = false, progress = progress)
        }
    }

    private fun drawExpandingCircle(
        canvas: Canvas,
        w: Float,
        h: Float,
        ox: Float,
        oy: Float,
        p: Float
    ) {
        val maxR = maxOf(
            hypot(ox, oy),
            hypot(w - ox, oy),
            hypot(ox, h - oy),
            hypot(w - ox, h - oy)
        )
        val feather = maxR * RADIAL_FEATHER_SHARE
        val innerR = -feather + p * (maxR + feather)
        val outerR = innerR + feather
        if (outerR <= 0.5f) {
            canvas.drawColor(Color.BLACK)
            return
        }

        val colors = IntArray(SMOOTH_STOPS)
        val stops = FloatArray(SMOOTH_STOPS)
        val startR = innerR.coerceAtLeast(0f)
        for (i in 0 until SMOOTH_STOPS) {
            val t = i.toFloat() / (SMOOTH_STOPS - 1)
            val r = startR + t * (outerR - startR)
            val u = ((r - innerR) / feather).coerceIn(0f, 1f)
            val alpha = smoothstep(u)
            colors[i] = Color.argb((alpha * 255f + 0.5f).toInt(), 0, 0, 0)
            stops[i] = (r / outerR).coerceIn(0f, 1f)
        }

        paint.shader = RadialGradient(ox, oy, outerR, colors, stops, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawContractingCircle(
        canvas: Canvas,
        w: Float,
        h: Float,
        cx: Float,
        cy: Float,
        p: Float
    ) {
        val maxR = hypot(cx, cy)
        val feather = maxR * RADIAL_FEATHER_SHARE
        val outerR = (maxR + feather) * (1f - p)
        if (outerR <= 0.5f) return
        val innerR = outerR - feather

        val colors = IntArray(SMOOTH_STOPS)
        val stops = FloatArray(SMOOTH_STOPS)
        val startR = innerR.coerceAtLeast(0f)
        for (i in 0 until SMOOTH_STOPS) {
            val t = i.toFloat() / (SMOOTH_STOPS - 1)
            val r = startR + t * (outerR - startR)
            val u = ((r - innerR) / feather).coerceIn(0f, 1f)
            val alpha = 1f - smoothstep(u)
            colors[i] = Color.argb((alpha * 255f + 0.5f).toInt(), 0, 0, 0)
            stops[i] = (r / outerR).coerceIn(0f, 1f)
        }

        paint.shader = RadialGradient(cx, cy, outerR, colors, stops, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawLinearWipe(
        canvas: Canvas,
        w: Float,
        h: Float,
        fromBottom: Boolean,
        progress: Float
    ) {
        val feather = h * LINEAR_FEATHER_SHARE
        val lead = -feather + progress * (h + feather)
        val y0 = if (fromBottom) h - lead else lead
        val y1 = if (fromBottom) h - (lead + feather) else lead + feather

        paint.shader = LinearGradient(
            0f, y0, 0f, y1,
            LINEAR_COLORS, LINEAR_STOPS,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun smoothstep(u: Float): Float = u * u * (3f - 2f * u)

    private companion object {
        const val RADIAL_FEATHER_SHARE = 0.45f
        const val LINEAR_FEATHER_SHARE = 0.42f
        const val SMOOTH_STOPS = 7
        val LINEAR_STOPS = floatArrayOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f)
        val LINEAR_COLORS = intArrayOf(
            Color.argb(0, 0, 0, 0),
            Color.argb(27, 0, 0, 0),
            Color.argb(90, 0, 0, 0),
            Color.argb(165, 0, 0, 0),
            Color.argb(228, 0, 0, 0),
            Color.argb(255, 0, 0, 0)
        )
    }
}
