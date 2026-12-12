package com.supernova.launcher.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.widget.Toast
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref

// Nebula: locked apps (pref lockedApps), a section of their own apart from
// the hidden ones. They stay out of the drawer, search, folders and the
// pickers like hidden apps, and only show in the Locked apps card
// (LockedAppsCard) once the phone's own lock (a fingerprint, face, PIN,
// pattern or password) is passed. An unlock holds for a short while, so the
// card's app opens without a second prompt, and ends when the home screen
// goes away (relock).
object AppLock {

    private const val GRACE_MS = 60_000L
    private var unlockedAt = 0L

    // The same keys as hidden apps: "userSerial/package/class".
    fun isLocked(prefs: LauncherPrefs, key: String): Boolean = key in prefs.lockedApps

    fun unlocked(): Boolean = unlockedAt != 0L && SystemClock.elapsedRealtime() - unlockedAt < GRACE_MS

    fun relock() {
        unlockedAt = 0L
    }

    // Locks or unlocks some apps in one write.
    fun setLocked(viewModel: LauncherViewModel, keys: Set<String>, locked: Boolean) {
        val now = viewModel.state.value.prefs.lockedApps
        viewModel.set(Pref.lockedApps, if (locked) now + keys else now - keys)
    }

    // Before a locked app opens from anywhere but the card (an icon left on
    // the home screen, a gesture set before it was locked): true when it
    // took over, asking for the unlock and opening it after.
    fun guard(activity: Activity, viewModel: LauncherViewModel, key: String, open: () -> Unit): Boolean {
        if (!isLocked(viewModel.state.value.prefs, key) || unlocked()) return false
        authenticate(activity, open)
        return true
    }

    // The phone's lock, then onSuccess. A phone with no screen lock has
    // nothing to lock with: it says so and opens nothing.
    fun authenticate(activity: Activity, onSuccess: () -> Unit) {
        if (unlocked()) {
            onSuccess()
            return
        }
        val keyguard = activity.getSystemService(KeyguardManager::class.java)
        if (keyguard?.isDeviceSecure != true) {
            Toast.makeText(activity, R.string.locked_apps_no_screen_lock, Toast.LENGTH_LONG).show()
            return
        }
        val passed = {
            unlockedAt = SystemClock.elapsedRealtime()
            onSuccess()
        }
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> prompt(activity, passed) {
                setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> prompt(activity, passed) {
                @Suppress("DEPRECATION")
                setDeviceCredentialAllowed(true)
            }
            // Android 9's prompt can't fall back to the PIN: the system's
            // own confirm screen instead, which offers both on most phones.
            else -> ConfirmCredentialActivity.confirm(activity, passed)
        }
    }

    private fun prompt(activity: Activity, passed: () -> Unit, allow: BiometricPrompt.Builder.() -> Unit) {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(activity.getString(R.string.locked_apps))
            .setSubtitle(activity.getString(R.string.locked_apps_prompt))
            .apply(allow)
            .build()
        prompt.authenticate(
            CancellationSignal(), activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = passed()
            }
        )
    }
}

// Nebula: the system's confirm-your-PIN screen, for AppLock on Android 9. No
// window of its own; the waiting callback runs when it is passed.
class ConfirmCredentialActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val keyguard = getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val ask = keyguard?.createConfirmDeviceCredentialIntent(
            getString(R.string.locked_apps), getString(R.string.locked_apps_prompt)
        )
        if (ask == null) {
            finishWith(passed = false)
        } else {
            @Suppress("DEPRECATION")
            startActivityForResult(ask, REQUEST)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST) finishWith(resultCode == RESULT_OK)
    }

    private fun finishWith(passed: Boolean) {
        val then = waiting
        waiting = null
        finish()
        if (passed) then?.invoke()
    }

    companion object {
        private const val REQUEST = 1
        private var waiting: (() -> Unit)? = null

        fun confirm(activity: Activity, passed: () -> Unit) {
            waiting = passed
            activity.startActivity(Intent(activity, ConfirmCredentialActivity::class.java))
        }
    }
}
