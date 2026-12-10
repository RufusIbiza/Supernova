package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.core.graphics.ColorUtils
import com.supernova.launcher.data.CustomShapeSpec
import com.supernova.launcher.data.GlassPainter
import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPrefs
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import kotlin.math.roundToInt

// The frosted option for the dock, the drawer and open folders.
// Supports three blur backends for maximum compatibility across Android 12+ devices:
// 1. Samsung One UI real-time per-view backdrop blur (SemBlurInfo) — blurs wallpaper
//    and views behind individual views (dock, drawer sheet, folder card).
// 2. AOSP cross-window blur (FLAG_BLUR_BEHIND) — blurs behind whole windows
//    (drawer, folder popup) on devices where WindowManager.isCrossWindowBlurEnabled is true.
// 3. In-window GPU RenderEffect blur — blurs launcher content behind open folders and
//    during drawer transitions on any Android 12+ device as a universal fallback.
object Frost {

    private const val TAG = "Frost"

    fun windowBlurAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true

    fun viewBlurAvailable(context: Context): Boolean = SemBlur.available(context)

    fun blurAvailable(context: Context): Boolean =
        windowBlurAvailable(context) || viewBlurAvailable(context)

    fun renderBlurAvailable(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun blurRadiusPx(context: Context): Int = context.dp(BLUR_DP)

    fun semBlurRadiusPx(context: Context): Int = context.dp(SEM_BLUR_DP)

    fun iconBlurRadiusPx(context: Context): Int = context.dp(ICON_BLUR_DP)

    // Applies per-view backdrop blur (Samsung SemBlurInfo) when available.
    // radiiPx is [TL, TR, BR, BL]. backgroundColor is drawn over the blur so the
    // user's color and opacity controls apply on top of the blur.
    fun applyViewBlur(
        view: View,
        radiiPx: FloatArray,
        backgroundColor: Int,
        radiusPx: Int = semBlurRadiusPx(view.context)
    ): Boolean = SemBlur.apply(view, radiusPx, radiiPx, backgroundColor)

    fun clearViewBlur(view: View) = SemBlur.clear(view)

    // Applies or clears real-time backdrop blur behind an icon view, clipped
    // to the active icon shape's corner radii.
    fun applyIconBlur(view: View, sizePx: Float, prefs: LauncherPrefs, enabled: Boolean = prefs.iconGlass.blurred) {
        if (!enabled || !viewBlurAvailable(view.context) || sizePx <= 0f) {
            clearViewBlur(view)
            return
        }
        val radii = iconCornerRadii(prefs.iconShape, sizePx, prefs.iconShapeCustom)
        applyViewBlur(view, radii, backgroundColor = 0, radiusPx = iconBlurRadiusPx(view.context))
    }

    // Corner radii [TL, TR, BR, BL] approximating an IconShape for backdrop blur clipping.
    fun iconCornerRadii(shape: IconShape, sizePx: Float, customRaw: String = ""): FloatArray = when (shape) {
        IconShape.CIRCLE -> FloatArray(4) { sizePx * 0.5f }
        IconShape.SQUIRCLE -> FloatArray(4) { sizePx * 0.38f }
        IconShape.ROUNDED_SQUARE -> FloatArray(4) { sizePx * 0.22f }
        IconShape.SQUARE -> FloatArray(4) { 0f }
        IconShape.TEARDROP -> {
            val r = sizePx * 0.5f
            floatArrayOf(r, r, sizePx * 0.12f, r)
        }
        IconShape.CROP -> FloatArray(4) { sizePx * 0.08f }
        IconShape.SYSTEM -> FloatArray(4) { sizePx * 0.30f }
        IconShape.CUSTOM -> {
            val spec = CustomShapeSpec.decode(customRaw)
            val half = sizePx * 0.5f
            FloatArray(4) { i -> half * spec.radiusAt(i) / 100f }
        }
        else -> FloatArray(4) { sizePx * 0.35f }
    }

    // Applies or clears an in-window GPU RenderEffect blur on Android 12+.
    fun applyRenderBlur(view: View, radiusPx: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val effect = if (radiusPx > MIN_RENDER_BLUR_PX) {
            RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
        } else {
            null
        }
        view.setRenderEffect(effect)
    }

    fun clearRenderBlur(view: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        view.setRenderEffect(null)
    }

    // Preserves the user's chosen background color and opacity so the blur
    // acts in addition to the surface's color/opacity controls.
    fun tint(color: Int, blurred: Boolean): Int {
        if (blurred) return color
        val most = (PLAIN_ALPHA * OPAQUE).roundToInt()
        val milky = ColorUtils.blendARGB(color or Color.BLACK, Color.WHITE, HAZE)
        return ColorUtils.setAlphaComponent(milky, minOf(Color.alpha(color), most))
    }

    // radiiPx is [TL, TR, BR, BL].
    fun background(color: Int, radiiPx: FloatArray, blurred: Boolean): GradientDrawable =
        FrostedDrawable(FloatArray(8) { radiiPx[it / 2] }).apply { setColor(tint(color, blurred)) }

    private const val BLUR_DP = 24
    private const val SEM_BLUR_DP = 44
    private const val ICON_BLUR_DP = 32
    private const val MIN_RENDER_BLUR_PX = 0.5f
    private const val PLAIN_ALPHA = 0.75f
    private const val HAZE = 0.12f
    private const val OPAQUE = 255

    // Reflection wrapper for Samsung One UI's android.view.SemBlurInfo.
    // Fails safely and disables itself on non-Samsung devices or if restricted.
    private object SemBlur {
        private const val BLUR_MODE_WINDOW = 0
        private const val REDUCE_TRANSPARENCY = "accessibility_reduce_transparency"

        private class Reflection(
            val builderCtor: Constructor<*>,
            val setRadius: Method,
            val setBackgroundColor: Method?,
            val setCornerRadii4: Method?,
            val setCornerRadius1: Method?,
            val build: Method,
            val setBlurInfo: Method
        )

        @Volatile
        private var failed = false

        private val api: Reflection? by lazy { resolve() }

        private fun resolve(): Reflection? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
            return runCatching {
                val infoClass = Class.forName("android.view.SemBlurInfo")
                val builderClass = Class.forName("android.view.SemBlurInfo\$Builder")
                val builderCtor = builderClass.getConstructor(Int::class.javaPrimitiveType)
                val setRadius = builderClass.getMethod("setRadius", Int::class.javaPrimitiveType)
                val setBackgroundColor = runCatching {
                    builderClass.getMethod("setBackgroundColor", Int::class.javaPrimitiveType)
                }.getOrNull()
                val setCornerRadii4 = runCatching {
                    builderClass.getMethod(
                        "setBackgroundCornerRadius",
                        Float::class.javaPrimitiveType,
                        Float::class.javaPrimitiveType,
                        Float::class.javaPrimitiveType,
                        Float::class.javaPrimitiveType
                    )
                }.getOrNull()
                val setCornerRadius1 = runCatching {
                    builderClass.getMethod("setBackgroundCornerRadius", Float::class.javaPrimitiveType)
                }.getOrNull()
                val build = builderClass.getMethod("build")
                val setBlurInfo = View::class.java.getMethod("semSetBlurInfo", infoClass)
                Reflection(
                    builderCtor, setRadius, setBackgroundColor,
                    setCornerRadii4, setCornerRadius1, build, setBlurInfo
                )
            }.onFailure { err ->
                Log.d(TAG, "SemBlurInfo unavailable: ${err.javaClass.simpleName}: ${err.message}")
            }.getOrNull()
        }

        fun available(context: Context): Boolean {
            if (failed || api == null) return false
            val reduced = runCatching {
                Settings.Global.getInt(context.contentResolver, REDUCE_TRANSPARENCY, 0)
            }.getOrDefault(0)
            return reduced == 0
        }

        // radiiPx is [TL, TR, BR, BL]; SemBlurInfo's 4-arg order is (TL, TR, BL, BR).
        fun apply(view: View, radiusPx: Int, radiiPx: FloatArray, backgroundColor: Int): Boolean {
            if (!available(view.context)) return false
            val ref = api ?: return false
            return runCatching {
                if (radiusPx <= 0) {
                    ref.setBlurInfo.invoke(view, null)
                    return false
                }
                val builder = ref.builderCtor.newInstance(BLUR_MODE_WINDOW)
                ref.setRadius.invoke(builder, radiusPx)
                if (backgroundColor != 0) {
                    ref.setBackgroundColor?.invoke(builder, backgroundColor)
                }
                if (ref.setCornerRadii4 != null && radiiPx.size >= 4) {
                    ref.setCornerRadii4.invoke(builder, radiiPx[0], radiiPx[1], radiiPx[3], radiiPx[2])
                } else if (ref.setCornerRadius1 != null && radiiPx.isNotEmpty()) {
                    ref.setCornerRadius1.invoke(builder, radiiPx.max())
                }
                val info = ref.build.invoke(builder)
                ref.setBlurInfo.invoke(view, info)
                true
            }.onFailure { err ->
                failed = true
                Log.w(TAG, "SemBlurInfo apply failed, disabling: ${err.javaClass.simpleName}: ${err.message}")
            }.getOrDefault(false)
        }

        fun clear(view: View) {
            if (failed) return
            val ref = api ?: return
            runCatching { ref.setBlurInfo.invoke(view, null) }
        }
    }
}

// A GradientDrawable, so code that recolors a surface's background still can.
private class FrostedDrawable(private val radii: FloatArray) : GradientDrawable() {

    private val grain = Paint().apply { shader = painter.grainShader() }
    private val sheen = Paint()
    private val path = Path()
    private val box = RectF()

    init {
        cornerRadii = radii
    }

    override fun draw(canvas: Canvas) {
        super.draw(canvas)
        box.set(bounds)
        path.rewind()
        path.addRoundRect(box, radii, Path.Direction.CW)
        canvas.drawPath(path, grain)
        sheen.shader = LinearGradient(
            0f, box.top, 0f, box.top + box.height() * SHEEN_DEPTH,
            SHEEN_COLOR, Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, sheen)
    }

    private companion object {
        val painter = GlassPainter()
        const val SHEEN_DEPTH = 0.4f
        const val SHEEN_COLOR = 0x24FFFFFF
    }
}
