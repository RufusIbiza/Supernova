package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.WindowManager
import androidx.core.graphics.ColorUtils
import com.supernova.launcher.data.GlassPainter
import kotlin.math.roundToInt

// The frosted option for the dock, the drawer and open folders. A launcher
// can't read the wallpaper, so the pane itself is paint: a see-through tint,
// grain and a sheen. Where a whole window can have what is behind it blurred
// (the drawer and folders, Android 12+), the system does that as well.
object Frost {

    fun blurAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true

    fun blurRadiusPx(context: Context): Int = context.dp(BLUR_DP)

    // The surface's own color, milkier, and never more opaque than frost can
    // be and still show something through. A lower opacity setting is kept.
    // Without a blur behind it the pane stays denser, so text stays readable.
    fun tint(color: Int, blurred: Boolean): Int {
        val most = ((if (blurred) BLURRED_ALPHA else PLAIN_ALPHA) * OPAQUE).roundToInt()
        val milky = ColorUtils.blendARGB(color or Color.BLACK, Color.WHITE, HAZE)
        return ColorUtils.setAlphaComponent(milky, minOf(Color.alpha(color), most))
    }

    // radiiPx is [TL, TR, BR, BL].
    fun background(color: Int, radiiPx: FloatArray, blurred: Boolean): GradientDrawable =
        FrostedDrawable(FloatArray(8) { radiiPx[it / 2] }).apply { setColor(tint(color, blurred)) }

    private const val BLUR_DP = 24
    private const val BLURRED_ALPHA = 0.55f
    private const val PLAIN_ALPHA = 0.75f
    private const val HAZE = 0.12f
    private const val OPAQUE = 255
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
