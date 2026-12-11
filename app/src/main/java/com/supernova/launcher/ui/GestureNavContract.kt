package com.supernova.launcher.ui

import android.content.ComponentName
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.UserHandle
import android.util.Log
import android.view.SurfaceControl
import androidx.core.os.BundleCompat

// Android 11+ gesture-navigation return-to-icon contract (gesture_nav_contract_v1).
// When the user swipes up from an app to go home, SystemUI passes the closing app's
// ComponentName, UserHandle, and a reply Messenger in the HOME intent. Replying with
// the matching home/dock icon's on-screen RectF, a valid SurfaceControl, and a finish
// callback lets the system (including Samsung One UI's HoneySpace) animate the app
// window shrinking straight back into its icon.
class GestureNavContract private constructor(
    val componentName: ComponentName,
    val user: UserHandle,
    private val remoteCallback: Message
) {

    fun sendEndPosition(bounds: RectF) {
        val result = Bundle().apply {
            putParcelable(EXTRA_ICON_POSITION, bounds)
        }
        var surface: SurfaceControl? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val w = bounds.width().toInt().coerceAtLeast(1)
            val h = bounds.height().toInt().coerceAtLeast(1)
            surface = runCatching {
                SurfaceControl.Builder()
                    .setName("GestureNavIcon")
                    .setBufferSize(w, h)
                    .setFormat(PixelFormat.TRANSLUCENT)
                    .build()
            }.getOrNull()
            if (surface != null) {
                result.putParcelable(EXTRA_ICON_SURFACE, surface)
                val sc = surface
                val handler = Handler(Looper.getMainLooper()) {
                    runCatching { sc.release() }
                    true
                }
                val finishMsg = Message.obtain().apply { replyTo = Messenger(handler) }
                result.putParcelable(EXTRA_ON_FINISH_CALLBACK, finishMsg)
                // Safety net in case SystemUI never invokes the finish callback.
                handler.postDelayed({ runCatching { sc.release() } }, RELEASE_TIMEOUT_MS)
            }
        }
        val reply = Message.obtain().apply {
            copyFrom(remoteCallback)
            data = result
        }
        runCatching {
            remoteCallback.replyTo?.send(reply)
            Log.d(
                TAG,
                "Sent icon bounds $bounds (surface=${surface != null}) for ${componentName.flattenToShortString()}"
            )
        }.onFailure { err ->
            runCatching { surface?.release() }
            Log.w(TAG, "Failed to send gesture nav contract reply", err)
        }
    }

    companion object {
        private const val TAG = "GestureNavContract"
        private const val EXTRA_GESTURE_CONTRACT = "gesture_nav_contract_v1"
        private const val EXTRA_ICON_POSITION = "gesture_nav_contract_icon_position"
        private const val EXTRA_ICON_SURFACE = "gesture_nav_contract_surface_control"
        private const val EXTRA_ON_FINISH_CALLBACK = "gesture_nav_contract_finish_callback"
        private const val EXTRA_REMOTE_CALLBACK = "android.intent.extra.REMOTE_CALLBACK"
        private const val RELEASE_TIMEOUT_MS = 2000L

        fun fromIntent(intent: Intent): GestureNavContract? {
            val extras = intent.getBundleExtra(EXTRA_GESTURE_CONTRACT) ?: return null
            intent.removeExtra(EXTRA_GESTURE_CONTRACT)
            val component = BundleCompat.getParcelable(extras, Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)
                ?: return null
            val user = BundleCompat.getParcelable(extras, Intent.EXTRA_USER, UserHandle::class.java)
                ?: return null
            val callback = BundleCompat.getParcelable(extras, EXTRA_REMOTE_CALLBACK, Message::class.java)
                ?: return null
            if (callback.replyTo == null) return null
            return GestureNavContract(component, user, callback)
        }
    }
}
