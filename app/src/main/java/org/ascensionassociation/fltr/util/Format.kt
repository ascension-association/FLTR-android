package org.ascensionassociation.fltr.util

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "0m", "<1m", "45m", "2h", "1h 30m". */
/** A long span, such as how long the appliance has been on: "2 days 3h" past a day, else as [formatDuration]. */
fun formatUptime(seconds: Long): String {
    val days = seconds / 86_400
    if (days == 0L) return formatDuration(seconds)
    val h = (seconds % 86_400) / 3_600
    val d = if (days == 1L) "1 day" else "$days days"
    return if (h == 0L) d else "$d ${h}h"
}

fun formatDuration(seconds: Long): String {
    if (seconds <= 0) return "0m"
    if (seconds < 60) return "<1m"
    val minutes = seconds / 60
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "${m}m"
        m == 0L -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

/** "just now", "5 min ago", "3 h ago", "yesterday", or a short date. */
fun formatRelative(then: Instant, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val ago = Duration.between(then, now)
    return when {
        ago.seconds < 60 -> "just now"
        ago.toMinutes() < 60 -> "${ago.toMinutes()} min ago"
        ago.toHours() < 12 -> "${ago.toHours()} h ago"
        else -> {
            val day = then.atZone(zone).toLocalDate()
            val today = now.atZone(zone).toLocalDate()
            when (day) {
                today -> formatClock(then, zone)
                today.minusDays(1) -> "yesterday"
                else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
            }
        }
    }
}

fun formatClock(t: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    t.atZone(zone).toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** "Today", "Yesterday", or a full date, with the year only if it's another one. */
fun formatDay(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> day.format(
        if (day.year == today.year) DateTimeFormatter.ofPattern("EEEE, MMMM d") else DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL),
    )
}

/** "alice" -> "Alice". FLTR user names are ASCII identifiers. */
/** A user's name as shown: capitalized, with '_' as spaces (shared devices' names: "Living_room_TV"). */
fun displayName(name: String): String = name.replace('_', ' ').replaceFirstChar { it.titlecase() }

/**
 * A user name FLTR accepts for a shared device called [label]: spaces as
 * '_', other characters it doesn't take dropped, at most 32. "" if nothing
 * is left.
 */
fun sharedUserName(label: String): String =
    label.trim().replace(Regex("\\s+"), "_").replace(Regex("[^A-Za-z0-9_.-]"), "").take(32).trim('_')

/** FLTR accepts user names of letters, digits, '_', '.' and '-'. */
private val USER_NAME = Regex("[A-Za-z0-9_.-]{1,32}")

fun isValidUserName(name: String): Boolean = USER_NAME.matches(name)

/** "192.168.1.23/32" -> "192.168.1.23"; ranges keep their prefix. */
fun displayDeviceValue(type: String, value: String): String =
    if (type == "ip") value.removeSuffix("/32").removeSuffix("/128") else value

/** True for an IP rule that covers a range rather than one device. */
fun isIpRange(type: String, value: String): Boolean =
    type == "ip" && value.contains('/') && !value.endsWith("/32") && !value.endsWith("/128")

/** "22:00" (an appliance time of day, HH:MM) as "10:00 PM"; unparseable text is returned as is. */
fun formatClockText(hhmm: String): String = runCatching {
    java.time.LocalTime.parse(hhmm).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))
}.getOrDefault(hhmm)

/** When a stay ends: "midnight", a time today ("9:00 PM"), or a day and time ("Sat 9:00 PM"). */
fun formatUntil(t: Instant, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val at = t.atZone(zone)
    val today = now.atZone(zone).toLocalDate()
    return when {
        at.toLocalTime() == java.time.LocalTime.MIDNIGHT && at.toLocalDate() == today.plusDays(1) -> "midnight"
        at.toLocalDate() == today -> formatClock(t, zone)
        else -> at.format(java.time.format.DateTimeFormatter.ofPattern("EEE h:mm a"))
    }
}
