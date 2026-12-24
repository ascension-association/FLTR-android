package org.ascensionassociation.fltr.ui.metrics

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import java.time.Instant
import java.time.ZoneId
import org.ascensionassociation.fltr.data.CategoryTime
import org.ascensionassociation.fltr.data.MetricsPeriod
import org.ascensionassociation.fltr.data.OTHER_WEBSITES
import org.ascensionassociation.fltr.data.PLAIN_WEB
import org.ascensionassociation.fltr.data.PersonUsage
import org.ascensionassociation.fltr.data.SMART_HOME
import org.ascensionassociation.fltr.data.SpeedTestState
import org.ascensionassociation.fltr.data.categoryIndex
import org.ascensionassociation.fltr.data.formatBytes
import org.ascensionassociation.fltr.data.formatCount
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.data.siteInfo
import org.ascensionassociation.fltr.data.summarizeUsage
import org.ascensionassociation.fltr.ui.MetricsState
import org.ascensionassociation.fltr.ui.appliance.categoryLabel
import org.ascensionassociation.fltr.ui.components.CardTitle
import org.ascensionassociation.fltr.ui.components.ExpandButton
import org.ascensionassociation.fltr.ui.components.Illustrated
import org.ascensionassociation.fltr.ui.components.PersonAvatar
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatDuration
import org.ascensionassociation.fltr.util.formatRelative

/**
 * High-level numbers: each person's internet use and time per kind of app
 * over today or the last 7 days (from the appliance's hourly history), each
 * behind a button with their name and total, and a speed test of the home
 * internet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricsScreen(
    state: MetricsState,
    contentPadding: PaddingValues,
    onRefresh: () -> Unit,
    onPeriod: (MetricsPeriod) -> Unit,
    onSpeedTest: () -> Unit,
    /** Smart home devices' history keys ("mac ..."), shown apart from the unassigned devices. */
    smartHome: Set<String> = emptySet(),
) {
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(state.hours) { Instant.now() }
    val usage = remember(state.hours, state.period, state.protocols, smartHome) {
        state.hours?.let { summarizeUsage(it, state.period, categoryIndex(state.protocols), now, zone, smartHome) }
    }
    val buckets = remember(state.period, now) { state.period.buckets(now, zone) }
    PullToRefreshBox(
        isRefreshing = state.loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.unsupported) {
                item {
                    Illustrated(
                        title = "Update your FLTR appliance",
                        body = "Usage needs FLTR 0.3.3 or later. The appliance updates itself within a day.",
                    )
                }
                return@LazyColumn
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    MetricsPeriod.entries.forEachIndexed { i, p ->
                        SegmentedButton(
                            selected = state.period == p,
                            onClick = { onPeriod(p) },
                            shape = SegmentedButtonDefaults.itemShape(i, MetricsPeriod.entries.size),
                        ) { Text(p.label) }
                    }
                }
            }
            item { TimeCard(usage, state.period) }
            if (usage?.any { it.lookups.isNotEmpty() } == true) {
                item { LookupsCard(usage, state.period) }
            }
            // Internet use right above the speed test: both about the connection.
            item { UsageCard(usage, buckets.map { it.second }, state.period) }
            item { SpeedTestCard(state.metrics?.speedTest, state.testing, onSpeedTest) }
        }
    }
}

@Composable
private fun SpeedTestCard(st: SpeedTestState?, testing: Boolean, onSpeedTest: () -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        CardTitle(Icons.Rounded.Speed, "Internet speed")
        val last = st?.last
        // The numbers only once there's a result to show.
        if (last != null) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Download", mbps(last.downloadMbps), "Mbps", Modifier.weight(1f))
                Stat("Upload", mbps(last.uploadMbps), "Mbps", Modifier.weight(1f))
                Stat("Latency", "%.0f".format(last.latencyMs), "ms", Modifier.weight(1f))
            }
        }
        Text(
            when {
                testing -> "Testing from the appliance. Please wait up to a minute for the test to complete."
                last != null -> "Tested " + (parseTime(last.time)?.let { formatRelative(it) } ?: "") +
                    (last.server?.takeIf { it.isNotBlank() }?.let { " via $it" } ?: "") +
                    ". Measures your home internet itself, not Wi-Fi."
                else -> "Measures your home internet from the appliance, not Wi-Fi. Once started, please wait up to a minute for the test to complete."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp, bottom = 10.dp),
        )
        Button(
            onClick = onSpeedTest,
            enabled = !testing && st?.available == true,
            shape = MaterialTheme.shapes.small,
        ) {
            if (testing) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(8.dp))
                Text("Testing…")
            } else {
                Text(if (last == null) "Run a speed test" else "Test again")
            }
        }
    }
}

private fun mbps(v: Double) = if (v >= 100) "%.0f".format(v) else "%.1f".format(v)

@Composable
private fun Stat(label: String, value: String?, unit: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value ?: "–", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(4.dp))
            Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 5.dp))
        }
    }
}

private fun whoName(user: String?) = when (user) {
    null -> "Unassigned devices"
    SMART_HOME -> "Smart home"
    else -> displayName(user)
}

@Composable
private fun UsageCard(usage: List<PersonUsage>?, labels: List<String>, period: MetricsPeriod) {
    StickerCard(Modifier.fillMaxWidth()) {
        CardTitle(
            Icons.Rounded.DataUsage,
            "Internet use",
            if (period == MetricsPeriod.Today) "By hour, up to the last full hour. Tap a name for the chart, and a bar for its amount." else "By day. Tap a name for the chart, and a bar for its amount.",
        )
        when {
            usage == null -> Loading()
            usage.none { it.totalBytes > 0 } -> Empty("No internet use recorded yet.")
            else -> usage.filter { it.totalBytes > 0 }.forEach { p ->
                PersonSection(p.user, formatBytes(p.totalBytes)) {
                    BarChart(p.bytes, labels, period, whoName(p.user))
                }
            }
        }
    }
}

/** Someone's (or a group of devices') part of a card: a button with their name and total, and [content] once it's opened. */
@Composable
private fun PersonSection(user: String?, value: String, content: @Composable () -> Unit) = key(user) {
    var open by rememberSaveable { mutableStateOf(false) }
    Spacer(Modifier.height(10.dp))
    ExpandButton(open, onToggle = { open = !open }) {
        if (user != null && user != SMART_HOME) PersonAvatar(user, size = 28.dp)
        Text(whoName(user), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
    if (open) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) { content() }
    }
}

/** One person's bytes per bucket: thin bars anchored to the baseline, rounded at the top. */
@Composable
private fun BarChart(values: List<Long>, labels: List<String>, period: MetricsPeriod, who: String) {
    var selected by remember(values) { mutableStateOf<Int?>(null) }
    val bar = MaterialTheme.colorScheme.primary
    val faded = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val description = "$who, internet use " + labels.indices.joinToString { i ->
        (labels[i].ifEmpty { "hour ${i}" }) + " " + formatBytes(values[i])
    }
    Text(
        selected?.let { i -> bucketName(i, labels, period) + ": " + formatBytes(values[i]) } ?: " ",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .semantics { contentDescription = description }
            .pointerInput(values) {
                detectTapGestures { o ->
                    val i = (o.x / (size.width / values.size.toFloat())).toInt().coerceIn(0, values.lastIndex)
                    selected = if (selected == i) null else i
                }
            },
    ) {
        val slot = size.width / values.size
        val gap = 2.dp.toPx()
        val w = (slot - gap).coerceAtMost(if (values.size > 10) 10.dp.toPx() else 28.dp.toPx())
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        values.forEachIndexed { i, v ->
            if (v <= 0) return@forEachIndexed
            val h = (v.toFloat() / max * size.height).coerceAtLeast(2.dp.toPx())
            val x = i * slot + (slot - w) / 2
            topRounded(if (selected == null || selected == i) bar else faded, x, size.height - h, w, h, 4.dp.toPx())
        }
    }
    Row(Modifier.fillMaxWidth()) {
        labels.forEach { l ->
            Text(
                l,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun bucketName(i: Int, labels: List<String>, period: MetricsPeriod): String =
    if (period == MetricsPeriod.Today) {
        val h = i % 12
        "${if (h == 0) 12 else h}${if (i < 12) " AM" else " PM"}"
    } else {
        java.time.LocalDate.now().minusDays((labels.size - 1 - i).toLong())
            .let { if (i == labels.lastIndex) "Today" else it.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) }
    }

/** A bar with rounded top corners and a square foot on the baseline. */
private fun DrawScope.topRounded(color: androidx.compose.ui.graphics.Color, x: Float, y: Float, w: Float, h: Float, r: Float) {
    val rr = r.coerceAtMost(minOf(w / 2, h))
    val path = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = x, top = y, right = x + w, bottom = y + h,
                topLeftCornerRadius = CornerRadius(rr), topRightCornerRadius = CornerRadius(rr),
                bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
            ),
        )
    }
    drawPath(path, color)
}

@Composable
private fun TimeCard(usage: List<PersonUsage>?, period: MetricsPeriod) {
    // A kind of app tapped: every app in it, for that person.
    var open by remember(usage) { mutableStateOf<Pair<String?, CategoryTime>?>(null) }
    StickerCard(Modifier.fillMaxWidth()) {
        CardTitle(
            Icons.Rounded.HourglassTop,
            "Time by kind of app",
            "Minutes with an app in use, on any of the person's devices. Background traffic isn't counted. Tap a name for the kinds of app, and a kind for all of its apps.",
        )
        val people = usage?.filter { it.time.isNotEmpty() }
        when {
            usage == null -> Loading()
            people.isNullOrEmpty() -> Empty("No app time recorded yet. FLTR 0.3.3 and later record it, hour by hour.")
            else -> people.forEach { p ->
                PersonSection(p.user, formatDuration(p.time.sumOf { it.seconds })) {
                    val top = p.time.take(5)
                    val max = top.maxOf { it.seconds }.coerceAtLeast(1)
                    top.forEach { c ->
                        HBar(categoryLabel(c.category), formatDuration(c.seconds), c.seconds.toFloat() / max, topApps(c), onClick = { open = p.user to c })
                    }
                    if (p.time.size > 5) {
                        val rest = p.time.drop(5).sumOf { it.seconds }
                        Text(
                            "Other kinds: ${formatDuration(rest)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    open?.let { (user, c) -> CategorySheet(user, c, period, onDismiss = { open = null }) }
}

/**
 * Every app of one kind someone used over the period, most first: the
 * card shows only the top few under each bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySheet(user: String?, c: CategoryTime, period: MetricsPeriod, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text(categoryLabel(c.category), style = MaterialTheme.typography.titleLarge)
            Text(
                "${whoName(user)} · ${period.label} · ${formatDuration(c.seconds)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )
            val max = c.apps.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(c.apps, key = { it.first }) { (app, s) ->
                    val site = app.takeIf { '.' in it }
                    HBar(
                        appLabel(app), formatDuration(s), s.toFloat() / max, site?.let(::siteInfo),
                        onClick = site?.let { searchFor(it) }, clickLabel = "Search the web for it", clickIcon = Icons.Rounded.Search,
                    )
                }
            }
        }
    }
}

/**
 * The sites each person's devices looked up most (FLTR 0.3.11 and later),
 * the top few per person; tapping one opens them all.
 */
@Composable
private fun LookupsCard(usage: List<PersonUsage>, period: MetricsPeriod) {
    var open by remember(usage) { mutableStateOf<PersonUsage?>(null) }
    StickerCard(Modifier.fillMaxWidth()) {
        CardTitle(
            Icons.Rounded.TravelExplore,
            "Most looked-up sites",
            "How often each site was looked up. Apps and pages look up many sites in the background, so it's what's busy, not time spent. Tap a name for the top sites, and a site for all of them.",
        )
        usage.filter { it.lookups.isNotEmpty() }.forEach { p ->
            PersonSection(p.user, formatCount(p.lookups.sumOf { it.second }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())) {
                val top = p.lookups.take(5)
                val max = top.maxOf { it.second }.coerceAtLeast(1)
                top.forEach { (site, n) ->
                    HBar(site, lookupCount(n), n.toFloat() / max, null, onClick = { open = p }, clickLabel = "See all sites")
                }
                TextButton(onClick = { open = p }) {
                    Text(if (p.lookups.size == 1) "See what this site is for" else "See all ${p.lookups.size} sites and what they're for")
                }
            }
        }
    }
    open?.let { p -> LookupsSheet(p, period, onDismiss = { open = null }) }
}

/** Every site one person's devices looked up over the period, most first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LookupsSheet(p: PersonUsage, period: MetricsPeriod, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Most looked-up sites", style = MaterialTheme.typography.titleLarge)
            Text(
                "${whoName(p.user)} · ${period.label} · ${p.lookups.size} sites. Tap a site you don't know to search the web for it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )
            val max = p.lookups.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(p.lookups, key = { it.first }) { (site, n) ->
                    HBar(site, lookupCount(n), n.toFloat() / max, siteInfo(site), onClick = searchFor(site), clickLabel = "Search the web for it", clickIcon = Icons.Rounded.Search)
                }
            }
        }
    }
}

/** Opens a web search for [site], in whatever the phone searches with. */
@Composable
private fun searchFor(site: String): () -> Unit {
    val context = LocalContext.current
    return {
        val query = "what is $site"
        try {
            context.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))
        } catch (_: ActivityNotFoundException) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, "https://duckduckgo.com/?q=${Uri.encode(query)}".toUri()))
            } catch (_: ActivityNotFoundException) {
            }
        }
    }
}

private fun lookupCount(n: Long) = if (n == 1L) "1 lookup" else "${formatCount(n.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())} lookups"

/** nDPI's names for traffic it couldn't put a name to, in words. */
private fun appLabel(app: String): String = when {
    app == "TLS" || app == "QUIC" -> "Other secure websites"
    app == "HTTP" || app == "HTTP_Proxy" -> OTHER_WEBSITES
    '.' in app -> app // a site, e.g. wikipedia.org
    else -> app.replace('_', ' ')
}

private fun topApps(c: CategoryTime): String? =
    c.apps.filter { it.first !in PLAIN_WEB && it.first != OTHER_WEBSITES }
        .take(3).takeIf { it.isNotEmpty() }
        ?.joinToString { (app, s) -> "$app ${formatDuration(s)}" }

/** A labelled horizontal bar: name and value as text, the bar for the comparison. */
@Composable
private fun HBar(
    label: String,
    value: String,
    fraction: Float,
    detail: String?,
    onClick: (() -> Unit)? = null,
    clickLabel: String = "See all apps",
    clickIcon: ImageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = clickLabel, onClick = onClick) else Modifier)
            .padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.bodyMedium)
            // Says a row can be tapped, and what for: more details, or a web search.
            if (onClick != null) {
                Icon(
                    clickIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp).size(18.dp),
                )
            }
        }
        Box(
            Modifier
                .padding(top = 3.dp)
                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                .height(8.dp)
                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
        detail?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}

@Composable
private fun Empty(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
}
