package org.ascensionassociation.fltr.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BlockEntryTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun showsIPv4WhenKnown() {
        val e = json.decodeFromString<BlockEntry>(
            """{"time":"2026-12-07T12:00:00Z","client":"fd00::31","client_v4":"192.168.1.31","reason":"blocklist"}""",
        )
        assertEquals("192.168.1.31", e.clientAddress)
        assertEquals("fd00::31", e.client)
    }

    @Test
    fun fallsBackToClient() {
        assertEquals("fd00::32", BlockEntry(time = "t", client = "fd00::32").clientAddress)
        assertEquals("192.168.1.30", BlockEntry(time = "t", client = "192.168.1.30", clientV4 = "").clientAddress)
    }
}
