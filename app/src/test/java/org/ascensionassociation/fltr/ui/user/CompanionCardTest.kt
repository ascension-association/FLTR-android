package org.ascensionassociation.fltr.ui.user

import java.time.Instant
import org.ascensionassociation.fltr.data.LinkedPhone
import org.ascensionassociation.fltr.data.SeenDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionCardTest {
    private val now = Instant.parse("2026-12-24T12:00:00Z")
    private val phone = LinkedPhone("c1", "bob", "TCL", lastSeen = "2026-12-24T11:50:00Z", protected = true)

    @Test
    fun saysWhetherThePhoneIsProtected() {
        assertTrue(companionStatus(phone, now).startsWith("Protected · Checked in "))
        assertTrue(companionStatus(phone.copy(protected = false), now).startsWith("Not locked · "))
        assertTrue(companionStatus(phone.copy(protected = null), now).startsWith("Checked in "))
        assertTrue(companionStatus(phone.copy(releasing = true), now).startsWith("Being released"))
    }

    @Test
    fun anOfflinePhoneIsNotCalledProtected() {
        val status = companionStatus(phone.copy(lastSeen = "2026-12-24T11:00:00Z"), now)
        assertTrue(status, status.startsWith("Offline, last check-in "))
        assertFalse(status, "Protected" in status)
    }

    @Test
    fun saysWhenALinkedPhoneCannotBeLocked() {
        val released = phone.copy(protected = false, canLock = false)
        assertTrue(cannotLock(released, now))
        assertTrue(companionStatus(released, now).startsWith("Not protected · "))
        assertFalse(cannotLock(released.copy(canLock = true), now))
        // An older appliance or Roam Companion doesn't say.
        assertFalse(cannotLock(released.copy(canLock = null), now))
        assertTrue(companionStatus(released.copy(canLock = null), now).startsWith("Not locked · "))
        // Being released, or offline: what it last said no longer matters.
        assertFalse(cannotLock(released.copy(releasing = true), now))
        assertFalse(cannotLock(released.copy(lastSeen = "2026-12-24T11:00:00Z"), now))
    }

    @Test
    fun noticesThePhoneThatUsedTheCode() {
        val added = phone.copy(id = "c2", name = "S21")
        assertEquals(null, newlyLinked(setOf("c1"), listOf(phone)))
        assertEquals(added, newlyLinked(setOf("c1"), listOf(phone, added)))
        // One released meanwhile isn't a new one.
        assertEquals(null, newlyLinked(setOf("c1", "c2"), listOf(added)))
    }

    @Test
    fun asksForANameOnlyWhenItsNeeded() {
        val mac = "56:50:a3:0a:1b:f8"
        val linked = phone.copy(mac = mac)
        val device = SeenDevice(ip = "192.168.1.32", mac = mac.uppercase(), name = "Bob's phone", user = "bob")
        assertFalse(needsName(linked, listOf(device)))
        assertTrue(needsName(linked, listOf(device.copy(name = null))))
        assertTrue(needsName(linked, listOf(device.copy(user = null))))
        assertTrue(needsName(linked, listOf(SeenDevice(ip = "192.168.1.9"))))
        // Nothing to go by: an older appliance, or the devices aren't loaded.
        assertFalse(needsName(phone, listOf(device.copy(name = null))))
        assertFalse(needsName(linked, emptyList()))
        assertFalse(needsName(linked.copy(releasing = true), listOf(device.copy(name = null))))
    }

    @Test
    fun namesAPhoneThatGaveNone() {
        assertEquals("TCL", phone.title)
        assertEquals("A phone", phone.copy(name = "").title)
    }
}
