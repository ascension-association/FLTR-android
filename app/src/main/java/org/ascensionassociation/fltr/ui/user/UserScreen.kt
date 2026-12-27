package org.ascensionassociation.fltr.ui.user

import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.rounded.Password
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.DeviceBody
import org.ascensionassociation.fltr.data.FltrUser
import org.ascensionassociation.fltr.data.LinkedPhone
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.UserDevice
import org.ascensionassociation.fltr.ui.HomeState
import org.ascensionassociation.fltr.ui.activity.AlertDetailsDialog
import org.ascensionassociation.fltr.ui.activity.AlertItem
import org.ascensionassociation.fltr.ui.activity.AllowSiteDialog
import org.ascensionassociation.fltr.ui.activity.BlockRow
import org.ascensionassociation.fltr.ui.components.Illustrated
import org.ascensionassociation.fltr.ui.components.PersonAvatar
import org.ascensionassociation.fltr.ui.components.Pill
import org.ascensionassociation.fltr.ui.components.SectionTitle
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.components.TimeRing
import org.ascensionassociation.fltr.ui.family.statusLine
import org.ascensionassociation.fltr.ui.matches
import org.ascensionassociation.fltr.ui.sheets.AddDeviceSheet
import org.ascensionassociation.fltr.ui.sheets.AllowancePicker
import org.ascensionassociation.fltr.ui.theme.FltrTheme
import org.ascensionassociation.fltr.util.displayDeviceValue
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.formatDuration
import org.ascensionassociation.fltr.util.isIpRange
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Switch
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import org.ascensionassociation.fltr.data.Bedtime
import org.ascensionassociation.fltr.data.ScheduleMode
import org.ascensionassociation.fltr.data.allowanceWeek
import org.ascensionassociation.fltr.data.baseAndOverrides
import org.ascensionassociation.fltr.data.bedtimeOf
import org.ascensionassociation.fltr.data.bedtimeWeek
import org.ascensionassociation.fltr.data.dayGroups
import org.ascensionassociation.fltr.data.modeOf
import org.ascensionassociation.fltr.ui.sheets.DayGroupChips
import org.ascensionassociation.fltr.ui.sheets.ScheduleModeRow
import org.ascensionassociation.fltr.ui.sheets.fitSchedule
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.util.formatClockText

private val EXTRA_CHOICES = listOf(15L, 30L, 60L, 120L)

/** Daily time when the parent turns a limit on: 2 hours every day. */
private const val DEFAULT_ALLOWANCE = 2 * 3600L

/** Daily time with no limit: all day. */
private const val NO_LIMIT = 24 * 3600L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserScreen(
    name: String,
    state: HomeState,
    onBack: () -> Unit,
    onPause: (FltrUser, Boolean) -> Unit,
    onExtra: (FltrUser, Long) -> Unit,
    onSetAllowance: (FltrUser, Long?, Map<String, Long>) -> Unit,
    onAddDevices: (FltrUser, List<DeviceBody>, Map<DeviceBody, String>) -> Unit,
    onRemoveDevice: (FltrUser, DeviceBody) -> Unit,
    onDelete: (FltrUser) -> Unit,
    onLoadDevices: () -> Unit,
    onSetBedtime: (FltrUser, Bedtime?) -> Unit = { _, _ -> },
    onSetPin: (FltrUser, String?) -> Unit = { _, _ -> },
    onAllowSite: (domain: String) -> Unit = {},
    /** Allows a site on one device only, by its MAC address (FLTR 0.3.12 and later). */
    onAllowOnDevice: (mac: String, what: String, domain: String) -> Unit = { _, _, _ -> },
    /** Links, releases and forgets phones with Roam Companion (FLTR 0.6.18). */
    onInviteCompanion: (FltrUser, onLink: (String?) -> Unit) -> Unit = { _, _ -> },
    onCheckCompanions: () -> Unit = {},
    onCompanionLinked: (LinkedPhone) -> Unit = {},
    onNameCompanion: (LinkedPhone, String) -> Unit = { _, _ -> },
    onReleaseCompanion: (LinkedPhone) -> Unit = {},
    onForgetCompanion: (LinkedPhone) -> Unit = {},
) {
    val user = state.user(name)
    var allowing by remember { mutableStateOf<BlockEntry?>(null) }
    var blockDetails by remember { mutableStateOf<BlockEntry?>(null) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var addDevice by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(displayName(name)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (user?.managed == true) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Remove ${displayName(name)}") },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (user == null) {
            Illustrated(
                title = "Not found",
                body = "${displayName(name)} isn't on your FLTR appliance any more.",
                primary = "Back" to onBack,
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { TodayCard(user) }
            item { PauseCard(user, onToggle = { onPause(user, !user.paused) }) }
            item { ExtraTimeCard(user, onExtra = { onExtra(user, it) }) }
            item {
                AllowanceCard(
                    user,
                    canUseRulesDefault = user.managed,
                    onSet = { seconds, days -> onSetAllowance(user, seconds, days) },
                )
            }
            item { BedtimeCard(user, timeZone = state.status?.timezone, onSet = { onSetBedtime(user, it) }) }
            // Only on appliances with sign-in.
            if (state.signIn != null && !user.shared) item { PinCard(user, signInOn = state.signIn, onSet = { onSetPin(user, it) }) }
            item {
                DevicesCard(
                    user = user,
                    seen = state.devices,
                    onAdd = { onLoadDevices(); addDevice = true },
                    onRemove = { onRemoveDevice(user, it) },
                )
            }
            state.companions?.filter { it.user == user.name }?.let { phones ->
                if (!user.shared || phones.isNotEmpty()) item {
                    CompanionCard(
                        person = user.name,
                        phones = phones,
                        devices = state.devices,
                        onInvite = { onLink -> onLoadDevices(); onInviteCompanion(user, onLink) },
                        onName = onNameCompanion,
                        onCheck = onCheckCompanions,
                        onLinked = onCompanionLinked,
                        onRelease = onReleaseCompanion,
                        onForget = onForgetCompanion,
                    )
                }
            }
            item {
                RecentBlocks(
                    state.blocks.filter { it.user == user.name && !it.allowed && !it.isChange }.take(8),
                    devices = state.devices,
                    onAllow = { allowing = it },
                    onDetails = { blockDetails = it },
                )
            }
        }

        allowing?.let { e ->
            val what = e.deviceLabel(state.devices)
            AllowSiteDialog(
                e, what,
                onAllow = { d, mac -> allowing = null; if (mac != null) onAllowOnDevice(mac, what, d) else onAllowSite(d) },
                onDismiss = { allowing = null },
            )
        }
        blockDetails?.let { e ->
            AlertDetailsDialog(AlertItem.Block(e, state.blocks.indexOf(e)), state.devices, onDismiss = { blockDetails = null })
        }

        if (addDevice) {
            val mine = user.devices.map { it.toBody() }
            AddDeviceSheet(
                personName = user.name,
                seen = state.devices.filter { d -> mine.none { it.matches(DeviceBody("mac", d.mac ?: "")) || it.matches(DeviceBody("ip", d.ip)) } },
                onAdd = { devices, names -> addDevice = false; onAddDevices(user, devices, names) },
                onDismiss = { addDevice = false },
            )
        }
        // The appliance refuses: the phone would be left with nobody's rules.
        val linked = state.companions.orEmpty().filter { it.user == name }
        if (confirmDelete && linked.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Release their phone first") },
                text = {
                    Text(
                        "${linked.joinToString(" and ") { it.title }} still " + (if (linked.size == 1) "gets" else "get") +
                            " ${displayName(name)}'s rules. Release it under Roam Companion on this page, then remove ${displayName(name)}."
                    )
                },
                confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmDelete = false }) { Text("OK") } },
            )
        } else if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Remove ${displayName(name)}?") },
                text = {
                    Text(
                        if (user.devices.any { !it.editable })
                            "This removes what you set in the app. ${displayName(name)} stays because rules.txt lists them."
                        else "Their devices will follow FLTR's default rules again."
                    )
                },
                confirmButton = {
                    Button(
                        shape = MaterialTheme.shapes.small,
                        onClick = { confirmDelete = false; onDelete(user) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("Remove") }
                },
                dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmDelete = false }) { Text("Cancel") } },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayCard(user: FltrUser) {
    val extra = FltrTheme.colors
    StickerCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            TimeRing(
                fraction = user.remainingFraction,
                size = 180.dp,
                stroke = 16.dp,
                color = when {
                    user.paused || user.remainingSeconds == 0L -> MaterialTheme.colorScheme.tertiary
                    user.remainingFraction < 0.2f -> extra.warn
                    else -> MaterialTheme.colorScheme.secondary
                },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PersonAvatar(user.name, size = 44.dp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when {
                            user.paused -> "Paused"
                            else -> formatDuration(user.remainingSeconds)
                        },
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    if (!user.paused) Text("left today", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(statusLine(user), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill("Used ${formatDuration(user.usedSeconds)}")
                if (user.extraSeconds > 0) {
                    Pill(
                        "+${formatDuration(user.extraSeconds)} extra",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            user.allSeconds?.takeIf { it > user.usedSeconds }?.let {
                Spacer(Modifier.height(12.dp))
                Text("All activity today: ${formatDuration(it)}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "This also has calls and any other categories you left out, and quiet moments such as reading a long page. Those don't use up their time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PauseCard(user: FltrUser, onToggle: () -> Unit) {
    StickerCard(
        Modifier.fillMaxWidth(),
        color = if (user.paused) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (user.paused) "Paused" else "Pause", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (user.paused) "No time until you resume or the daily reset."
                    else "Stop their time right now, until the daily reset.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(12.dp))
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = onToggle,
                colors = if (user.paused) ButtonDefaults.buttonColors()
                else ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
            ) {
                Icon(if (user.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text(if (user.paused) "Resume" else "Pause")
            }
        }
    }
}

/**
 * When the person's devices get no internet at all: every night alike, or
 * night by night (FLTR 0.4.10), with nights off. Off until the parent turns
 * it on; turning it on starts it at 9 PM to 6 AM. Times are the FLTR appliance's, in its
 * time zone, whatever the devices' clocks say.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BedtimeCard(user: FltrUser, timeZone: String?, onSet: (Bedtime?) -> Unit) {
    val bt = user.bedtime
    var picking by rememberSaveable { mutableStateOf<String?>(null) } // "from" or "to"
    var editingNight by rememberSaveable { mutableStateOf(false) } // a chip's nights, in a dialog
    val week = bt?.let { bedtimeWeek(it) }
    // The mode is the parent's choice while here; nights alike still show as chosen.
    var mode by rememberSaveable(bt == null) { mutableStateOf(week?.let { modeOf(it, nights = true) } ?: ScheduleMode.EVERY_DAY) }
    var group by rememberSaveable { mutableIntStateOf(0) }
    val groups = dayGroups(mode, nights = true)
    val editing = groups[group.coerceAtMost(groups.lastIndex)]
    val night = week?.get(editing.days.first())
    val span = { n: Bedtime? -> n?.let { "${formatClockText(it.from)} to ${formatClockText(it.to)}" } ?: "none" }
    StickerCard(
        Modifier.fillMaxWidth(),
        color = if (user.bedtimeNow) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Bedtime", style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        bt == null || week == null -> "No internet at all on their devices at night."
                        user.bedtimeNow -> "It's bedtime: no internet until " +
                            (parseTime(user.bedtimeEnds)?.atZone(applianceZone(timeZone))?.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))
                                ?: formatClockText(bt.to)) + "."
                        modeOf(week, nights = true) == ScheduleMode.EVERY_DAY -> "No internet from ${formatClockText(bt.from)} to ${formatClockText(bt.to)}, every night."
                        else -> scheduleText(week, nights = true) { span(it) } + "."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = bt != null, onCheckedChange = { on -> onSet(if (on) Bedtime.DEFAULT else null) })
        }
        if (bt != null && week != null) {
            Spacer(Modifier.height(10.dp))
            ScheduleModeRow(mode, nights = true, onChange = { m ->
                mode = m
                group = 0
                // Every night alike: the times most nights with a bedtime have.
                val fitted = if (m == ScheduleMode.EVERY_DAY) bedtimeOf(week)?.let { Bedtime(it.from, it.to) }
                else bedtimeOf(fitSchedule(week, m, nights = true))
                if (fitted != bt) onSet(fitted)
            })
            val setNight = { n: Bedtime? -> onSet(bedtimeOf(week + editing.days.associateWith { n })) }
            val times = @Composable {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (night != null) {
                        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { picking = "from" }, modifier = Modifier.weight(1f)) {
                            Text("From ${formatClockText(night.from)}")
                        }
                        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { picking = "to" }, modifier = Modifier.weight(1f)) {
                            Text("To ${formatClockText(night.to)}")
                        }
                    }
                }
            }
            if (groups.size > 1) {
                // Tapping nights opens them, to change their times or give them none.
                Spacer(Modifier.height(8.dp))
                DayGroupChips(groups, group, value = { span(week[it.days.first()]) }, onSelect = { group = it; editingNight = true })
                Text(
                    "Tap nights to change them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                Spacer(Modifier.height(10.dp))
                times()
            }
            if (editingNight && groups.size > 1) {
                // A night off: no bedtime those nights, unless it's the last night with one.
                val off = night == null
                val others = week.filterKeys { it !in editing.days }.values.any { it != null }
                AlertDialog(
                    onDismissRequest = { editingNight = false },
                    title = { Text("Bedtime: ${editing.label}") },
                    text = {
                        Column {
                            times()
                            if (off || others) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                                    Text("No bedtime these nights", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Switch(checked = off, onCheckedChange = { on ->
                                        setNight(if (on) null else (baseAndOverrides(week).first ?: Bedtime(Bedtime.DEFAULT.from, Bedtime.DEFAULT.to)))
                                    })
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { editingNight = false }) { Text("Done") } },
                )
            }
            Text(
                "Their devices can't use the internet at all then. " +
                    "A night's bedtime runs into the next morning. " +
                    "It follows FLTR's own clock" + (timeZone?.let { " ($it)" } ?: "") + "; changing a device's clock changes nothing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            val which = picking
            if (night != null && which != null) {
                val current = java.time.LocalTime.parse(if (which == "from") night.from else night.to)
                val state = rememberTimePickerState(initialHour = current.hour, initialMinute = current.minute)
                AlertDialog(
                    onDismissRequest = { picking = null },
                    title = { Text((if (which == "from") "Bedtime starts" else "Bedtime ends") + if (groups.size > 1) ": ${editing.label}" else "") },
                    text = { TimePicker(state = state) },
                    confirmButton = {
                        Button(shape = MaterialTheme.shapes.small, onClick = {
                            val t = "%02d:%02d".format(state.hour, state.minute)
                            val next = if (which == "from") night.copy(from = t) else night.copy(to = t)
                            picking = null
                            if (next.from != next.to) setNight(next)
                        }) { Text("Set") }
                    },
                    dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { picking = null }) { Text("Cancel") } },
                )
            }
        }
    }
}

/**
 * A weekly schedule for the parent: "School nights 9:00 PM to 6:00 AM; Fri
 * and Sat nights 10:30 PM to 8:00 AM", or day by day.
 */
private fun <T> scheduleText(week: Map<String, T>, nights: Boolean, value: (T) -> String): String =
    dayGroups(modeOf(week, nights), nights).joinToString("; ") { g -> "${g.label} ${value(week.getValue(g.days.first()))}" }

/**
 * The PIN [user] signs in a new device with on FLTR's page, when sign-in
 * for new devices is on. FLTR keeps only a hash, so it can't be shown.
 */
@Composable
private fun PinCard(user: FltrUser, signInOn: Boolean, onSet: (String?) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Password, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Sign-in PIN", style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        !user.hasPin -> "No PIN: ${displayName(user.name)} can't sign in a new device at my.fltr.us."
                        signInOn -> "${displayName(user.name)} signs in a new phone, tablet or laptop at my.fltr.us with it."
                        else -> "Set. It's used when sign-in for new devices is on (Settings tab)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { editing = true }, modifier = Modifier.weight(1f)) {
                Text(if (user.hasPin) "Change PIN" else "Set a PIN")
            }
            if (user.hasPin) {
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { onSet(null) }, modifier = Modifier.weight(1f)) { Text("Remove") }
            }
        }
    }
    if (editing) {
        var pin by rememberSaveable { mutableStateOf("") }
        var again by rememberSaveable { mutableStateOf("") }
        val valid = pin.length in 4..6 && pin.all { it.isDigit() }
        val error = when {
            pin.isNotEmpty() && !valid -> "4 to 6 digits"
            again.isNotEmpty() && again != pin -> "The PINs don't match"
            else -> null
        }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(if (user.hasPin) "New PIN for ${displayName(user.name)}" else "PIN for ${displayName(user.name)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val digits = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    OutlinedTextField(
                        value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(6) }, label = { Text("PIN") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = digits,
                    )
                    OutlinedTextField(
                        value = again, onValueChange = { again = it.filter(Char::isDigit).take(6) }, label = { Text("Again") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = digits,
                        isError = error != null, supportingText = { Text(error ?: "Tell ${displayName(user.name)}; FLTR can't show it later.") },
                    )
                }
            },
            confirmButton = {
                Button(shape = MaterialTheme.shapes.small, enabled = valid && again == pin, onClick = { editing = false; onSet(pin) }) { Text("Save") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}

private fun applianceZone(name: String?): java.time.ZoneId =
    name?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() } ?: java.time.ZoneId.systemDefault()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtraTimeCard(user: FltrUser, onExtra: (Long) -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        Text("Extra time today", style = MaterialTheme.typography.titleMedium)
        Text(
            "A reward or a little more time to finish something. It ends at the daily reset.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EXTRA_CHOICES.forEach { minutes ->
                AssistChip(
                    onClick = { onExtra(minutes * 60) },
                    label = { Text("+${formatDuration(minutes * 60)}") },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
            if (user.extraSeconds > 0) {
                val back = minOf(user.extraSeconds, 15 * 60L)
                AssistChip(
                    onClick = { onExtra(-back) },
                    label = { Text("Take back ${formatDuration(back)}") },
                    leadingIcon = { Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
        }
    }
}

/**
 * The person's daily time, set like bedtime: the switch turns a daily limit
 * on, starting at [DEFAULT_ALLOWANCE] every day, and off (all day, every
 * day: FLTR has no "no limit", so it's 24 hours). The amount can differ by
 * day. [onSet] gets the every-day value (null: FLTR's default) and the days
 * that differ from it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllowanceCard(user: FltrUser, canUseRulesDefault: Boolean, onSet: (Long?, Map<String, Long>) -> Unit) {
    val week = allowanceWeek(user)
    val limited = week.values.any { it < NO_LIMIT }
    var editingAmount by rememberSaveable { mutableStateOf(false) }
    // The mode is the parent's choice while here; days alike still show as chosen.
    var mode by rememberSaveable(limited) { mutableStateOf(modeOf(week, nights = false)) }
    var group by rememberSaveable { mutableIntStateOf(0) }
    val groups = dayGroups(mode, nights = false)
    val editing = groups[group.coerceAtMost(groups.lastIndex)]
    val amount = { s: Long -> if (s == 0L) "Always blocked" else formatDuration(s) }
    val setWeek = { w: Map<String, Long> -> baseAndOverrides(w).let { (base, days) -> onSet(base, days) } }
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Daily time", style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        !limited -> "No daily limit."
                        modeOf(week, nights = false) == ScheduleMode.EVERY_DAY ->
                            if (user.allowanceSeconds == 0L) "Always blocked, every day." else "${formatDuration(user.allowanceSeconds)} every day."
                        else -> "${amount(user.allowanceSeconds)} today. " + scheduleText(week, nights = false) { amount(it) } + "."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = limited, onCheckedChange = { on -> onSet(if (on) DEFAULT_ALLOWANCE else NO_LIMIT, emptyMap()) })
        }
        if (limited) {
            Spacer(Modifier.height(10.dp))
            ScheduleModeRow(mode, nights = false, onChange = { m ->
                mode = m
                group = 0
                val fitted = fitSchedule(week, m, nights = false)
                if (fitted != week) setWeek(fitted)
            })
            if (groups.size > 1) {
                Spacer(Modifier.height(8.dp))
                // Tapping days opens them, to change their time.
                DayGroupChips(groups, group, value = { amount(week.getValue(it.days.first())) }, onSelect = { group = it; editingAmount = true })
                Text(
                    "Tap days to change them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            val current = week.getValue(editing.days.first())
            if (groups.size == 1) {
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = { editingAmount = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                ) {
                    Text(if (current == 0L) "Always blocked" else "${formatDuration(current)} a day")
                }
            }
            Text(
                "Shared by all of ${displayName(user.name)}'s devices. Everything they actively do online counts, websites too, except calls and " +
                    "any other categories you left out in Settings. Background traffic, such as app updates and photo backups, doesn't.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (editingAmount) {
                var picked by rememberSaveable { mutableLongStateOf(current) }
                AlertDialog(
                    onDismissRequest = { editingAmount = false },
                    title = { Text("Daily time" + if (groups.size > 1) ": ${editing.label}" else "") },
                    text = { AllowancePicker(picked, onChange = { picked = it }) },
                    confirmButton = {
                        Button(shape = MaterialTheme.shapes.small, onClick = {
                            editingAmount = false
                            val next = week + editing.days.associateWith { picked }
                            if (next != week) setWeek(next)
                        }) { Text("Set") }
                    },
                    dismissButton = {
                        Row {
                            if (canUseRulesDefault) {
                                TextButton(shape = MaterialTheme.shapes.small, onClick = { editingAmount = false; onSet(null, emptyMap()) }) {
                                    Text("FLTR default")
                                }
                            }
                            TextButton(shape = MaterialTheme.shapes.small, onClick = { editingAmount = false }) { Text("Cancel") }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun DevicesCard(user: FltrUser, seen: List<SeenDevice>, onAdd: () -> Unit, onRemove: (DeviceBody) -> Unit) {
    StickerCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Devices", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
                Text("Add")
            }
        }
        if (user.devices.isEmpty()) {
            Text(
                "No devices yet. Add the phones, tablets and computers ${displayName(user.name)} uses.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        user.devices.forEach { device -> DeviceRow(device, seen, onRemove) }
    }
}

@Composable
private fun DeviceRow(device: UserDevice, seen: List<SeenDevice>, onRemove: (DeviceBody) -> Unit) {
    val body = device.toBody()
    val match = seen.firstOrNull { s ->
        (s.mac != null && body.matches(DeviceBody("mac", s.mac))) || body.matches(DeviceBody("ip", s.ip))
    }
    val range = isIpRange(device.type, device.value)
    val signedIn = device.source == UserDevice.SOURCE_SIGNIN
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (range) Icons.Rounded.Hub else Icons.Rounded.Devices,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                device.name ?: match?.title ?: if (range) "A range of addresses" else displayDeviceValue(device.type, device.value),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "${device.type.uppercase()} ${displayDeviceValue(device.type, device.value)}" +
                    (if (device.type == "mac" && match != null) " · IP ${match.ip}" else "") + when {
                    device.editable -> ""
                    signedIn -> " · signed in at my.fltr.us until the daily reset"
                    else -> " · from rules.txt"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (device.editable) {
            IconButton(onClick = { onRemove(body) }) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove ${device.value}")
            }
        } else if (!signedIn) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = "Set in rules.txt; change it there",
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

/**
 * The person's latest blocks. Tapping one offers to allow the site, as in
 * Activity, or shows its details when it can't be allowed.
 */
@Composable
private fun RecentBlocks(
    blocks: List<BlockEntry>,
    devices: List<SeenDevice>,
    onAllow: (BlockEntry) -> Unit,
    onDetails: (BlockEntry) -> Unit,
) {
    if (blocks.isEmpty()) return
    Column {
        SectionTitle("Recently blocked")
        if (blocks.any { it.canAllow }) {
            Text(
                "Tap a blocked site to allow it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        StickerCard(Modifier.fillMaxWidth()) {
            blocks.forEach { e ->
                BlockRow(
                    e,
                    showUser = false,
                    onClick = if (e.canAllow) ({ onAllow(e) }) else ({ onDetails(e) }),
                    devices = devices,
                    onClickLabel = if (e.canAllow) "Allow this site" else "Show details",
                )
            }
        }
    }
}
