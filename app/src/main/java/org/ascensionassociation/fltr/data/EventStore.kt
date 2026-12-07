package org.ascensionassociation.fltr.data

import android.content.Context
import androidx.core.content.edit

/**
 * Remembers which of FLTR's protection events (GET /status `events`) the
 * parent has been told about: [notifiedId] by a notification or on screen,
 * [seenId] dismissed in the app. Event IDs keep increasing on the appliance.
 */
class EventStore(context: Context) {
    private val prefs = context.getSharedPreferences("fltr_events", Context.MODE_PRIVATE)

    val notifiedId: Long get() = prefs.getLong(KEY_NOTIFIED, UNSET)
    val seenId: Long get() = prefs.getLong(KEY_SEEN, UNSET)

    /**
     * Events newer than [seenId], newest first. The first time (after
     * pairing), everything the appliance already had counts as seen: old news
     * isn't worth an alert.
     */
    fun unseen(events: List<ProtectionEvent>): List<ProtectionEvent> {
        val newest = events.maxOfOrNull { it.id } ?: 0L
        if (seenId == UNSET) {
            prefs.edit { putLong(KEY_SEEN, newest); putLong(KEY_NOTIFIED, newest) }
            return emptyList()
        }
        return events.filter { it.id > seenId }
    }

    /** Events not yet notified about, oldest first, and marks them notified. */
    fun takeUnnotified(events: List<ProtectionEvent>): List<ProtectionEvent> {
        val newest = events.maxOfOrNull { it.id } ?: return emptyList()
        val since = notifiedId
        if (since == UNSET) {
            prefs.edit { putLong(KEY_NOTIFIED, newest); putLong(KEY_SEEN, newest) }
            return emptyList()
        }
        if (newest > since) prefs.edit { putLong(KEY_NOTIFIED, newest) }
        return events.filter { it.id > since }.sortedBy { it.id }
    }

    fun markSeen(id: Long) = prefs.edit {
        putLong(KEY_SEEN, maxOf(id, seenId))
        putLong(KEY_NOTIFIED, maxOf(id, notifiedId))
    }

    fun clear() = prefs.edit { clear() }

    private companion object {
        const val UNSET = -1L
        const val KEY_NOTIFIED = "notified_id"
        const val KEY_SEEN = "seen_id"
    }
}
