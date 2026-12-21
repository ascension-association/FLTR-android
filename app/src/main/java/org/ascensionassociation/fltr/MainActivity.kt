package org.ascensionassociation.fltr

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.SystemBarStyle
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
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.FltrApi
import org.ascensionassociation.fltr.data.Pairing
import org.ascensionassociation.fltr.ui.FltrApp
import org.ascensionassociation.fltr.ui.FltrViewModel
import org.ascensionassociation.fltr.ui.lock.AppLock
import org.ascensionassociation.fltr.ui.lock.LockScreen
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.ui.theme.isDarkTheme

// A FragmentActivity, which the fingerprint prompt needs.
class MainActivity : FragmentActivity() {

    private val vm: FltrViewModel by viewModels { FltrViewModel.Factory }
    private val lock by lazy { AppLock.get(this) }

    private var locked by mutableStateOf(false)
    private var lockError by mutableStateOf<String?>(null)
    /** The phone has a fingerprint, face, PIN, pattern or password to unlock with. */
    private var canUnlock by mutableStateOf(true)
    /** Bumped each time the app locks, to ask for the fingerprint once per lock. */
    private var lockCount by mutableStateOf(0)
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After rotation, stay as we were; on a fresh start, always locked.
        locked = savedInstanceState?.getBoolean(KEY_LOCKED) ?: true
        if (locked) lockCount++
        // Only on a fresh start: after rotation the link was already handled.
        if (savedInstanceState == null) {
            handlePairingLink(intent)
            handleOpenActivity(intent)
        }
        setContent {
            val dark = isDarkTheme()
            // Status and navigation bar icons to match the app's theme, not just the phone's.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            FltrTheme(darkTheme = dark) {
                if (locked) {
                    LaunchedEffect(lockCount) { unlock() }
                    LockScreen(lockError, canUnlock = canUnlock, onUnlock = ::unlock, onSetUpLock = ::openSecuritySettings)
                } else {
                    FltrApp(vm)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Hide FLTR's screens from the recent apps list.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        canUnlock = lock.available(this)
        if (!locked && stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt >= AppLock.GRACE_MILLIS) {
            locked = true
            lockError = null
            lockCount++
        } else if (locked && canUnlock && lockError == NO_LOCK) {
            // Back from setting up a screen lock: ask right away.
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
        canUnlock = lock.available(this)
        if (!canUnlock) {
            // No screen lock on this phone: FLTR stays locked until it gets one.
            lockError = NO_LOCK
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

    /**
     * A one-block notification opens its details; one for several blocks, the
     * Activity tab; a new device one, Devices; a late-night one, the person's page.
     */
    private fun handleOpenActivity(intent: Intent?) {
        if (intent?.getBooleanExtra(ProtectionAlerts.EXTRA_OPEN_ACTIVITY, false) == true) {
            vm.showActivity(
                person = intent.getStringExtra(ProtectionAlerts.EXTRA_ACTIVITY_PERSON),
                kind = intent.getStringExtra(ProtectionAlerts.EXTRA_ACTIVITY_KIND),
            )
        }
        intent?.getStringExtra(ProtectionAlerts.EXTRA_OPEN_BLOCK)?.let { json ->
            runCatching { FltrApi.JSON.decodeFromString(BlockEntry.serializer(), json) }.getOrNull()?.let(vm::showBlock)
        }
        if (intent?.getBooleanExtra(ProtectionAlerts.EXTRA_OPEN_DEVICES, false) == true) vm.showDevices()
        intent?.getStringExtra(ProtectionAlerts.EXTRA_OPEN_USER)?.let(vm::showUser)
        if (intent?.action == ACTION_PROTECT) vm.openProtect()
    }

    /** fltr://pair?… from the system camera or another app. */
    private fun handlePairingLink(intent: Intent?) {
        // Reopened from recents (or after the system ended the app), the task brings back the link that
        // first opened it: that one was handled then.
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val data = intent.data ?: return
        if (data.scheme.equals(Pairing.SCHEME, ignoreCase = true)) {
            vm.pairFromLink(data.toString())
        }
    }

    /** Opens the phone's settings to set a screen lock. */
    private fun openSecuritySettings() {
        runCatching { startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)) }
    }

    companion object {
        /** Opens Roaming protection: Android's VPN settings link here. */
        const val ACTION_PROTECT = "org.ascensionassociation.fltr.PROTECT"
        private const val KEY_LOCKED = "locked"
        /** lockError while the phone has no screen lock (not shown as an error). */
        private const val NO_LOCK = "no-lock"
    }
}
