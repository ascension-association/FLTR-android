package org.ascensionassociation.fltr.alerts

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.time.Instant

/**
 * Which notifications the parent wants, and how far the block and new device
 * notifications have got. Each kind is on until the parent turns them off on the Settings tab.
 */
class AlertPrefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("alerts", Context.MODE_PRIVATE)

    /** Notify about settings changes, going online at bedtime and adult sites. */
    var blocks by mutableStateOf(prefs.getBoolean(KEY_BLOCKS, true))
        private set

    /** Notify about someone online late at night. */
    var protection by mutableStateOf(prefs.getBoolean(KEY_PROTECTION, true))
        private set

    fun turnBlocks(on: Boolean) {
        blocks = on
        prefs.edit { putBoolean(KEY_BLOCKS, on) }
        // Turning it back on starts from now, not with everything missed meanwhile.
        if (on) prefs.edit { remove(KEY_BLOCKS_SINCE) }
    }

    /** Notify when a device joins the home network for the first time. */
    var devices by mutableStateOf(prefs.getBoolean(KEY_DEVICES, true))
        private set

    fun turnDevices(on: Boolean) {
        devices = on
        prefs.edit { putBoolean(KEY_DEVICES, on) }
        // Turning it back on starts from the devices there now, not every one that came meanwhile.
        if (on) knownDevices = null
    }

    /**
     * The devices already notified or there before (see [deviceKey]); null
     * until the first check, which takes the list as it is without a notification.
     */
    var knownDevices: Set<String>?
        get() = prefs.getString(KEY_KNOWN_DEVICES, null)?.split('\n')?.filter { it.isNotEmpty() }?.toSet()
        set(value) = prefs.edit {
            if (value == null) remove(KEY_KNOWN_DEVICES) else putString(KEY_KNOWN_DEVICES, value.joinToString("\n"))
        }

    fun turnProtection(on: Boolean) {
        protection = on
        prefs.edit { putBoolean(KEY_PROTECTION, on) }
    }

    /** Alerts after this are unread: the parent hasn't opened the full list since. Null until the first look. */
    var alertsSeenAt by mutableStateOf(
        prefs.getString(KEY_ALERTS_SEEN, null)?.let { runCatching { Instant.parse(it) }.getOrNull() }
    )
        private set

    /** The full list of alerts was viewed with its newest at [newest]: nothing before it is unread. */
    fun markAlertsSeen(newest: Instant) {
        val seen = alertsSeenAt
        if (seen == null || newest.isAfter(seen)) {
            alertsSeenAt = newest
            prefs.edit { putString(KEY_ALERTS_SEEN, newest.toString()) }
        }
    }

    /** A new pairing: everything the appliance had so far counts as read. */
    fun startAlertsNow() {
        val now = Instant.now()
        alertsSeenAt = now
        prefs.edit { putString(KEY_ALERTS_SEEN, now.toString()) }
        knownDevices = null // another appliance's devices, or a reset one's: none of them is news
    }

    /** Nothing older than this shows on the Family tab's alerts: the parent cleared what was there. */
    var homeClearedBefore by mutableStateOf(
        prefs.getString(KEY_HOME_CLEARED_BEFORE, null)?.let { runCatching { Instant.parse(it) }.getOrNull() }
    )
        private set

    /** Alerts the parent swiped off the Family tab, by stable key, oldest first. */
    var homeCleared by mutableStateOf(prefs.getString(KEY_HOME_CLEARED, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty())
        private set

    /**
     * The parent swiped [key] off the Family tab while it showed alerts back
     * to [oldestShown]: older ones don't move up in its place.
     */
    fun clearFromHome(key: String, oldestShown: Instant?) {
        val floor = listOfNotNull(homeClearedBefore, oldestShown).maxOrNull()
        // Only the last few matter: older ones are below the floor by now.
        val keys = (homeCleared - key + key).takeLast(MAX_CLEARED)
        homeClearedBefore = floor
        homeCleared = keys
        prefs.edit {
            if (floor != null) putString(KEY_HOME_CLEARED_BEFORE, floor.toString())
            putString(KEY_HOME_CLEARED, keys.joinToString("\n"))
        }
    }

    /** Blocks after this were neither notified nor seen; null until the first check. */
    var blocksSince: Instant?
        get() = prefs.getString(KEY_BLOCKS_SINCE, null)?.let { runCatching { Instant.parse(it) }.getOrNull() }
        set(value) = prefs.edit { if (value == null) remove(KEY_BLOCKS_SINCE) else putString(KEY_BLOCKS_SINCE, value.toString()) }

    /**
     * The last time each block was notified, as "key\ttime" (key by
     * [org.ascensionassociation.fltr.ui.activity.sameBlock]), so the same try
     * isn't notified twice: a device's lookups over IPv4 and IPv6, or a
     * retry, are separate blocks.
     */
    var notifiedBlocks: Set<String>
        get() = prefs.getStringSet(KEY_NOTIFIED_BLOCKS, null)?.toSet() ?: emptySet()
        set(value) = prefs.edit { putStringSet(KEY_NOTIFIED_BLOCKS, value) }

    /** The parent saw blocks up to [time] in the app: no notification for them later. */
    fun markBlocksSeen(time: Instant) {
        val since = blocksSince
        if (since != null && time.isAfter(since)) blocksSince = time
    }

    companion object {
        private const val KEY_BLOCKS = "blocks"
        private const val KEY_PROTECTION = "protection"
        private const val KEY_DEVICES = "devices"
        private const val KEY_KNOWN_DEVICES = "known_devices"
        private const val KEY_BLOCKS_SINCE = "blocks_since"
        private const val KEY_NOTIFIED_BLOCKS = "notified_blocks"
        private const val KEY_ALERTS_SEEN = "alerts_seen"
        private const val KEY_HOME_CLEARED_BEFORE = "home_cleared_before"
        private const val KEY_HOME_CLEARED = "home_cleared"
        private const val MAX_CLEARED = 20

        @Volatile private var instance: AlertPrefs? = null

        fun get(context: Context): AlertPrefs =
            instance ?: synchronized(this) { instance ?: AlertPrefs(context.applicationContext).also { instance = it } }
    }
}
