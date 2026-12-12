package com.supernova.launcher.data

// Nebula: how Search by index lays out its letter tiles, from the Columns
// and Rows settings (0 = Auto). Columns set the grid's width in tiles. Rows
// set how many rows it always takes, whatever the number of letters, so the
// panel keeps one height as apps come and go: with Columns on Auto, the
// letters spread over that many rows; with both set, rows the letters don't
// fill stay empty, and letters past them add rows.
object IndexGrid {

    const val AUTO_COLUMNS = 5
    const val COLUMNS_MAX = 10
    const val ROWS_MAX = 10
    // The tile's size, as a percent of its cell.
    const val SIZE_MIN = 40
    const val SIZE_MAX = 100

    data class Shape(val columns: Int, val rows: Int)

    fun shape(letters: Int, columns: Int, rows: Int): Shape {
        val cols = when {
            columns > 0 -> columns
            rows > 0 -> ceilDiv(letters, rows).coerceAtLeast(1)
            else -> AUTO_COLUMNS
        }
        return Shape(cols, maxOf(rows, ceilDiv(letters, cols)))
    }

    private fun ceilDiv(a: Int, b: Int) = (a + b - 1) / b
}
