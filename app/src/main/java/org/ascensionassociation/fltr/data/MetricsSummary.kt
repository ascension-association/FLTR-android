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

/**
 * Stands in for a person's name in [PersonUsage.user] for smart home
 * devices: it can't be one (names have no control characters).
 */
const val SMART_HOME = "\u0000smart home"

/** One person's (or the smart home or unassigned devices') internet use over a [MetricsPeriod]. */
data class PersonUsage(
    /** The person's name, [SMART_HOME], or null for other devices that aren't anyone's. */
    val user: String?,
    /** Bytes per bucket of the period, in order. */
    val bytes: List<Long>,
    /** Time per kind of app, most first. */
    val time: List<CategoryTime>,
    /** Sites looked up, and how many times, most first (FLTR 0.3.11 and later). */
    val lookups: List<Pair<String, Long>> = emptyList(),
) {
    val totalBytes: Long get() = bytes.sum()
}

/**
 * Time spent on one kind of app, and its apps, most first. For websites, the
 * sites FLTR named (FLTR 0.3.10 and later) stand in for "a website" among
 * the apps, with what's left as [OTHER_WEBSITES].
 */
data class CategoryTime(val category: String, val seconds: Long, val apps: List<Pair<String, Long>>)

/** Among a [CategoryTime]'s apps: website time FLTR didn't name a site for. */
const val OTHER_WEBSITES = "Other websites"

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
val PLAIN_WEB = setOf("TLS", "QUIC", "HTTP", "HTTP_Proxy")

/**
 * Sums [hours] (GET /history) into each person's use over [period]: bytes per
 * bucket, from their devices' entries, and time per kind of app, from their
 * own entries ([categoryOf] maps an app to its nDPI category). Smart home
 * devices ([smartHome], by history device key, "mac ...") come after the
 * people as one, with user [SMART_HOME], and other devices that aren't
 * anyone's last as one, with user null. People with no use are left out;
 * the rest are ordered by bytes, most first.
 */
fun summarizeUsage(
    hours: List<HistoryHour>,
    period: MetricsPeriod,
    categoryOf: (String) -> String?,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    smartHome: Set<String> = emptySet(),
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
    val sites = mutableMapOf<String?, MutableMap<String, Long>>()
    val lookups = mutableMapOf<String?, MutableMap<String, Long>>()
    for (h in hours) {
        if (h.type != "hour") continue
        val t = parseTime(h.time) ?: continue
        val i = bucketOf(t) ?: continue
        val who = h.user?.takeIf { it.isNotEmpty() } ?: SMART_HOME.takeIf { h.device in smartHome }
        if (h.bytes > 0 && h.device != null) {
            bytes.getOrPut(who) { LongArray(buckets.size) }[i] += h.bytes
        }
        for ((app, s) in h.appSeconds) {
            if (s > 0) apps.getOrPut(who) { mutableMapOf() }.merge(app, s, Long::plus)
        }
        for ((site, s) in h.siteSeconds) {
            if (s > 0) sites.getOrPut(who) { mutableMapOf() }.merge(site, s, Long::plus)
        }
        // "other" sums an hour's rest: not a site.
        for (l in h.topLookups) {
            if (l.count > 0 && l.domain != "other") lookups.getOrPut(who) { mutableMapOf() }.merge(l.domain, l.count, Long::plus)
        }
    }
    val people = (bytes.keys + apps.keys + lookups.keys).toSet()
    return people.map { who ->
        PersonUsage(
            who, bytes[who]?.toList() ?: List(buckets.size) { 0L },
            timeByCategory(apps[who].orEmpty(), categoryOf, sites[who].orEmpty()),
            lookups[who].orEmpty().toList().sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first }),
        )
    }.filter { it.totalBytes > 0 || it.time.isNotEmpty() || it.lookups.isNotEmpty() }
        .sortedWith(compareBy<PersonUsage> { if (it.user == null) 2 else if (it.user == SMART_HOME) 1 else 0 }.thenByDescending { it.totalBytes })
}

/**
 * Groups app seconds by kind, leaving out background traffic; most first.
 * [siteSeconds] break plain website time down by site (see [CategoryTime]).
 */
fun timeByCategory(
    appSeconds: Map<String, Long>,
    categoryOf: (String) -> String?,
    siteSeconds: Map<String, Long> = emptyMap(),
): List<CategoryTime> {
    val byCat = mutableMapOf<String, MutableList<Pair<String, Long>>>()
    for ((app, s) in appSeconds) {
        val cat = if (app in PLAIN_WEB) "Web" else categoryOf(app) ?: continue
        if (cat in BACKGROUND_CATEGORIES) continue
        byCat.getOrPut(cat) { mutableListOf() } += app to s
    }
    // Two apps of a kind in use at once (on two devices, say) both count.
    return byCat.map { (cat, list) ->
        CategoryTime(cat, list.sumOf { it.second }, namedSites(list, siteSeconds).sortedByDescending { it.second })
    }.sortedByDescending { it.seconds }
}

/**
 * Puts [siteSeconds] in place of the plain website apps in [list], and what
 * they don't account for as [OTHER_WEBSITES]. Sites in use at once each
 * count, so they can add up to more than the websites' time: then nothing
 * is left over.
 */
private fun namedSites(list: List<Pair<String, Long>>, siteSeconds: Map<String, Long>): List<Pair<String, Long>> {
    val (web, rest) = list.partition { it.first in PLAIN_WEB }
    if (web.isEmpty() || siteSeconds.isEmpty()) return list
    val left = web.sumOf { it.second } - siteSeconds.values.sum()
    return rest + siteSeconds.toList() + listOfNotNull(left.takeIf { it > 0 }?.let { OTHER_WEBSITES to it })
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
