package org.ascensionassociation.fltr.ui.user

import java.time.Instant
import org.ascensionassociation.fltr.data.LinkedPhone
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
    fun noticesThePhoneThatUsedTheCode() {
        val added = phone.copy(id = "c2", name = "S21")
        assertEquals(null, newlyLinked(setOf("c1"), listOf(phone)))
        assertEquals(added, newlyLinked(setOf("c1"), listOf(phone, added)))
        // One released meanwhile isn't a new one.
        assertEquals(null, newlyLinked(setOf("c1", "c2"), listOf(added)))
    }

    @Test
    fun namesAPhoneThatGaveNone() {
        assertEquals("TCL", phone.title)
        assertEquals("A phone", phone.copy(name = "").title)
    }
}
