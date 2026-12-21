package org.ascensionassociation.fltr.ui.activity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.ui.HomeState
import org.ascensionassociation.fltr.ui.appliance.friendlyCategories
import org.ascensionassociation.fltr.ui.components.Illustrated
import org.ascensionassociation.fltr.ui.components.ProblemBanner
import org.ascensionassociation.fltr.ui.components.SectionTitle
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatClock
import org.ascensionassociation.fltr.util.formatDay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    state: HomeState,
    contentPadding: PaddingValues,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onPairAgain: () -> Unit,
    onAllowSite: (domain: String) -> Unit,
    onOpenUser: (String) -> Unit = {},
    /** Allows a site on one device only, by its MAC address (FLTR 0.3.12 and later). */
    onAllowOnDevice: (mac: String, what: String, domain: String) -> Unit = { _, _, _ -> },
    /** Filters a notification asked for, applied once; then [onFiltered]. */
    requested: org.ascensionassociation.fltr.ui.ActivityFilter? = null,
    onFiltered: () -> Unit = {},
    threat: ThreatActions = ThreatActions(),
) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(requested) {
        requested?.let {
            filter = it.person
            kind = it.kind
            onFiltered()
        }
    }
    var bedtimeDetails by remember { mutableStateOf<AlertItem.Bedtime?>(null) }
    var allowing by remember { mutableStateOf<BlockEntry?>(null) }
    var eventDetails by remember { mutableStateOf<ProtectionEvent?>(null) }
    var blockDetails by remember { mutableStateOf<AlertItem.Block?>(null) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val shown = state.blocks.filter { filter == null || it.user == filter }
    // Protection events aren't anyone's, so they show only for everyone.
    val everyKind = alertFeed(shown, if (filter == null) state.status?.events.orEmpty() else emptyList())
    // The kinds there are, to narrow the list to one.
    val kinds = everyKind.map(::alertKind).distinct()
    val feed = if (kind == null || kind !in kinds) everyKind else everyKind.filter { alertKind(it) == kind }
    val byDay = feed.groupBy { it.time?.atZone(zone)?.toLocalDate() ?: today }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.problem?.let { problem ->
                item { ProblemBanner(problem, onRetry = onRefresh, onPairAgain = onPairAgain) }
            }
            if (state.users.isNotEmpty() || kinds.size > 1) {
                item {
                    FilterCard(
                        people = listOf(null to "Everyone") +
                            state.users.map { it.name to displayName(it.name) }.sortedBy { it.second.lowercase() },
                        person = filter,
                        onPerson = { filter = it },
                        kinds = listOf(null to "All") + kinds.sortedBy { it.lowercase() }.map { it to it },
                        kind = kind?.takeIf { it in kinds },
                        onKind = { kind = it },
                    )
                }
            }
            if (feed.isEmpty()) {
                item {
                    Illustrated(
                        title = "All quiet",
                        body = "When FLTR blocks something or its protection changes, you'll see it here: what, when, and why.",
                    )
                }
            }
            // Only when something shown can be allowed: adult content and the like can't, and tap to their details.
            if (feed.any { (it as? AlertItem.Block)?.entry?.canAllow == true }) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.TouchApp, contentDescription = null)
                            Spacer(Modifier.size(12.dp))
                            Text("Tap a blocked site to allow it.", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
            byDay.forEach { (day, entries) ->
                item(key = "day-$day") { SectionTitle(formatDay(day, today)) }
                item(key = "list-$day") {
                    StickerCard(Modifier.fillMaxWidth()) {
                        entries.forEach { item ->
                            val e = (item as? AlertItem.Block)?.entry
                            AlertRow(
                                item,
                                showUser = filter == null,
                                onClick = when {
                                    e?.canAllow == true -> ({ allowing = e })
                                    item is AlertItem.Block -> ({ blockDetails = item })
                                    item is AlertItem.Event -> ({ eventDetails = item.event })
                                    item is AlertItem.Bedtime -> ({ bedtimeDetails = item })
                                    else -> null
                                },
                                onClickLabel = if (e?.canAllow == true) "Allow this site" else "Show details",
                                onSetBedtime = bedtimeAction(state.users, onOpenUser),
                                devices = state.devices,
                            )
                        }
                    }
                }
            }
        }
    }

    blockDetails?.let { item ->
        AlertDetailsDialog(item, state.devices, onDismiss = { blockDetails = null })
    }

    bedtimeDetails?.let { item ->
        BedtimeDetailsDialog(item, state.devices, onDismiss = { bedtimeDetails = null })
    }

    eventDetails?.let { ev ->
        EventDetailsDialog(
            ev,
            onSetBedtime = bedtimeAction(state.users, onOpenUser)(ev)?.let { set -> { eventDetails = null; set() } },
            threat = threat,
            onDismiss = { eventDetails = null },
        )
    }

    allowing?.let { e ->
        val what = e.deviceLabel(state.devices)
        AllowSiteDialog(
            e, what,
            onAllow = { d, mac -> allowing = null; if (mac != null) onAllowOnDevice(mac, what, d) else onAllowSite(d) },
            onDismiss = { allowing = null },
        )
    }
}

/**
 * Asks before allowing a site a domain list blocked: on the device it was
 * blocked on ([what]), when its MAC address is known, or on every device.
 * Offers the name looked up and, when the list matched a parent domain, that
 * too. [onAllow] gets the MAC address for one device, null for all.
 */
@Composable
private fun AllowSiteDialog(entry: BlockEntry, what: String, onAllow: (domain: String, mac: String?) -> Unit, onDismiss: () -> Unit) {
    val host = entry.host.orEmpty()
    val listed = entry.entry?.takeIf { it.isNotBlank() && it != host }
    var choice by remember { mutableStateOf(host) }
    val mac = entry.mac?.takeIf { it.isNotBlank() }
    var onlyHere by remember { mutableStateOf(mac != null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
        title = { Text("Allow this site?") },
        text = {
            Column {
                Text(
                    (if (onlyHere) "It will no longer be blocked on $what" else "It will no longer be blocked on any device in your home") +
                        (entry.list?.let { ", although it's on the $it list" } ?: "") +
                        (if (onlyHere) ". You can block it again from the device, in Devices." else ". You can block it again from the Settings tab."),
                )
                if (mac != null) {
                    Spacer(Modifier.size(8.dp))
                    listOf(true to "Only on $what", false to "On every device").forEach { (only, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onlyHere = only },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = onlyHere == only, onClick = { onlyHere = only })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (listed != null) {
                    Spacer(Modifier.size(8.dp))
                    listOf(host to "Just $host", listed to "All of $listed").forEach { (d, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { choice = d },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = choice == d, onClick = { choice = d })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    Spacer(Modifier.size(8.dp))
                    Text(host, style = MaterialTheme.typography.titleSmall)
                }
            }
        },
        confirmButton = {
            Button(shape = MaterialTheme.shapes.small, onClick = { onAllow(choice, mac.takeIf { onlyHere }) }, enabled = choice.isNotBlank()) { Text("Allow") }
        },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Why FLTR blocked (or noted) [entry], in words, as [BlockRow] and the alert details say it. */
fun blockWhy(entry: BlockEntry): String = when {
    entry.routine -> "Routine: a device checking for encrypted DNS by itself"
    else -> when (entry.reason) {
        BlockEntry.REASON_CHANGE -> "Settings changed"
        BlockEntry.REASON_BEDTIME -> "Tried to go online at bedtime"
        BlockEntry.REASON_ALLOWED -> "Allowed by you" + (entry.list?.let { " (on $it)" } ?: "")
        BlockEntry.REASON_ALLOWANCE -> "Out of time"
        BlockEntry.REASON_PAUSED -> "Paused"
        BlockEntry.REASON_BLOCKLIST -> entry.list?.let { "On $it" } ?: "On a block list"
        else -> "Always blocked"
    }
}

/**
 * One blocked connection: who, what, why and when. A lookup a parent allowed
 * shows as information, not a block. [onClick] offers to allow the site.
 */
@Composable
fun BlockRow(
    entry: BlockEntry,
    showUser: Boolean,
    onClick: (() -> Unit)? = null,
    devices: List<SeenDevice> = emptyList(),
    count: Int = 1,
    onClickLabel: String = "Allow this site",
) {
    val extra = FltrTheme.colors
    val why = blockWhy(entry)
    val (icon, tint) = when {
        entry.routine -> Icons.Rounded.Public to MaterialTheme.colorScheme.outline
        else -> when (entry.reason) {
        BlockEntry.REASON_CHANGE -> Icons.Rounded.Tune to extra.warn
        BlockEntry.REASON_BEDTIME -> Icons.Rounded.Bedtime to MaterialTheme.colorScheme.primary
        BlockEntry.REASON_ALLOWED -> Icons.Rounded.Info to MaterialTheme.colorScheme.primary
        BlockEntry.REASON_ALLOWANCE -> Icons.Rounded.HourglassBottom to extra.warn
        BlockEntry.REASON_PAUSED -> Icons.Rounded.PauseCircle to MaterialTheme.colorScheme.tertiary
        BlockEntry.REASON_BLOCKLIST -> Icons.Rounded.Public to MaterialTheme.colorScheme.tertiary
        else -> Icons.Rounded.Block to MaterialTheme.colorScheme.tertiary
        }
    }
    val device = entry.deviceLabel(devices)
    val who = entry.user?.let(::displayName) ?: device
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = MaterialTheme.shapes.small, color = tint.copy(alpha = 0.14f), modifier = Modifier.size(36.dp)) {
            Icon(icon, contentDescription = why, tint = tint, modifier = Modifier.padding(7.dp))
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (entry.isChange) "Settings changed"
                else (if (showUser) "$who · ${entry.app}" else entry.app) + if (entry.allowed) " · allowed" else "",
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                (if (entry.isChange) listOfNotNull(entry.detail?.let(::friendlyCategories)?.replaceFirstChar { it.uppercase() }, "from $device")
                else if (entry.fromList) listOfNotNull(entry.host, why)
                else listOfNotNull(why, entry.host, device.takeIf { showUser && entry.user != null }))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (entry.isChange) 3 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            parseTime(entry.time)?.let {
                Text(
                    (if (count > 1) "Last " else "") + formatClock(it),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (count > 1) {
                Text(
                    "$count times",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The Blocked tab's filters, styled like a Settings section: whose blocks
 * ([people], null for everyone) and what type ([kinds], null for all), each
 * a dropdown.
 */
@Composable
private fun FilterCard(
    people: List<Pair<String?, String>>,
    person: String?,
    onPerson: (String?) -> Unit,
    kinds: List<Pair<String?, String>>,
    kind: String?,
    onKind: (String?) -> Unit,
) {
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FilterAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text("Filter", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(12.dp))
        // Side by side when both fit, else one above the other (a narrow screen, large text).
        val minWidth = 150.dp * LocalDensity.current.fontScale
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (people.size > 1) Dropdown("Person", people, person, onPerson, Modifier.weight(1f).widthIn(min = minWidth))
            Dropdown("Type", kinds, kind, onKind, Modifier.weight(1f).widthIn(min = minWidth))
        }
    }
}

/** A labelled dropdown of [options] (value to label), showing [selected]'s label. */
@Composable
private fun Dropdown(label: String, options: List<Pair<String?, String>>, selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Box {
            OutlinedButton(
                onClick = { open = true },
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(start = 12.dp, end = 4.dp),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$label: ${options.firstOrNull { it.first == selected }?.second}" },
            ) {
                Text(
                    options.firstOrNull { it.first == selected }?.second ?: options.first().second,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = { Text(text) },
                        onClick = { open = false; onSelect(value) },
                        leadingIcon = if (value == selected) ({ Icon(Icons.Rounded.Check, contentDescription = null) }) else null,
                    )
                }
            }
        }
    }
}

