package org.ascensionassociation.fltr

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.Pairing
import org.ascensionassociation.fltr.ui.FltrApp
import org.ascensionassociation.fltr.ui.FltrViewModel
import org.ascensionassociation.fltr.ui.lock.AppLock
import org.ascensionassociation.fltr.ui.lock.LockScreen
import org.ascensionassociation.fltr.ui.theme.FltrTheme

// A FragmentActivity, which the fingerprint prompt needs.
class MainActivity : FragmentActivity() {

    private val vm: FltrViewModel by viewModels { FltrViewModel.Factory }
    private val lock by lazy { AppLock.get(this) }

    private var locked by mutableStateOf(false)
    private var lockError by mutableStateOf<String?>(null)
    /** Bumped each time the app locks, to ask for the fingerprint once per lock. */
    private var lockCount by mutableStateOf(0)
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After rotation, stay as we were; on a fresh start, lock if it's on.
        locked = savedInstanceState?.getBoolean(KEY_LOCKED) ?: lock.enabled
        if (locked) lockCount++
        // Only on a fresh start: after rotation the link was already handled.
        if (savedInstanceState == null) {
            handlePairingLink(intent)
            handleOpenActivity(intent)
        }
        setContent {
            FltrTheme {
                if (locked && lock.enabled) {
                    LaunchedEffect(lockCount) { unlock() }
                    LockScreen(lockError, onUnlock = ::unlock)
                } else {
                    FltrApp(vm)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Hide FLTR's screens from the recent apps list while it's locked.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!lock.enabled)
        if (lock.enabled && !locked && stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt >= AppLock.GRACE_MILLIS) {
            locked = true
            lockError = null
            lockCount++
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_LOCKED, locked)
    }

    private fun unlock() {
        if (!lock.available(this)) {
            // The phone's screen lock was removed: there's nothing to unlock with.
            lock.turn(false)
            locked = false
            return
        }
        lock.authenticate(this, "Unlock FLTR") { error ->
            if (error == null) {
                locked = false
                lockError = null
            } else {
                lockError = error
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handlePairingLink(intent)
        handleOpenActivity(intent)
    }

    /** A block notification opens the Activity tab. */
    private fun handleOpenActivity(intent: Intent?) {
        if (intent?.getBooleanExtra(ProtectionAlerts.EXTRA_OPEN_ACTIVITY, false) == true) vm.showActivity()
    }

    /** fltr://pair?… from the system camera or another app. */
    private fun handlePairingLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme.equals(Pairing.SCHEME, ignoreCase = true)) {
            vm.pairFromLink(data.toString())
        }
    }

    private companion object {
        const val KEY_LOCKED = "locked"
    }
}
