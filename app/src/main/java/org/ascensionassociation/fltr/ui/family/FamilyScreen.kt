package org.ascensionassociation.fltr.ui.family

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.Instant
import org.ascensionassociation.fltr.data.FltrStatus
import org.ascensionassociation.fltr.data.FltrRequest
import org.ascensionassociation.fltr.data.FltrUser
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.description
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.ui.HomeState
import org.ascensionassociation.fltr.ui.components.Illustrated
import org.ascensionassociation.fltr.ui.components.PersonAvatar
import org.ascensionassociation.fltr.ui.components.Pill
import org.ascensionassociation.fltr.ui.components.ProblemBanner
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.components.TimeRing
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatClock
import org.ascensionassociation.fltr.ui.activity.AlertItem
import org.ascensionassociation.fltr.ui.activity.AlertsCard
import org.ascensionassociation.fltr.ui.activity.alertFeed
import org.ascensionassociation.fltr.ui.activity.bedtimeAction
import org.ascensionassociation.fltr.util.formatDuration
import org.ascensionassociation.fltr.util.formatRelative
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import org.ascensionassociation.fltr.alerts.AlertPrefs
import androidx.compose.material.icons.rounded.PersonAdd
import org.ascensionassociation.fltr.ui.components.ExpandButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyScreen(
    state: HomeState,
    contentPadding: PaddingValues,
    onRefresh: () -> Unit,
    onPairAgain: () -> Unit,
    onOpenUser: (String) -> Unit,
    onAddPerson: () -> Unit,
    onPause: (FltrUser, Boolean) -> Unit,
    onExtra: (FltrUser, Long) -> Unit,
    onDecide: (FltrRequest, String, Instant?) -> Unit = { _, _, _ -> },
    onOpenAlerts: () -> Unit = {},
    onPauseHome: (Long) -> Unit = {},
    onResumeHome: () -> Unit = {},
    threat: org.ascensionassociation.fltr.ui.activity.ThreatActions = org.ascensionassociation.fltr.ui.activity.ThreatActions(),
) {
    // One Alerts card: important protection events not seen yet (not protected,
    // offline, IPv6, wrong PINs) are pinned on top until the full list is opened,
    // then the newest two others. Only what notifies (settings changes, bedtime,
    // adult sites, late nights) or warns is here and counts as unread; other
    // blocks, such as ads, are in the Activity tab, and requests have their own card.
    val feed = remember(state.blocks, state.status?.events) {
        alertFeed(
            state.blocks.filter(ProtectionAlerts::pushes),
            state.status?.events.orEmpty().filter { ProtectionAlerts.pushes(it) || it.warning },
        )
    }
    // Looked at less often than people, so folded away.
    var showShared by rememberSaveable { mutableStateOf(false) }
    val important = state.newEvents.filter { it.warning }.map { it.id }.toSet()
    val context = LocalContext.current
    val prefs = remember { AlertPrefs.get(context) }
    // Swiped-away ones stay off here (not off the Activity tab), and older ones don't move up in their place.
    val clearedBefore = prefs.homeClearedBefore
    val cleared = prefs.homeCleared.toSet()
    val pinned = feed.filter { it is AlertItem.Event && it.event.id in important && it.stableKey !in cleared }
    val newest = feed.filter { a -> a !in pinned && a.stableKey !in cleared && (clearedBefore == null || a.time?.isBefore(clearedBefore) == false) }.take(2)
    val alerts = pinned + newest
    val seenAt = prefs.alertsSeenAt
    // The first time, everything so far counts as read: only news is unread.
    LaunchedEffect(seenAt) {
        if (seenAt == null) prefs.markAlertsSeen(java.time.Instant.now())
    }
    val unreadCount = if (seenAt == null) 0 else feed.count { it.time?.isAfter(seenAt) == true }
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.problem?.let { problem ->
                item { ProblemBanner(problem, onRetry = onRefresh, onPairAgain = onPairAgain) }
            }
            // On top: the one button for the whole home, at dinner time.
            state.homePause?.let { pause ->
                item(key = "home-pause") { HomePauseCard(pause, onPause = onPauseHome, onResume = onResumeHome) }
            }
            if (state.pendingRequests.isNotEmpty()) {
                item { RequestsCard(state.pendingRequests, state.devices, onDecide) }
            }
            if (alerts.isNotEmpty()) {
                item { AlertsCard(
                        alerts,
                        unread = unreadCount,
                        onOpen = onOpenAlerts,
                        onClear = { prefs.clearFromHome(it.stableKey, newest.mapNotNull { a -> a.time }.minOrNull()) },
                        onSetBedtime = bedtimeAction(state.users, onOpenUser),
                        devices = state.devices,
                        threat = threat,
                    ) }
            }
            if (state.loaded && state.users.isEmpty()) {
                item {
                    Illustrated(
                        title = "Who's in your family?",
                        body = "Add each person and their phones, tablets and laptops. Their devices then share one daily allowance.",
                        primary = "Add a person" to onAddPerson,
                    )
                }
            }
            val (shared, people) = state.users.partition { it.shared }
            items(people, key = { it.name }) { user ->
                UserCard(
                    user = user,
                    onClick = { onOpenUser(user.name) },
                    onPause = { onPause(user, !user.paused) },
                    onExtra = { onExtra(user, 15 * 60L) },
                )
            }
            if (shared.isNotEmpty()) {
                item(key = "h-shared") {
                    ExpandButton("Shared devices", "${shared.size}", open = showShared, onToggle = { showShared = !showShared })
                }
                if (showShared) items(shared, key = { it.name }) { user ->
                    UserCard(
                        user = user,
                        onClick = { onOpenUser(user.name) },
                        onPause = { onPause(user, !user.paused) },
                        onExtra = { onExtra(user, 15 * 60L) },
                    )
                }
            }
            // At the end of the list rather than floating, so it never covers a card.
            if (state.users.isNotEmpty()) {
                item {
                    OutlinedButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = onAddPerson,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add person", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

/** Requests from FLTR's page waiting for an answer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestsCard(requests: List<FltrRequest>, devices: List<SeenDevice>, onDecide: (FltrRequest, String, Instant?) -> Unit) {
    val decide = { r: FltrRequest, d: String -> onDecide(r, d, null) }
    var lettingIn by remember { mutableStateOf<FltrRequest?>(null) }
    lettingIn?.let { r ->
        LetGuestInDialog(r, onLetIn = { until -> lettingIn = null; onDecide(r, FltrRequest.DECISION_ALLOW, until) }, onDismiss = { lettingIn = null })
    }
    StickerCard(Modifier.fillMaxWidth(), color = FltrTheme.colors.warnContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = FltrTheme.colors.onWarnContainer)
            Spacer(Modifier.width(10.dp))
            Text(
                if (requests.size == 1) "1 request" else "${requests.size} requests",
                style = MaterialTheme.typography.titleMedium,
                color = FltrTheme.colors.onWarnContainer,
            )
        }
        requests.forEach { r ->
            Spacer(Modifier.height(12.dp))
            val who = r.user?.let(::displayName) ?: r.name ?: r.ip
            val guest = r.kind == FltrRequest.KIND_GUEST
            val claim = r.kind == FltrRequest.KIND_DEVICE
            // The device as the Devices tab names it, for "this is mine".
            val device = r.mac?.let { m -> devices.firstOrNull { it.mac.equals(m, ignoreCase = true) } }
            val owner = r.forUser?.let(::displayName) ?: "someone"
            Text(
                when {
                    guest -> "${r.guest ?: "Someone"} wants to go online as a guest"
                    claim -> "${device?.title ?: r.name ?: "A device"} says it's $owner's"
                    r.isSite -> "$who asks to unblock ${r.host ?: r.domain}"
                    else -> "$who asks for ${r.minutes} more minutes"
                },
                style = MaterialTheme.typography.titleSmall,
                color = FltrTheme.colors.onWarnContainer,
            )
            val detail = buildList {
                if (r.isSite) {
                    r.category?.let { add(it) }
                    r.list?.let { add("on $it") }
                    if (r.blocked > 1) add("blocked ${r.blocked} times today")
                }
                if (claim) device?.description?.takeIf { it.isNotEmpty() }?.let { add(it) }
                if (r.user != null || guest) r.name?.takeIf { it != "No name yet" }?.let { add(it) }
                parseTime(r.time)?.let { add(formatRelative(it)) }
            }.joinToString(" · ")
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = FltrTheme.colors.onWarnContainer)
            }
            r.message?.takeIf { it.isNotBlank() }?.let {
                Text("“$it”", style = MaterialTheme.typography.bodyMedium, color = FltrTheme.colors.onWarnContainer)
            }
            if (r.isSite && r.domain != null && r.domain != r.host) {
                Text(
                    "Allowing unblocks ${r.domain} and its subdomains, only on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FltrTheme.colors.onWarnContainer,
                )
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (guest) {
                    FilledTonalButton(shape = MaterialTheme.shapes.small, onClick = { lettingIn = r }) { Text("Let in…") }
                } else if (claim) {
                    FilledTonalButton(shape = MaterialTheme.shapes.small, onClick = { decide(r, FltrRequest.DECISION_ALLOW) }) { Text("Yes, it's $owner's") }
                } else if (r.isSite) {
                    FilledTonalButton(shape = MaterialTheme.shapes.small, onClick = { decide(r, FltrRequest.DECISION_ALLOW_HOUR) }) { Text("1 hour") }
                    FilledTonalButton(shape = MaterialTheme.shapes.small, onClick = { decide(r, FltrRequest.DECISION_ALLOW_TODAY) }) { Text("Today") }
                    FilledTonalButton(shape = MaterialTheme.shapes.small, onClick = { decide(r, FltrRequest.DECISION_ALLOW_ALWAYS) }) { Text("Always") }
                } else if (r.user != null) {
                    FilledTonalButton(shape = MaterialTheme.shapes.small, onClick = { decide(r, FltrRequest.DECISION_ALLOW) }) { Text("Give ${r.minutes} min") }
                }
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { decide(r, FltrRequest.DECISION_DENY) }) { Text(if (guest) "Not now" else "No") }
            }
        }
    }
}

/**
 * How long a guest can stay: until midnight unless the parent picks longer,
 * at most a week (FLTR's limit).
 */
@Composable
private fun LetGuestInDialog(request: FltrRequest, onLetIn: (Instant?) -> Unit, onDismiss: () -> Unit) {
    val choices = remember { guestStays() }
    var picked by rememberSaveable { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Let ${request.guest ?: "the guest"} in") },
        text = {
            Column {
                Text(
                    "Only adult content, malware, scams and ways around FLTR stay blocked for a guest. No screen time limits apply.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                choices.forEachIndexed { i, (label, _) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { picked = i }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = picked == i, onClick = { picked = i })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { Button(shape = MaterialTheme.shapes.small, onClick = { onLetIn(choices[picked].second) }) { Text("Let in") } },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The stays offered for a guest, with when each ends; null is midnight (FLTR's default, by its clock). */
private fun guestStays(now: java.time.ZonedDateTime = java.time.ZonedDateTime.now()): List<Pair<String, Instant?>> {
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    return listOf(
        "Until midnight" to null,
        "Until tomorrow night" to midnight.plusDays(1).toInstant(),
        "For 3 days" to midnight.plusDays(2).toInstant(),
        // FLTR allows up to 7 days from now; a minute less leaves room for the clock.
        "For a week" to now.plusDays(7).minusMinutes(1).toInstant(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserCard(user: FltrUser, onClick: () -> Unit, onPause: () -> Unit, onExtra: () -> Unit) {
    val extra = FltrTheme.colors
    StickerCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimeRing(
                fraction = user.remainingFraction,
                size = 64.dp,
                color = when {
                    user.paused || user.remainingSeconds == 0L -> MaterialTheme.colorScheme.tertiary
                    user.remainingFraction < 0.2f -> extra.warn
                    else -> MaterialTheme.colorScheme.secondary
                },
            ) {
                PersonAvatar(user.name, size = 42.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(displayName(user.name), style = MaterialTheme.typography.titleLarge)
                Text(
                    statusLine(user),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                // Wraps: with large text, two pills don't fit side by side.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (user.paused) {
                        Pill(
                            "Paused",
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                            icon = Icons.Rounded.Pause,
                        )
                    }
                    if (user.bedtimeNow) {
                        Pill(
                            "Bedtime",
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                            icon = Icons.Rounded.Bedtime,
                        )
                    }
                    Pill(devicesLabel(user.devices.size))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(
                    onClick = onPause,
                    colors = if (user.paused) IconButtonDefaults.filledTonalIconButtonColors()
                    else IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                ) {
                    Icon(
                        if (user.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (user.paused) "Resume ${user.name}" else "Pause ${user.name}",
                    )
                }
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = onExtra,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("15m", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

internal fun statusLine(user: FltrUser): String = when {
    user.paused -> "Paused until the daily reset"
    user.alwaysBlocked -> "Always blocked"
    user.remainingSeconds == 0L -> "Time's up for today"
    else -> "${formatDuration(user.remainingSeconds)} left of ${formatDuration(user.totalSeconds)}"
}

internal fun devicesLabel(n: Int) = when (n) {
    0 -> "No devices"
    1 -> "1 device"
    else -> "$n devices"
}
