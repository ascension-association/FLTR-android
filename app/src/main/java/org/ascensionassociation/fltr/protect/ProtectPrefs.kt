package org.ascensionassociation.fltr.protect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.edit

/** Whether roaming protection should be on, so it comes back after a restart or an update. */
class ProtectPrefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("protect", Context.MODE_PRIVATE)

    var on: Boolean
        get() = prefs.getBoolean(KEY_ON, false)
        set(v) = prefs.edit { putBoolean(KEY_ON, v) }

    companion object {
        private const val KEY_ON = "on"

        @Volatile private var instance: ProtectPrefs? = null

        fun get(context: Context): ProtectPrefs =
            instance ?: synchronized(this) { instance ?: ProtectPrefs(context.applicationContext).also { instance = it } }
    }
}

/**
 * Starts protection again after the phone restarts or the app updates (an
 * update stops the VPN), if it was on. Android's always-on VPN, when set,
 * starts it by itself too.
 */
class ProtectRestart : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Unit
            else -> return
        }
        if (ProtectPrefs.get(context).on && VpnService.prepare(context) == null) {
            runCatching { ProtectService.start(context) }
        }
    }
}
