package org.ascensionassociation.fltr.ui.appliance

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Public
import org.ascensionassociation.fltr.protect.ProtectState
import org.ascensionassociation.fltr.protect.ProtectService
import org.ascensionassociation.fltr.data.AdminPhone
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.QrCode2
import androidx.fragment.app.FragmentActivity
import org.ascensionassociation.fltr.ui.lock.AppLock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import kotlinx.coroutines.delay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material.icons.rounded.Check
import org.ascensionassociation.fltr.data.RemoteStatus
import org.ascensionassociation.fltr.data.ProtocolList
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import org.ascensionassociation.fltr.BuildConfig
import org.ascensionassociation.fltr.data.FltrStatus
import org.ascensionassociation.fltr.data.Ipv6Offer
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.Pairing
import org.ascensionassociation.fltr.data.Protection
import org.ascensionassociation.fltr.alerts.AlertPrefs
import org.ascensionassociation.fltr.ui.theme.ThemePrefs
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.ui.HomeState
import org.ascensionassociation.fltr.ui.components.Astronaut
import org.ascensionassociation.fltr.ui.components.Pill
import org.ascensionassociation.fltr.ui.components.ProblemBanner
import org.ascensionassociation.fltr.ui.components.SectionTitle
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.formatClock
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatDuration
import org.ascensionassociation.fltr.util.formatUptime
import org.ascensionassociation.fltr.util.formatRelative

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplianceScreen(
    state: HomeState,
    pairing: Pairing,
    contentPadding: PaddingValues,
    onRefresh: () -> Unit,
    onPairAgain: () -> Unit,
    onForget: () -> Unit,
    onLoadProtocols: () -> Unit,
    onSaveProtocols: (list: List<String>?, onDone: () -> Unit) -> Unit,
    onLoadAllowlist: () -> Unit,
    onAllowSite: (domain: String, onDone: () -> Unit) -> Unit,
    onUnallowSite: (domain: String) -> Unit,
    onSetTimeZone: (name: String) -> Unit,
    onSetSignIn: (Boolean) -> Unit = {},
    onSetIpv6Blocked: (Boolean) -> Unit = {},
    onSetOisdBig: (Boolean) -> Unit = {},
    onSetThreatAlerts: (Boolean) -> Unit = {},
    onSetRemoteAccess: (Boolean) -> Unit = {},
    onCheckRemote: () -> Unit = {},
    onRemovePhone: (AdminPhone) -> Unit = {},
    onInvitePhone: (onLink: (String?) -> Unit) -> Unit = {},
    onResetAppliance: () -> Unit = {},
    onOpenProtect: () -> Unit = {},
) {
    LaunchedEffect(Unit) {
        onLoadAllowlist()
        onLoadProtocols() // what's in each screen time category, for its summary
    }
    var confirmForget by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    // Not saveable: after the app has been away, the unlock is asked for again.
    var showPairCode by remember { mutableStateOf(false) }
    var pairLink by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<AdminPhone?>(null) }
    val context = LocalContext.current
    // Away from home, changes that weaken protection or cut people off ask for the phone's unlock first,
    // in case the phone isn't in its parent's hands.
    val away = state.remote?.away == true
    val confirmAway: (String, () -> Unit) -> Unit = { title, action ->
        val activity = context as? FragmentActivity
        if (!away || activity == null) action()
        else AppLock.get(activity).authenticate(activity, title) { error -> if (error == null) action() }
    }
    // Pull down to load the appliance's status again (e.g. its version after an update).
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.problem?.let { problem ->
                item { ProblemBanner(problem, onRetry = onRefresh, onPairAgain = onPairAgain) }
            }
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Astronaut(Modifier.widthIn(max = 160.dp).fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text("Your FLTR appliance", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        pairing.displayHost,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // FLTR 0.2.26 and later report their version.
                    val appliance = state.status?.let { it.version ?: "older than 0.2.26" }
                    Text(
                        listOfNotNull(appliance?.let { "Appliance $it" }, "App ${BuildConfig.VERSION_NAME}").joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (state.status != null && state.status.version == null) {
                        Text(
                            "The appliance updates itself within a few minutes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    state.lastUpdated?.let {
                        Text(
                            "Updated ${formatRelative(it, Instant.now())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            state.status?.let { status ->
                // The router isn't listed with the devices; its address is here for reference.
                val router = state.devices.firstOrNull { it.router }?.ip
                status.protection?.ipv6?.let { offer -> item { Ipv6Card(offer, state.devices, router) } }
                item { StatusCard(status, router, pairing.address) }
            }
            item {
                ConnectionCard(
                    onPairPhone = {
                        // The code carries the token: ask for the phone's unlock again before showing it.
                        val activity = context as? FragmentActivity
                        val show = {
                            pairLink = null
                            showPairCode = true
                            onInvitePhone { link -> if (link == null) showPairCode = false else pairLink = link }
                        }
                        if (activity == null) {
                            show()
                        } else {
                            AppLock.get(activity).authenticate(activity, "Show the pairing code") { error ->
                                if (error == null) show()
                            }
                        }
                    },
                )
            }
            state.phones?.let { phones -> item { AdminPhonesCard(phones, state.devices, onRemove = { removing = it }) } }
            state.remote?.takeIf { it.available }?.let { remote ->
                item { RemoteAccessCard(remote, pairing.away?.peerId, onSetRemoteAccess, onCheckRemote) }
            }
            item { HouseholdPageCard(https = state.status?.pageHttps == true) }
            state.signIn?.let { on ->
                item {
                    SignInCard(on, state.users.any { it.hasPin }) { v ->
                        if (v) onSetSignIn(true) else confirmAway("Turn off sign-in") { onSetSignIn(false) }
                    }
                }
            }
            state.ipv6Blocked?.let { blocked ->
                item {
                    Ipv6BlockCard(blocked) { v ->
                        if (v) onSetIpv6Blocked(true) else confirmAway("Allow IPv6") { onSetIpv6Blocked(false) }
                    }
                }
            }
            state.oisdBig?.let { big ->
                item {
                    OisdCard(big) { v ->
                        if (v) onSetOisdBig(true) else confirmAway("Block only basic ads") { onSetOisdBig(false) }
                    }
                }
            }
            state.threatAlerts?.let { on ->
                item {
                    ThreatAlertsCard(on) { v ->
                        if (v) onSetThreatAlerts(true) else confirmAway("Stop watching for hacked devices") { onSetThreatAlerts(false) }
                    }
                }
            }
            state.allowlist?.let { list -> item { AllowedSitesCard(list, onAllowSite, onUnallowSite) } }
            state.status?.takeIf { it.timezone != null }?.let { status ->
                item { TimeCard(status, state.lastUpdated, onSetTimeZone) }
            }
            item { ProtectPhoneCard(onOpenProtect) }
            item { NotificationsCard() }
            item { AppearanceCard() }
            state.status?.let { status ->
                item { ScreenTimeCard(status, state.protocols, onChange = { onLoadProtocols(); choosing = true }) }
            }
            item { DangerZoneCard(onForget = { confirmForget = true }) }
            item { AboutCard() }
        }
    }

    if (choosing) {
        ManagedAppsSheet(
            protocols = state.protocols,
            unsupported = state.protocolsUnsupported,
            onSave = { list -> onSaveProtocols(list) { choosing = false } },
            onDismiss = { choosing = false },
        )
    }

    if (showPairCode) {
        PairPhoneDialog(pairLink, invited = pairing.phoneId != null, onDismiss = { showPairCode = false })
    }

    removing?.let { phone ->
        val name = phoneTitle(phone, state.devices)
        AlertDialog(
            onDismissRequest = { removing = null },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Remove $name?") },
            text = {
                Text(
                    "It can no longer manage FLTR, at home or away. The other phones stay paired. " +
                        "To manage FLTR again, it pairs again with a QR code."
                )
            },
            confirmButton = {
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = { removing = null; confirmAway("Remove $name") { onRemovePhone(phone) } },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { removing = null }) { Text("Cancel") } },
        )
    }

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Forget this FLTR appliance?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Forget on this phone: this phone stops managing FLTR until you pair it again. FLTR keeps all of its settings."
                    )
                    Text(
                        "Reset for a new owner: FLTR erases its people, rules and activity, and unpairs every phone. " +
                            "Use this before you sell or give it away."
                    )
                    OutlinedButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = { confirmForget = false; onForget() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Forget on this phone") }
                    Button(
                        shape = MaterialTheme.shapes.small,
                        onClick = { confirmForget = false; confirmReset = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Reset for a new owner") }
                }
            },
            confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmForget = false }) { Text("Cancel") } },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Erase FLTR for a new owner?") },
            text = {
                Text(
                    "FLTR erases its people, rules, device names, allowed sites, allowance use and activity, and unpairs every phone, " +
                        "other parents' too. This can't be undone. FLTR then restarts, ready for its new owner to pair."
                )
            },
            confirmButton = {
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = { confirmReset = false; confirmAway("Erase FLTR for a new owner") { onResetAppliance() } },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Erase and reset") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StatusCard(status: FltrStatus, router: String?, appliance: String) {
    StickerCard(Modifier.fillMaxWidth()) {
        Text("Protection", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        status.protection?.let { prot ->
            // Only when it's bad news: protected is the normal case.
            if (prot.unprotected) {
                Text(
                    prot.message.ifEmpty { "FLTR isn't protecting your home network." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = FltrTheme.colors.warn,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Fact("Devices active", "${prot.devicesActive} in the last 15 minutes")
        }
        router?.let { Fact("Your router", it) }
        Fact("Your FLTR appliance", appliance)
        status.tlsKeyExchange?.let { kx ->
            val pq = kx.contains("MLKEM", ignoreCase = true)
            Fact("Encryption", if (pq) "Post-quantum ($kx)" else kx, warn = !pq)
        }
        val onFor = status.applianceUptimeSeconds
        if (onFor != null) {
            // FLTR restarts with each update, so its own uptime isn't how long the appliance has been on.
            Fact("On for", formatUptime(onFor))
            Fact("FLTR started", "${formatUptime(status.uptimeSeconds)} ago")
        } else {
            Fact("Running for", formatUptime(status.uptimeSeconds))
        }
        parseTime(status.nextReset)?.let { Fact("Daily time resets", formatClock(it)) }
    }
}

/**
 * The apps and categories whose time counts toward each person's daily
 * time (the appliance's protocol list). Anything else isn't counted or
 * limited. Everything starts counted, so the card shows the exceptions,
 * once [protocols] (the categories' contents) is loaded.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScreenTimeCard(status: FltrStatus, protocols: ProtocolList?, onChange: () -> Unit) {
    val extra = FltrTheme.colors
    val cover = remember(status.protocols, protocols) {
        protocols?.let { coverage(status.protocols, familyCategories(it.categories)) }?.takeIf { it.isNotEmpty() }
    }
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Screen time categories", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            "Time on these kinds of apps counts toward each person's daily time, and they're blocked when it runs out. " +
                "FLTR starts with all of them except Calls, so children can always call home. Untick any you don't want counted or limited.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
        )
        if (cover == null) {
            // Not loaded yet, or an appliance without categories: what's in effect, as it is.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                status.protocols.forEach {
                    Pill(entryLabel(it), container = extra.goodContainer, content = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        } else {
            val counted = cover.filter { it.all }
            val partly = cover.filter { !it.all && !it.none }
            val off = cover.filter { it.none }
            Pill(
                if (counted.size == cover.size) "All ${cover.size} kinds of apps counted"
                else "${counted.size} of ${cover.size} kinds of apps counted",
                container = extra.goodContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
                icon = Icons.Rounded.Check,
            )
            if (counted.size == cover.size) {
                Text(
                    cover.take(5).joinToString(", ") { it.category.label } + (if (cover.size > 5) " and ${cover.size - 5} more." else "."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (partly.isNotEmpty()) {
                CoverageGroup("Partly counted") {
                    partly.forEach {
                        Pill(
                            "${it.category.label} (${it.counted} of ${it.category.protocols.size})",
                            container = extra.warnContainer,
                            content = extra.onWarnContainer,
                        )
                    }
                }
            }
            if (off.isNotEmpty()) {
                CoverageGroup("Untracked") {
                    off.forEach { Pill(it.category.label) }
                }
            }
        }
        Button(shape = MaterialTheme.shapes.small, onClick = onChange, modifier = Modifier.padding(top = 12.dp)) {
            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Change categories")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoverageGroup(title: String, pills: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { pills() }
}

/** FLTR's page for everyone at home, which opens in the browser (on the home network). */
@Composable
private fun HouseholdPageCard(https: Boolean) {
    val uri = LocalUriHandler.current
    StickerCard(Modifier.fillMaxWidth(), onClick = { runCatching { uri.openUri(if (https) "https://my.fltr.us" else "http://my.fltr.us") } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Household page", style = MaterialTheme.typography.titleMedium)
                Text("my.fltr.us", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open", tint = MaterialTheme.colorScheme.primary)
        }
        Text(
            "Anyone at home can open it to see what FLTR does for their device, and ask you to unblock a site or for more time.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        // Android 17 keeps apps off the home network until they're allowed to
        // reach it; browsers then fail with a vague error (ERR_TOO_MANY_RETRIES).
        Text(
            "Won't open on an Android phone? In the phone's Settings, go to Apps, then the browser, then Permissions, " +
                "and allow Nearby devices.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/**
 * Sign-in for new devices: phones, tablets and laptops with a private Wi-Fi
 * address that aren't anyone's wait at FLTR's page until someone signs in
 * with a PIN, or a parent lets them in as a guest.
 */
@Composable
private fun SignInCard(on: Boolean, anyPin: Boolean, onSet: (Boolean) -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Sign-in for new devices", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = onSet)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "A phone, tablet or laptop that uses a private Wi-Fi address and isn't anyone's yet gets no internet until it signs in " +
                "at my.fltr.us: someone picks their name and types their PIN, or asks you to let them in as a guest. " +
                "Consoles, TVs and smart home devices are never asked, and neither is this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (on && !anyPin) {
            Text(
                "Nobody has a PIN yet, so only Guest is offered. Set one on each person's page.",
                style = MaterialTheme.typography.bodyMedium,
                color = FltrTheme.colors.warn,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/**
 * Block IPv6: on by default (appliance 0.4.0 and newer), FLTR blocks IPv6
 * on the whole home network, and devices use IPv4; off, it filters IPv6
 * like IPv4.
 */
@Composable
private fun Ipv6BlockCard(blocked: Boolean, onSet: (Boolean) -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Block IPv6", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = blocked, onCheckedChange = onSet)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (blocked) {
                "IPv6 is blocked on your home network, so devices use IPv4. Turn this off to let IPv6 through again; FLTR filters it like IPv4."
            } else {
                "FLTR filters IPv6 like IPv4. Turn this on to block IPv6 on your whole home network instead, so devices use IPv4."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Block malware and trackers: on by default (appliance 0.4.9 and newer), FLTR
 * blocks with OISD's big list; off, with its small one, basic ads mostly.
 */
@Composable
private fun OisdCard(big: Boolean, onSet: (Boolean) -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Block malware and trackers", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = big, onCheckedChange = onSet)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "By default, FLTR blocks ads, phishing, malvertising, malware, spyware, ransomware, cryptojacking, and telemetry/tracking. Disable to only block basic ads.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Whether FLTR watches for devices behaving as if something unwanted took
 * them over (FLTR 0.4.11), on by default.
 */
/**
 * Remote access (FLTR 0.5.0): this phone manages FLTR from anywhere,
 * through FLTR's relays, which carry only encrypted traffic. [mine] is this
 * phone's peer ID while it has remote access.
 */
@Composable
private fun RemoteAccessCard(remote: RemoteStatus, mine: String?, onSet: (Boolean) -> Unit, onCheck: () -> Unit) {
    val on = mine != null && remote.phones.any { it.peerId == mine }
    val others = remote.phones.count { it.peerId != mine }
    // Until every relay holds a place for the appliance, it's still enabling: check again every few seconds.
    val enabling = on && !remote.away && (remote.relayCount == 0 || remote.reserved < remote.relayCount)
    // After a minute it shows a warning instead of the spinner, and keeps checking, less often.
    var stuck by remember { mutableStateOf(false) }
    LaunchedEffect(enabling) {
        stuck = false
        if (!enabling) return@LaunchedEffect
        val started = System.currentTimeMillis()
        while (true) {
            delay(if (stuck) 15_000 else 3_000)
            onCheck()
            if (System.currentTimeMillis() - started > 60_000) stuck = true
        }
    }
    val otherPhones = when (others) {
        0 -> ""
        1 -> " One other phone has it on."
        else -> " $others other phones have it on."
    }
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Manage FLTR away from home", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = onSet)
        }
        Spacer(Modifier.height(6.dp))
        val style = MaterialTheme.typography.bodyMedium
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        if (enabling && stuck) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 2.dp).size(16.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    "FLTR can't reach its relays yet, so this phone can't reach it away from home. " +
                        "FLTR keeps trying. Check that the appliance is online." + otherPhones,
                    style = style,
                    color = color,
                )
            }
        } else if (enabling) {
            Row(verticalAlignment = Alignment.Top) {
                CircularProgressIndicator(
                    Modifier.padding(top = 2.dp).size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    "Enabling… " + (
                        if (remote.relayCount > 0) "FLTR is reachable through ${remote.reserved} of its ${remote.relayCount} relays."
                        else "FLTR is connecting to its relays."
                    ) + otherPhones,
                    style = style,
                    color = color,
                )
            }
        } else {
            Text(
                when {
                    on && remote.away -> "You're connected away from home."
                    on -> "Active. FLTR is reachable through ${remote.reserved} of its ${remote.relayCount} relays."
                    else -> "Change settings and see alerts from anywhere, not just on your home Wi-Fi. " +
                        "This phone reaches FLTR through FLTR's relays, which only pass along encrypted traffic. " +
                        "Enable while connected to your home Wi-Fi."
                } + otherPhones,
                style = style,
                color = color,
            )
        }
    }
}

@Composable
private fun ThreatAlertsCard(on: Boolean, onSet: (Boolean) -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.GppMaybe, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Watch for hacked devices", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = onSet)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Heuristic monitor for devices acting like a bot or controlled by a botnet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Devices use the IPv6 the router offers without going through FLTR: which
 * ones, and how to fix it. It shows while there are any.
 */
@Composable
private fun Ipv6Card(offer: Ipv6Offer, devices: List<SeenDevice>, routerIp: String?) {
    val warn = FltrTheme.colors.warn
    StickerCard(Modifier.fillMaxWidth(), color = warn.copy(alpha = 0.12f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = warn)
            Spacer(Modifier.size(12.dp))
            Text("IPv6 gets around FLTR", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Your router offers IPv6" + (parseTime(offer.since)?.let { " (since ${formatRelative(it)})" } ?: "") +
                ", and some devices use it without going through FLTR, so their IPv6 isn't filtered. " +
                "Their Wi-Fi or router may keep them from taking FLTR as their IPv6 router.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (offer.devices.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Using IPv6 without FLTR", style = MaterialTheme.typography.titleSmall)
            offer.devices.forEach { d ->
                val seen = devices.firstOrNull { it.mac.equals(d.mac, ignoreCase = true) }
                val name = seen?.title ?: seen?.ip?.let { "Device at $it" } ?: d.mac
                val owner = seen?.user?.let { " · ${displayName(it)}" }.orEmpty()
                val last = parseTime(d.lastSeen)?.let { " · ${formatRelative(it)}" }.orEmpty()
                Text("• $name$owner$last", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("To fix it", style = MaterialTheme.typography.titleSmall)
        Text(
            "Open your router's settings" + (routerIp?.let { " (usually http://$it)" } ?: "") +
                ", find IPv6 (often under Internet, WAN or Advanced), and turn it off. " +
                "FLTR notices within about half an hour and lets you know. " +
                "Or connect FLTR between your router and your devices, with a second cable: then IPv6 goes through FLTR too, and is filtered.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "FLTR hears IPv6 announcements on your network, not the traffic itself, so some devices may be missing from the list.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun Fact(label: String, value: String, warn: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = if (warn) FltrTheme.colors.warn else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.6f),
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * Sites allowed on every device although a domain list blocks them: add one
 * by name, or take one back. (Sites can also be allowed from the Activity tab.)
 */
@Composable
private fun AllowedSitesCard(
    domains: List<String>,
    onAllow: (domain: String, onDone: () -> Unit) -> Unit,
    onRemove: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    StickerCard(Modifier.fillMaxWidth()) {
        Text("Allowed sites", style = MaterialTheme.typography.titleMedium)
        Text(
            "Never blocked by FLTR's site lists, on any device.\n\nNote: adult content, malware, and protection bypass " +
                "methods are always blocked - adding them to this list will have no effect.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        if (domains.isEmpty()) {
            Text("None yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        domains.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(10.dp))
                Text(d, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { onRemove(d) }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Block $d again")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.trim().take(253) },
                placeholder = { Text("e.g. school.example.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f),
            )
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = { onAllow(text) { text = "" } },
                enabled = text.contains('.'),
            ) { Text("Allow") }
        }
    }
}

/**
 * The appliance's clock and timezone. FLTR keeps time by its own clock (set over
 * the internet) in this timezone, whatever devices say theirs is.
 */
@Composable
private fun TimeCard(status: FltrStatus, fetched: Instant?, onSetTimeZone: (String) -> Unit) {
    val zone = status.timezone.orEmpty()
    val applianceZone = runCatching { java.time.ZoneId.of(zone) }.getOrNull()
    val phoneZone = java.time.ZoneId.systemDefault()
    val applianceNow = parseTime(status.time)
    var choosing by rememberSaveable { mutableStateOf(false) }
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Time", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(6.dp))
        if (applianceNow != null && applianceZone != null) {
            Fact(
                "FLTR's time",
                java.time.format.DateTimeFormatter.ofPattern("h:mm a, EEE MMM d").format(applianceNow.atZone(applianceZone)),
            )
        }
        Fact(
            "Time zone",
            if (status.timezoneSource == FltrStatus.TZ_DEFAULT) "Not set (UTC)" else zone,
            warn = status.timezoneSource == FltrStatus.TZ_DEFAULT,
        )
        Text(
            "Daily time, bedtimes and resets follow FLTR's own clock in this time zone. " +
                "Changing a device's clock or time zone changes nothing.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // FLTR sets its clock over the internet; a big difference means it can't.
        if (applianceNow != null && fetched != null) {
            val off = java.time.Duration.between(applianceNow, fetched).abs()
            if (off > java.time.Duration.ofMinutes(2)) {
                Text(
                    "FLTR's clock is ${formatDuration(off.seconds)} off from this phone's. It sets its clock over the " +
                        "internet, so check that it can reach the internet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FltrTheme.colors.warn,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            if (phoneZone.id != zone) {
                Button(shape = MaterialTheme.shapes.small, onClick = { onSetTimeZone(phoneZone.id) }) {
                    Text("Use this phone's (${phoneZone.id})", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            TextButton(shape = MaterialTheme.shapes.small, onClick = { choosing = true }) { Text("Choose…") }
        }
    }
    if (choosing) {
        TimeZoneDialog(current = zone, onPick = { choosing = false; onSetTimeZone(it) }, onDismiss = { choosing = false })
    }
}

/** Picks a timezone by name, e.g. "denver" finds America/Denver. */
@Composable
private fun TimeZoneDialog(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = remember { java.time.ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc/") }.sorted() }
    val shown = remember(query) {
        val q = query.trim().replace(' ', '_')
        if (q.isEmpty()) all else all.filter { it.contains(q, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("FLTR's time zone") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search, e.g. Denver") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.height(320.dp).padding(top = 8.dp)) {
                    items(shown.size) { i ->
                        val z = shown[i]
                        Text(
                            z.replace('_', ' '),
                            style = if (z == current) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                            color = if (z == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(z) }.padding(vertical = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Protect this phone (FLTR 0.7.0): the phone filters itself away from home. */
@Composable
private fun ProtectPhoneCard(onOpen: () -> Unit) {
    val status by ProtectService.status.collectAsStateWithLifecycle()
    StickerCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Protect this phone", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                when (status.state) {
                    ProtectState.On -> "On"
                    ProtectState.Starting -> "Starting…"
                    ProtectState.Off -> "Off"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            "Filters this phone on any network, away from home too.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Which notifications FLTR sends, for a parent who'd rather not be interrupted. */
@Composable
private fun NotificationsCard() {
    val context = LocalContext.current
    val prefs = remember { AlertPrefs.get(context) }
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Notifications", style = MaterialTheme.typography.titleMedium)
        }
        Toggle("Settings, bedtime and adult sites", "When someone changes FLTR's settings, goes online at bedtime, or tries an adult site", prefs.blocks, prefs::turnBlocks)
        Toggle("Online late at night", "When someone without a bedtime is online late at night", prefs.protection, prefs::turnProtection)
        Toggle("New devices", "When a device joins your home network for the first time", prefs.devices, prefs::turnDevices)
        Text(
            "Everything else, such as other blocks and requests, is in Alerts and the Blocked tab.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (!ProtectionAlerts.allowed(context)) {
            Text(
                "Notifications are off for FLTR in your phone's settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** Light or dark, or System to follow the phone's setting. */
@Composable
private fun AppearanceCard() {
    val context = LocalContext.current
    val prefs = remember { ThemePrefs.get(context) }
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            "System follows your phone's setting, and is dark if your phone doesn't have one.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
        )
        val choices = listOf(null to "System", false to "Light", true to "Dark")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            choices.forEachIndexed { i, (dark, label) ->
                SegmentedButton(
                    selected = prefs.dark == dark,
                    onClick = { prefs.choose(context, dark) },
                    shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                ) { Text(label) }
            }
        }
    }
}

@Composable
private fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.size(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ConnectionCard(onPairPhone: () -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        Text("Pairing", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        // The card's one everyday action: filled, in the brand color, and a size up from other buttons.
        Button(
            shape = MaterialTheme.shapes.small,
            onClick = onPairPhone,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.size(10.dp))
            Text("Pair another admin phone", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** The admin phones paired with FLTR (0.6.0), and removing one without unpairing the others. */
@Composable
private fun AdminPhonesCard(phones: List<AdminPhone>, devices: List<SeenDevice>, onRemove: (AdminPhone) -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Admin phones", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Phones that can manage FLTR. Remove one that's lost or no longer used: the others stay paired.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        phones.forEach { phone ->
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        phoneTitle(phone, devices) + if (phone.`this`) " (this phone)" else "",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    val details = listOfNotNull(
                        parseTime(phone.added)?.let { "paired ${formatRelative(it)}" },
                        if (phone.`this`) null else parseTime(phone.lastSeen)?.let { "last used ${formatRelative(it)}" },
                        if (phone.remote) "manages FLTR away from home" else null,
                    )
                    if (details.isNotEmpty()) {
                        Text(
                            details.joinToString(" · ").replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!phone.`this`) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { onRemove(phone) }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

/** What to call an admin phone: its name in the Devices tab, else the model it gave when it paired. */
internal fun phoneTitle(phone: AdminPhone, devices: List<SeenDevice>): String =
    phone.mac?.let { mac -> devices.firstOrNull { it.mac.equals(mac, ignoreCase = true) }?.title }
        ?: phone.name ?: "A phone"

/** Actions that can't be undone, apart from everything else at the bottom of Settings. */
@Composable
private fun DangerZoneCard(onForget: () -> Unit) {
    val danger = MaterialTheme.colorScheme.error
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = danger, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text("Danger Zone", style = MaterialTheme.typography.titleMedium, color = danger)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Disconnect this app from the FLTR appliance or factory reset",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        // Destructive: red, with a warning sign, so it isn't mistaken for an everyday action.
        OutlinedButton(
            shape = MaterialTheme.shapes.small,
            onClick = onForget,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = danger),
            border = BorderStroke(1.5.dp, danger),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Forget this appliance")
        }
    }
}

@Composable
private fun AboutCard() {
    Column {
        SectionTitle("About")
        Text(
            "© ${java.time.Year.now().value} Ascension Association. Artwork by Catalyst Vibes. Nunito typeface by the " +
                "Nunito Project Authors (SIL Open Font License).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
