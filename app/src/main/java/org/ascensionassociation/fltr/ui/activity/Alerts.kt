package org.ascensionassociation.fltr.ui.activity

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
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.formatClock
import org.ascensionassociation.fltr.util.formatRelative

/** One line of the alerts: something FLTR blocked or noted, or a change to its protection. */
sealed interface AlertItem {
    val time: Instant?
    val key: String

    /** Names this alert across refreshes, unlike [key], for remembering it was cleared. */
    val stableKey: String

    data class Block(val entry: BlockEntry, val index: Int) : AlertItem {
        override val time get() = parseTime(entry.time)
        override val key get() = "b$index-${entry.time}"
        override val stableKey get() = with(entry) { "b$time|$reason|$client|$clientPort|$server|$serverPort|$host|$detail".hashCode().toString() }
    }

    data class Event(val event: ProtectionEvent) : AlertItem {
        override val time get() = parseTime(event.time)
        override val key get() = "e${event.id}"
        override val stableKey get() = key
    }
}

/** Blocks and protection events together, newest first. */
fun alertFeed(blocks: List<BlockEntry>, events: List<ProtectionEvent>): List<AlertItem> =
    (blocks.mapIndexed { i, b -> AlertItem.Block(b, i) } + events.map { AlertItem.Event(it) })
        .sortedByDescending { it.time ?: Instant.EPOCH }

/** A protection event as a row of the alerts, like [BlockRow]. */
@Composable
fun EventRow(event: ProtectionEvent) {
    val tint = if (event.warning) FltrTheme.colors.warn else MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = MaterialTheme.shapes.small, color = tint.copy(alpha = 0.14f), modifier = Modifier.size(36.dp)) {
            Icon(
                when {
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
        }
        parseTime(event.time)?.let {
            Text(formatClock(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AlertRow(item: AlertItem, showUser: Boolean = true, onClick: (() -> Unit)? = null) = when (item) {
    is AlertItem.Block -> BlockRow(item.entry, showUser, onClick)
    is AlertItem.Event -> EventRow(item.event)
}

/**
 * The newest alerts, for the Family tab, with how many the parent hasn't
 * seen in the full list. Tapping anywhere opens the full list (the Activity
 * tab), which marks them read; swiping one either way clears it from here.
 */
@Composable
fun AlertsCard(items: List<AlertItem>, unread: Int, onOpen: () -> Unit, onClear: (AlertItem) -> Unit) {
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
            items.forEach { item -> key(item.stableKey) { SwipeToClear(onClear = { onClear(item) }) { AlertRow(item) } } }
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
