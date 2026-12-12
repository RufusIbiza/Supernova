package com.supernova.launcher.ui

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import com.supernova.launcher.runLogged

// Nebula: the flashlight, for the Flashlight action. Android tells whoever
// listens whether the torch is on (another app or the quick settings tile may
// have turned it on), so the first toggle waits for that answer before it
// flips it; no permission is needed for either.
object Torch {

    private val main = Handler(Looper.getMainLooper())
    private var cameraId: String? = null
    private var on: Boolean? = null
    private var waiting = false
    private var manager: CameraManager? = null

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id != cameraId) return
            on = enabled
            if (waiting) flip()
        }
    }

    // False when the phone has no flash to turn on.
    fun toggle(context: Context): Boolean {
        val id = cameraId ?: findFlash(context)?.also { cameraId = it }
        if (id != null) {
            if (on == null) {
                // The callback answers at once with the torch as it is; if
                // it doesn't, the torch is taken as off.
                waiting = true
                main.postDelayed({ if (waiting) flip() }, ANSWER_MS)
            } else {
                flip()
            }
        }
        return id != null
    }

    // The first camera with a flash, now watched for its torch.
    private fun findFlash(context: Context): String? {
        val cameras = context.applicationContext.getSystemService(CameraManager::class.java) ?: return null
        manager = cameras
        val id = runCatching {
            cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
        if (id != null) cameras.registerTorchCallback(callback, main)
        return id
    }

    private fun flip() {
        waiting = false
        val id = cameraId ?: return
        val next = on != true
        runLogged("toggle the flashlight") { manager?.setTorchMode(id, next) }
        on = next
    }

    private const val ANSWER_MS = 300L
}
