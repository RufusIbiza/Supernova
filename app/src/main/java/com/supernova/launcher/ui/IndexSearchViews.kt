package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// The pieces Search by index (IndexSearchPanel) is built from: rows of
// letter tiles (their style, shape and size from the settings), and the header's text and buttons, in the drawer's
// text colour and label font.
internal class IndexSearchViews(
    private val context: Context,
    private val textColor: Int,
    private val tile: Int,
    private val font: Typeface
) {

    // A row of equal cells, gap apart, the last row's spare cells left empty
    // so every column lines up.
    fun rows(cells: List<View>, columns: Int, cellHeight: Int): List<LinearLayout> =
        cells.chunked(columns).map { chunk ->
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                chunk.forEachIndexed { i, cell ->
                    addView(cell, LinearLayout.LayoutParams(0, cellHeight, 1f).apply {
                        if (i > 0) marginStart = context.dp(GAP_DP)
                    })
                }
                repeat(columns - chunk.size) {
                    addView(View(context), LinearLayout.LayoutParams(0, cellHeight, 1f).apply {
                        marginStart = context.dp(GAP_DP)
                    })
                }
            }
        }

    // A letter's tile, side px square, centred in its cell: the drawer's
    // text colour faint behind it (FILLED), as its outline (OUTLINED), or
    // the letter alone (PLAIN). Its letter grows with it.
    fun letterTile(
        key: String,
        side: Int,
        look: TileLook,
        onTap: () -> Unit
    ): View {
        val style = look.style
        val letter = TextView(context).apply {
            this.text = key
            gravity = Gravity.CENTER
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, side * TEXT_SHARE)
            typeface = font
            background = tileBackground(side, style, look.shape)
            contentDescription = key
            setOnClickListener { onTap() }
            // A tile casts its shadow from its outline; the letter alone
            // casts one from its glyph.
            if (look.shadow && style == IndexTileStyle.PLAIN) {
                setShadowLayer(context.dp(TEXT_SHADOW_DP), 0f, context.dp(1f), SHADOW_COLOR)
            } else if (look.shadow) {
                elevation = context.dp(ELEVATION_DP)
            }
        }
        return FrameLayout(context).apply {
            // The shadow falls past the cell.
            clipChildren = false
            addView(letter, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
        }
    }

    private fun tileBackground(side: Int, style: IndexTileStyle, shape: IndexTileShape): GradientDrawable? {
        if (style == IndexTileStyle.PLAIN) return null
        return GradientDrawable().apply {
            cornerRadius = when (shape) {
                IndexTileShape.ROUNDED -> side * ROUNDED_SHARE
                IndexTileShape.CIRCLE -> side / 2f
                IndexTileShape.SQUARE -> 0f
            }
            if (style == IndexTileStyle.FILLED) {
                setColor(tile)
            } else {
                setColor(android.graphics.Color.TRANSPARENT)
                val width = context.dp(OUTLINE_DP).toInt().coerceAtLeast(1)
                setStroke(width, (OUTLINE_ALPHA shl ALPHA_SHIFT) or (textColor and RGB))
            }
        }
    }

    fun title(sizeSp: Float): TextView = TextView(context).apply {
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = Typeface.create(font, Typeface.BOLD)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    fun button(icon: Int, description: String, onTap: () -> Unit): ImageView = ImageView(context).apply {
        setImageResource(icon)
        imageTintList = android.content.res.ColorStateList.valueOf(textColor)
        contentDescription = description
        scaleType = ImageView.ScaleType.CENTER
        setOnClickListener { onTap() }
    }

    // How the letter tiles look, as Settings sets them.
    data class TileLook(val style: IndexTileStyle, val shape: IndexTileShape, val shadow: Boolean) {
        companion object {
            fun of(prefs: com.supernova.launcher.data.LauncherPrefs) =
                TileLook(prefs.indexTileStyle, prefs.indexTileShape, prefs.indexTileShadow)
        }
    }

    // A scroll view no taller than the room the panel has.
    class CappedScroll(context: Context) : ScrollView(context) {
        var maxHeight = Int.MAX_VALUE

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST))
        }
    }

    companion object {
        const val GAP_DP = 12
        // At the default size (five columns, about 60dp), 14dp corners and
        // a 20sp letter, as the tiles had before they could be resized.
        const val ROUNDED_SHARE = 0.23f
        const val TEXT_SHARE = 0.38f
        const val OUTLINE_DP = 1.5f
        const val OUTLINE_ALPHA = 0x66
        const val ELEVATION_DP = 4f
        const val TEXT_SHADOW_DP = 3f
        const val SHADOW_COLOR = 0x66000000
        const val ALPHA_SHIFT = 24
        const val RGB = 0xFFFFFF
    }
}
