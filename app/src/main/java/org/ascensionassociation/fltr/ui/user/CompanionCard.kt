package org.ascensionassociation.fltr.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import org.ascensionassociation.fltr.data.LinkedPhone
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.ui.appliance.QrDialog
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.lock.AppLock
import org.ascensionassociation.fltr.ui.sheets.DeviceNameField
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatRelative

/** A phone asks about every 15 minutes with its screen off; Android may stretch that. */
private val QUIET_AFTER = Duration.ofMinutes(45)

/** While a link code shows, how often to look whether a phone used it, and how many times: the code's 10 minutes. */
private const val LINK_CHECK_MILLIS = 2_000L
private const val LINK_CHECKS = 300

/** The phone in [phones] that wasn't there when the code was made, by the [before] ids. */
internal fun newlyLinked(before: Set<String>, phones: List<LinkedPhone>): LinkedPhone? = phones.firstOrNull { it.id !in before }

/** The device in the Devices tab that [phone] is, if the appliance says and it's listed. */
internal fun deviceOf(phone: LinkedPhone, devices: List<SeenDevice>): SeenDevice? =
    phone.mac?.let { mac -> devices.firstOrNull { it.mac.equals(mac, ignoreCase = true) } }

/**
 * Whether to ask for a name: the Devices tab has none for it, or it isn't
 * among the person's devices, so FLTR wouldn't count its time at home as
 * theirs. Not from an appliance that doesn't say which device it is.
 */
internal fun needsName(phone: LinkedPhone, devices: List<SeenDevice>): Boolean {
    if (phone.mac == null || phone.releasing) return false
    val device = deviceOf(phone, devices) ?: return devices.isNotEmpty()
    return device.name.isNullOrBlank() || device.user != phone.user
}

private fun isQuiet(phone: LinkedPhone, now: Instant) =
    parseTime(phone.lastSeen)?.let { Duration.between(it, now) > QUIET_AFTER } ?: false

/** Whether [phone] is linked but Roam Companion can't lock it, such as after a release. */
internal fun cannotLock(phone: LinkedPhone, now: Instant = Instant.now()): Boolean =
    phone.canLock == false && !phone.releasing && !isQuiet(phone, now)

/** What a linked phone's line says under its name. */
internal fun companionStatus(phone: LinkedPhone, now: Instant = Instant.now()): String {
    val seen = parseTime(phone.lastSeen)
    val quiet = isQuiet(phone, now)
    return listOfNotNull(
        when {
            phone.releasing -> "Being released: waiting for the phone"
            quiet -> null // what it last said may no longer be so
            cannotLock(phone, now) -> "Not protected"
            phone.protected == true -> "Protected"
            phone.protected == false -> "Not locked"
            else -> null
        },
        seen?.let { if (quiet) "Offline, last check-in ${formatRelative(it, now)}" else "Checked in ${formatRelative(it, now)}" },
    ).joinToString(" · ")
}

/** A person's phones with Roam Companion (FLTR 0.6.18): linking one, how it's doing, and releasing it. */
@Composable
internal fun CompanionCard(
    person: String,
    phones: List<LinkedPhone>,
    devices: List<SeenDevice>,
    onInvite: (onLink: (String?) -> Unit) -> Unit,
    onCheck: () -> Unit,
    onLinked: (LinkedPhone) -> Unit,
    onName: (LinkedPhone, String) -> Unit,
    onRelease: (LinkedPhone) -> Unit,
    onForget: (LinkedPhone) -> Unit,
) {
    val context = LocalContext.current
    // Not saveable: after the app has been away, the unlock is asked for again.
    var showCode by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf<String?>(null) }
    var before by remember { mutableStateOf(emptySet<String>()) }
    var waiting by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf<LinkedPhone?>(null) }
    var releasing by remember { mutableStateOf<LinkedPhone?>(null) }
    var forgetting by remember { mutableStateOf<LinkedPhone?>(null) }

    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Text("Roam Companion", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Link ${displayName(person)}'s phone, so it gets their rules from FLTR.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        phones.forEach { phone ->
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(deviceOf(phone, devices)?.name?.ifBlank { null } ?: phone.title, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        companionStatus(phone),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (cannotLock(phone)) {
                        Text(
                            "It's linked, but Roam Companion can't lock it until it's set up on that phone again.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (needsName(phone, devices)) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { naming = phone }) { Text("Name") }
                }
                TextButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = { if (phone.releasing) forgetting = phone else releasing = phone },
                ) { Text(if (phone.releasing) "Forget" else "Release", color = MaterialTheme.colorScheme.error) }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            shape = MaterialTheme.shapes.small,
            onClick = {
                // Whoever scans the code gets the person's rules: ask for the phone's unlock before showing it.
                AppLock.get(context).confirm(context, "Show the link code") {
                    link = null
                    before = phones.map { it.id }.toSet()
                    showCode = true
                    onInvite { made -> if (made == null) showCode = false else link = made }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("Add a phone")
        }
    }

    if (showCode && link != null) {
        LaunchedEffect(link) {
            waiting = true
            repeat(LINK_CHECKS) {
                delay(LINK_CHECK_MILLIS)
                onCheck()
            }
            waiting = false
        }
        LaunchedEffect(phones) {
            newlyLinked(before, phones)?.let {
                showCode = false
                onLinked(it)
                if (needsName(it, devices)) naming = it
            }
        }
    }
    if (showCode) {
        QrDialog(
            link = link,
            title = "Link ${displayName(person)}'s phone",
            text = "On ${displayName(person)}'s phone, join your home Wi-Fi, open Roam Companion (its icon says Roam), tap Link to FLTR and scan this code. " +
                "The code links one phone, within 10 minutes.",
            note = "It gives that phone ${displayName(person)}'s rules and nothing else: it can't change FLTR's settings.",
            description = "Link QR code",
            status = if (waiting) "Waiting for the phone to scan it…" else null,
            onDismiss = { showCode = false },
        )
    }
    naming?.let { phone ->
        val device = deviceOf(phone, devices)
        var name by remember(phone.id) { mutableStateOf(device?.name?.ifBlank { null } ?: "${displayName(person)}'s phone") }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text("Name this phone") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${phone.title} is linked. The Devices tab will show it by this name.")
                    DeviceNameField(name, onChange = { name = it }, label = "Name")
                    if (device?.user != phone.user) {
                        Text(
                            "It's also added to ${displayName(person)}'s devices, so their time and bedtime apply to it at home." +
                                (device?.user?.let { " Now it's one of ${displayName(it)}'s." } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    shape = MaterialTheme.shapes.small,
                    enabled = name.isNotBlank(),
                    onClick = { naming = null; onName(phone, name) },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { naming = null }) { Text("Not now") } },
        )
    }
    releasing?.let { phone ->
        ConfirmDialog(
            title = "Release ${phone.title}?",
            text = {
                Text(
                    "Roam Companion stops managing the phone and gives it back unlocked, with no rules or filter of its own. " +
                        "That happens once the phone is on your home Wi-Fi and in use. " +
                        "To lock it again later, Roam Companion has to be set up on it again; linking it isn't enough."
                )
            },
            confirm = "Release",
            onConfirm = { releasing = null; AppLock.get(context).confirm(context, "Release ${phone.title}") { onRelease(phone) } },
            onDismiss = { releasing = null },
            other = "It's lost or was reset" to { releasing = null; forgetting = phone },
        )
    }
    forgetting?.let { phone ->
        ConfirmDialog(
            title = "Forget ${phone.title}?",
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Only for a phone that's lost, broken or was reset. FLTR stops listing it right away, without releasing it.")
                    Text("If the phone is still locked, it stays locked, and only its recovery code opens it.")
                }
            },
            confirm = "Forget",
            onConfirm = { forgetting = null; AppLock.get(context).confirm(context, "Forget ${phone.title}") { onForget(phone) } },
            onDismiss = { forgetting = null },
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: @Composable () -> Unit,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    other: Pair<String, () -> Unit>? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                text()
                other?.let { (label, action) ->
                    Spacer(Modifier.height(4.dp))
                    TextButton(shape = MaterialTheme.shapes.small, onClick = action) { Text(label) }
                }
            }
        },
        confirmButton = {
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}
