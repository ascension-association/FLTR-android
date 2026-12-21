package org.ascensionassociation.fltr.ui.protect

import android.app.Activity
import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.formatRelative

/**
 * Roaming protection (FLTR 0.7.0): turn the on-device filter on or off, see
 * what it did today, and how to keep it on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtectScreen(paired: Boolean, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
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
    val turn: (Boolean) -> Unit = { on -> if (on) turnOn() else ProtectService.stop(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                // Back to where it opened from: Settings, or the first screen before pairing.
                title = { Text(if (paired) "Settings" else "Back") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val wide = Modifier.fillMaxWidth().widthIn(max = 560.dp)
            ProtectCard(status, numbers, paired, turn, wide)
            if (status.state == ProtectState.On) KeepItOnCard(status, wide)
            PrivateDnsWarning(wide)
        }
    }
}

@Composable
private fun ProtectCard(status: ProtectStatus, numbers: ProtectNumbers?, paired: Boolean, onTurn: (Boolean) -> Unit, modifier: Modifier) {
    StickerCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Roaming protection", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (status.state == ProtectState.Starting) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
            } else {
                Switch(checked = status.state == ProtectState.On, onCheckedChange = onTurn)
            }
        }
        Text(
            "Protect this device on any network, even when traveling.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        val line = when (status.state) {
            ProtectState.Starting -> "Starting…"
            ProtectState.Off -> null
            ProtectState.On -> numbers?.let { n ->
                val count = NumberFormat.getIntegerInstance()
                buildList {
                    add("${count.format(n.blockedToday)} blocked today")
                    if (n.domains > 0) add("${count.format(n.domains)} sites on its lists")
                    if (n.listsUpdated > 0) add("lists updated ${formatRelative(Instant.ofEpochSecond(n.listsUpdated))}")
                }.joinToString(" · ").replaceFirstChar { it.uppercase() }
            }
        }
        line?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
        }
        if (status.state == ProtectState.On && numbers != null && numbers.listsUpdated == 0L) {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(10.dp))
                Text("Downloading its lists…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (status.state == ProtectState.On && status.atHome) {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    "At home, your FLTR appliance filters this phone instead.",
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
                buildString {
                    append("Android runs one VPN at a time, so turning this on replaces another VPN app's.")
                    if (paired) append(" At home, your FLTR appliance keeps filtering this phone either way.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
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

/** Android's always-on VPN starts protection with the phone; its lockdown would cut FLTR off. */
@Composable
private fun KeepItOnCard(status: ProtectStatus, modifier: Modifier) {
    val context = LocalContext.current
    if (status.alwaysOn && !status.lockdown) return
    StickerCard(modifier) {
        if (status.lockdown) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.size(12.dp))
                Text(ProtectNotice.LOCKDOWN_TITLE, style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Text("Keep it on", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            if (status.lockdown) {
                ProtectNotice.LOCKDOWN_TEXT
            } else {
                "In Android's VPN settings, tap the gear next to FLTR and turn on Always-on VPN, so protection starts with " +
                    "the phone. Leave “Block connections without VPN” off: FLTR's VPN only carries lookups, so it would " +
                    "block every website and app."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
        )
        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
        }) { Text("Open VPN settings") }
    }
}

/** Private DNS set to a provider sends lookups around the VPN, and so around FLTR. */
@Composable
private fun PrivateDnsWarning(modifier: Modifier) {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val server = remember {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.getLinkProperties(cm.activeNetwork)?.privateDnsServerName
    } ?: return
    StickerCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.size(12.dp))
            Text("Private DNS", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            "Private DNS is set to $server, so this phone's lookups go around FLTR. " +
                "Set Private DNS to Automatic or Off in Android's network settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
        )
        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        }) { Text("Open network settings") }
        Spacer(Modifier.height(2.dp))
    }
}
