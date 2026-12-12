package com.supernova.launcher.data

// Nebula: a dock of up to three rows (pref dockRows). A dock page holds
// dockCount x dockRows slots, stored as ranks page * perPage + row * dockCount
// + column, so with one row a rank means what it always has. Row 0 is the
// bottom row, the one a single-row dock has; the rows added go above it
// (ui/DockGridLayout).
object DockRows {

    const val MAX = 3

    fun rows(prefs: LauncherPrefs): Int = prefs.dockRows.coerceIn(1, MAX)

    // Slots on one dock page.
    fun perPage(prefs: LauncherPrefs): Int = perPage(prefs.dockCount, rows(prefs))

    fun perPage(count: Int, rows: Int): Int = count.coerceAtLeast(1) * rows.coerceIn(1, MAX)

    // Slots over every dock page.
    fun slots(prefs: LauncherPrefs): Int = perPage(prefs) * prefs.dockPages.coerceAtLeast(1)

    // The dock's icons once its rows go from `from` to `to`: each keeps its
    // page, row and column. One on a row that is gone takes the first free
    // slot on any page, else waits past the last one, as an icon does when
    // the dock loses columns or pages.
    fun regrid(model: LauncherModel, count: Int, from: Int, to: Int, pages: Int): LauncherModel {
        val columns = count.coerceAtLeast(1)
        val before = perPage(columns, from)
        val after = perPage(columns, to)
        if (before == after) return model
        val dock = model.items.filter { it.container == ContainerType.DOCK }.sortedBy { it.rank }
        val placed = mutableMapOf<String, Int>()
        val homeless = mutableListOf<LauncherItem>()
        dock.forEach { item ->
            val page = item.rank / before
            val slot = item.rank % before
            if (slot / columns < to.coerceIn(1, MAX)) placed[item.id] = page * after + slot else homeless += item
        }
        val capacity = after * pages.coerceAtLeast(1)
        val taken = placed.values.toMutableSet()
        var past = maxOf(capacity, (taken.maxOrNull() ?: -1) + 1)
        homeless.forEach { item ->
            val free = (0 until capacity).firstOrNull { it !in taken } ?: past++
            taken += free
            placed[item.id] = free
        }
        return model.copy(items = model.items.map { item -> placed[item.id]?.let { item.copy(rank = it) } ?: item })
    }
}
