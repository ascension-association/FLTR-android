package org.ascensionassociation.fltr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceIdentityTest {
    private fun dev(
        deviceName: String? = null, model: String? = null, hostname: String? = null,
        manufacturer: String? = null, os: String? = null, user: String? = null,
    ) = SeenDevice(ip = "192.168.1.9", deviceName = deviceName, model = model, hostname = hostname, manufacturer = manufacturer, os = os, user = user)

    @Test
    fun namesFromWhatTheDeviceSays() {
        assertEquals("Living Room TV", dev(deviceName = "Living Room TV", model = "Roku Ultra").title)
        assertEquals("Roku Ultra 4800X", dev(model = "Roku Ultra 4800X", hostname = "roku").title)
        assertEquals("Bens iPhone", dev(hostname = "Bens-iPhone.local").title)
        assertEquals("Intel computer", dev(manufacturer = "Intel Corporate", hostname = "android-1a2b3c4d5e").title)
        assertEquals("Apple device", dev(manufacturer = "Apple, Inc.").title)
        assertNull(dev().title)
        // A name given in the app wins.
        assertEquals("Ben's laptop", dev(hostname = "DESKTOP-1").copy(name = "Ben's laptop").title)
    }

    @Test
    fun kinds() {
        assertEquals(DeviceKind.Phone, dev(hostname = "Bens-iPhone").kind)
        assertEquals(DeviceKind.Tablet, dev(deviceName = "Mia's iPad").kind)
        assertEquals(DeviceKind.Tv, dev(model = "Chromecast").kind)
        assertEquals(DeviceKind.Console, dev(hostname = "XBOX").kind)
        assertEquals(DeviceKind.Computer, dev(manufacturer = "Intel Corporate").kind)
        assertEquals(DeviceKind.Computer, dev(os = "Windows").kind)
        assertEquals(DeviceKind.Speaker, dev(deviceName = "Kitchen Echo").kind)
        assertEquals(DeviceKind.Unknown, dev().kind)
    }

    @Test
    fun description() {
        assertEquals("Computer · Intel · Windows", dev(manufacturer = "Intel Corporate", os = "Windows").description)
        assertEquals("", dev().description)
    }

    @Test
    fun suggestedOwner() {
        val users = listOf(FltrUser(name = "ben"), FltrUser(name = "mia"), FltrUser(name = "al"))
        assertEquals("ben", dev(hostname = "Bens-iPhone").suggestedOwner(users)?.name)
        assertEquals("mia", dev(deviceName = "Mia’s iPad").suggestedOwner(users)?.name)
        assertEquals("ben", dev(deviceName = "ben laptop").suggestedOwner(users)?.name)
        assertNull("not a whole word", dev(hostname = "Benjamins-PC").suggestedOwner(users))
        assertNull("names under 3 letters are too easy to match", dev(hostname = "Als-iPad").suggestedOwner(users))
        assertNull("already someone's", dev(hostname = "Bens-iPhone", user = "mia").suggestedOwner(users))
        assertNull("two people", dev(deviceName = "Ben and Mia TV").suggestedOwner(users))
    }
}
