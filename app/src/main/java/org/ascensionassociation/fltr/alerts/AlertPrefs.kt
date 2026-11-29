package org.ascensionassociation.fltr.alerts

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.time.Instant

/**
 * Which notifications the parent wants, and how far the block notifications
 * have got. Both kinds are on until the parent turns them off on the Settings tab.
 */
class AlertPrefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("alerts", Context.MODE_PRIVATE)

    /** Notify about new blocks and settings changes. */
    var blocks by mutableStateOf(prefs.getBoolean(KEY_BLOCKS, true))
        private set

    /** Notify about protection changes and requests. */
    var protection by mutableStateOf(prefs.getBoolean(KEY_PROTECTION, true))
        private set

    fun turnBlocks(on: Boolean) {
        blocks = on
        prefs.edit { putBoolean(KEY_BLOCKS, on) }
        // Turning it back on starts from now, not with everything missed meanwhile.
        if (on) prefs.edit { remove(KEY_BLOCKS_SINCE) }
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

    /** A new pairing: everything the box had so far counts as read. */
    fun startAlertsNow() {
        val now = Instant.now()
        alertsSeenAt = now
        prefs.edit { putString(KEY_ALERTS_SEEN, now.toString()) }
    }

    /** Blocks after this were neither notified nor seen; null until the first check. */
    var blocksSince: Instant?
        get() = prefs.getString(KEY_BLOCKS_SINCE, null)?.let { runCatching { Instant.parse(it) }.getOrNull() }
        set(value) = prefs.edit { if (value == null) remove(KEY_BLOCKS_SINCE) else putString(KEY_BLOCKS_SINCE, value.toString()) }

    /** The parent saw blocks up to [time] in the app: no notification for them later. */
    fun markBlocksSeen(time: Instant) {
        val since = blocksSince
        if (since != null && time.isAfter(since)) blocksSince = time
    }

    companion object {
        private const val KEY_BLOCKS = "blocks"
        private const val KEY_PROTECTION = "protection"
        private const val KEY_BLOCKS_SINCE = "blocks_since"
        private const val KEY_ALERTS_SEEN = "alerts_seen"

        @Volatile private var instance: AlertPrefs? = null

        fun get(context: Context): AlertPrefs =
            instance ?: synchronized(this) { instance ?: AlertPrefs(context.applicationContext).also { instance = it } }
    }
}
