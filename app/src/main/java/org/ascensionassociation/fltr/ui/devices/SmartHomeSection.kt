package org.ascensionassociation.fltr.ui.devices

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.parseTime
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A site blocked on one device, and how often, newest first. */
data class DeviceBlock(val domain: String, val count: Int, val list: String?)

/**
 * The blocks among [entries] that were [device]'s and that a parent can
 * allow, by the domain to allow, most recent first.
 */
fun blocksOf(device: SeenDevice, entries: List<BlockEntry>): List<DeviceBlock> {
    val mac = device.mac?.lowercase()
    val mine = entries.filter { e ->
        e.canAllow && ((mac != null && e.mac?.lowercase() == mac) || e.client == device.ip || e.clientV4 == device.ip)
    }.sortedByDescending { parseTime(it.time) ?: Instant.EPOCH }
    val counts = linkedMapOf<String, DeviceBlock>()
    for (e in mine) {
        val d = (e.entry ?: e.host)?.takeIf { it.isNotBlank() } ?: continue
        if (d in device.allowedSites) continue
        val prev = counts[d]
        counts[d] = DeviceBlock(d, (prev?.count ?: 0) + 1, prev?.list ?: e.list)
    }
    return counts.values.toList()
}

/**
 * Something using a smart home or shared device's address doesn't seem to be
 * it. [limits] says what it gets all the same; [onTrust] is for after a
 * reset or update.
 */
@Composable
fun ImpostorNotice(limits: String, onTrust: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.GppMaybe, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.size(8.dp))
            Text(
                "Something using its network address doesn't seem to be it: someone may be posing as it to get around FLTR. " +
                    "$limits If you just reset or updated it, tell FLTR it's really it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(
            shape = MaterialTheme.shapes.small,
            onClick = onTrust,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp),
        ) { Text("It's really this device") }
    }
}

/** What a smart home device's sheet adds: learning or locked, its sites, and what was blocked on it. */
@Composable
fun SmartHomeSection(
    device: SeenDevice,
    loadBlocks: suspend () -> List<BlockEntry>,
    onAllow: (domain: String, allow: Boolean) -> Unit,
    onTrust: () -> Unit,
) {
    var blocks by remember(device.mac) { mutableStateOf<List<DeviceBlock>?>(null) }
    LaunchedEffect(device.mac, device.allowedSites) { blocks = blocksOf(device, loadBlocks()) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(top = 12.dp)) {
        if (device.impostor) {
            ImpostorNotice("It can still reach only this device's usual sites.", onTrust)
            Spacer(Modifier.height(12.dp))
        }
        val lockFrom = parseTime(device.lockFrom)
        Text(
            when {
                device.locked -> "Locked to the sites it used in its first week, and any you allow below."
                lockFrom != null && lockFrom.isAfter(Instant.now()) ->
                    "Learning the sites it uses until ${DateTimeFormatter.ofPattern("EEE, MMM d").format(lockFrom.atZone(ZoneId.systemDefault()))}. " +
                        "After that, it can reach only those."
                else -> "Still learning: FLTR hasn't seen it use the internet yet."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (device.learnedSites.isNotEmpty()) {
            val shown = device.learnedSites.take(8)
            val more = device.learnedSites.size - shown.size
            Text(
                "Its sites: " + shown.joinToString(", ") + if (more > 0) " and $more more" else "",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (device.allowedSites.isNotEmpty()) {
            Text("Allowed by you", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
            device.allowedSites.forEach { d ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(d, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { onAllow(d, false) }) { Text("Block again") }
                }
            }
        }
        blocks?.takeIf { it.isNotEmpty() }?.let { list ->
            Text("Blocked lately", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
            Text(
                "If it stopped working, allow what it needs here.",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            list.take(10).forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.domain, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(if (b.count == 1) "Once" else "${b.count} times", b.list).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = muted,
                        )
                    }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { onAllow(b.domain, true) }) { Text("Allow") }
                }
            }
        }
    }
}
