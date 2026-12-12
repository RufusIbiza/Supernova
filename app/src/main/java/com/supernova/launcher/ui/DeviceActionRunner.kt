package com.supernova.launcher.ui

import android.app.Activity
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.view.KeyEvent
import android.widget.Toast
import androidx.annotation.StringRes
import com.supernova.launcher.R
import com.supernova.launcher.SupernovaAccessibilityService
import com.supernova.launcher.gesture.DeviceActions
import com.supernova.launcher.gesture.GestureAction

// Runs each of DeviceActions and supplies its label. ActionRunner and
// EnumLabels delegate these actions here; their tiles are in ActionIcons.
object DeviceActionRunner {

    // True when the action was handled (as ActionRunner.run).
    fun run(activity: Activity, action: GestureAction): Boolean {
        val handled = action in DeviceActions.actions
        when (action) {
            GestureAction.FLASHLIGHT ->
                if (!Torch.toggle(activity)) toast(activity, R.string.action_flashlight_unavailable)
            GestureAction.SCREENSHOT ->
                if (!SupernovaAccessibilityService.takeScreenshot()) PermissionPrompts.explainAccessibility(activity)
            GestureAction.POWER_MENU ->
                if (!SupernovaAccessibilityService.showPowerDialog()) PermissionPrompts.explainAccessibility(activity)
            GestureAction.OPEN_CAMERA -> start(activity, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            GestureAction.SHOW_ALARMS -> start(activity, Intent(AlarmClock.ACTION_SHOW_ALARMS))
            GestureAction.MEDIA_PLAY_PAUSE -> mediaKey(activity, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            GestureAction.MEDIA_NEXT -> mediaKey(activity, KeyEvent.KEYCODE_MEDIA_NEXT)
            GestureAction.MEDIA_PREVIOUS -> mediaKey(activity, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            GestureAction.LOCKED_APPS -> (activity as? com.supernova.launcher.LauncherActivity)?.openLockedApps(null)
            GestureAction.VOLUME_PANEL -> activity.getSystemService(AudioManager::class.java)
                ?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
            else -> Unit
        }
        return handled
    }

    @StringRes
    fun label(action: GestureAction): Int = when (action) {
        GestureAction.FLASHLIGHT -> R.string.action_flashlight
        GestureAction.SCREENSHOT -> R.string.action_screenshot
        GestureAction.POWER_MENU -> R.string.action_power_menu
        GestureAction.OPEN_CAMERA -> R.string.action_open_camera
        GestureAction.SHOW_ALARMS -> R.string.action_show_alarms
        GestureAction.MEDIA_PLAY_PAUSE -> R.string.action_media_play_pause
        GestureAction.MEDIA_NEXT -> R.string.action_media_next
        GestureAction.MEDIA_PREVIOUS -> R.string.action_media_previous
        GestureAction.VOLUME_PANEL -> R.string.action_volume_panel
        GestureAction.LOCKED_APPS -> R.string.action_locked_apps
        else -> R.string.action_none
    }

    private fun start(activity: Activity, intent: Intent) {
        val started = runCatching { activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!started) toast(activity, R.string.action_app_unavailable)
    }

    // A press and release of a media key, to whatever is playing (or last
    // played).
    private fun mediaKey(activity: Activity, code: Int) {
        val audio = activity.getSystemService(AudioManager::class.java) ?: return
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
    }

    private fun toast(activity: Activity, @StringRes text: Int) =
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
}
