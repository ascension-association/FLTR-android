package org.ascensionassociation.fltr.ui.family

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.data.FltrStatus
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import org.ascensionassociation.fltr.ui.components.BlockedSitesTable

/**
 * Whether the home is protected, as a small badge beside the Family title.
 * Red when it isn't; tapping it says why, and how many sites FLTR blocks by
 * kind ([sites], loaded by [onOpen]).
 */
@Composable
fun ProtectionBadge(
    status: FltrStatus,
    modifier: Modifier = Modifier,
    sites: Map<String, Int>? = null,
    sitesTotal: Int = 0,
    onOpen: () -> Unit = {},
) {
    val unprotected = status.protection?.unprotected == true
    // Devices using IPv6 without going through FLTR: still protected, with a warning.
    val ipv6 = status.protection?.ipv6
    val ok = status.failClosed && !unprotected && ipv6 == null
    var open by rememberSaveable { mutableStateOf(false) }
    val container = if (unprotected) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (unprotected) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(onClick = { open = true; onOpen() }, shape = MaterialTheme.shapes.extraLarge, color = container, contentColor = content, modifier = modifier) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (ok) Icons.Rounded.Shield else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (ok) FltrTheme.colors.good else if (unprotected) MaterialTheme.colorScheme.error else FltrTheme.colors.warn,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(6.dp))
            Text(if (unprotected) "Not protected" else "Protected", style = MaterialTheme.typography.labelLarge)
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            icon = { Icon(if (ok) Icons.Rounded.Shield else Icons.Rounded.Warning, contentDescription = null) },
            title = { Text(if (unprotected) "Your home isn't protected" else "Your home is protected") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        (
                            status.protection?.message?.takeIf { it.isNotBlank() }
                                ?: if (status.failClosed) "FLTR is protecting the devices on your home network."
                                else "FLTR is running, but if it stops, traffic passes unfiltered (fail-open)."
                            ) + if (ipv6 != null) "\n\nBut some devices use IPv6 without going through FLTR. See the Settings tab." else ""
                    )
                    if (!sites.isNullOrEmpty()) {
                        Spacer(Modifier.height(20.dp))
                        Text("Blocked sites", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        BlockedSitesTable(sites, sitesTotal)
                    }
                }
            },
            confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { open = false }) { Text("OK") } },
        )
    }
}
