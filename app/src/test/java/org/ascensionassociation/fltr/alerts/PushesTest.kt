package org.ascensionassociation.fltr.alerts

import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class PushesTest {
    private fun block(reason: String, category: String? = null, routine: Boolean = false) =
        BlockEntry(time = "2026-12-07T23:00:00Z", reason = reason, category = category, routine = routine)

    @Test
    fun onlySettingsBedtimeAndAdultSitesNotify() {
        assertEquals(true, ProtectionAlerts.pushes(block(BlockEntry.REASON_CHANGE)))
        assertEquals(true, ProtectionAlerts.pushes(block(BlockEntry.REASON_BEDTIME)))
        assertEquals(true, ProtectionAlerts.pushes(block(BlockEntry.REASON_BLOCKLIST, "Adult content")))
        assertEquals(false, ProtectionAlerts.pushes(block(BlockEntry.REASON_BLOCKLIST, "Gambling")))
        assertEquals(false, ProtectionAlerts.pushes(block(BlockEntry.REASON_BLOCKLIST, "Adult content", routine = true)))
        assertEquals(false, ProtectionAlerts.pushes(block(BlockEntry.REASON_ALLOWED, "Adult content")))
        assertEquals(false, ProtectionAlerts.pushes(block(BlockEntry.REASON_RULE)))
        assertEquals(false, ProtectionAlerts.pushes(block(BlockEntry.REASON_ALLOWANCE)))
        assertEquals(false, ProtectionAlerts.pushes(block(BlockEntry.REASON_PAUSED)))
    }

    @Test
    fun onlyLateNightAndBypassEventsNotify() {
        fun event(kind: String) = ProtectionEvent(id = kind.hashCode().toLong(), kind = kind)
        assertEquals(true, ProtectionAlerts.pushes(event(ProtectionEvent.KIND_NIGHT)))
        assertEquals(true, ProtectionAlerts.pushes(event(ProtectionEvent.KIND_BYPASS)))
        assertEquals(true, event(ProtectionEvent.KIND_BYPASS).grows)
        for (k in listOf(ProtectionEvent.KIND_OFFLINE, ProtectionEvent.KIND_WAITING, ProtectionEvent.KIND_REQUEST, ProtectionEvent.KIND_STEER_CONFLICT)) {
            assertEquals(false, ProtectionAlerts.pushes(event(k)))
        }
    }
}
