package org.ascensionassociation.fltr.ui.devices

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import java.time.Instant
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.formatUntil
import org.ascensionassociation.fltr.data.SignInSession
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.data.DeviceBody
import org.ascensionassociation.fltr.data.FltrUser
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.ui.HomeState
import org.ascensionassociation.fltr.ui.components.Illustrated
import org.ascensionassociation.fltr.ui.components.PersonAvatar
import org.ascensionassociation.fltr.ui.components.Pill
import org.ascensionassociation.fltr.ui.components.ProblemBanner
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.sheets.DeviceNameField
import org.ascensionassociation.fltr.ui.sheets.PrivateAddressNote
import org.ascensionassociation.fltr.ui.sheets.toBody
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatRelative

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    state: HomeState,
    contentPadding: PaddingValues,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onPairAgain: () -> Unit,
    /** Gives the device to a person and saves the name typed for it, in one step. */
    onAssign: (device: SeenDevice, body: DeviceBody, userName: String, name: String) -> Unit,
    onRename: (SeenDevice, String) -> Unit,
    onAddPerson: (body: DeviceBody, name: String?) -> Unit,
    onSignOut: (SignInSession) -> Unit = {},
    onExtend: (SignInSession, Instant) -> Unit = { _, _ -> },
) {
    var assigning by remember { mutableStateOf<SeenDevice?>(null) }
    val devices = state.devices.filterNot { it.router }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.problem?.let { problem ->
                item { ProblemBanner(problem, onRetry = onRefresh, onPairAgain = onPairAgain) }
            }
            item {
                Text(
                    "Devices FLTR has seen in the last 30 days. Tap one to name it or choose who it belongs to.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            if (devices.isEmpty()) {
                item {
                    Illustrated(
                        title = "No devices yet",
                        body = "Devices show up here once they use the internet through FLTR. Pull down to check again.",
                    )
                }
            }
            // The router isn't anyone's device and has nothing to set: left out.
            items(devices, key = { it.ip + (it.mac ?: "") }) { device ->
                DeviceCard(device, state.session(device.session), onClick = { assigning = device })
            }
        }
    }

    assigning?.let { device ->
        AssignSheet(
            device = device,
            session = state.session(device.session),
            onSignOut = { assigning = null; onSignOut(it) },
            onExtend = { se, until -> assigning = null; onExtend(se, until) },
            users = state.users,
            onAssign = { body, user, name -> assigning = null; onAssign(device, body, user, name) },
            onAddPerson = { body, name -> assigning = null; onAddPerson(body, name) },
            onRename = { name -> assigning = null; onRename(device, name) },
            onDismiss = { assigning = null },
        )
    }
}

@Composable
private fun DeviceCard(device: SeenDevice, session: SignInSession?, onClick: () -> Unit) {
    StickerCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    Icons.Rounded.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp),
                )
            }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    device.title ?: "Unknown device",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    // With a name as the title, still show the software it runs.
                    listOfNotNull(device.clientLabel.takeIf { device.name != null }, device.ip, device.mac)
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val active = device.isActive
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = if (active) FltrTheme.colors.good else MaterialTheme.colorScheme.onSurfaceVariant)) {
                            append(
                                if (active) "● Active now"
                                else parseTime(device.lastSeen)?.let { "Last seen ${formatRelative(it)}" } ?: "Not active",
                            )
                        }
                        device.host?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.size(8.dp))
            when {
                device.held -> Pill(
                    "Waiting to sign in",
                    container = FltrTheme.colors.warnContainer,
                    content = FltrTheme.colors.onWarnContainer,
                )
                session?.kind == SignInSession.KIND_GUEST -> Pill("Guest: ${session.guest}")
                device.user != null -> PersonAvatar(device.user, size = 36.dp)
                session?.kind == SignInSession.KIND_PARENT -> Pill("Parent")
                else -> Pill("Unassigned")
            }
        }
    }
}

/** Who a signed-in device is signed in as, until when, and what a parent can do about it. */
@Composable
private fun SessionBox(se: SignInSession, onSignOut: (SignInSession) -> Unit, onExtend: (SignInSession, Instant) -> Unit) {
    val guest = se.kind == SignInSession.KIND_GUEST
    val end = parseTime(se.end)
    val latest = parseTime(se.latest)
    var extending by remember { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                if (guest) "Guest: ${se.guest}" else "Signed in as ${se.user?.let(::displayName)}",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                (end?.let { "Until ${formatUntil(it)}" } ?: "") +
                    if (guest) ". Only adult content, malware, scams and ways around FLTR are blocked." else ", with ${se.user?.let(::displayName)}'s limits.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { onSignOut(se) }) { Text("Sign out") }
                if (guest && end != null && latest != null && latest.isAfter(end)) {
                    OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { extending = true }) { Text("Stay longer") }
                }
            }
        }
    }
    if (extending && end != null && latest != null) {
        // A day more, or as long as FLTR allows.
        val choices = listOf(
            "One more day" to minOf(end.plus(java.time.Duration.ofDays(1)), latest),
            "As long as allowed (${formatUntil(latest)})" to latest,
        ).distinctBy { it.second }
        AlertDialog(
            onDismissRequest = { extending = false },
            title = { Text("Let ${se.guest} stay longer") },
            text = {
                Column {
                    choices.forEach { (label, until) ->
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { extending = false; onExtend(se, until) }) { Text(label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { extending = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignSheet(
    device: SeenDevice,
    session: SignInSession?,
    onSignOut: (SignInSession) -> Unit,
    onExtend: (SignInSession, Instant) -> Unit,
    users: List<FltrUser>,
    onAssign: (body: DeviceBody, userName: String, name: String) -> Unit,
    onAddPerson: (body: DeviceBody, name: String?) -> Unit,
    onRename: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var byMac by remember { mutableStateOf(device.mac != null) }
    var name by rememberSaveable { mutableStateOf(device.name.orEmpty()) }
    val renamed = name.trim() != device.name.orEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .imePadding()
        ) {
            Text("Whose device is this?", style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(device.clientLabel, device.ip, device.mac).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (device.held) {
                Text(
                    "It's waiting to sign in at my.fltr.us, with no internet until then. Give it to someone below to let it in for good.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FltrTheme.colors.warn,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            session?.takeIf { it.kind != SignInSession.KIND_PARENT }?.let { se -> SessionBox(se, onSignOut, onExtend) }
            Spacer(Modifier.height(12.dp))
            DeviceNameField(name, onChange = { name = it }, label = "Device name")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Saved on FLTR, so every paired phone sees it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (renamed) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { onRename(name) }) {
                        Text(if (name.isBlank()) "Remove name" else "Save name only")
                    }
                }
            }
            if (device.mac != null) {
                Spacer(Modifier.height(16.dp))
                Text("Recognize it by", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(byMac, { byMac = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("MAC address") }
                    SegmentedButton(!byMac, { byMac = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("IP address") }
                }
                if (byMac && device.privateMac) {
                    PrivateAddressNote(Modifier.padding(top = 8.dp))
                } else {
                    Text(
                        if (byMac) "Best for most devices. It must keep the same MAC address on this Wi-Fi."
                        else "Use this if the device changes its MAC address. Give it a fixed IP in your router.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            if (users.isNotEmpty()) {
                Text(
                    if (renamed && name.isNotBlank()) "Tap a person to save the name and give it to them" else "Tap a person to give it to them",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(6.dp))
            }
            users.forEach { user ->
                val current = device.user == user.name
                ListItem(
                    headlineContent = { Text(displayName(user.name)) },
                    leadingContent = { PersonAvatar(user.name, size = 36.dp) },
                    trailingContent = { if (current) Pill("Current") },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .then(
                            when {
                                // Already theirs: tapping only saves a changed name.
                                current && renamed -> Modifier.clickable { onRename(name) }
                                current -> Modifier
                                else -> Modifier.clickable { onAssign(device.toBody(preferMac = byMac), user.name, name) }
                            }
                        ),
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = { onAddPerson(device.toBody(preferMac = byMac), name.trim().takeIf { renamed && it.isNotEmpty() }) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Someone new")
            }
        }
    }
}
