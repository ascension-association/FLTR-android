package org.ascensionassociation.fltr.data

import org.ascensionassociation.fltr.ui.sheets.fitSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleTest {
    private fun week(weekday: Long, weekend: Long) =
        DAY_KEYS.associateWith { if (it == "sat" || it == "sun") weekend else weekday }

    @Test
    fun weekdaysAndWeekend() {
        val w = week(7200, 10800)
        assertEquals(ScheduleMode.WEEKENDS, modeOf(w, nights = false))
        assertEquals(7200L to mapOf("sat" to 10800L, "sun" to 10800L), baseAndOverrides(w))
        assertEquals(ScheduleMode.EVERY_DAY, modeOf(week(7200, 7200), nights = false))
        assertEquals(7200L to emptyMap<String, Long>(), baseAndOverrides(week(7200, 7200)))
        // Saturday and Sunday nights aren't the bedtime weekend: Friday and Saturday are.
        assertEquals(ScheduleMode.EACH_DAY, modeOf(w, nights = true))
    }

    @Test
    fun allowanceWeekFromUser() {
        val user = FltrUser("ben", allowanceSeconds = 10800, allowanceDays = week(7200, 10800))
        assertEquals(week(7200, 10800), allowanceWeek(user))
        assertEquals(DAY_KEYS.associateWith { 3600L }, allowanceWeek(FltrUser("amy", allowanceSeconds = 3600)))
    }

    @Test
    fun bedtimeNightByNight() {
        val bt = Bedtime("21:00", "06:00", mapOf("fri" to BedtimeDay("22:30", "08:00"), "sat" to BedtimeDay(off = true)))
        val w = bedtimeWeek(bt)
        assertEquals(Bedtime("21:00", "06:00"), w["mon"])
        assertEquals(Bedtime("22:30", "08:00"), w["fri"])
        assertNull(w["sat"])
        assertEquals(ScheduleMode.EACH_DAY, modeOf(w, nights = true))
        assertEquals(bt, bedtimeOf(w)) // round trip
        assertEquals(Bedtime("21:00", "06:00"), bedtimeOf(bedtimeWeek(Bedtime("21:00", "06:00"))))
        assertNull(bedtimeOf(DAY_KEYS.associateWith { null }))
        // Weekends: school nights alike, Friday and Saturday alike.
        val weekends = fitSchedule(w, ScheduleMode.WEEKENDS, nights = true)
        assertEquals(ScheduleMode.WEEKENDS, modeOf(weekends, nights = true))
        assertEquals(Bedtime("22:30", "08:00"), weekends["sat"])
        assertEquals(Bedtime("21:00", "06:00", mapOf("fri" to BedtimeDay("22:30", "08:00"), "sat" to BedtimeDay("22:30", "08:00"))), bedtimeOf(weekends))
        // Mostly nights off: the nights with a bedtime set the times sent.
        val few = DAY_KEYS.associateWith { if (it == "mon") Bedtime("20:00", "07:00") else null }
        assertEquals("20:00", bedtimeOf(few)?.from)
        assertEquals(6, bedtimeOf(few)?.days?.count { it.value.off })
    }
}
