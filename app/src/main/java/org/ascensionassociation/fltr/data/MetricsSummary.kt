package org.ascensionassociation.fltr.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The time range the Metrics tab shows. */
enum class MetricsPeriod(val label: String) {
    Today("Today"),
    Week("Last 7 days"),
    ;

    /** When the period starts, in [zone]. */
    fun start(now: Instant, zone: ZoneId): Instant {
        val today = now.atZone(zone).toLocalDate()
        val first = if (this == Today) today else today.minusDays(6)
        return first.atStartOfDay(zone).toInstant()
    }

    /**
     * The period's bars: the hours of today, or the last 7 days. Each is a
     * start time and a short label.
     */
    fun buckets(now: Instant, zone: ZoneId): List<Pair<Instant, String>> {
        val start = start(now, zone)
        return if (this == Today) {
            (0 until 24).map { h ->
                start.plus(h.toLong(), ChronoUnit.HOURS) to (if (h % 6 == 0) hourLabel(h) else "")
            }
        } else {
            val first = start.atZone(zone).toLocalDate()
            (0 until 7).map { d ->
                val day = first.plusDays(d.toLong())
                day.atStartOfDay(zone).toInstant() to day.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault())
            }
        }
    }

    private fun hourLabel(h: Int) = when (h) {
        0 -> "12a"
        12 -> "12p"
        in 1..11 -> "${h}a"
        else -> "${h - 12}p"
    }
}

/** One person's (or the unassigned devices') internet use over a [MetricsPeriod]. */
data class PersonUsage(
    /** The person's name, or null for devices that aren't anyone's. */
    val user: String?,
    /** Bytes per bucket of the period, in order. */
    val bytes: List<Long>,
    /** Time per kind of app, most first. */
    val time: List<CategoryTime>,
) {
    val totalBytes: Long get() = bytes.sum()
}

/** Time spent on one kind of app, and its apps, most first. */
data class CategoryTime(val category: String, val seconds: Long, val apps: List<Pair<String, Long>>)

/**
 * nDPI categories that are devices' background traffic (updates, push,
 * DNS, ads, cloud sync) rather than someone doing something: left out of
 * time per kind of app.
 */
private val BACKGROUND_CATEGORIES = setOf(
    "Network", "System_OS", "Unspecified", "Advertisement", "Cybersecurity", "RPC", "Database",
    "IoT_Scada", "Cloud", "Mining", "Remote_access", "DataTransfer", "Collaborative", "Email",
    "Unknown",
)

/** Apps that are just "a website" to nDPI: grouped as such, whatever their category. */
private val PLAIN_WEB = setOf("TLS", "QUIC", "HTTP", "HTTP_Proxy")

/**
 * Sums [hours] (GET /history) into each person's use over [period]: bytes per
 * bucket, from their devices' entries, and time per kind of app, from their
 * own entries ([categoryOf] maps an app to its nDPI category). Devices that
 * aren't anyone's come last as one, with user null. People with no use are
 * left out; the rest are ordered by bytes, most first.
 */
fun summarizeUsage(
    hours: List<HistoryHour>,
    period: MetricsPeriod,
    categoryOf: (String) -> String?,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<PersonUsage> {
    val buckets = period.buckets(now, zone).map { it.first }
    val start = buckets.first()
    fun bucketOf(t: Instant): Int? {
        if (t.isBefore(start)) return null
        val i = buckets.indexOfLast { !t.isBefore(it) }
        return i.takeIf { it >= 0 }
    }
    val bytes = mutableMapOf<String?, LongArray>()
    val apps = mutableMapOf<String?, MutableMap<String, Long>>()
    for (h in hours) {
        if (h.type != "hour") continue
        val t = parseTime(h.time) ?: continue
        val i = bucketOf(t) ?: continue
        val who = h.user?.takeIf { it.isNotEmpty() }
        if (h.bytes > 0 && h.device != null) {
            bytes.getOrPut(who) { LongArray(buckets.size) }[i] += h.bytes
        }
        for ((app, s) in h.appSeconds) {
            if (s > 0) apps.getOrPut(who) { mutableMapOf() }.merge(app, s, Long::plus)
        }
    }
    val people = (bytes.keys + apps.keys).toSet()
    return people.map { who ->
        PersonUsage(who, bytes[who]?.toList() ?: List(buckets.size) { 0L }, timeByCategory(apps[who].orEmpty(), categoryOf))
    }.filter { it.totalBytes > 0 || it.time.isNotEmpty() }
        .sortedWith(compareBy<PersonUsage> { it.user == null }.thenByDescending { it.totalBytes })
}

/** Groups app seconds by kind, leaving out background traffic; most first. */
fun timeByCategory(appSeconds: Map<String, Long>, categoryOf: (String) -> String?): List<CategoryTime> {
    val byCat = mutableMapOf<String, MutableList<Pair<String, Long>>>()
    for ((app, s) in appSeconds) {
        val cat = if (app in PLAIN_WEB) "Web" else categoryOf(app) ?: continue
        if (cat in BACKGROUND_CATEGORIES) continue
        byCat.getOrPut(cat) { mutableListOf() } += app to s
    }
    // Two apps of a kind in use at once (on two devices, say) both count.
    return byCat.map { (cat, list) ->
        CategoryTime(cat, list.sumOf { it.second }, list.sortedByDescending { it.second })
    }.sortedByDescending { it.seconds }
}

/** An app's nDPI category, from GET /protocols' categories. */
fun categoryIndex(list: ProtocolList?): (String) -> String? {
    val index = list?.categories.orEmpty()
        .flatMap { c -> c.protocols.map { it.lowercase() to c.name } }
        .toMap()
    return { app -> index[app.lowercase()] }
}

/** "1.2 GB", "350 MB", "12 KB". */
fun formatBytes(n: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = n.toDouble()
    var u = 0
    while (v >= 1000 && u < units.lastIndex) {
        v /= 1000
        u++
    }
    return if (u == 0 || v >= 100) "${v.toLong()} ${units[u]}" else "%.1f %s".format(v, units[u])
}

/** "1.4M", "950K", "320". */
fun formatCount(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 10_000 -> "${n / 1000}K"
    n >= 1000 -> "%.1fK".format(n / 1000.0)
    else -> n.toString()
}
