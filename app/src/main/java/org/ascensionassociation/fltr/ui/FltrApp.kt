package org.ascensionassociation.fltr.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.ascensionassociation.fltr.FltrApplication
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.data.DeviceBody
import org.ascensionassociation.fltr.ui.activity.AlertDetailsDialog
import org.ascensionassociation.fltr.ui.activity.AlertItem
import org.ascensionassociation.fltr.data.LOCAL_NETWORK_PERMISSION
import org.ascensionassociation.fltr.data.needsLocalNetworkPermission
import org.ascensionassociation.fltr.ui.activity.ActivityScreen
import org.ascensionassociation.fltr.ui.appliance.ApplianceScreen
import org.ascensionassociation.fltr.ui.components.ProblemState
import org.ascensionassociation.fltr.ui.devices.DevicesGuideDialog
import org.ascensionassociation.fltr.ui.devices.DevicesScreen
import org.ascensionassociation.fltr.ui.family.FamilyScreen
import org.ascensionassociation.fltr.ui.pair.PairScreen
import org.ascensionassociation.fltr.ui.protect.rememberTurnOnProtect
import org.ascensionassociation.fltr.ui.sheets.AddPersonSheet
import org.ascensionassociation.fltr.ui.user.UserScreen
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import org.ascensionassociation.fltr.alerts.AlertPrefs
import org.ascensionassociation.fltr.ui.family.ProtectionBadge

private enum class Tab(val route: String, val label: String, val title: String, val icon: ImageVector) {
    Family("family", "Family", "Family", Icons.Rounded.FamilyRestroom),
    Devices("devices", "Devices", "Devices", Icons.Rounded.Devices),
    // Usage in the middle. The Metrics and Activity routes keep their names, shown as Usage and Blocked.
    Metrics("metrics", "Usage", "Usage", Icons.Rounded.Insights),
    Activity("activity", "Blocked", "Blocked", Icons.Rounded.Block),
    Appliance("appliance", "Settings", "Settings", Icons.Rounded.Settings),
}

@Composable
fun FltrApp(vm: FltrViewModel) {
    val pairing by vm.pairing.collectAsStateWithLifecycle()
    val pairState by vm.pairState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }
    AskForLocalNetwork(onAllowed = { if (pairing != null) vm.localNetworkAllowed() })

    val current = pairing
    Box(Modifier.fillMaxSize()) {
        // Not paired yet, or a pairing link arrived while paired: show pairing.
        if (current == null || pairState != PairState.Idle) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                PairScreen(
                    state = pairState,
                    onCode = vm::pair,
                    onFind = vm::findAppliance,
                    onClaim = vm::claimAppliance,
                    onConfirm = vm::confirmPairing,
                    onSaveAnyway = vm::savePairingAnyway,
                    onDismiss = vm::dismissPairing,
                )
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
        } else {
            Home(vm, current, snackbar)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Home(vm: FltrViewModel, pairing: org.ascensionassociation.fltr.data.Pairing, snackbar: SnackbarHostState) {
    val state by vm.home.collectAsStateWithLifecycle()
    AskForAlerts()
    if (state.offerRemote) {
        OfferRemoteAccess(
            onYes = { vm.dismissRemoteOffer(); vm.setRemoteAccess(true) },
            onNo = vm::dismissRemoteOffer,
        )
    } else if (state.offerProtect) {
        val turnOn = rememberTurnOnProtect()
        OfferRoamingProtection(
            onYes = { vm.dismissProtectOffer(); turnOn() },
            onNo = vm::dismissProtectOffer,
        )
    }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tab.entries.firstOrNull { it.route == route }
    var addPerson by rememberSaveable { mutableStateOf(false) }
    var addPersonDevice by remember { mutableStateOf<DeviceBody?>(null) }
    // A name typed for that device before choosing "Someone new".
    var addPersonDeviceName by remember { mutableStateOf<String?>(null) }
    val uiPrefs = UiPrefs.get(LocalContext.current)
    var showDevicesGuide by rememberSaveable { mutableStateOf(false) }

    // Poll while the app is on screen; stop in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, pairing) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.pollWhileVisible() }
    }

    val refreshLists: () -> Unit = {
        vm.refreshNow()
        when (tab) {
            Tab.Devices -> vm.refreshDevices()
            Tab.Activity -> vm.loadBlocked()
            else -> Unit
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = if (tab != null) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (tab != null) {
                LargeTopAppBar(
                    title = {
                        // Family: whether the home is protected, beside the title, to leave room for people.
                        val status = state.status
                        if (tab == Tab.Family && status != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tab.title, modifier = Modifier.weight(1f))
                                val metrics by vm.metrics.collectAsStateWithLifecycle()
                                ProtectionBadge(
                                    status, Modifier.padding(end = 12.dp),
                                    sites = metrics.metrics?.blockedDomains,
                                    sitesTotal = metrics.metrics?.blockedDomainsTotal ?: 0,
                                    onOpen = vm::loadBlockedSites,
                                )
                            }
                        } else if (tab == Tab.Devices && uiPrefs.devicesGuideHidden) {
                            // The guide to finding each child's devices, put away with "Got it".
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tab.title)
                                IconButton(onClick = { showDevicesGuide = true }) {
                                    Icon(
                                        Icons.Outlined.Info,
                                        contentDescription = "How to find each child's devices",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            Text(tab.title)
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            }
        },
        bottomBar = {
            if (tab != null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = {
                                // Large text grows these only a little: five labels share the
                                // width, and "Settings" would reach the edge of the screen.
                                val density = LocalDensity.current
                                CompositionLocalProvider(
                                    LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f)),
                                ) { Text(t.label, maxLines = 1) }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Nothing loaded yet: show progress, or what's wrong.
        if (!state.loaded) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val problem = state.problem
                if (problem == null) {
                    CircularProgressIndicator()
                } else {
                    ProblemState(problem, onRetry = vm::refreshNow, onPairAgain = vm::forgetAppliance)
                }
            }
            return@Scaffold
        }

        val openActivity by vm.openActivity.collectAsStateWithLifecycle()
        val activityFilter by vm.activityFilter.collectAsStateWithLifecycle()
        LaunchedEffect(openActivity) {
            if (openActivity) {
                // From a notification: the whole list, not the person last picked there.
                nav.navigate(Tab.Activity.route) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
                vm.activityOpened()
            }
        }
        // From a one-block notification: its details over the Family tab, as tapping it there shows.
        val appContext = LocalContext.current
        var blockDetails by remember { mutableStateOf<BlockEntry?>(null) }
        val openBlock by vm.openBlock.collectAsStateWithLifecycle()
        LaunchedEffect(openBlock) {
            openBlock?.let { entry ->
                nav.navigate(Tab.Family.route) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                blockDetails = entry
                vm.blockOpened()
            }
        }
        blockDetails?.takeIf { it.reason == BlockEntry.REASON_BEDTIME && it.user != null }?.let { entry ->
            // A try at bedtime: that night's tries, as in the Blocked tab, once the blocks have loaded.
            val item = remember(entry, state.blocks) {
                val zone = java.time.ZoneId.systemDefault()
                val night = parseTime(entry.time)?.let { org.ascensionassociation.fltr.ui.activity.nightOf(it, zone) }
                org.ascensionassociation.fltr.ui.activity.alertFeed(state.blocks, emptyList(), zone)
                    .filterIsInstance<AlertItem.Bedtime>()
                    .firstOrNull { b -> b.entries.first().user == entry.user && b.time?.let { org.ascensionassociation.fltr.ui.activity.nightOf(it, zone) } == night }
                    ?: AlertItem.Bedtime(listOf(entry))
            }
            org.ascensionassociation.fltr.ui.activity.BedtimeDetailsDialog(
                item, state.devices,
                onSeeAll = {
                    blockDetails = null
                    vm.showActivity(person = entry.user, kind = org.ascensionassociation.fltr.ui.activity.alertKind(item))
                },
                onClear = { blockDetails = null; AlertPrefs.get(appContext).clearFromHome(item.stableKey, null) },
                onDismiss = { blockDetails = null },
            )
        }
        blockDetails?.takeUnless { it.reason == BlockEntry.REASON_BEDTIME && it.user != null }?.let { entry ->
            // With every attempt that day, as in the Blocked tab, once the blocks have loaded.
            val item = remember(entry, state.blocks) {
                val zone = java.time.ZoneId.systemDefault()
                val key = org.ascensionassociation.fltr.ui.activity.sameBlock(entry, zone)
                org.ascensionassociation.fltr.ui.activity.alertFeed(state.blocks, emptyList(), zone)
                    .filterIsInstance<AlertItem.Block>()
                    .firstOrNull { key != null && org.ascensionassociation.fltr.ui.activity.sameBlock(it.entry, zone) == key }
                    ?: AlertItem.Block(entry, 0)
            }
            AlertDetailsDialog(
                item, state.devices,
                onSeeAll = {
                    blockDetails = null
                    vm.showActivity(person = entry.user, kind = org.ascensionassociation.fltr.ui.activity.alertKind(item))
                },
                onClear = { blockDetails = null; AlertPrefs.get(appContext).clearFromHome(item.stableKey, null) },
                onDismiss = { blockDetails = null },
            )
        }
        val openDevices by vm.openDevices.collectAsStateWithLifecycle()
        LaunchedEffect(openDevices) {
            if (openDevices) {
                nav.navigate(Tab.Devices.route) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                vm.devicesOpened()
            }
        }
        val openUser by vm.openUser.collectAsStateWithLifecycle()
        LaunchedEffect(openUser) {
            openUser?.let { name ->
                nav.navigate("user/$name") { launchSingleTop = true }
                vm.userOpened()
            }
        }

        NavHost(nav, startDestination = Tab.Family.route) {
            composable(Tab.Family.route) {
                LaunchedEffect(Unit) { vm.refreshBlocks() }
                FamilyScreen(
                    state = state,
                    contentPadding = padding,
                    onRefresh = refreshLists,
                    onPairAgain = vm::forgetAppliance,
                    onOpenUser = { nav.navigate("user/$it") },
                    onAddPerson = { vm.refreshDevices(); addPerson = true },
                    onPause = vm::setPaused,
                    onExtra = vm::addExtra,
                    onDecide = vm::decide,
                    onPauseHome = vm::pauseHome,
                    onResumeHome = vm::resumeHome,
                    threat = org.ascensionassociation.fltr.ui.activity.ThreatActions(vm::alertExpected, vm::letGo, vm::blockFromAlert),
                    onOpenAlerts = {
                        // Everyone's alerts, as on the card, not the person last picked there.
                        nav.navigate(Tab.Activity.route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(Tab.Devices.route) {
                LaunchedEffect(Unit) { vm.refreshDevices() }
                DevicesScreen(
                    state = state,
                    contentPadding = padding,
                    refreshing = state.refreshing,
                    onRefresh = refreshLists,
                    onPairAgain = vm::forgetAppliance,
                    onAssign = vm::assignDevice,
                    onRename = vm::renameDevice,
                    onBlock = vm::setDeviceBlocked,
                    onSignOut = vm::signOut,
                    onExtend = vm::extendSession,
                    onAddPerson = { device, name -> addPersonDevice = device; addPersonDeviceName = name; addPerson = true },
                    onForget = vm::forgetDevice,
                    onSmartHome = vm::setSmartHome,
                    onAllowOnDevice = { device, domain, allow ->
                        device.mac?.let { vm.allowOnDevice(it, device.title ?: "this device", domain, allow) }
                    },
                    loadBlocks = vm::recentBlocks,
                    onShared = vm::makeShared,
                    onTrust = vm::trustDevice,
                    guideHidden = uiPrefs.devicesGuideHidden,
                    onHideGuide = { uiPrefs.hideDevicesGuide() },
                )
            }
            composable(Tab.Activity.route) {
                // Viewing the full list marks the alerts read.
                val context = LocalContext.current
                val newest = remember(state.blocks, state.status?.events) {
                    org.ascensionassociation.fltr.ui.activity.alertFeed(state.blocks, state.status?.events.orEmpty()).firstOrNull()?.time
                }
                LaunchedEffect(newest) {
                    newest?.let { AlertPrefs.get(context).markAlertsSeen(it) }
                    vm.dismissEvents() // shown here: no longer pinned on the Family tab
                }
                LaunchedEffect(Unit) { vm.loadBlocked() }
                val older by vm.olderBlocks.collectAsStateWithLifecycle()
                ActivityScreen(
                    state = state,
                    older = older,
                    onLoadRange = vm::loadBlockRange,
                    onClearRange = vm::clearBlockRange,
                    contentPadding = padding,
                    refreshing = state.refreshing,
                    onRefresh = refreshLists,
                    onPairAgain = vm::forgetAppliance,
                    onAllowSite = { vm.allowSite(it) },
                    onOpenUser = { nav.navigate("user/$it") },
                    onAllowOnDevice = { mac, what, domain -> vm.allowOnDevice(mac, what, domain, true) },
                    requested = activityFilter,
                    onFiltered = vm::activityFiltered,
                    threat = org.ascensionassociation.fltr.ui.activity.ThreatActions(vm::alertExpected, vm::letGo, vm::blockFromAlert),
                )
            }
            composable(Tab.Metrics.route) {
                val metrics by vm.metrics.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { vm.loadMetrics(); vm.refreshDevices() } // devices: which are smart home
                org.ascensionassociation.fltr.ui.metrics.MetricsScreen(
                    state = metrics,
                    contentPadding = padding,
                    onRefresh = vm::loadMetrics,
                    onPeriod = vm::setMetricsPeriod,
                    onSpeedTest = vm::runSpeedTest,
                    smartHome = remember(state.devices) {
                        state.devices.filter { it.smartHome }.mapNotNull { d -> d.mac?.let { "mac " + it.lowercase() } }.toSet()
                    },
                )
            }
            composable(Tab.Appliance.route) {
                LaunchedEffect(Unit) { vm.refreshDevices() } // for the router's address
                ApplianceScreen(
                    state = state,
                    pairing = pairing,
                    contentPadding = padding,
                    onRefresh = vm::refreshNow,
                    onPairAgain = vm::forgetAppliance,
                    onForget = vm::forgetAppliance,
                    onResetAppliance = vm::resetAppliance,
                    onLoadProtocols = vm::loadProtocols,
                    onSaveProtocols = { list, onDone -> vm.saveProtocols(list, onDone) },
                    onLoadAllowlist = vm::loadAllowlist,
                    onAllowSite = { d, onDone -> vm.allowSite(d, onDone) },
                    onUnallowSite = vm::unallowSite,
                    onCheckSite = { d, onResult -> vm.checkSite(d, onResult) },
                    onSetTimeZone = vm::setTimeZone,
                    onSetSignIn = vm::setSignIn,
                    onSetIpv6Blocked = vm::setIpv6Blocked,
                    onSetOisdBig = vm::setOisdBig,
                    onSetThreatAlerts = vm::setThreatAlerts,
                    onSetRemoteAccess = vm::setRemoteAccess,
                    onCheckRemote = vm::checkRemote,
                    onRemovePhone = vm::removePhone,
                    onInvitePhone = vm::invitePhone,
                )
            }
            composable(
                "user/{name}",
                arguments = listOf(navArgument("name") { type = NavType.StringType }),
            ) { backStackEntry ->
                val name = backStackEntry.arguments?.getString("name").orEmpty()
                LaunchedEffect(name) {
                    vm.refreshBlocks()
                    vm.refreshDevices()
                }
                UserScreen(
                    name = name,
                    state = state,
                    onBack = { nav.popBackStack() },
                    onPause = vm::setPaused,
                    onExtra = vm::addExtra,
                    onSetAllowance = vm::setAllowance,
                    onAddDevices = vm::addDevices,
                    onRemoveDevice = vm::removeDevice,
                    onDelete = { user -> vm.deleteUser(user) { nav.popBackStack() } },
                    onLoadDevices = vm::refreshDevices,
                    onSetBedtime = vm::setBedtime,
                    onSetPin = vm::setPin,
                    onAllowSite = { vm.allowSite(it) },
                    onAllowOnDevice = { mac, what, domain -> vm.allowOnDevice(mac, what, domain, true) },
                    onInviteCompanion = vm::inviteCompanion,
                    onCheckCompanions = vm::checkCompanions,
                    onCompanionLinked = vm::companionLinked,
                    onNameCompanion = vm::nameCompanion,
                    onReleaseCompanion = vm::releaseCompanion,
                    onForgetCompanion = vm::forgetCompanion,
                )
            }
        }

        if (showDevicesGuide) {
            DevicesGuideDialog(hasPeople = state.users.isNotEmpty(), onDismiss = { showDevicesGuide = false })
        }

        if (addPerson) {
            AddPersonSheet(
                existingNames = state.users.map { it.name.lowercase() }.toSet(),
                seen = state.devices,
                initialDevices = listOfNotNull(addPersonDevice),
                initialDeviceNames = addPersonDevice?.let { d -> addPersonDeviceName?.let { mapOf(d to it) } }.orEmpty(),
                onCreate = { name, allowance, devices, deviceNames ->
                    vm.createUser(name, allowance, devices, deviceNames) {
                        addPerson = false
                        addPersonDevice = null
                        addPersonDeviceName = null
                    }
                },
                onDismiss = { addPerson = false; addPersonDevice = null; addPersonDeviceName = null },
            )
        }
    }
}

/**
 * Asked once, after pairing on the home Wi-Fi with an appliance that offers
 * remote access: Yes is the recommended answer, and Settings can change it.
 */
@Composable
private fun OfferRemoteAccess(onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        icon = { Icon(Icons.Rounded.Public, contentDescription = null) },
        title = { Text("Manage FLTR away from home?") },
        text = {
            Text(
                "Change settings and see alerts from anywhere, not just on your home Wi-Fi. " +
                    "This phone reaches FLTR through FLTR's relays, which only pass along encrypted traffic. " +
                    "You can change this later in Settings."
            )
        },
        confirmButton = { Button(shape = MaterialTheme.shapes.small, onClick = onYes) { Text("Turn on") } },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onNo) { Text("Not now") } },
    )
}

/**
 * Asked once after pairing, while roaming protection is off: the phone
 * filters itself away from home too. Settings can change it.
 */
@Composable
private fun OfferRoamingProtection(onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        icon = { Icon(Icons.Rounded.Public, contentDescription = null) },
        title = { Text("Turn on roaming protection?") },
        text = {
            Text(
                "Protect this device on any network, even when traveling. At home, your FLTR appliance filters it as usual. " +
                    "Android asks once to allow FLTR's VPN. You can change this later in Settings."
            )
        },
        confirmButton = { Button(shape = MaterialTheme.shapes.small, onClick = onYes) { Text("Turn on") } },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onNo) { Text("Not now") } },
    )
}

/**
 * Asks on Android 17 and later to reach devices on the home network ("Nearby
 * devices"), without which the app can't find or talk to the appliance. Asked
 * first, before pairing; if it's turned down, the errors say where to allow it.
 */
@Composable
private fun AskForLocalNetwork(onAllowed: () -> Unit) {
    if (!needsLocalNetworkPermission()) return
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onAllowed()
    }
    LaunchedEffect(Unit) {
        val app = context.applicationContext as FltrApplication
        if (!asked && !app.homeNetwork.localNetworkAllowed()) {
            asked = true
            launcher.launch(LOCAL_NETWORK_PERMISSION)
        }
    }
}

/**
 * Once paired, asks (on Android 13 and later) to post notifications, so the
 * parent hears when FLTR stops protecting the home or something changes.
 * Android stops showing the prompt after it's been turned down twice.
 */
@Composable
private fun AskForAlerts() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (!asked && !ProtectionAlerts.allowed(context)) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
