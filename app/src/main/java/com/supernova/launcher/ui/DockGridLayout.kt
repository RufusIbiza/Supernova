package com.supernova.launcher.ui

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isNotEmpty
import com.supernova.launcher.data.DockRows

// Nebula: the dock bar, which lays its slots out in rows once the dock has
// more than one (DockRows). With one row it is the plain horizontal
// LinearLayout it always was. The slots stay its direct children in rank
// order, so everything that walks them (the drop lookup, the drag's reveal,
// the settle) keeps working; the first `columns` are the bottom row, the
// next ones the row above it. A settings preview keeps every slot the dock
// can have and hides those past its size, so hidden slots take no place.
class DockGridLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    var columns: Int = 1
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    var rows: Int = 1
        set(value) {
            val held = value.coerceIn(1, DockRows.MAX)
            if (field == held) return
            field = held
            requestLayout()
        }

    // Each row's height, bottom row first; kept, as measuring runs often.
    private val rowHeights = IntArray(DockRows.MAX)

    private val gridded: Boolean get() = rows > 1 && isNotEmpty()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (!gridded) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val cols = columns.coerceAtLeast(1)
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        rowHeights.fill(0)
        // Each row as tall as its tallest slot, then every slot made exactly
        // its row's height, as the single row's MATCH_PARENT slots are.
        forEachShown { i, child ->
            child.measure(MeasureSpec.makeMeasureSpec(cellWidth(i % cols, width), MeasureSpec.EXACTLY), unspecified)
            val row = rowOf(i, cols)
            rowHeights[row] = maxOf(rowHeights[row], child.measuredHeight, child.minimumHeight)
        }
        forEachShown { i, child ->
            child.measure(
                MeasureSpec.makeMeasureSpec(cellWidth(i % cols, width), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(rowHeights[rowOf(i, cols)], MeasureSpec.EXACTLY)
            )
        }
        val height = rowHeights.sum() + paddingTop + paddingBottom
        setMeasuredDimension(
            resolveSize(width, widthMeasureSpec),
            resolveSize(maxOf(height, suggestedMinimumHeight), heightMeasureSpec)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        if (!gridded) {
            super.onLayout(changed, l, t, r, b)
            return
        }
        val cols = columns.coerceAtLeast(1)
        val width = r - l
        forEachShown { i, child ->
            // Row 0 at the bottom: the rows above it come first from the top.
            val row = rowOf(i, cols)
            var top = paddingTop
            for (above in row + 1 until rowHeights.size) top += rowHeights[above]
            val left = cellLeft(i % cols, width)
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }

    // The slots drawn, numbered among themselves.
    private inline fun forEachShown(action: (Int, View) -> Unit) {
        var shown = 0
        for (c in 0 until childCount) {
            val child = getChildAt(c)
            if (child.visibility != GONE) action(shown++, child)
        }
    }

    private fun rowOf(index: Int, cols: Int): Int = (index / cols).coerceAtMost(rowHeights.size - 1)

    // The columns split the width as equal weights would, the leftover
    // pixels spread across them.
    private fun cellLeft(column: Int, width: Int): Int {
        val inner = width - paddingLeft - paddingRight
        return paddingLeft + inner * column / columns.coerceAtLeast(1)
    }

    private fun cellWidth(column: Int, width: Int): Int = cellLeft(column + 1, width) - cellLeft(column, width)
}
