package com.supernova.launcher.ui.settings

import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.supernova.launcher.R
import com.supernova.launcher.ui.LauncherViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Nebula: putting settings back to their defaults (E2). A row's long press
// offers its own default in a menu at the row; a page's More menu resets
// every row on it. Either way a bar offers Undo, which writes the rows back
// to the prefs from just before.
class SettingsResets(
    private val activity: AppCompatActivity,
    private val viewModel: LauncherViewModel,
    // Shows a one-line menu at the view, and what a pick does.
    private val menu: (View, List<CharSequence>, (Int) -> Unit) -> Unit,
    // Where the Undo bar shows.
    private val host: () -> View
) {
    val defaults by lazy { RowReset.defaults(activity) }

    fun offerRow(row: SettingItem, view: View) {
        val label = RowReset.label(activity, row, defaults) ?: return
        val name = rowName(row)
        menu(view, listOf(activity.getString(R.string.reset_row, label))) {
            reset(listOf(row), activity.getString(R.string.reset_row_done, name))
        }
    }

    fun offerPage(section: SettingsSection, anchor: View) {
        menu(anchor, listOf(activity.getString(R.string.reset_page))) {
            val rows = RowReset.pending(section.items, viewModel.state.value.prefs, defaults)
            if (rows.isEmpty()) {
                Toast.makeText(activity, R.string.reset_page_nothing, Toast.LENGTH_SHORT).show()
            } else {
                reset(rows, activity.getString(R.string.reset_page_done))
            }
        }
    }

    private fun reset(rows: List<SettingItem>, done: String) {
        val before = viewModel.state.value.prefs
        activity.lifecycleScope.launch {
            if (write(rows, defaults) == 0) return@launch
            Snackbar.make(host(), done, Snackbar.LENGTH_LONG)
                .setAction(R.string.undo) { activity.lifecycleScope.launch { write(rows, before) } }
                .show()
        }
    }

    private suspend fun write(rows: List<SettingItem>, target: com.supernova.launcher.data.LauncherPrefs): Int =
        RowReset.run(rows, target, { viewModel.state.value.prefs }, viewModel.state.map { it.prefs })

    private fun rowName(row: SettingItem): CharSequence = when {
        row is SettingItem.Toggle && row.titleText != null -> row.titleText
        row is SettingItem.Row && row.titleText != null -> row.titleText
        row.title != 0 -> activity.getString(row.title)
        else -> ""
    }
}
