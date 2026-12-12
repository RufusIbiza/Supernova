package com.supernova.launcher.ui

import com.supernova.launcher.data.LauncherPrefs

// Nebula: the room in an open folder, in dp. Padding is the gap between
// neighbouring icons (FolderPopup.cellPadPx); margin is the card's edge to
// its content. Padding below 0 still draws the edge in closer, taking from
// the margin, as it did before the margin could be set.
data class FolderSpacing(
    val paddingH: Int = 0,
    val paddingV: Int = 0,
    val marginH: Int = MARGIN_DEFAULT,
    val marginV: Int = MARGIN_DEFAULT
) {
    val cardPadH: Int get() = cardPad(marginH, paddingH)
    val cardPadV: Int get() = cardPad(marginV, paddingV)

    companion object {
        // The card's padding before the margin could be set (space_ms).
        const val MARGIN_DEFAULT = 12
        const val MARGIN_MAX = 48

        fun of(prefs: LauncherPrefs) = FolderSpacing(
            prefs.folderPaddingH, prefs.folderPaddingV, prefs.folderMarginH, prefs.folderMarginV
        )

        fun cardPad(marginDp: Int, paddingDp: Int): Int = (marginDp + paddingDp.coerceAtMost(0)).coerceAtLeast(0)
    }
}
