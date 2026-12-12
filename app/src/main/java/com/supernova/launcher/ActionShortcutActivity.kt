package com.supernova.launcher

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.gesture.ExternalActions
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.ui.ActionIcons
import com.supernova.launcher.ui.settings.EnumLabels
import com.supernova.launcher.ui.theme.ThemeEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

// "Supernova actions" in another app's shortcut picker (a gesture app,
// Tasker, a launcher's Shortcuts list), as Nova's Actions are: pick a
// launcher action and that app gets a shortcut that runs it on the home
// screen (ExternalActions).
class ActionShortcutActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action != Intent.ACTION_CREATE_SHORTCUT) {
            finish()
            return
        }
        // The dialog's colours resolve through the accent overlay; without
        // it MaterialAlertDialogBuilder finds no theme colours (as in
        // PinRequestActivity).
        ThemeEngine.applyAccent(this, runBlocking { appGraph.preferences.flow.first() }.accentColor)
        val choices = ExternalActions.offered
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_shortcuts_label)
            .setItems(choices.map { getString(EnumLabels.of(it)) }.toTypedArray()) { _, which ->
                setResult(RESULT_OK, shortcutResult(choices[which]))
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }

    // Both forms in one: the pinned-shortcut request a launcher on Android 8+
    // takes, and the legacy name, icon and intent extras gesture apps and
    // Tasker read (ShortcutManagerCompat adds those to the same intent).
    private fun shortcutResult(action: GestureAction): Intent {
        val target = Intent(ExternalActions.intentAction(action)).setClass(this, LauncherActivity::class.java)
        val shortcut = ShortcutInfoCompat.Builder(this, "action-${action.name}")
            .setShortLabel(getString(EnumLabels.of(action)))
            .setIcon(IconCompat.createWithResource(this, ActionIcons.of(action)))
            .setIntent(target)
            .build()
        return ShortcutManagerCompat.createShortcutResultIntent(this, shortcut)
    }
}
