package org.ascensionassociation.fltr.data

/**
 * Days of the week for screen time and bedtime (FLTR 0.4.10 and later), as
 * the appliance names them. A bedtime's day is the night it starts, so
 * Friday's bedtime runs into Saturday morning.
 */
val DAY_KEYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

/** How a parent sets a weekly schedule: the same every day, weekends apart, or day by day. */
enum class ScheduleMode { EVERY_DAY, WEEKENDS, EACH_DAY }

/** A group of days edited together, and what the app calls it. */
data class DayGroup(val days: List<String>, val label: String)

private val DAY_NAMES = mapOf(
    "mon" to "Monday", "tue" to "Tuesday", "wed" to "Wednesday", "thu" to "Thursday",
    "fri" to "Friday", "sat" to "Saturday", "sun" to "Sunday",
)

/** "Monday" for "mon"; "Mon" short. */
fun dayName(key: String, short: Boolean = false): String =
    DAY_NAMES[key]?.let { if (short) it.take(3) else it } ?: key

/**
 * The groups of days edited together in [mode]. For [nights] (bedtime),
 * the weekend is Friday and Saturday night and school nights are Sunday to
 * Thursday; for screen time, it's Saturday and Sunday.
 */
fun dayGroups(mode: ScheduleMode, nights: Boolean): List<DayGroup> = when (mode) {
    ScheduleMode.EVERY_DAY -> listOf(DayGroup(DAY_KEYS, if (nights) "Every night" else "Every day"))
    ScheduleMode.WEEKENDS ->
        if (nights) listOf(
            DayGroup(listOf("sun", "mon", "tue", "wed", "thu"), "School nights"),
            DayGroup(listOf("fri", "sat"), "Fri and Sat nights"),
        ) else listOf(
            DayGroup(listOf("mon", "tue", "wed", "thu", "fri"), "Weekdays"),
            DayGroup(listOf("sat", "sun"), "Weekend"),
        )
    ScheduleMode.EACH_DAY -> DAY_KEYS.map { DayGroup(listOf(it), dayName(it, short = true)) }
}

/** The simplest mode that fits [week] (a value for every day). */
fun <T> modeOf(week: Map<String, T>, nights: Boolean): ScheduleMode = when {
    DAY_KEYS.map { week[it] }.distinct().size <= 1 -> ScheduleMode.EVERY_DAY
    dayGroups(ScheduleMode.WEEKENDS, nights).all { g -> g.days.map { week[it] }.distinct().size == 1 } -> ScheduleMode.WEEKENDS
    else -> ScheduleMode.EACH_DAY
}

/**
 * Splits [week] into the value most days have (ties: the earliest day's in
 * the week) and the days that differ from it.
 */
fun <T> baseAndOverrides(week: Map<String, T>): Pair<T, Map<String, T>> {
    val values = DAY_KEYS.map { week.getValue(it) }
    val counts = values.groupingBy { it }.eachCount()
    val base = values.maxBy { counts.getValue(it) } // maxBy keeps the first of equals
    return base to DAY_KEYS.filter { week.getValue(it) != base }.associateWith { week.getValue(it) }
}

/** [user]'s allowance each day: their own days, or every day the same. */
fun allowanceWeek(user: FltrUser): Map<String, Long> =
    DAY_KEYS.associateWith { user.allowanceDays?.get(it) ?: user.allowanceSeconds }

/** One night's bedtime, or null for none. */
fun bedtimeWeek(bt: Bedtime): Map<String, Bedtime?> = DAY_KEYS.associateWith { day ->
    val own = bt.days?.get(day)
    when {
        own == null -> Bedtime(bt.from, bt.to)
        own.off -> null
        else -> Bedtime(own.from.orEmpty(), own.to.orEmpty())
    }
}

/**
 * The bedtime to send for [week]: the most common night's times, and the
 * nights that differ, or null when no night has one.
 */
fun bedtimeOf(week: Map<String, Bedtime?>): Bedtime? {
    val nights = week.filterValues { it != null }
    if (nights.isEmpty()) return null
    // Most common among nights that have a bedtime, so a night off is the exception.
    val counts = DAY_KEYS.mapNotNull { week[it] }.groupingBy { it }.eachCount()
    val base = DAY_KEYS.mapNotNull { week[it] }.maxBy { counts.getValue(it) }
    val days = DAY_KEYS.filter { week[it] != base }.associateWith { day ->
        week[day]?.let { BedtimeDay(from = it.from, to = it.to) } ?: BedtimeDay(off = true)
    }
    return Bedtime(base.from, base.to, days.ifEmpty { null })
}
