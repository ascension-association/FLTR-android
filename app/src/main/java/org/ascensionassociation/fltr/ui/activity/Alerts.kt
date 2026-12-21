package org.ascensionassociation.fltr.ui.activity

import org.ascensionassociation.fltr.ui.lock.AppLock
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.FltrUser
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.formatBytes
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.ui.appliance.friendlyCategories
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatClock
import org.ascensionassociation.fltr.util.formatDay
import org.ascensionassociation.fltr.util.formatRelative

/** One line of the alerts: something FLTR blocked or noted, or a change to its protection. */
sealed interface AlertItem {
    val time: Instant?
    val key: String

    /** Names this alert across refreshes, unlike [key], for remembering it was cleared. */
    val stableKey: String

    /**
     * A block, the newest of those alike that day (see [alertFeed]), with
     * [times], newest first: when each try was ([attempts]).
     */
    data class Block(val entry: BlockEntry, val index: Int, val times: List<Instant> = listOfNotNull(parseTime(entry.time))) : AlertItem {
        /** How many tries. */
        val count: Int get() = times.size.coerceAtLeast(1)
        override val time get() = parseTime(entry.time)
        override val key get() = "b$index-${entry.time}"
        override val stableKey get() = with(entry) { "b$time|$reason|$client|$clientPort|$server|$serverPort|$host|$detail".hashCode().toString() }
    }

    data class Event(val event: ProtectionEvent) : AlertItem {
        override val time get() = parseTime(event.time)
        override val key get() = "e${event.id}"
        override val stableKey get() = key
    }

    /** A person's tries to go online during one night's bedtime, newest first: one alert, not one per try. */
    data class Bedtime(val entries: List<BlockEntry>) : AlertItem {
        /** The sites looked up in the tries (FLTR 0.4.8 and later), most tried first. */
        val sites: List<String>
            get() = entries.flatMap { it.sites.ifEmpty { listOfNotNull(it.host) } }
                .groupingBy { it }.eachCount().entries
                .sortedByDescending { it.value }.map { it.key }
        val from get() = parseTime(entries.last().time)
        override val time get() = parseTime(entries.first().time)
        override val key get() = "t${entries.last().time}-${entries.first().user}"
        override val stableKey get() = "t${entries.last().time}|${entries.first().user}".hashCode().toString()
    }
}

/**
 * Blocks and protection events together, newest first. Each person's tries
 * at bedtime are one alert a night, and the same block on the same device
 * (the same site, or app, and why) is one alert a day, with how many times.
 */
fun alertFeed(blocks: List<BlockEntry>, events: List<ProtectionEvent>, zone: ZoneId = ZoneId.systemDefault()): List<AlertItem> {
    val (tries, others) = blocks.withIndex().partition { (_, b) ->
        b.reason == BlockEntry.REASON_BEDTIME && b.user != null && parseTime(b.time) != null
    }
    val nights = tries.map { it.value }
        .groupBy { b -> b.user to nightOf(parseTime(b.time)!!, zone) }
        .values.map { AlertItem.Bedtime(it.sortedByDescending { b -> parseTime(b.time) }) }
    val rolled = others.groupBy { (i, b) -> sameBlock(b, zone) ?: "#$i" }.values.map { alike ->
        val newest = alike.maxBy { (_, b) -> parseTime(b.time) ?: Instant.EPOCH }
        AlertItem.Block(newest.value, newest.index, attempts(alike.mapNotNull { (_, b) -> parseTime(b.time) }))
    }
    return (rolled + nights + events.map { AlertItem.Event(it) })
        .sortedByDescending { it.time ?: Instant.EPOCH }
}

/**
 * What kind of alert [item] is, for filtering the Blocked tab: a block
 * list's category (such as "Adult content"), screen time, blocked apps,
 * allowed sites, settings changes, or FLTR's own alerts.
 */
fun alertKind(item: AlertItem): String = when (item) {
    is AlertItem.Event -> "FLTR alerts"
    is AlertItem.Bedtime -> "Screen time"
    is AlertItem.Block -> with(item.entry) {
        when {
            isChange -> "Settings changes"
            reason == BlockEntry.REASON_BLOCKLIST -> category?.takeIf { it.isNotBlank() } ?: "Blocked sites"
            reason == BlockEntry.REASON_ALLOWED -> "Allowed sites"
            reason == BlockEntry.REASON_ALLOWANCE || reason == BlockEntry.REASON_PAUSED || reason == BlockEntry.REASON_BEDTIME -> "Screen time"
            else -> "Blocked apps"
        }
    }
}

/**
 * What makes blocks alike for [alertFeed] and the blocks notification, or
 * null for one that stands alone (a settings change): the same day, why,
 * whose, device (by MAC, else IPv4 address, so its IPv4 and IPv6 lookups
 * are one) and site.
 */
fun sameBlock(b: BlockEntry, zone: ZoneId): String? {
    if (b.isChange) return null
    val day = parseTime(b.time)?.atZone(zone)?.toLocalDate() ?: return null
    val device = b.mac?.lowercase() ?: b.clientV4 ?: b.client
    return listOf(day, b.reason, b.user, device, b.host, b.classification, b.list, b.routine).joinToString("|")
}

/**
 * [times] as tries, newest first: blocks within a minute of each other are
 * one try (a device looks a site up over IPv4 and IPv6 at once).
 */
fun attempts(times: List<Instant>): List<Instant> {
    val out = mutableListOf<Instant>()
    for (t in times.sortedDescending()) {
        if (out.isEmpty() || java.time.Duration.between(t, out.last()) >= java.time.Duration.ofMinutes(1)) out.add(t)
    }
    return out
}

/** The night [t] falls in, named by its evening: before noon counts as the night before. */
fun nightOf(t: Instant, zone: ZoneId): LocalDate {
    val local = t.atZone(zone)
    return if (local.hour < 12) local.toLocalDate().minusDays(1) else local.toLocalDate()
}

/**
 * For [AlertRow]: what tapping a late-night alert does, which is to open
 * the person's page to set a bedtime, when they still have none.
 */
fun bedtimeAction(users: List<FltrUser>, onOpenUser: (String) -> Unit): (ProtectionEvent) -> (() -> Unit)? = { e ->
    e.user?.takeIf { e.kind == ProtectionEvent.KIND_NIGHT && users.any { u -> u.name == it && u.bedtime == null } }
        ?.let { name -> { onOpenUser(name) } }
}

/** The icon for [event], in its rows and details. */
private fun eventIcon(event: ProtectionEvent) = when {
    event.kind == ProtectionEvent.KIND_BYPASS -> Icons.Rounded.VpnLock
    event.kind == ProtectionEvent.KIND_IMPOSTOR -> Icons.Rounded.GppMaybe
    event.kind == ProtectionEvent.KIND_MANY_ADDRESSES -> Icons.Rounded.GppMaybe
    event.kind == ProtectionEvent.KIND_RISKY_CONNECTION -> Icons.Rounded.GppMaybe
    event.kind == ProtectionEvent.KIND_LARGE_UPLOAD -> Icons.Rounded.GppMaybe
    event.warning -> Icons.Rounded.Warning
    event.kind == ProtectionEvent.KIND_REQUEST -> Icons.Rounded.NotificationsActive
    event.kind == ProtectionEvent.KIND_NIGHT -> Icons.Rounded.Bedtime
    else -> Icons.Rounded.Shield
}

/**
 * A protection event as a row of the alerts, like [BlockRow]. Tapping it
 * calls [onClick] (its details); [onSetBedtime] set adds a "Set a bedtime"
 * hint, and is what a tap does when there's no [onClick].
 */
@Composable
fun EventRow(event: ProtectionEvent, onClick: (() -> Unit)? = null, onSetBedtime: (() -> Unit)? = null) {
    val tint = if (event.warning) FltrTheme.colors.warn else MaterialTheme.colorScheme.primary
    val tap = onClick ?: onSetBedtime
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (tap != null) {
                    Modifier.clickable(onClickLabel = if (onClick != null) "Show details" else "Set a bedtime", onClick = tap)
                } else Modifier,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = MaterialTheme.shapes.small, color = tint.copy(alpha = 0.14f), modifier = Modifier.size(36.dp)) {
            Icon(eventIcon(event), contentDescription = null, tint = tint, modifier = Modifier.padding(7.dp))
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ProtectionAlerts.title(event), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                event.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (!event.known) {
                Text("Update the FLTR app to act on it", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (onSetBedtime != null) {
                Text("Set a bedtime", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        parseTime(event.time)?.let {
            Text(formatClock(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A person's tries to go online during one night's bedtime, as one row like [BlockRow]. */
@Composable
fun BedtimeRow(item: AlertItem.Bedtime, showUser: Boolean, onClick: (() -> Unit)? = null) {
    val tint = MaterialTheme.colorScheme.primary
    val who = item.entries.first().user?.let(::displayName).orEmpty()
    val from = item.from
    val to = item.time
    val sites = item.sites
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Show details", onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = MaterialTheme.shapes.small, color = tint.copy(alpha = 0.14f), modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = tint, modifier = Modifier.padding(7.dp))
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (showUser) "$who · Bedtime" else "Bedtime",
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Tried to go online at bedtime" +
                    (if (from != null && to != null && item.entries.size > 1) ", ${formatClock(from)} to ${formatClock(to)}" else "") +
                    (if (sites.isNotEmpty()) ": " + sites.take(3).joinToString(", ") else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        to?.let {
            Text(formatClock(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * One alert. [onClick] is what tapping a block or an event does.
 * [onSetBedtime] (see [bedtimeAction]) makes a late-night alert offer a bedtime.
 */
@Composable
fun AlertRow(
    item: AlertItem,
    showUser: Boolean = true,
    onClick: (() -> Unit)? = null,
    onSetBedtime: (ProtectionEvent) -> (() -> Unit)? = { null },
    devices: List<SeenDevice> = emptyList(),
    onClickLabel: String = "Allow this site",
) = when (item) {
    is AlertItem.Block -> BlockRow(item.entry, showUser, onClick, devices, item.count, onClickLabel)
    is AlertItem.Bedtime -> BedtimeRow(item, showUser, onClick)
    is AlertItem.Event -> EventRow(item.event, onClick, onSetBedtime(item.event))
}

/**
 * The newest alerts, for the Family tab, with how many the parent hasn't
 * seen in the full list. Tapping a block, settings change or protection
 * event shows it whole ([AlertDetailsDialog], [EventDetailsDialog]), where
 * it can be cleared too; tapping anywhere else opens the full list (the
 * Activity tab), which marks them read; swiping one either way clears it
 * from here.
 */
@Composable
fun AlertsCard(
    items: List<AlertItem>,
    unread: Int,
    onOpen: () -> Unit,
    onClear: (AlertItem) -> Unit,
    onSetBedtime: (ProtectionEvent) -> (() -> Unit)? = { null },
    devices: List<SeenDevice> = emptyList(),
    threat: ThreatActions = ThreatActions(),
) {
    var details by remember { mutableStateOf<AlertItem?>(null) }
    StickerCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Alerts", style = MaterialTheme.typography.titleMedium)
            if (unread > 0) {
                Text(
                    " ($unread unread)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.weight(1f))
            Text("See all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 6.dp)) {
            items.forEach { item ->
                key(item.stableKey) {
                    SwipeToClear(onClear = { onClear(item) }) {
                        AlertRow(
                            item,
                            onClick = { details = item },
                            onSetBedtime = onSetBedtime,
                            devices = devices,
                            onClickLabel = "Show details",
                        )
                    }
                }
            }
        }
    }
    when (val it = details) {
        is AlertItem.Block -> AlertDetailsDialog(
            it, devices,
            onSeeAll = { details = null; onOpen() },
            onClear = { details = null; onClear(it) },
            onDismiss = { details = null },
        )
        is AlertItem.Event -> EventDetailsDialog(
            it.event,
            onSetBedtime = onSetBedtime(it.event)?.let { set -> { details = null; set() } },
            threat = threat,
            onSeeAll = { details = null; onOpen() },
            onClear = { details = null; onClear(it) },
            onDismiss = { details = null },
        )
        is AlertItem.Bedtime -> BedtimeDetailsDialog(
            it, devices,
            onSeeAll = { details = null; onOpen() },
            onClear = { details = null; onClear(it) },
            onDismiss = { details = null },
        )
        null -> {}
    }
}

/**
 * The whole of one protection event: what happened, who, on which devices,
 * and when. [onClear] (the Family tab only) takes it off the Family tab, as
 * a swipe does; [onSeeAll] opens the Activity tab; [onSetBedtime], for a
 * late-night alert, the person's page.
 */
@Composable
fun EventDetailsDialog(
    event: ProtectionEvent,
    onSetBedtime: (() -> Unit)? = null,
    threat: ThreatActions = ThreatActions(),
    onSeeAll: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    fun at(t: Instant) = "${formatDay(t.atZone(zone).toLocalDate(), today)}, ${formatClock(t)}"
    val from = parseTime(event.from)
    val to = parseTime(event.to)
    val time = parseTime(event.time)
    val facts = listOfNotNull(
        event.user?.let { "Person" to displayName(it) },
        event.devices.takeIf { it.isNotEmpty() }?.let { (if (it.size > 1) "Devices" else "Device") to it.joinToString(", ") },
        event.sites.takeIf { it.isNotEmpty() }?.let { (if (event.kind == ProtectionEvent.KIND_RISKY_CONNECTION) "Sites" else "Services") to it.joinToString(", ") },
        event.software.takeIf { it.isNotEmpty() }?.let { "Matches" to it.joinToString(", ") },
        event.bytes.takeIf { it > 0 }?.let { "Sent" to formatBytes(it) + if (event.usualBytes > 0) " (usually ${formatBytes(event.usualBytes)} an hour)" else "" },
        event.servers.takeIf { it.isNotEmpty() }?.let { "Mostly to" to it.joinToString(", ") },
        event.addresses.takeIf { it > 0 }?.let { "Tried" to "$it addresses" + event.ports.takeIf { p -> p.isNotEmpty() }?.let { p -> ", on ports ${p.joinToString(", ")}" }.orEmpty() },
        when {
            from != null && to != null -> "When" to "${at(from)} to ${formatClock(to)}"
            from != null -> "Since" to at(from)
            time != null -> "When" to at(time)
            else -> null
        },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(eventIcon(event), contentDescription = null) },
        title = { Text(ProtectionAlerts.title(event)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(event.text, style = MaterialTheme.typography.bodyLarge)
                facts.forEach { (label, value) ->
                    Row {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (event.kind == ProtectionEvent.KIND_RISKY_CONNECTION && event.mac != null && event.risks.isNotEmpty() && event.sites.isNotEmpty()) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { onDismiss(); threat.expected(event) }) { Text("That was expected") }
                }
                if (event.kind == ProtectionEvent.KIND_LARGE_UPLOAD && event.mac != null) {
                    Row {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { onDismiss(); threat.expected(event) }) { Text("That was expected") }
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { onDismiss(); threat.block(event) }) { Text("Block it from the internet") }
                    }
                }
                if (event.kind == ProtectionEvent.KIND_MANY_ADDRESSES && event.mac != null) {
                    val context = LocalContext.current
                    Row {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { onDismiss(); threat.expected(event) }) { Text("That was expected") }
                        if (event.held) {
                            TextButton(shape = MaterialTheme.shapes.small, onClick = {
                                // Letting it out undoes FLTR's protection: ask for the phone's unlock again.
                                val activity = context as? FragmentActivity
                                if (activity == null) {
                                    onDismiss(); threat.letGo(event)
                                } else {
                                    AppLock.get(activity).authenticate(activity, "Let it reach any site") { error ->
                                        if (error == null) { onDismiss(); threat.letGo(event) }
                                    }
                                }
                            }) { Text("Let it reach any site") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                if (onSetBedtime != null) TextButton(shape = MaterialTheme.shapes.small, onClick = onSetBedtime) { Text("Set a bedtime") }
                if (onClear != null) TextButton(shape = MaterialTheme.shapes.small, onClick = onClear) { Text("Clear") }
                TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("OK") }
            }
        },
        dismissButton = onSeeAll?.let { { TextButton(shape = MaterialTheme.shapes.small, onClick = it) { Text("See all") } } },
    )
}

/**
 * The whole of one blocked site or settings change: what happened, on which
 * device, whose, and when. From the Family tab, [onClear] takes it off the
 * Family tab, as a swipe does (it stays in the Blocked tab), and [onSeeAll]
 * opens the Blocked tab; from the Blocked tab, for a site that can't be
 * allowed, neither is offered.
 */
@Composable
fun AlertDetailsDialog(
    item: AlertItem.Block,
    devices: List<SeenDevice>,
    onSeeAll: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val e = item.entry
    val zone = ZoneId.systemDefault()
    val time = parseTime(e.time)
    val facts = listOfNotNull(
        if (e.isChange) null else e.host?.let { "Site" to it },
        if (e.isChange) null else "Why" to blockWhy(e),
        "Device" to e.deviceLabel(devices),
        e.user?.let { "Person" to displayName(it) },
        // The full date, so a screenshot says when; each day is its own alert.
        time?.let { "Date" to it.atZone(zone).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) },
        // Each try that day, oldest first, to see what times of day it happens.
        item.times.ifEmpty { listOfNotNull(time) }.takeIf { it.isNotEmpty() }?.let { times ->
            (if (e.isChange) "When" else "Attempts") to times.asReversed().joinToString("\n") { formatClock(it) }
        },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            if (e.isChange) {
                Icon(Icons.Rounded.Tune, contentDescription = null)
            } else {
                Icon(Icons.Rounded.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            }
        },
        title = { Text(if (e.isChange) "Settings changed" else e.user?.let { "${displayName(it)} · ${e.app}" } ?: e.app) },
        text = {
            // Scrolls when a site was tried many times that day.
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.isChange) {
                    e.detail?.let { Text(friendlyCategories(it).replaceFirstChar { c -> c.uppercase() }, style = MaterialTheme.typography.bodyLarge) }
                }
                facts.forEach { (label, value) ->
                    Row {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Row {
                if (onClear != null) TextButton(shape = MaterialTheme.shapes.small, onClick = onClear) { Text("Clear") }
                TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("OK") }
            }
        },
        dismissButton = onSeeAll?.let { { TextButton(shape = MaterialTheme.shapes.small, onClick = it) { Text("See all") } } },
    )
}

/**
 * A person's tries to go online during one night's bedtime: on which
 * devices, and each try with what it looked up (FLTR 0.4.8 and later), so a
 * parent can tell someone opening YouTube from a phone that's just checking
 * in. [onSeeAll] and [onClear] as for [AlertDetailsDialog].
 */
@Composable
fun BedtimeDetailsDialog(
    item: AlertItem.Bedtime,
    devices: List<SeenDevice>,
    onSeeAll: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val first = item.entries.first()
    val night = item.time?.let { nightOf(it, zone) }
    val tries = item.entries.asReversed().mapNotNull { e ->
        val t = parseTime(e.time) ?: return@mapNotNull null
        val what = e.sites.ifEmpty { listOfNotNull(e.host) }
        listOf(formatClock(t), e.deviceLabel(devices)).plus(what.takeIf { it.isNotEmpty() }?.joinToString(", ")).filterNotNull()
            .joinToString(" · ")
    }
    val facts = listOfNotNull(
        first.user?.let { "Person" to displayName(it) },
        item.entries.map { it.deviceLabel(devices) }.distinct().let { (if (it.size > 1) "Devices" else "Device") to it.joinToString(", ") },
        night?.let { "Night" to it.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) },
        item.sites.takeIf { it.isNotEmpty() }?.let { "Sites" to it.joinToString(", ") },
        tries.takeIf { it.isNotEmpty() }?.let { "Attempts" to it.joinToString("\n") },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bedtime, contentDescription = null) },
        title = { Text(first.user?.let { "${displayName(it)} · Bedtime" } ?: "Bedtime") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tried to go online at bedtime", style = MaterialTheme.typography.bodyLarge)
                facts.forEach { (label, value) ->
                    Row {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Row {
                if (onClear != null) TextButton(shape = MaterialTheme.shapes.small, onClick = onClear) { Text("Clear") }
                TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("OK") }
            }
        },
        dismissButton = onSeeAll?.let { { TextButton(shape = MaterialTheme.shapes.small, onClick = it) { Text("See all") } } },
    )
}

/** [content], which slides away when swiped left or right and then calls [onClear]. */
@Composable
private fun SwipeToClear(onClear: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val cleared = state.currentValue != SwipeToDismissBoxValue.Settled
    LaunchedEffect(cleared) { if (cleared) onClear() }
    SwipeToDismissBox(state = state, backgroundContent = {}) { content() }
}

/** What a parent can do about a threat alert: "That was expected", and letting a kept device reach any site. */
class ThreatActions(
    val expected: (ProtectionEvent) -> Unit = {},
    val letGo: (ProtectionEvent) -> Unit = {},
    val block: (ProtectionEvent) -> Unit = {},
)
