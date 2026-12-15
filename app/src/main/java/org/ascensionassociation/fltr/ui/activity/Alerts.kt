package org.ascensionassociation.fltr.ui.activity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.FltrUser
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatClock
import org.ascensionassociation.fltr.util.formatRelative

/** One line of the alerts: something FLTR blocked or noted, or a change to its protection. */
sealed interface AlertItem {
    val time: Instant?
    val key: String

    /** Names this alert across refreshes, unlike [key], for remembering it was cleared. */
    val stableKey: String

    /** A block, the newest of [count] alike that day (see [alertFeed]). */
    data class Block(val entry: BlockEntry, val index: Int, val count: Int = 1) : AlertItem {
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
        AlertItem.Block(newest.value, newest.index, alike.size)
    }
    return (rolled + nights + events.map { AlertItem.Event(it) })
        .sortedByDescending { it.time ?: Instant.EPOCH }
}

/** What makes blocks alike for [alertFeed], or null for one that stands alone (a settings change). */
private fun sameBlock(b: BlockEntry, zone: ZoneId): String? {
    if (b.isChange) return null
    val day = parseTime(b.time)?.atZone(zone)?.toLocalDate() ?: return null
    val device = b.mac?.lowercase() ?: b.clientV4 ?: b.client
    return listOf(day, b.reason, b.user, device, b.host, b.classification, b.list, b.routine).joinToString("|")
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

/** A protection event as a row of the alerts, like [BlockRow]. */
@Composable
fun EventRow(event: ProtectionEvent, onSetBedtime: (() -> Unit)? = null) {
    val tint = if (event.warning) FltrTheme.colors.warn else MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onSetBedtime != null) Modifier.clickable(onClickLabel = "Set a bedtime", onClick = onSetBedtime) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = MaterialTheme.shapes.small, color = tint.copy(alpha = 0.14f), modifier = Modifier.size(36.dp)) {
            Icon(
                when {
                    event.kind == ProtectionEvent.KIND_BYPASS -> Icons.Rounded.VpnLock
                    event.kind == ProtectionEvent.KIND_IMPOSTOR -> Icons.Rounded.GppMaybe
                    event.warning -> Icons.Rounded.Warning
                    event.kind == ProtectionEvent.KIND_REQUEST -> Icons.Rounded.NotificationsActive
                    event.kind == ProtectionEvent.KIND_NIGHT -> Icons.Rounded.Bedtime
                    else -> Icons.Rounded.Shield
                },
                contentDescription = null,
                tint = tint,
                modifier = Modifier.padding(7.dp),
            )
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ProtectionAlerts.title(event), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                event.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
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
fun BedtimeRow(item: AlertItem.Bedtime, showUser: Boolean) {
    val tint = MaterialTheme.colorScheme.primary
    val who = item.entries.first().user?.let(::displayName).orEmpty()
    val from = item.from
    val to = item.time
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    if (from != null && to != null && item.entries.size > 1) ", ${formatClock(from)} to ${formatClock(to)}" else "",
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

/** One alert. [onSetBedtime] (see [bedtimeAction]) makes a late-night alert offer a bedtime. */
@Composable
fun AlertRow(
    item: AlertItem,
    showUser: Boolean = true,
    onClick: (() -> Unit)? = null,
    onSetBedtime: (ProtectionEvent) -> (() -> Unit)? = { null },
    devices: List<SeenDevice> = emptyList(),
) = when (item) {
    is AlertItem.Block -> BlockRow(item.entry, showUser, onClick, devices, item.count)
    is AlertItem.Bedtime -> BedtimeRow(item, showUser)
    is AlertItem.Event -> EventRow(item.event, onSetBedtime(item.event))
}

/**
 * The newest alerts, for the Family tab, with how many the parent hasn't
 * seen in the full list. Tapping anywhere opens the full list (the Activity
 * tab), which marks them read; swiping one either way clears it from here.
 */
@Composable
fun AlertsCard(
    items: List<AlertItem>,
    unread: Int,
    onOpen: () -> Unit,
    onClear: (AlertItem) -> Unit,
    onSetBedtime: (ProtectionEvent) -> (() -> Unit)? = { null },
    devices: List<SeenDevice> = emptyList(),
) {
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
            items.forEach { item -> key(item.stableKey) { SwipeToClear(onClear = { onClear(item) }) { AlertRow(item, onSetBedtime = onSetBedtime, devices = devices) } } }
        }
    }
}

/** [content], which slides away when swiped left or right and then calls [onClear]. */
@Composable
private fun SwipeToClear(onClear: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val cleared = state.currentValue != SwipeToDismissBoxValue.Settled
    LaunchedEffect(cleared) { if (cleared) onClear() }
    SwipeToDismissBox(state = state, backgroundContent = {}) { content() }
}
