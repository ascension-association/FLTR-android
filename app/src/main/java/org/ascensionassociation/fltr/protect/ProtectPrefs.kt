package org.ascensionassociation.fltr.protect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import androidx.core.content.edit
import java.io.File

/**
 * Whether the phone was unlocked since it started. Until then only
 * device-protected storage can be read, and the pairing can't.
 */
fun Context.unlockedSinceStart(): Boolean = getSystemService(UserManager::class.java)?.isUserUnlocked != false

/**
 * Whether roaming protection should be on, so it comes back after a restart
 * or an update. In device-protected storage, to know before the first unlock.
 */
class ProtectPrefs private constructor(context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext().run {
        // Before 0.6.4 it was in the app's usual storage.
        if (context.unlockedSinceStart()) moveSharedPreferencesFrom(context, NAME)
        getSharedPreferences(NAME, Context.MODE_PRIVATE)
    }

    var on: Boolean
        get() = prefs.getBoolean(KEY_ON, false)
        set(v) = prefs.edit { putBoolean(KEY_ON, v) }

    companion object {
        private const val NAME = "protect"
        private const val KEY_ON = "on"

        @Volatile private var instance: ProtectPrefs? = null

        fun get(context: Context): ProtectPrefs =
            instance ?: synchronized(this) { instance ?: ProtectPrefs(context.applicationContext).also { instance = it } }
    }
}

/** Where the filter keeps its lists: device-protected storage, to filter before the first unlock. */
fun protectDir(context: Context): File {
    val dir = context.createDeviceProtectedStorageContext().filesDir.resolve("protect")
    if (context.unlockedSinceStart()) {
        // Before 0.6.4 they were in the app's usual storage. A failed copy only means downloading them again.
        val old = context.filesDir.resolve("protect")
        if (old.exists()) {
            runCatching { old.copyRecursively(dir, overwrite = true) }
            old.deleteRecursively()
        }
    }
    return dir
}

/**
 * Starts protection again after the phone restarts or the app updates (an
 * update stops the VPN), if it was on. Android says it restarted twice:
 * while the phone still waits for its first unlock, and some time after it.
 * Android's always-on VPN, when set, starts it by itself too.
 */
class ProtectRestart : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                ProtectService.resume(context)
        }
    }
}
