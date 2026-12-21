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
    fun onlyLateNightAndImpostorEventsNotify() {
        fun event(kind: String) = ProtectionEvent(id = kind.hashCode().toLong(), kind = kind)
        assertEquals(true, ProtectionAlerts.pushes(event(ProtectionEvent.KIND_NIGHT)))
        assertEquals(true, ProtectionAlerts.pushes(event(ProtectionEvent.KIND_IMPOSTOR)))
        assertEquals(true, ProtectionAlerts.pushes(event(ProtectionEvent.KIND_MANY_ADDRESSES)))
        assertEquals(true, event(ProtectionEvent.KIND_MANY_ADDRESSES).grows)
        assertEquals(true, ProtectionAlerts.pushes(event(ProtectionEvent.KIND_RISKY_CONNECTION)))
        assertEquals(true, event(ProtectionEvent.KIND_RISKY_CONNECTION).grows)
        assertEquals(true, event(ProtectionEvent.KIND_RISKY_CONNECTION).warning)
        assertEquals(true, ProtectionAlerts.pushes(event(ProtectionEvent.KIND_LARGE_UPLOAD)))
        assertEquals(true, event(ProtectionEvent.KIND_LARGE_UPLOAD).grows)
        assertEquals(true, event(ProtectionEvent.KIND_LARGE_UPLOAD).warning)
        assertEquals(true, event(ProtectionEvent.KIND_BYPASS).grows)
        assertEquals(false, event(ProtectionEvent.KIND_BYPASS).warning)
        for (k in listOf(ProtectionEvent.KIND_BYPASS, ProtectionEvent.KIND_OFFLINE, ProtectionEvent.KIND_WAITING, ProtectionEvent.KIND_REQUEST, ProtectionEvent.KIND_STEER_CONFLICT)) {
            assertEquals(false, ProtectionAlerts.pushes(event(k)))
        }
    }

    @Test
    fun olderBypassMessagesReadCalmly() {
        val old = ProtectionEvent(
            id = 1, kind = ProtectionEvent.KIND_BYPASS,
            message = "Jill, on Pixel 8, looked up VPN or proxy services (a.example, b.example, c.example): " +
                "an app may be trying to get around FLTR. FLTR blocked them.",
        )
        assertEquals(
            "Jill, on Pixel 8, looked up VPN or proxy services (a.example, b.example, c.example). " +
                "FLTR blocked them, as it does for everyone. Phones and apps often do this on their own, " +
                "such as a built-in privacy feature, so it's usually nothing to worry about.",
            old.text,
        )
        val smart = old.copy(
            message = "Doorbell, a smart home device, looked up VPN or proxy services (a.example). That's unusual for it: " +
                "someone may be posing as it, or it may have been tampered with. FLTR blocked them.",
        )
        assertEquals(
            "Doorbell, a smart home device, looked up VPN or proxy services (a.example). FLTR blocked them. " +
                "Smart home devices don't usually do that, so you may want to check its settings.",
            smart.text,
        )
        val night = ProtectionEvent(id = 2, kind = ProtectionEvent.KIND_NIGHT, message = "trying to get around FLTR")
        assertEquals(night.message, night.text)
        assertEquals("VPN or proxy blocked", ProtectionAlerts.title(old))
    }

    @Test
    fun aTryNotifiesOnceAndATryLaterAgain() {
        val zone = java.time.ZoneOffset.UTC
        val t0 = java.time.Instant.parse("2026-12-16T20:00:00Z")
        fun adult(at: java.time.Instant, client: String = "192.168.1.20", v4: String? = null) = BlockEntry(
            time = at.toString(), reason = BlockEntry.REASON_BLOCKLIST, category = "Adult content",
            host = "exampleadultsite.com", client = client, clientV4 = v4, user = "jill",
        )
        // One try: looked up over IPv4 and over IPv6.
        val (first, keys) = ProtectionAlerts.newBlocks(
            listOf(adult(t0), adult(t0.plusSeconds(1), "fd00::20", v4 = "192.168.1.20")), emptySet(), zone, t0,
        )
        assertEquals(1, first.size)
        // The browser retrying a few minutes on: the same try.
        val (retry, keys2) = ProtectionAlerts.newBlocks(listOf(adult(t0.plusSeconds(300))), keys, zone, t0)
        assertEquals(0, retry.size)
        // Tried again half an hour later: notified again.
        val (again, keys3) = ProtectionAlerts.newBlocks(listOf(adult(t0.plusSeconds(1800))), keys2, zone, t0)
        assertEquals(1, again.size)
        // Another device is news; what's over a day old is forgotten.
        val (other, kept) = ProtectionAlerts.newBlocks(listOf(adult(t0, "192.168.1.30")), keys3 + "old\t2026-12-01T00:00:00Z", zone, t0)
        assertEquals(1, other.size)
        assertEquals(false, kept.any { it.startsWith("old") })
    }

    @Test
    fun anEveningOfBedtimeTriesIsOneNotification() {
        val zone = java.time.ZoneOffset.UTC
        val t0 = java.time.Instant.parse("2026-12-16T23:00:00Z")
        fun bedtime(at: java.time.Instant, mac: String, user: String = "jill") = BlockEntry(
            time = at.toString(), reason = BlockEntry.REASON_BEDTIME, mac = mac, user = user,
            host = "youtube.com", sites = listOf("youtube.com", "googlevideo.com", "ytimg.com"),
        )
        // Tries 15 minutes apart, on a phone and a tablet: one notification.
        val (first, keys) = ProtectionAlerts.newBlocks(
            listOf(
                bedtime(t0, "aa:bb:cc:dd:ee:01"),
                bedtime(t0.plusSeconds(900), "aa:bb:cc:dd:ee:01"),
                bedtime(t0.plusSeconds(1200), "aa:bb:cc:dd:ee:02"),
            ),
            emptySet(), zone, t0,
        )
        assertEquals(1, first.size)
        // Someone else at bedtime is news.
        val (other, keys2) = ProtectionAlerts.newBlocks(listOf(bedtime(t0.plusSeconds(1300), "aa:bb:cc:dd:ee:03", "jack")), keys, zone, t0)
        assertEquals(1, other.size)
        // Trying again over an hour later, the same night (past midnight): notified again.
        val (later, _) = ProtectionAlerts.newBlocks(listOf(bedtime(t0.plusSeconds(5400), "aa:bb:cc:dd:ee:01")), keys2, zone, t0)
        assertEquals(1, later.size)
    }

    @Test
    fun manyAddressesParsesAndNamesTheDevice() {
        val e = org.ascensionassociation.fltr.data.FltrApi.JSON.decodeFromString(
            ProtectionEvent.serializer(),
            """{"id": 7, "kind": "many_addresses", "message": "m", "device": "mac aa:bb:cc:dd:ee:20", "mac": "aa:bb:cc:dd:ee:20",
               "devices": ["Living room plug"], "minutes": 2, "addresses": 80, "ports": [23], "held": true}""",
        )
        assertEquals("aa:bb:cc:dd:ee:20", e.mac)
        assertEquals(80, e.addresses)
        assertEquals(listOf(23), e.ports)
        assertEquals("Living room plug is kept to its usual sites", ProtectionAlerts.title(e))
        assertEquals("Living room plug tried to reach many addresses", ProtectionAlerts.title(e.copy(held = false)))
    }

    @Test
    fun riskyConnectionParsesAndNamesTheRisk() {
        val e = org.ascensionassociation.fltr.data.FltrApi.JSON.decodeFromString(
            ProtectionEvent.serializer(),
            """{"id": 8, "kind": "risky_connection", "message": "m", "device": "mac aa:bb:cc:dd:ee:20", "mac": "aa:bb:cc:dd:ee:20",
               "devices": ["Front door camera"], "risks": ["clear_text_password"], "sites": ["cam.example"]}""",
        )
        assertEquals(listOf("cam.example"), e.sites)
        assertEquals("Front door camera sent a password unencrypted", ProtectionAlerts.title(e))
        assertEquals("Front door camera reached a machine-made name", ProtectionAlerts.title(e.copy(risks = listOf(ProtectionEvent.RISK_MADE_UP_NAME))))
        assertEquals("Front door camera made an unusual connection", ProtectionAlerts.title(e.copy(risks = listOf("something_new"))))
        val m = org.ascensionassociation.fltr.data.FltrApi.JSON.decodeFromString(
            ProtectionEvent.serializer(),
            """{"id": 9, "kind": "risky_connection", "message": "m", "devices": ["Front door camera"], "risks": ["known_malware"], "software": ["Havoc"], "sites": ["c2.example"]}""",
        )
        assertEquals(listOf("Havoc"), m.software)
        assertEquals("Front door camera matched known unwanted software", ProtectionAlerts.title(m))
        val body = org.ascensionassociation.fltr.data.FltrApi.JSON.encodeToString(
            org.ascensionassociation.fltr.data.ExpectedBody.serializer(),
            org.ascensionassociation.fltr.data.ExpectedBody(ProtectionEvent.KIND_MANY_ADDRESSES),
        )
        assertEquals("""{"kind":"many_addresses"}""", body)
    }

    @Test
    fun unknownKindIsANewKindOfAlert() {
        val e = ProtectionEvent(id = 9, kind = "something_new", message = "FLTR noticed something new.")
        assertEquals(false, e.known)
        assertEquals("New kind of alert", ProtectionAlerts.title(e))
        assertEquals(false, ProtectionAlerts.pushes(e))
        // Protection's own states are known, with their usual title.
        val steering = ProtectionEvent(id = 10, kind = ProtectionEvent.KIND_STEERING)
        assertEquals(true, steering.known)
        assertEquals("FLTR's protection changed", ProtectionAlerts.title(steering))
    }
}
