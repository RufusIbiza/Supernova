package com.supernova.launcher.ui.settings

import android.content.Context
import com.supernova.launcher.R
import com.supernova.launcher.data.DeviceProfile
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.DesktopSearchBarConfig
import com.supernova.launcher.ui.SearchBarConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// Nebula: how one settings row goes back to a value. differs says whether
// the row reads differently in two snapshots; apply writes the row's value
// as it reads in the given snapshot. With the defaults as that snapshot it
// resets the row; with the prefs from before a reset it undoes one.
class RowReset(
    val differs: (LauncherPrefs, LauncherPrefs) -> Boolean,
    val apply: (LauncherPrefs) -> Unit
) {
    companion object {
        // What a fresh install on this screen starts with, as Backup's
        // Reset to default writes it (LauncherViewModel.resetToDefaults).
        fun defaults(context: Context): LauncherPrefs =
            DeviceProfile.forDevice(context.applicationContext).applyTo(LauncherPrefs()).copy(
                searchBarConfig = SearchBarConfig(desktop = DesktopSearchBarConfig.FRESH).encode()
            )

        // The rows of a page that read differently from target, in page
        // order. A row no setting can bring back (visibleIf) is left alone.
        fun pending(rows: List<SettingItem>, now: LauncherPrefs, target: LauncherPrefs): List<SettingItem> =
            rows.filter { row -> row.visibleIf(now) && row.reset?.differs?.invoke(now, target) == true }

        // The row's value in snapshot, as the row would show it: its menu's
        // "Reset to default: 5".
        fun label(context: Context, row: SettingItem, snapshot: LauncherPrefs): CharSequence? = when (row) {
            is SettingItem.Toggle -> context.getString(if (row.get(snapshot)) R.string.mode_on else R.string.mode_off)
            is SettingItem.Slider -> row.display(row.get(snapshot))
            is SettingItem.Row -> row.subtitle(snapshot)
            else -> null
        }

        // Writes the rows back to target one at a time, each after the
        // last one's write has come back. Many rows edit one stored value
        // (a search bar's JSON) from the prefs as they are, so two writes
        // in a row would each start from the same old value and the second
        // would undo the first.
        suspend fun run(
            rows: List<SettingItem>,
            target: LauncherPrefs,
            prefs: () -> LauncherPrefs,
            updates: Flow<LauncherPrefs>
        ): Int {
            var changed = 0
            for (row in rows) {
                val now = prefs()
                if (pending(listOf(row), now, target).isEmpty()) continue
                row.reset?.apply?.invoke(target)
                changed++
                withTimeoutOrNull(WRITE_WAIT_MS) { updates.first { it != now } }
            }
            return changed
        }

        private const val WRITE_WAIT_MS = 1500L
    }
}
