package org.ascensionassociation.fltr.ui.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockTest {
    private val lock = AppLock.forTest()

    @Test
    fun lockedUntilUnlocked() {
        // As when Android ended the app and opens it again.
        assertFalse(lock.stillUnlocked(now = 1))
        lock.unlocked()
        assertTrue(lock.stillUnlocked(now = 2))
        lock.lock()
        assertFalse(lock.stillUnlocked(now = 3))
    }

    @Test
    fun locksAfterTheGraceTimeInTheBackground() {
        lock.unlocked()
        lock.left(now = 1_000)
        assertTrue(lock.stillUnlocked(now = 1_000 + AppLock.GRACE_MILLIS - 1))
        // The next time away starts from zero.
        assertTrue(lock.stillUnlocked(now = 500_000))
        lock.left(now = 600_000)
        assertFalse(lock.stillUnlocked(now = 600_000 + AppLock.GRACE_MILLIS))
        assertFalse(lock.stillUnlocked(now = 600_001 + AppLock.GRACE_MILLIS))
    }
}
