package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DockRowsTest {

    private fun dock(vararg ranks: Int) = LauncherModel(
        items = ranks.map {
            LauncherItem(id = "r$it", itemType = ItemType.APP, container = ContainerType.DOCK, rank = it)
        }
    )

    private fun ranks(model: LauncherModel) = model.items.associate { it.id to it.rank }

    @Test
    fun `one row means what a rank always meant`() {
        val prefs = LauncherPrefs(dockCount = 5, dockPages = 2)
        assertEquals(5, DockRows.perPage(prefs))
        assertEquals(10, DockRows.slots(prefs))
    }

    @Test
    fun `rows multiply a page's slots`() {
        val prefs = LauncherPrefs(dockCount = 5, dockRows = 3, dockPages = 2)
        assertEquals(15, DockRows.perPage(prefs))
        assertEquals(30, DockRows.slots(prefs))
    }

    @Test
    fun `a row added keeps every icon on its page and column`() {
        // Page 0 slot 2, page 1 slot 4, with five columns.
        val moved = DockRows.regrid(dock(2, 9), count = 5, from = 1, to = 2, pages = 2)
        assertEquals(mapOf("r2" to 2, "r9" to 14), ranks(moved))
    }

    @Test
    fun `a row taken away moves its icons to free slots`() {
        // Two rows of 3 on one page: slot 4 is the upper row's middle.
        val moved = DockRows.regrid(dock(0, 4), count = 3, from = 2, to = 1, pages = 1)
        assertEquals(mapOf("r0" to 0, "r4" to 1), ranks(moved))
    }

    @Test
    fun `with no free slot left an icon waits past the last one`() {
        val moved = DockRows.regrid(dock(0, 1, 2, 3), count = 2, from = 2, to = 1, pages = 1)
        val ranks = ranks(moved)
        assertEquals(0, ranks["r0"])
        assertEquals(1, ranks["r1"])
        assertEquals(setOf(2, 3), setOf(ranks["r2"], ranks["r3"]))
    }

    @Test
    fun `workspace items are left alone`() {
        val home = LauncherItem(id = "home", itemType = ItemType.APP, container = ContainerType.WORKSPACE, rank = 7)
        val model = dock(1).let { it.copy(items = it.items + home) }
        val moved = DockRows.regrid(model, count = 5, from = 1, to = 3, pages = 1)
        assertEquals(7, moved.items.first { it.id == "home" }.rank)
    }
}
