package org.ascensionassociation.fltr.data

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class MetricsSummaryTest {
    private val zone = ZoneId.of("America/Denver")
    // Monday 8 December 2026, 3 PM in Denver.
    private val now = Instant.parse("2026-12-08T22:00:00Z")
    private val categories = ProtocolList(
        categories = listOf(
            ProtocolCategory("Game", listOf("Roblox", "Minecraft")),
            ProtocolCategory("Media", listOf("YouTube")),
            ProtocolCategory("Network", listOf("DNS")),
            ProtocolCategory("Web", listOf("TLS")),
        ),
    )

    private fun hour(time: String, user: String?, device: String?, bytes: Long = 0, apps: Map<String, Long> = emptyMap()) =
        HistoryHour(type = "hour", time = time, user = user, device = device, bytes = bytes, appSeconds = apps)

    @Test
    fun sumsBytesPerDayAndTimePerKind() {
        val hours = listOf(
            // Bill's phone and laptop, Sunday and Monday (Denver time).
            hour("2026-12-07T20:00:00Z", "bill", "mac 01", bytes = 1_000),
            hour("2026-12-08T20:00:00Z", "bill", "mac 01", bytes = 2_000),
            hour("2026-12-08T21:00:00Z", "bill", "mac 02", bytes = 500),
            hour("2026-12-08T20:00:00Z", "bill", null, apps = mapOf("Roblox" to 3000, "Minecraft" to 600, "YouTube" to 30, "DNS" to 3600, "TLS" to 120)),
            // A TV nobody has, and an hour from before the week.
            hour("2026-12-08T20:00:00Z", null, "mac 09", bytes = 9_000, apps = mapOf("YouTube" to 1200)),
            hour("2026-11-20T20:00:00Z", "bill", "mac 01", bytes = 99_999),
        )
        val week = summarizeUsage(hours, MetricsPeriod.Week, categoryIndex(categories), now, zone)
        assertEquals(listOf("bill", null), week.map { it.user })
        val bill = week[0]
        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 1_000L, 2_500L), bill.bytes)
        assertEquals(listOf("Game", "Web", "Media"), bill.time.map { it.category })
        assertEquals(3_600L, bill.time[0].seconds)
        assertEquals("Roblox", bill.time[0].apps.first().first)
        assertEquals(9_000L, week[1].totalBytes)

        val today = summarizeUsage(hours, MetricsPeriod.Today, categoryIndex(categories), now, zone)
        // 20:00Z is 1 PM in Denver.
        val billToday = today.first { it.user == "bill" }
        assertEquals(2_000L, billToday.bytes[13])
        assertEquals(500L, billToday.bytes[14])
    }

    @Test
    fun namesWebsitesFltrSawWithTheRestAsOther() {
        val hours = listOf(
            HistoryHour(
                type = "hour", time = "2026-12-08T20:00:00Z", user = "bill",
                appSeconds = mapOf("TLS" to 3000, "QUIC" to 600, "Roblox" to 1200),
                siteSeconds = mapOf("wikipedia.org" to 1800, "bbc.co.uk" to 1200),
            ),
        )
        val web = summarizeUsage(hours, MetricsPeriod.Today, categoryIndex(categories), now, zone)
            .single().time.single { it.category == "Web" }
        assertEquals(3600, web.seconds)
        assertEquals(
            listOf("wikipedia.org" to 1800L, "bbc.co.uk" to 1200L, OTHER_WEBSITES to 600L),
            web.apps,
        )
        // An appliance from before FLTR 0.3.10 names no sites.
        val old = timeByCategory(mapOf("TLS" to 3000), categoryIndex(categories)).single()
        assertEquals(listOf("TLS" to 3000L), old.apps)
    }

    @Test
    fun sumsLookupsPerPersonLeavingOutOther() {
        val hours = listOf(
            HistoryHour(
                type = "hour", time = "2026-12-08T19:00:00Z", user = "bill", device = "mac 01",
                topLookups = listOf(DomainCount("roblox.com", 30), DomainCount("google.com", 12), DomainCount("other", 99)),
            ),
            HistoryHour(
                type = "hour", time = "2026-12-08T20:00:00Z", user = "bill", device = "mac 02",
                topLookups = listOf(DomainCount("google.com", 20)),
            ),
        )
        val bill = summarizeUsage(hours, MetricsPeriod.Today, categoryIndex(categories), now, zone).single()
        assertEquals(listOf("google.com" to 32L, "roblox.com" to 30L), bill.lookups)
    }

    @Test
    fun smartHomeDevicesAreTheirOwnGroup() {
        val hours = listOf(
            hour("2026-12-08T20:00:00Z", "bill", "mac 01", bytes = 1_000),
            hour("2026-12-08T20:00:00Z", null, "mac 09", bytes = 9_000), // the TV
            hour("2026-12-08T20:00:00Z", null, "mac 33", bytes = 300), // the doorbell
            hour("2026-12-08T21:00:00Z", null, "mac 34", bytes = 400), // the thermostat
        )
        val week = summarizeUsage(hours, MetricsPeriod.Week, categoryIndex(categories), now, zone, smartHome = setOf("mac 33", "mac 34"))
        assertEquals(listOf("bill", SMART_HOME, null), week.map { it.user })
        assertEquals(700L, week[1].totalBytes)
        assertEquals(9_000L, week[2].totalBytes)
    }

    @Test
    fun formats() {
        assertEquals("950 B", formatBytes(950))
        assertEquals("1.5 KB", formatBytes(1_500))
        assertEquals("350 MB", formatBytes(350_000_000))
        assertEquals("1.2 GB", formatBytes(1_200_000_000))
        assertEquals("1.4M", formatCount(1_400_000))
        assertEquals("950K", formatCount(950_000))
        assertEquals("320", formatCount(320))
    }
}
