package org.ascensionassociation.fltr.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.data.DAY_KEYS
import org.ascensionassociation.fltr.data.DayGroup
import org.ascensionassociation.fltr.data.DeviceBody
import org.ascensionassociation.fltr.data.ScheduleMode
import org.ascensionassociation.fltr.data.baseAndOverrides
import org.ascensionassociation.fltr.data.dayGroups
import org.ascensionassociation.fltr.data.modeOf
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatDuration
import org.ascensionassociation.fltr.util.formatRelative
import org.ascensionassociation.fltr.util.isValidUserName

private const val STEP_MINUTES = 15
private const val MAX_MINUTES = 24 * 60
private val PRESETS = listOf(0L, 30L, 60L, 90L, 120L, 180L)

/** Picks a daily allowance in 15-minute steps, 0 to 24 h. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllowancePicker(seconds: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            if (seconds == 0L) "Always blocked" else "${formatDuration(seconds)} a day",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            if (seconds == 0L) "No time unless you grant extra time."
            else "Shared by all of this person's devices. Only active use counts.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = (seconds / 60f).coerceIn(0f, MAX_MINUTES.toFloat()),
            onValueChange = { minutes ->
                onChange(((minutes / STEP_MINUTES).roundToLong() * STEP_MINUTES) * 60)
            },
            // Snaps to 15 minutes in onValueChange; `steps` would draw 95 tick marks.
            valueRange = 0f..MAX_MINUTES.toFloat(),
            modifier = Modifier.padding(vertical = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRESETS.forEach { minutes ->
                FilterChip(
                    selected = seconds == minutes * 60,
                    onClick = { onChange(minutes * 60) },
                    label = { Text(if (minutes == 0L) "Block" else formatDuration(minutes * 60)) },
                )
            }
        }
    }
}

/**
 * Every day the same, weekends apart, or day by day: how a weekly schedule
 * is set. [nights] names it for bedtime.
 */
@Composable
fun ScheduleModeRow(mode: ScheduleMode, nights: Boolean, onChange: (ScheduleMode) -> Unit, modifier: Modifier = Modifier) {
    val choices = listOf(
        ScheduleMode.EVERY_DAY to if (nights) "Every night" else "Every day",
        ScheduleMode.WEEKENDS to "Weekends differ",
        ScheduleMode.EACH_DAY to if (nights) "Each night" else "Each day",
    )
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        choices.forEachIndexed { i, (m, label) ->
            SegmentedButton(
                selected = mode == m,
                onClick = { onChange(m) },
                shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                icon = {},
            ) { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

/** Chips for the groups of days in a schedule, each with its value ([value]); picks the one to edit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayGroupChips(groups: List<DayGroup>, selected: Int, value: (DayGroup) -> String, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        groups.forEachIndexed { i, g ->
            FilterChip(selected = i == selected, onClick = { onSelect(i) }, label = { Text("${g.label} · ${value(g)}") })
        }
    }
}

/**
 * [week] with the days of each of [mode]'s groups set alike: to the value
 * most days have when every day is the same, else to the group's first day's.
 */
fun <T> fitSchedule(week: Map<String, T>, mode: ScheduleMode, nights: Boolean): Map<String, T> = when (mode) {
    ScheduleMode.EVERY_DAY -> baseAndOverrides(week).first.let { base -> DAY_KEYS.associateWith { base } }
    ScheduleMode.WEEKENDS -> dayGroups(mode, nights).flatMap { g -> g.days.map { it to week.getValue(g.days.first()) } }.toMap()
    ScheduleMode.EACH_DAY -> week
}

/** A short duration for a chip: "2h", "1h 30m", "Block". */
private fun chipDuration(seconds: Long): String = when {
    seconds == 0L -> "Block"
    seconds % 3600 == 0L -> "${seconds / 3600}h"
    seconds < 3600 -> "${seconds / 60}m"
    else -> "${seconds / 3600}h ${seconds % 3600 / 60}m"
}

/**
 * The person's daily time, the same every day or different by day ([current],
 * each day's). [onSave] gets the every-day value (null: FLTR's default) and
 * the days that differ from it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllowanceSheet(
    name: String,
    current: Map<String, Long>,
    canUseRulesDefault: Boolean,
    onSave: (Long?, Map<String, Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var week by remember { mutableStateOf(current) }
    var mode by remember { mutableStateOf(modeOf(current, nights = false)) }
    var group by remember { mutableIntStateOf(0) }
    val groups = dayGroups(mode, nights = false)
    val editing = groups[group.coerceAtMost(groups.lastIndex)]
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("${displayName(name)}'s daily time", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            ScheduleModeRow(mode, nights = false, onChange = { m ->
                mode = m
                group = 0
                week = fitSchedule(week, m, nights = false)
            })
            if (groups.size > 1) {
                Spacer(Modifier.height(12.dp))
                DayGroupChips(groups, group, value = { chipDuration(week.getValue(it.days.first())) }, onSelect = { group = it })
            }
            Spacer(Modifier.height(16.dp))
            AllowancePicker(
                week.getValue(editing.days.first()),
                onChange = { v -> week = week + editing.days.associateWith { v } },
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canUseRulesDefault) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { onSave(null, emptyMap()) }) { Text("Use FLTR default") }
                }
                Spacer(Modifier.weight(1f))
                TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") }
                Button(shape = MaterialTheme.shapes.small, onClick = {
                    val (base, days) = baseAndOverrides(week)
                    onSave(base, days)
                }) { Text("Save") }
            }
        }
    }
}

/** A device the person can pick: seen on the network, not yet theirs. */
private fun SeenDevice.title() = title ?: host?.let { "Last visited $it" } ?: "Unknown device"

/** Longest device name FLTR accepts. */
const val MAX_DEVICE_NAME = 64

/** Keeps a typed device name within what FLTR accepts. */
fun cleanDeviceName(text: String): String = text.filterNot(Char::isISOControl).take(MAX_DEVICE_NAME)

/**
 * The names to save for [selected] devices: only ones the parent typed, and
 * only when they differ from the name FLTR already has.
 */
fun namesToSave(seen: List<SeenDevice>, selected: List<DeviceBody>, names: Map<DeviceBody, String>): Map<DeviceBody, String> =
    selected.mapNotNull { body ->
        val name = names[body]?.trim().orEmpty()
        // Either address: a device can be added by IP even when FLTR knows its MAC.
        val current = seen.firstOrNull { it.toBody() == body || it.toBody(preferMac = false) == body }?.name
        if (name.isEmpty() || name == current) null else body to name
    }.toMap()

@Composable
fun DeviceNameField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Device name (optional)",
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(cleanDeviceName(it)) },
        label = { Text(label) },
        placeholder = { Text("e.g. Alice's iPad") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * For a device with a private (random) MAC address, recognized by it: it's
 * forgotten as soon as it picks a new one, so say how to keep one for this
 * network. Per-network private addresses are fine; per-connection ones aren't.
 */
@Composable
fun PrivateAddressNote(modifier: Modifier = Modifier) {
    val warn = FltrTheme.colors.warn
    Surface(shape = MaterialTheme.shapes.small, color = warn.copy(alpha = 0.12f), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp)) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = warn, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(10.dp))
            Column {
                Text("It uses a private Wi-Fi address", style = MaterialTheme.typography.labelLarge)
                Text(
                    "If it makes up a new one each time it connects, FLTR will forget it. " +
                        "On the device, have it keep one address for this Wi-Fi: " +
                        "on Android, \"Use per-network randomized MAC\"; on iPhone or iPad, \"Fixed\"; " +
                        "on Windows, random addresses \"On\", not \"Change daily\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** MAC is steadier than IP on most home networks, unless the phone randomizes it. */
fun SeenDevice.toBody(preferMac: Boolean = true): DeviceBody =
    if (preferMac && mac != null) DeviceBody("mac", mac) else DeviceBody("ip", ip)

@Composable
private fun SeenDeviceRow(device: SeenDevice, checked: Boolean, onToggle: () -> Unit) {
    ListItem(
        modifier = Modifier.fillMaxWidth(),
        headlineContent = { Text(device.title()) },
        supportingContent = {
            val seen = if (device.isActive) " · active now" else parseTime(device.lastSeen)?.let { " · seen ${formatRelative(it)}" }.orEmpty()
            val owner = device.user?.let { " · belongs to ${displayName(it)}" }.orEmpty()
            Text(listOfNotNull(device.ip, device.mac).joinToString(" · ") + seen + owner)
        },
        leadingContent = { Icon(Icons.Rounded.Devices, contentDescription = null) },
        trailingContent = { Checkbox(checked = checked, onCheckedChange = { onToggle() }) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}

/**
 * Pick devices from what FLTR has seen, or type a MAC or IP address, and
 * optionally name each one. Shared by "Add device" and "Add person".
 */
@Composable
fun DeviceChooser(
    seen: List<SeenDevice>,
    selected: MutableList<DeviceBody>,
    names: MutableMap<DeviceBody, String>,
    modifier: Modifier = Modifier,
) {
    var manualType by rememberSaveable { mutableStateOf("mac") }
    var manualValue by rememberSaveable { mutableStateOf("") }
    var manualName by rememberSaveable { mutableStateOf("") }
    // The router isn't anyone's device.
    val seen = seen.filterNot { it.router }
    Column(modifier) {
        if (seen.isEmpty()) {
            Text(
                "FLTR hasn't seen any devices since it started. Use a device for a minute, or type its address below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("Seen on your network", style = MaterialTheme.typography.titleSmall)
            // A plain column: the sheet around it scrolls, and nested scrolling hid devices.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                seen.forEach { device ->
                    val body = device.toBody()
                    val checked = selected.any { it == body }
                    SeenDeviceRow(device, checked) {
                        if (checked) {
                            selected.removeAll { it == body }
                            names.remove(body)
                        } else {
                            selected.add(body)
                            device.name?.let { names[body] = it }
                        }
                    }
                    if (checked) {
                        DeviceNameField(
                            value = names[body].orEmpty(),
                            onChange = { names[body] = it },
                            modifier = Modifier.padding(start = 16.dp, end = 4.dp, bottom = 8.dp),
                        )
                        if (device.privateMac && body.type == "mac") {
                            PrivateAddressNote(Modifier.padding(start = 16.dp, end = 4.dp, bottom = 8.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Or add by address", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("mac" to "MAC address", "ip" to "IP address").forEachIndexed { i, (type, label) ->
                SegmentedButton(
                    selected = manualType == type,
                    onClick = { manualType = type },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(label) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = manualValue,
                onValueChange = { manualValue = it.trim() },
                placeholder = { Text(if (manualType == "mac") "aa:bb:cc:dd:ee:ff" else "192.168.1.23") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (manualType == "ip") KeyboardType.Uri else KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.weight(1f),
            )
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = {
                    val body = DeviceBody(manualType, manualValue)
                    if (body !in selected) selected.add(body)
                    if (manualName.isNotBlank()) names[body] = manualName.trim()
                    manualValue = ""
                    manualName = ""
                },
                enabled = manualValue.isNotEmpty(),
            ) { Text("Add") }
        }
        Spacer(Modifier.height(8.dp))
        DeviceNameField(manualName, onChange = { manualName = it })
        val manual = selected.filter { body -> seen.none { it.toBody() == body } }
        if (manual.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            manual.forEach { body ->
                val name = names[body]?.takeIf { it.isNotBlank() }?.let { "$it, " }.orEmpty()
                Text(
                    "• $name${body.value} (${body.type.uppercase()})",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDeviceSheet(
    personName: String,
    seen: List<SeenDevice>,
    onAdd: (devices: List<DeviceBody>, names: Map<DeviceBody, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val selected = remember { mutableStateListOf<DeviceBody>() }
    val names = remember { mutableStateMapOf<DeviceBody, String>() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .imePadding()
        ) {
            Text("Add a device for ${displayName(personName)}", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            DeviceChooser(seen, selected, names)
            Spacer(Modifier.height(16.dp))
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = { onAdd(selected.toList(), namesToSave(seen, selected, names)) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (selected.size > 1) "Add ${selected.size} devices" else "Add device") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPersonSheet(
    existingNames: Set<String>,
    seen: List<SeenDevice>,
    onCreate: (name: String, allowanceSeconds: Long, devices: List<DeviceBody>, deviceNames: Map<DeviceBody, String>) -> Unit,
    onDismiss: () -> Unit,
    initialDevices: List<DeviceBody> = emptyList(),
    /** Names already typed for [initialDevices]; otherwise their names on FLTR. */
    initialDeviceNames: Map<DeviceBody, String> = emptyMap(),
) {
    var name by rememberSaveable { mutableStateOf("") }
    var allowance by rememberSaveable { mutableStateOf(60 * 60L) }
    val selected = remember { mutableStateListOf<DeviceBody>().apply { addAll(initialDevices) } }
    val deviceNames = remember {
        mutableStateMapOf<DeviceBody, String>().apply {
            initialDevices.forEach { body ->
                (initialDeviceNames[body] ?: seen.firstOrNull { it.toBody(body.type == "mac") == body }?.name)?.let { put(body, it) }
            }
        }
    }
    val nameError = when {
        name.isEmpty() -> null
        !isValidUserName(name) -> "Use letters, numbers, '.', '_' or '-' (no spaces)"
        name.lowercase() in existingNames -> "There's already someone called that"
        else -> null
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.padding(horizontal = 24.dp).imePadding()) {
            item {
                Text("Add a person", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.trim() },
                    label = { Text("Name") },
                    isError = nameError != null,
                    supportingText = { Text(nameError ?: "One word, e.g. alice") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                AllowancePicker(allowance, onChange = { allowance = it })
                Spacer(Modifier.height(24.dp))
                Text("Their devices", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                DeviceChooser(seen, selected, deviceNames)
                Spacer(Modifier.height(20.dp))
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = { onCreate(name, allowance, selected.toList(), namesToSave(seen, selected, deviceNames)) },
                    enabled = name.isNotEmpty() && nameError == null,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Add ${if (name.isEmpty()) "person" else displayName(name)}") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
