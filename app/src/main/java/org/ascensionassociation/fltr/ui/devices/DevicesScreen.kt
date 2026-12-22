package org.ascensionassociation.fltr.ui.devices

import org.ascensionassociation.fltr.ui.lock.AppLock
import org.ascensionassociation.fltr.data.suggestedOwner
import org.ascensionassociation.fltr.data.kind
import org.ascensionassociation.fltr.data.description
import org.ascensionassociation.fltr.data.DeviceKind
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material.icons.rounded.Sensors
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.util.sharedUserName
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
import androidx.compose.ui.platform.LocalContext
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
    onBlock: (SeenDevice, Boolean) -> Unit = { _, _ -> },
    /** Removes a device that came by once from the list. */
    onForget: (SeenDevice) -> Unit = {},
    /** Marks a device as smart home gear, or not; again = true: "It's really this device". */
    onSmartHome: (SeenDevice, on: Boolean, again: Boolean) -> Unit = { _, _, _ -> },
    /** Allows a site on one device only, or takes it back. */
    onAllowOnDevice: (SeenDevice, domain: String, allow: Boolean) -> Unit = { _, _, _ -> },
    /** The latest blocks, for a smart home device's sheet. */
    loadBlocks: suspend () -> List<BlockEntry> = { emptyList() },
    /** Makes a device a shared one (the living room TV), called the label given. */
    onShared: (SeenDevice, label: String) -> Unit = { _, _ -> },
    /** Says a smart home or shared device is really itself, after an impostor alert. */
    onTrust: (SeenDevice) -> Unit = {},
    /** The parent tapped "Got it" on the guide: it's then behind the info button by the title. */
    guideHidden: Boolean = false,
    onHideGuide: () -> Unit = {},
) {
    var assigning by remember { mutableStateOf<SeenDevice?>(null) }
    val now = Instant.now()
    // Just connected first (that's the one a parent just switched on), then active, then most recent.
    val devices = state.devices.filterNot { it.router }
        .sortedWith(compareByDescending<SeenDevice> { it.justConnected(now) }.thenByDescending { it.isActive })
    val suggestions = devices.associateWith { it.suggestedOwner(state.users) }
    // What needs a parent: waiting to sign in, blocked, maybe posing as a smart
    // home device, or nobody's yet but just connected or likely someone's.
    val attention = devices.filter {
        it.held || it.blocked || it.impostor || it.keptSince != null ||
            (it.user == null && !it.smartHome && (it.justConnected(now) || suggestions[it] != null))
    }
    val byPerson = state.users.mapNotNull { u ->
        devices.filter { it.user == u.name && it !in attention }.takeIf { it.isNotEmpty() }?.let { u to it }
    }
    val assigned = byPerson.flatMap { it.second }.toSet()
    val smartHome = devices.filter { it.smartHome && it !in attention && it !in assigned }
    val others = devices.filter { it !in attention && it !in assigned && it !in smartHome }
    val assign = { device: SeenDevice, user: FltrUser ->
        onAssign(device, device.toBody(preferMac = device.mac != null), user.name, device.name.orEmpty())
    }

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
            if (!guideHidden && others.size + attention.count { it.user == null } > 0) {
                item(key = "guide") { SetupGuide(hasPeople = state.users.isNotEmpty(), onHide = onHideGuide) }
            }
            if (devices.isEmpty()) {
                item {
                    Illustrated(
                        title = "No devices yet",
                        body = "Devices show up here once they use the internet through FLTR. Pull down to check again.",
                    )
                }
            }
            if (attention.isNotEmpty()) {
                item(key = "h-attention") { GroupTitle("Needs a look") }
                items(attention, key = { "a" + it.ip + (it.mac ?: "") }) { device ->
                    DeviceCard(
                        device, state.session(device.session), now,
                        suggestion = suggestions[device],
                        onAccept = { u -> assign(device, u) },
                        onClick = { assigning = device },
                    )
                }
            }
            // Not anyone's yet, right below what needs a look: a parent sorts these out first.
            if (others.isNotEmpty()) {
                item(key = "h-others") {
                    Column(Modifier.padding(top = 8.dp, bottom = 2.dp)) {
                        Text("Not anyone's yet (${others.size})", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "No screen time limits apply. That's fine for printers and grown-ups' devices; tap one to give it to someone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(others, key = { "o" + it.ip + (it.mac ?: "") }) { device ->
                    DeviceCard(device, state.session(device.session), now, onClick = { assigning = device })
                }
            }
            byPerson.forEach { (user, list) ->
                item(key = "h-" + user.name) {
                    GroupTitle(if (user.shared) "${displayName(user.name)} · shared" else "${displayName(user.name)}'s devices")
                }
                items(list, key = { "u" + it.ip + (it.mac ?: "") }) { device ->
                    DeviceCard(device, state.session(device.session), now, onClick = { assigning = device })
                }
            }
            if (smartHome.isNotEmpty()) {
                item(key = "h-smart") {
                    Column(Modifier.padding(top = 8.dp, bottom = 2.dp)) {
                        Text("Smart home", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "No bedtime or limits. Each can reach only the sites it used in its first week, so copying its address gets no one anywhere.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(smartHome, key = { "s" + it.ip + (it.mac ?: "") }) { device ->
                    DeviceCard(device, state.session(device.session), now, onClick = { assigning = device })
                }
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
            onBlock = { on -> assigning = null; onBlock(device, on) },
            onForget = { assigning = null; onForget(device) },
            onSmartHome = { on, again -> assigning = null; onSmartHome(device, on, again) },
            onShared = { label -> assigning = null; onShared(device, label) },
            onTrust = { assigning = null; onTrust(device) },
            owner = state.users.firstOrNull { it.name == device.user },
            onAllowOnDevice = { domain, allow -> onAllowOnDevice(device, domain, allow) },
            loadBlocks = loadBlocks,
            onDismiss = { assigning = null },
        )
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
}

/**
 * How to tell which device is whose, for a family with many devices: only
 * the children's need a person, and the devices can say whose they are.
 */
@Composable
private fun SetupGuide(hasPeople: Boolean, onHide: () -> Unit) {
    StickerCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
        Text(GUIDE_TITLE, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        GuideText(hasPeople, MaterialTheme.colorScheme.onPrimaryContainer)
        TextButton(shape = MaterialTheme.shapes.small, onClick = onHide, modifier = Modifier.align(Alignment.End)) { Text("Got it") }
    }
}

private const val GUIDE_TITLE = "Find each child's devices"

@Composable
private fun GuideText(hasPeople: Boolean, color: androidx.compose.ui.graphics.Color) {
    Text(
        (if (hasPeople) "" else "First add each child on the Family tab. ") +
            "Only devices you give to someone get screen time limits; the rest can stay as they are. Two easy ways to find a device:",
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = Modifier.padding(top = 4.dp),
    )
    Text(
        "• On the child's phone or tablet, open my.fltr.us and tap “Is this your device?”. You'll get a request to confirm.\n" +
            "• Or turn the device's Wi-Fi off and on: it shows up at the top as Just connected.",
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** The guide again, from the info button by the Devices title, once it's been put away. */
@Composable
fun DevicesGuideDialog(hasPeople: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
        title = { Text(GUIDE_TITLE) },
        text = { Column { GuideText(hasPeople, MaterialTheme.colorScheme.onSurfaceVariant) } },
        confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Got it") } },
    )
}

/** The icon for a kind of device. */
fun DeviceKind.icon(): ImageVector = when (this) {
    DeviceKind.Phone -> Icons.Rounded.Smartphone
    DeviceKind.Tablet -> Icons.Rounded.TabletAndroid
    DeviceKind.Computer -> Icons.Rounded.Computer
    DeviceKind.Tv -> Icons.Rounded.Tv
    DeviceKind.Console -> Icons.Rounded.SportsEsports
    DeviceKind.Speaker -> Icons.Rounded.Speaker
    DeviceKind.Watch -> Icons.Rounded.Watch
    DeviceKind.Printer -> Icons.Rounded.Print
    DeviceKind.Camera -> Icons.Rounded.Videocam
    DeviceKind.SmartHome -> Icons.Rounded.Lightbulb
    DeviceKind.Unknown -> Icons.Rounded.Devices
}

@Composable
private fun DeviceCard(
    device: SeenDevice,
    session: SignInSession?,
    now: Instant,
    suggestion: FltrUser? = null,
    onAccept: (FltrUser) -> Unit = {},
    onClick: () -> Unit,
) {
    StickerCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    device.kind.icon(),
                    contentDescription = device.kind.label,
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
                // What it is, in words; its addresses are in the sheet's details.
                Text(
                    device.description.ifEmpty { device.ip },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val just = device.justConnected(now)
                val active = device.isActive
                Text(
                    buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = when {
                                    just -> MaterialTheme.colorScheme.primary
                                    active -> FltrTheme.colors.good
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (just) FontWeight.Bold else null,
                            )
                        ) {
                            append(
                                when {
                                    just -> "● Just connected"
                                    active -> "● Active now"
                                    else -> parseTime(device.lastSeen)?.let { "Last seen ${formatRelative(it)}" } ?: "Not active"
                                }
                            )
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.size(8.dp))
            when {
                device.blocked -> Pill(
                    "Blocked",
                    container = MaterialTheme.colorScheme.errorContainer,
                    content = MaterialTheme.colorScheme.onErrorContainer,
                )
                device.impostor -> Pill(
                    "Not itself?",
                    container = MaterialTheme.colorScheme.errorContainer,
                    content = MaterialTheme.colorScheme.onErrorContainer,
                )
                device.keptSince != null -> Pill(
                    "Kept to its usual sites",
                    container = FltrTheme.colors.warnContainer,
                    content = MaterialTheme.colorScheme.onSurface,
                )
                device.smartHome -> Pill(if (device.locked) "Locked to its sites" else "Learning its sites")
                device.held -> Pill(
                    "Waiting to sign in",
                    container = FltrTheme.colors.warnContainer,
                    content = FltrTheme.colors.onWarnContainer,
                )
                session?.kind == SignInSession.KIND_GUEST -> Pill("Guest: ${session.guest}")
                device.user != null -> PersonAvatar(device.user, size = 36.dp)
                session?.kind == SignInSession.KIND_PARENT -> Pill("Parent")
                suggestion != null -> {}
                else -> Pill("Not anyone's")
            }
        }
        // A likely owner from its name ("Bens-iPhone"): one tap to confirm.
        if (suggestion != null && !device.blocked) {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                PersonAvatar(suggestion.name, size = 28.dp)
                Spacer(Modifier.size(8.dp))
                Text(
                    "Looks like ${displayName(suggestion.name)}'s",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(shape = MaterialTheme.shapes.small, onClick = { onAccept(suggestion) }) { Text("Yes") }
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
    onBlock: (Boolean) -> Unit,
    onForget: () -> Unit,
    onSmartHome: (on: Boolean, again: Boolean) -> Unit,
    onAllowOnDevice: (domain: String, allow: Boolean) -> Unit,
    loadBlocks: suspend () -> List<BlockEntry>,
    onShared: (label: String) -> Unit,
    onTrust: () -> Unit,
    /** Who it belongs to, if anyone: a person or a shared device. */
    owner: FltrUser?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var confirmShared by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var confirmSmartHome by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }
    // Any device but the router, which is back on the list at once. Someone's
    // device, a blocked one or a signed-in one is first let go of (see
    // FltrViewModel.forgetDevice), as the confirmation says.
    val forgettable = !device.router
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
            Text(device.title ?: "Whose device is this?", style = MaterialTheme.typography.titleLarge)
            device.description.takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TechnicalDetails(device)
            if (device.blocked) {
                Text(
                    "Blocked: it has no internet until you let it back online below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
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
            if (device.smartHome) {
                SmartHomeSection(device, loadBlocks, onAllowOnDevice, onTrust = onTrust)
            } else if (device.impostor) {
                Spacer(Modifier.height(12.dp))
                ImpostorNotice(
                    owner?.takeIf { it.shared }?.let { "It still gets ${displayName(it.name)}'s bedtime and limits." } ?: "",
                    onTrust,
                )
            }
            Spacer(Modifier.height(16.dp))
            if (users.isNotEmpty() && !device.smartHome) {
                Text(
                    if (renamed && name.isNotBlank()) "Tap a person to save the name and give it to them" else "Tap a person to give it to them",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(6.dp))
            }
            val likely = device.suggestedOwner(users)
            if (!device.smartHome) users.forEach { user ->
                val current = device.user == user.name
                ListItem(
                    headlineContent = { Text(displayName(user.name)) },
                    leadingContent = { PersonAvatar(user.name, size = 36.dp) },
                    trailingContent = {
                        when {
                            current -> Pill("Current")
                            likely == user -> Pill("Likely")
                        }
                    },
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
            if (!device.smartHome) {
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
            // Shared devices and smart home gear go by MAC address, like blocking.
            if (device.mac != null && !device.router && !device.smartHome && owner?.shared != true) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = { confirmShared = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Rounded.Tv, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("It's a shared device")
                }
                Text(
                    "For the living room TV or a family computer: a bedtime and limits of its own, whoever uses it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (device.mac != null && !device.router && owner?.shared != true) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        // It's no longer kept to its usual sites then: ask for the phone's unlock again.
                        if (device.smartHome) AppLock.get(context).confirm(context, "Not a smart home device") { onSmartHome(false, false) }
                        else confirmSmartHome = true
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Rounded.Sensors, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (device.smartHome) "Not a smart home device" else "It's a smart home device")
                }
                Text(
                    if (device.smartHome) "Makes it an ordinary device again, and forgets the sites it learned."
                    else "For a thermostat, camera, doorbell or speaker: no bedtime or limits, and after a week it can reach only its usual sites.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            // Blocking goes by MAC address: without one there's nothing to block.
            if (device.mac != null) {
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))
                if (device.blocked) {
                    OutlinedButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = { onBlock(false) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Let it back online") }
                } else {
                    val danger = MaterialTheme.colorScheme.error
                    OutlinedButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = { confirmBlock = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = danger),
                        border = BorderStroke(1.5.dp, danger),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Block from the internet")
                    }
                    Text(
                        "For a device you don't recognize, or that shouldn't be online at all.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            if (forgettable) {
                Spacer(Modifier.height(if (device.mac != null) 16.dp else 20.dp))
                if (device.mac == null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = { confirmForget = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Remove from list")
                }
                Text(
                    "For a guest's device or one that came by once. If it comes back, it shows up again as new.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text("Remove ${device.title ?: "this device"}?") },
            text = {
                val first = listOfNotNull(
                    device.user?.let { "It's taken off ${displayName(it)}, so their limits no longer apply to it." },
                    session?.let { "It's signed out of FLTR's sign-in page." },
                    if (device.blocked) "Its block is lifted." else null,
                )
                Text(
                    (first.joinToString(" ") + " ").trimStart() +
                        "It leaves the list" + (if (device.name != null) ", and its name is forgotten" else "") +
                        ". It isn't blocked: if it uses your internet again, it shows up as a new device" +
                        (if (device.user != null || device.blocked) ", with FLTR's defaults only." else "."),
                )
            },
            confirmButton = {
                Button(shape = MaterialTheme.shapes.small, onClick = {
                    // Removing a smart home device frees it from its usual sites too, so it asks for the unlock as well.
                    if (device.smartHome) AppLock.get(context).confirm(context, "Remove from list") { confirmForget = false; onForget() }
                    else { confirmForget = false; onForget() }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmForget = false }) { Text("Cancel") } },
        )
    }
    if (confirmShared) {
        // The name typed in the sheet, if any: it isn't asked for again.
        val typed = name.trim()
        var label by rememberSaveable { mutableStateOf(typed.ifEmpty { device.title.orEmpty() }) }
        AlertDialog(
            onDismissRequest = { confirmShared = false },
            icon = { Icon(Icons.Rounded.Tv, contentDescription = null) },
            title = { Text(if (typed.isEmpty()) "Make it a shared device?" else "Make $typed a shared device?") },
            text = {
                Column {
                    Text(
                        listOfNotNull(
                            device.user?.let { "It's taken off ${displayName(it)}." },
                            "It gets its own bedtime, 10:30 PM to 4:30 AM to start, and no daily limit: change either on its page in Family. " +
                                "Copying its address gets no one past that bedtime, and FLTR tells you if something seems to be posing as it.",
                        ).joinToString(" "),
                    )
                    if (typed.isEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        DeviceNameField(label, onChange = { label = it }, label = "Call it")
                    }
                }
            },
            confirmButton = {
                Button(
                    shape = MaterialTheme.shapes.small,
                    enabled = sharedUserName(label).isNotEmpty(),
                    onClick = { confirmShared = false; onShared(label) },
                ) { Text("Make it shared") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmShared = false }) { Text("Cancel") } },
        )
    }
    if (confirmSmartHome) {
        AlertDialog(
            onDismissRequest = { confirmSmartHome = false },
            icon = { Icon(Icons.Rounded.Sensors, contentDescription = null) },
            title = { Text("Is ${device.title ?: "this device"} a smart home device?") },
            text = {
                Text(
                    listOfNotNull(
                        device.user?.let { "It's taken off ${displayName(it)}, so their limits no longer apply to it." },
                        "It gets no bedtime or limits. For a week FLTR learns the sites it uses, then it can reach only those and any you allow, " +
                            "so no one can copy its address to get around FLTR. FLTR also tells you if something else seems to be posing as it.",
                        "Not for TVs, consoles or computers: people use those.",
                    ).joinToString(" "),
                )
            },
            confirmButton = {
                Button(shape = MaterialTheme.shapes.small, onClick = { confirmSmartHome = false; onSmartHome(true, false) }) { Text("Yes, it is") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmSmartHome = false }) { Text("Cancel") } },
        )
    }
    if (confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            icon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Block ${device.title ?: "this device"}?") },
            text = {
                Text(
                    "It won't reach the internet at all, whoever it belongs to, until you let it back online here. " +
                        if (device.privateMac) "It uses a private Wi-Fi address, so it could come back under a new one: " +
                            "turn on Sign-in for new devices in Settings to keep new devices off until you let them in."
                        else "If it's an unknown device, also consider changing your Wi-Fi password."
                )
            },
            confirmButton = {
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = { confirmBlock = false; onBlock(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Block") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmBlock = false }) { Text("Cancel") } },
        )
    }
}

/** What only a technical eye needs, folded away: addresses and what the device reports. */
@Composable
private fun TechnicalDetails(device: SeenDevice) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Technical details",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
    if (open) {
        listOfNotNull(
            "IP address" to device.ip,
            device.mac?.let { "MAC address" to it + if (device.privateMac) " (private)" else "" },
            device.hostname?.let { "Host name" to it },
            device.deviceName?.let { "Calls itself" to it },
            device.model?.let { "Model" to it },
            device.manufacturer?.let { "Maker" to it },
            device.os?.let { "System" to it },
            device.clientLabel?.let { "Software" to it },
            device.host?.let { "Last site" to it },
        ).forEach { (label, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(0.35f),
                )
                Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.65f))
            }
        }
    }
}
