package com.supernova.launcher.ui.settings

import android.view.HapticFeedbackConstants
import android.view.View
import com.supernova.launcher.data.LauncherPrefs

// Nebula: a row's long press while it differs from its default: the row
// and its view go to onReset, which offers the reset (RowReset). A row at
// its default, or with nothing to reset, takes no long press.
class RowLongPress(
    val defaults: () -> LauncherPrefs?,
    private val onReset: (SettingItem, View) -> Unit
) {
    fun bind(view: View, item: SettingItem, prefs: LauncherPrefs) {
        val target = defaults()
        val differs = target != null && RowReset.pending(listOf(item), prefs, target).isNotEmpty()
        if (!differs) {
            view.setOnLongClickListener(null)
            view.isLongClickable = false
            return
        }
        view.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onReset(item, it)
            true
        }
    }
}

// Nebula: rows nested under nothing that folds them: a row deeper than the
// row before it, where that row is not a switch or a row one level up. The
// adapter would show such a row on its own in a tray (E6); the catalogue's
// debug builds log each one.
internal fun orphanNests(items: List<SettingItem>): List<SettingItem> {
    val orphans = ArrayList<SettingItem>()
    for ((index, item) in items.withIndex()) {
        if (item.nestLevel == 0) continue
        val over = items.subList(0, index).lastOrNull { it.nestLevel < item.nestLevel }
        // A kind's row on the Theme page heads its surfaces' tray too.
        val folds = over is SettingItem.Toggle || over is SettingItem.Row || over is SettingItem.StyleTarget
        if (over == null || !folds || over.nestLevel != item.nestLevel - 1) orphans.add(item)
    }
    return orphans
}
