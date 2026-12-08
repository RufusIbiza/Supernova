package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RenderNode
import android.os.Build
import android.graphics.Shader
import android.util.AttributeSet
import androidx.annotation.RequiresApi
import androidx.core.view.children
import androidx.core.view.isEmpty
import androidx.recyclerview.widget.RecyclerView

// A list whose rows fade out towards its top and bottom edges rather than
// being cut off there.
//
// The platform's own fading edge is no use to the drawer: it sits inside the
// list's padding, and this list scrolls through its bottom padding (under the
// navigation bar), so rows would fade out and then show again below the fade.
// Here the fade runs to the view's own edges, and each can be a different
// length - the bottom one takes in whatever the list scrolls under.
//
// The rows are faded themselves, to nothing, so whatever is behind the list
// shows through: there is no color to match.
//
// An edge fades only while there is more list beyond it, and grows in over
// the first stretch of scrolling, so the first and last rows at rest are
// never dimmed.
class EdgeFadeRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : RecyclerView(context, attrs) {

    var fadeTop: Int = 0
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var fadeBottom: Int = 0
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    // Opaque at 0, clear at 1 along y; DST_OUT takes that much of the rows
    // away, so 0 goes on the edge itself. One unit tall, stretched and placed
    // per edge by the matrix.
    private val gradient = LinearGradient(0f, 0f, 0f, 1f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
    private val matrix = Matrix()
    private val paint = Paint().apply {
        shader = gradient
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    // The list as drawn this frame, replayed for the middle and each faded
    // edge, so only the edges need an offscreen layer (API 29+).
    private val content: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) RenderNode("edge-fade") else null

    override fun draw(canvas: Canvas) {
        val top = fadeTop * strength(hiddenAbove(), fadeTop)
        val bottom = fadeBottom * strength(hiddenBelow(), fadeBottom)
        if (top < 1f && bottom < 1f) {
            super.draw(canvas)
            return
        }
        // Overlapping fades (a very short list) need the one shared layer.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && canvas.isHardwareAccelerated &&
            top + bottom < height
        ) {
            drawEdgeLayers(canvas, content as RenderNode, top, bottom)
            return
        }
        val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.draw(canvas)
        if (top >= 1f) fadeTopEdge(canvas, top)
        if (bottom >= 1f) fadeBottomEdge(canvas, bottom)
        canvas.restoreToCount(layer)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun drawEdgeLayers(canvas: Canvas, node: RenderNode, top: Float, bottom: Float) {
        node.setPosition(0, 0, width, height)
        val recording = node.beginRecording()
        try {
            super.draw(recording)
        } finally {
            node.endRecording()
        }
        val w = width.toFloat()
        val h = height.toFloat()
        val middleTop = if (top >= 1f) top else 0f
        val middleBottom = if (bottom >= 1f) h - bottom else h
        val middle = canvas.save()
        canvas.clipRect(0f, middleTop, w, middleBottom)
        canvas.drawRenderNode(node)
        canvas.restoreToCount(middle)
        if (top >= 1f) {
            val layer = canvas.saveLayer(0f, 0f, w, middleTop, null)
            canvas.clipRect(0f, 0f, w, middleTop)
            canvas.drawRenderNode(node)
            fadeTopEdge(canvas, top)
            canvas.restoreToCount(layer)
        }
        if (bottom >= 1f) {
            val layer = canvas.saveLayer(0f, middleBottom, w, h, null)
            canvas.clipRect(0f, middleBottom, w, h)
            canvas.drawRenderNode(node)
            fadeBottomEdge(canvas, bottom)
            canvas.restoreToCount(layer)
        }
    }

    // Clear at the edge, whole a fade's length in.
    private fun fadeTopEdge(canvas: Canvas, length: Float) {
        matrix.setScale(1f, length)
        gradient.setLocalMatrix(matrix)
        // Set again after each matrix, as View's own fading edges do:
        // the paint picks the shader's new state up here.
        paint.shader = gradient
        canvas.drawRect(0f, 0f, width.toFloat(), length, paint)
    }

    // The same, upside down from the bottom edge.
    private fun fadeBottomEdge(canvas: Canvas, length: Float) {
        val h = height.toFloat()
        matrix.setScale(1f, -length)
        matrix.postTranslate(0f, h)
        gradient.setLocalMatrix(matrix)
        paint.shader = gradient
        canvas.drawRect(0f, h - length, width.toFloat(), h, paint)
    }

    // How much of the list is out of sight past the top: the first item's
    // travel above its resting place, or more than any fade once it has gone.
    private fun hiddenAbove(): Int {
        val first = children.firstOrNull { getChildAdapterPosition(it) == 0 }
        return when {
            first != null -> paddingTop - (layoutManager?.getDecoratedTop(first) ?: paddingTop)
            isEmpty() -> 0
            else -> Int.MAX_VALUE
        }
    }

    // The same past the bottom, where the list comes to rest above its
    // padding.
    private fun hiddenBelow(): Int {
        val lastPosition = (adapter?.itemCount ?: 0) - 1
        val last = children.lastOrNull { getChildAdapterPosition(it) == lastPosition }
        val rest = height - paddingBottom
        return when {
            last != null -> (layoutManager?.getDecoratedBottom(last) ?: rest) - rest
            isEmpty() -> 0
            else -> Int.MAX_VALUE
        }
    }

    companion object {
        // 0..1: how much of an edge's fade shows with this much list hidden
        // past it. Full once a fade's length is hidden.
        fun strength(hidden: Int, length: Int): Float = when {
            length <= 0 || hidden <= 0 -> 0f
            hidden >= length -> 1f
            else -> hidden.toFloat() / length
        }
    }
}
