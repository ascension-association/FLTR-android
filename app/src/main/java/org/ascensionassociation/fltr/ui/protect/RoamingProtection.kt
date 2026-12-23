package org.ascensionassociation.fltr.ui.protect

import android.app.Activity
import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import java.time.Instant
import kotlinx.coroutines.delay
import org.ascensionassociation.fltr.protect.ProtectNotice
import org.ascensionassociation.fltr.protect.ProtectNumbers
import org.ascensionassociation.fltr.protect.ProtectService
import org.ascensionassociation.fltr.protect.ProtectState
import org.ascensionassociation.fltr.protect.ProtectStatus
import org.ascensionassociation.fltr.ui.components.BlockedSitesCard
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.formatRelative

/**
 * Roaming protection (FLTR 0.6.3): the phone filters itself on any network.
 * In Settings on a paired phone and under "Basic protection" on the
 * welcome screen on one that isn't: the switch, what it did today, and
 * what to change in Android's settings when something gets in its way.
 * The welcome screen also shows the sites its lists block.
 */
@Composable
fun RoamingProtectionCard(paired: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val status by ProtectService.status.collectAsStateWithLifecycle()
    var numbers by remember { mutableStateOf<ProtectNumbers?>(null) }
    LaunchedEffect(status.state) {
        while (true) {
            numbers = ProtectService.numbers()
            ProtectService.recheckSettings()
            delay(2_000)
        }
    }
    val turnOn = rememberTurnOnProtect()
    val on = status.state == ProtectState.On

    Column(modifier) {
        StickerCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(12.dp))
                Text(
                    // "Roaming" is away from an appliance's network: without one, it's just protection.
                    if (paired) "Roaming protection" else "Enable protection",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (status.state == ProtectState.Starting) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                } else {
                    Switch(checked = on, onCheckedChange = { if (it) turnOn() else ProtectService.stop(context) })
                }
            }
            Text(
                if (paired) "Protect this device on any network, even when traveling."
                else "Protect this device on any network, even when traveling. Free, and no FLTR appliance needed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ProtectPill(status.state)
                numbers?.takeIf { on }?.let { n ->
                    Spacer(Modifier.size(10.dp))
                    Text(
                        numbersText(n),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (on && numbers?.listsUpdated == 0L) {
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text("Downloading its lists…", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (on && status.atHome) {
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "At home, your FLTR appliance filters this device instead.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            status.problem?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 10.dp))
            }
            if (status.state == ProtectState.Off) {
                Text(
                    "Android runs one VPN at a time, so turning this on replaces another VPN app's.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            if (on) VpnSettingsAdvice(status)
            PrivateDnsWarning()
        }
        // Once its lists are downloaded. A paired phone has the appliance's in Metrics.
        numbers?.takeIf { on && !paired && it.listsUpdated > 0 }?.blockedSites?.takeIf { it.isNotEmpty() }?.let { sites ->
            Spacer(Modifier.height(16.dp))
            BlockedSitesCard(sites, sites.values.sum())
        }
    }
}

/** What it did today and how old its lists are. */
internal fun numbersText(n: ProtectNumbers, now: Instant = Instant.now()): String = buildList {
    add("${NumberFormat.getIntegerInstance().format(n.blockedToday)} blocked today")
    if (n.listsUpdated > 0) add("lists updated ${formatRelative(Instant.ofEpochSecond(n.listsUpdated), now)}")
}.joinToString(" · ")

/** Android's always-on VPN starts protection with the phone; "Block connections without VPN" would cut everything off. */
@Composable
private fun VpnSettingsAdvice(status: ProtectStatus) {
    val context = LocalContext.current
    if (status.alwaysOn && !status.lockdown) return
    val open: () -> Unit = { runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) } }
    if (status.lockdown) {
        Warning(ProtectNotice.LOCKDOWN_TITLE, ProtectNotice.LOCKDOWN_TEXT, "Open VPN settings", open)
    } else {
        Text(
            "FLTR turns it back on after a restart. To have Android keep it on too, tap the gear next to FLTR in VPN " +
                "settings and turn on Always-on VPN. " +
                "Leave “Block connections without VPN” off.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp),
        )
        TextButton(shape = MaterialTheme.shapes.small, onClick = open, contentPadding = PaddingValues(0.dp)) {
            Text("Open VPN settings")
        }
    }
}

/** Private DNS set to a provider sends lookups around the VPN, and so around FLTR. */
@Composable
private fun PrivateDnsWarning() {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val server = remember {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.getLinkProperties(cm.activeNetwork)?.privateDnsServerName
    } ?: return
    Warning(
        "Private DNS",
        "Private DNS is set to $server, so this device's lookups go around FLTR. " +
            "Set Private DNS to Automatic or Off in Android's network settings.",
        "Open network settings",
    ) { runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) } }
}

@Composable
private fun Warning(title: String, text: String, action: String, onAction: () -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = onAction) { Text(action) }
    }
}

/** On in green, off in red, as the Family tab shows the home's protection. */
@Composable
fun ProtectPill(state: ProtectState) {
    if (state == ProtectState.Starting) {
        Text("Starting…", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val on = state == ProtectState.On
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
        contentColor = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (on) Icons.Rounded.Shield else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (on) FltrTheme.colors.good else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(6.dp))
            Text(if (on) "On" else "Off", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Turns roaming protection on, asking Android's permission for FLTR's VPN
 * first when it hasn't been given.
 */
@Composable
fun rememberTurnOnProtect(): () -> Unit {
    val context = LocalContext.current
    val askVpn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) ProtectService.start(context)
    }
    return {
        val ask = VpnService.prepare(context)
        if (ask == null) ProtectService.start(context) else askVpn.launch(ask)
    }
}
