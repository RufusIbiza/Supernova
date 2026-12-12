package com.supernova.launcher.ui

import com.supernova.launcher.data.LauncherPrefs

// Nebula: the dock's background as a pill, its ends fully round
// (LauncherPrefs.dockBgPill). A radius past half the dock's height is held
// to half by the shape that draws it, so the pill is one radius that
// always reaches.
object DockPill {

    private const val RADIUS_DP = 999

    // The rounded dock's corner radius in dp: the pill's, else the setting's.
    fun radiusDp(prefs: LauncherPrefs): Int = if (prefs.dockBgPill) RADIUS_DP else prefs.dockBgRadius

    // A dock that runs to the bottom edge squares its bottom corners; a
    // pill keeps them round, all the way round.
    fun squareBottom(prefs: LauncherPrefs, toBottomEdge: Boolean): Boolean = toBottomEdge && !prefs.dockBgPill

    // The dock's padding in px for a stored dp value that may be below 0:
    // the background's own room (roomPx) shrinks first, and no further
    // than none.
    fun paddingPx(paddingDp: Int, roomPx: Int, density: Float): Int =
        ((paddingDp * density).toInt() + roomPx).coerceAtLeast(0)
}
