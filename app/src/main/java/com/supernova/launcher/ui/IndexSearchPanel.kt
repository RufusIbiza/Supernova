package com.supernova.launcher.ui

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.supernova.launcher.R
import com.supernova.launcher.data.AppIndex
import com.supernova.launcher.data.IndexGrid
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherPrefs

// Search by index (Nebula, the INDEX_SEARCH action), in the app drawer in
// place of its list (DrawerController.showIndexSearch): a tile for each first
// letter the drawer's apps start with, at the foot where a thumb reaches; a
// tile shows that letter's apps as the drawer shows its own (its tiles or
// rows, icons, labels and font, tap and long press); its header has the
// drawer's full list (at its end, on the tiles too) and the way back to the
// letters. Back goes from a letter to the tiles (back()), and from the tiles
// closes the drawer, as a tap off the panel does from either.
class IndexSearchPanel(private val container: ViewGroup, private val host: Host) {

    interface Host {
        fun prefs(): LauncherPrefs
        // The drawer's apps, in its order.
        fun apps(): List<LaunchableApp>
        // A list of the drawer's own showing apps, set out as the drawer is.
        fun appList(apps: List<LaunchableApp>): View
        // The drawer's full list, leaving the index.
        fun allApps()
        // Closes the drawer, index and all: a tap off the panel.
        fun close()
        fun textColor(): Int
        fun bottomInset(): Int
    }

    private val context = container.context
    private var root: FrameLayout? = null
    private var groups: List<Pair<String, List<LaunchableApp>>> = emptyList()
    private var shownKey: String? = null
    private lateinit var views: IndexSearchViews
    private lateinit var panel: LinearLayout
    private lateinit var header: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var scroll: IndexSearchViews.CappedScroll
    // The drawer's full list, at the header's end on the tiles and a letter;
    // one view, moved between them as the header is rebuilt, and made anew
    // with the colours on each show.
    private lateinit var drawerButton: View

    val isShowing: Boolean get() = root?.visibility == View.VISIBLE

    fun show() {
        groups = AppIndex.group(host.apps()) { it.label }
        val text = host.textColor()
        val tile = (TILE_ALPHA shl IndexSearchViews.ALPHA_SHIFT) or (text and IndexSearchViews.RGB)
        val font = LabelStyler.typeface(host.prefs(), LabelContext.DRAWER)
        views = IndexSearchViews(context, text, tile, font)
        drawerButton = views.button(R.drawable.ic_settings_drawer, context.getString(R.string.action_open_drawer)) {
            host.allApps()
        }
        val shown = root ?: build().also { root = it }
        // The sides pad the header and the tiles; a letter's list pads
        // itself as the drawer's does.
        val side = context.dp(SIDE_DP)
        header.setPadding(side, 0, side, 0)
        panel.setPadding(0, 0, 0, host.bottomInset() + context.dp(FOOT_DP))
        shown.visibility = View.VISIBLE
        shown.bringToFront()
        showTiles()
    }

    fun hide() {
        root?.visibility = View.GONE
        shownKey = null
    }

    // A letter's apps go back to the tiles; false when the tiles show.
    fun back(): Boolean {
        if (!isShowing || shownKey == null) return false
        showTiles()
        return true
    }

    private fun build(): FrameLayout {
        header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // The tiles' shadows fall past their rows.
            clipChildren = false
        }
        scroll = IndexSearchViews.CappedScroll(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(body)
        }
        panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // Taps between the tiles stay on the panel, not off it.
            isClickable = true
            addView(header, LinearLayout.LayoutParams(MATCH, context.dp(HEADER_DP)))
            addView(scroll, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        return FrameLayout(context).apply {
            // A tap off the panel closes it, and keeps off the list's views.
            isClickable = true
            setOnClickListener { host.close() }
            addView(panel, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
            // No taller than the list's room, less the header.
            addOnLayoutChangeListener { view, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top == oldBottom - oldTop) return@addOnLayoutChangeListener
                scroll.maxHeight = (view.height - context.dp(HEADER_DP) - panel.paddingBottom).coerceAtLeast(0)
                view.post { scroll.requestLayout() }
            }
            container.addView(this, FrameLayout.LayoutParams(MATCH, MATCH))
        }
    }

    private fun showTiles() {
        shownKey = null
        val prefs = host.prefs()
        val title = if (prefs.indexTitle) {
            views.title(TITLE_SP).apply { text = context.getString(R.string.index_search_title) }
        } else {
            View(context)
        }
        setHeader(title)
        addHeaderButton(drawerButton)
        val grid = IndexGrid.shape(groups.size, prefs.indexColumns, prefs.indexRows)
        val side = cellSize(grid.columns) * prefs.indexTileSize.coerceIn(IndexGrid.SIZE_MIN, IndexGrid.SIZE_MAX) /
            IndexGrid.SIZE_MAX
        val look = IndexSearchViews.TileLook.of(prefs)
        val tiles = groups.map { (key, _) -> views.letterTile(key, side, look) { showLetter(key) } }
        body.setPadding(context.dp(SIDE_DP), 0, context.dp(SIDE_DP), 0)
        val rows = views.rows(tiles, grid.columns, side)
        // Rows the letters leave empty go above them, so the tiles stay at
        // the foot and the panel's top stays put.
        val spare = List(grid.rows - rows.size) { View(context).apply { minimumHeight = side } }
        fill(spare + rows)
    }


    private fun addHeaderButton(button: View) {
        header.addView(button, LinearLayout.LayoutParams(context.dp(HEADER_DP), context.dp(HEADER_DP)))
    }

    private fun showLetter(key: String) {
        val apps = groups.firstOrNull { it.first == key }?.second ?: return
        shownKey = key
        setHeader(
            views.title(LETTER_SP).apply {
                text = key
                // The letter goes back to the tiles, as Back does.
                setOnClickListener { showTiles() }
            }
        )
        // The way back to the letters comes in before the drawer's button,
        // which keeps its place at the end.
        addHeaderButton(
            views.button(R.drawable.ic_index, context.getString(R.string.index_search_back)) { showTiles() }
        )
        addHeaderButton(drawerButton)
        val list = host.appList(apps)
        (list.parent as? ViewGroup)?.removeView(list)
        body.setPadding(0, 0, 0, 0)
        fill(listOf(list))
    }

    private fun setHeader(title: View) {
        header.removeAllViews()
        header.addView(title, LinearLayout.LayoutParams(0, WRAP, 1f))
    }

    private fun fill(rows: List<View>) {
        body.removeAllViews()
        rows.forEachIndexed { i, row ->
            body.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply {
                if (i > 0) topMargin = context.dp(ROW_GAP_DP)
            })
        }
        scroll.scrollTo(0, 0)
        val prefs = host.prefs()
        if (Animations.enabled(prefs)) {
            body.alpha = 0f
            body.animate().alpha(1f).setDuration(Animations.duration(prefs, SWAP_MS))
                .setInterpolator(Motion.OUT).start()
        }
    }

    // Square tiles: the panel's width, less its sides and the gaps, shared.
    private fun cellSize(columns: Int): Int {
        val width = (container.width.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels) -
            context.dp(SIDE_DP) * 2
        return (width - context.dp(IndexSearchViews.GAP_DP) * (columns - 1)) / columns
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val SIDE_DP = 24
        const val HEADER_DP = 64
        const val FOOT_DP = 16
        const val ROW_GAP_DP = 16
        const val TITLE_SP = 28f
        const val LETTER_SP = 34f
        // Filled tiles: the drawer's text colour, faint, so they read on any
        // drawer surface, light or dark.
        const val TILE_ALPHA = 0x1F
        const val SWAP_MS = 120L
    }
}
