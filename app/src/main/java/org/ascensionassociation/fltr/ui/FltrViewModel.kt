package org.ascensionassociation.fltr.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.ascensionassociation.fltr.protect.ProtectPrefs
import org.ascensionassociation.fltr.FltrApplication
import org.ascensionassociation.fltr.alerts.AlertPrefs
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.SiteCheck
import org.ascensionassociation.fltr.data.ApiException
import org.ascensionassociation.fltr.data.AwayAccess
import org.ascensionassociation.fltr.data.AwayRoute
import org.ascensionassociation.fltr.data.AdminPhone
import org.ascensionassociation.fltr.data.LinkedPhone
import org.ascensionassociation.fltr.data.PhoneToken
import org.ascensionassociation.fltr.data.RemoteStatus
import org.ascensionassociation.fltr.data.Bedtime
import org.ascensionassociation.fltr.data.allowanceWeek
import org.ascensionassociation.fltr.data.baseAndOverrides
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.ApplianceFinder
import org.ascensionassociation.fltr.data.CredentialStore
import org.ascensionassociation.fltr.data.DeviceBody
import org.ascensionassociation.fltr.data.EventStore
import org.ascensionassociation.fltr.data.FltrApi
import org.ascensionassociation.fltr.data.FltrRequest
import org.ascensionassociation.fltr.data.FltrStatus
import org.ascensionassociation.fltr.data.HomePause
import org.ascensionassociation.fltr.data.FltrUser
import org.ascensionassociation.fltr.data.FoundAppliance
import org.ascensionassociation.fltr.data.HomeNetwork
import org.ascensionassociation.fltr.data.InvalidPairingException
import org.ascensionassociation.fltr.data.Pairing
import java.time.ZoneId
import org.ascensionassociation.fltr.data.MetricsPeriod
import org.ascensionassociation.fltr.data.HistoryHour
import org.ascensionassociation.fltr.data.FltrMetrics
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.ascensionassociation.fltr.data.ProtocolList
import org.ascensionassociation.fltr.data.PutUserBody
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.SignInSession
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.data.markRouter
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.util.displayName
import org.ascensionassociation.fltr.util.sharedUserName
import org.ascensionassociation.fltr.util.formatClock
import org.ascensionassociation.fltr.util.formatClockText
import org.ascensionassociation.fltr.util.formatDuration
import org.ascensionassociation.fltr.util.formatUntil
import org.ascensionassociation.fltr.data.BLOCKS_PAGE
import org.ascensionassociation.fltr.data.BlockPages
import org.ascensionassociation.fltr.ui.activity.firstBlockedDay
import java.time.LocalDate

/** Something that stops the app from talking to FLTR, shown in place of (or above) the data. */
sealed interface Problem {
    /** Unreachable or 403. [onLocalNetwork] is false on mobile data. */
    data class OffHomeNetwork(val onLocalNetwork: Boolean) : Problem
    /** Remote access is on, but neither the home network nor the relays reach the appliance. */
    data object AwayUnreachable : Problem
    /** On Wi-Fi, but Android 17 hasn't let the app reach the home network ("Nearby devices"). */
    data object LocalNetworkBlocked : Problem
    data object Unpaired : Problem
    data object WrongAppliance : Problem
    data class RateLimited(val seconds: Long?) : Problem
    data class Other(val message: String) : Problem
}

data class HomeState(
    val status: FltrStatus? = null,
    val users: List<FltrUser> = emptyList(),
    val devices: List<SeenDevice> = emptyList(),
    val blocks: List<BlockEntry> = emptyList(),
    val loaded: Boolean = false,
    val refreshing: Boolean = false,
    val problem: Problem? = null,
    val lastUpdated: Instant? = null,
    /** Protection events the parent hasn't dismissed yet, newest first. */
    val newEvents: List<ProtectionEvent> = emptyList(),
    /** Requests from FLTR's page, newest first; empty from appliances without it. */
    val requests: List<FltrRequest> = emptyList(),
    /** What FLTR manages and could; null until asked for (see loadProtocols). */
    val protocols: ProtocolList? = null,
    /** The appliance is too old to change what it manages from the app. */
    val protocolsUnsupported: Boolean = false,
    /** Sites allowed for every device; null until loaded, or from an appliance without them. */
    val allowlist: List<String>? = null,
    /** Whether new devices with a random address must sign in; null from an appliance without sign-in. */
    val signIn: Boolean? = null,
    /** Sign-ins on FLTR's page in effect, newest first. */
    val sessions: List<SignInSession> = emptyList(),
    /** Whether IPv6 is blocked on the home network; null from an appliance without the switch. */
    val ipv6Blocked: Boolean? = null,
    /** Whether malware and trackers are blocked (OISD Big); null from an appliance without the switch (before 0.4.8). */
    val oisdBig: Boolean? = null,
    /** Whether FLTR watches for devices behaving as if taken over; null with an appliance before 0.4.11. */
    val threatAlerts: Boolean? = null,
    /** Whether the whole home is paused; null from an appliance without it (before 0.3.13). */
    val homePause: HomePause? = null,
    /** Remote access; null from an appliance before 0.5.0, or a phone the helper isn't built for. */
    val remote: RemoteStatus? = null,
    /** The admin phones; null from an appliance before 0.6.0. */
    val phones: List<AdminPhone>? = null,
    /** The phones with Roam Companion; null from an appliance before 0.6.18. */
    val companions: List<LinkedPhone>? = null,
    /** Just paired: ask once whether to manage FLTR away from home. */
    val offerRemote: Boolean = false,
    /** Just paired, and roaming protection is off: ask once about turning it on (after the remote access question). */
    val offerProtect: Boolean = false,
) {
    fun session(id: String?): SignInSession? = id?.let { sid -> sessions.firstOrNull { it.id == sid } }

    val pendingRequests: List<FltrRequest> get() = requests.filter { it.pending }

    fun user(name: String): FltrUser? = users.firstOrNull { it.name == name }
}

/** The Blocked tab's blocks from before the newest ones ([HomeState.blocks]). */
data class OlderBlocks(
    /** The rest of the days the tab lists by itself, newest first. */
    val week: List<BlockEntry> = emptyList(),
    /** The days the parent picked, their blocks (null while loading), and whether those are all. */
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val picked: BlockPages? = null,
)

/** The Usage tab. */
data class MetricsState(
    val period: MetricsPeriod = MetricsPeriod.Week,
    /** The hourly history of the last 7 days; null until loaded. */
    val hours: List<HistoryHour>? = null,
    val metrics: FltrMetrics? = null,
    /** For grouping apps by kind; null until loaded. */
    val protocols: ProtocolList? = null,
    val loading: Boolean = false,
    /** The appliance is too old for metrics (before 0.3.3). */
    val unsupported: Boolean = false,
    /** Asked for a speed test; true until it's done. */
    val testing: Boolean = false,
)

sealed interface PairState {
    data object Idle : PairState
    /** A pairing link arrived from outside the app; ask before trusting it. */
    data class Confirm(val pairing: Pairing) : PairState
    data object Checking : PairState
    /** Looking for an appliance on the Wi-Fi that no app has paired with yet. */
    data object Searching : PairState
    /** Found one; ask before taking it over. */
    data class Found(val appliance: FoundAppliance) : PairState
    /** [canSearchAgain]: the search found nothing usable, so offer it again. */
    data class Failed(
        val message: String,
        val pairing: Pairing?,
        val canSaveAnyway: Boolean,
        val canSearchAgain: Boolean = false,
    ) : PairState
}

class FltrViewModel(
    private val credentials: CredentialStore,
    private val homeNetwork: HomeNetwork,
    private val events: EventStore? = null,
    /** Turns the background protection check on (paired) or off. */
    private val backgroundAlerts: (Boolean) -> Unit = {},
    private val finder: ApplianceFinder = ApplianceFinder(),
    /** The parent saw the blocks up to this time: no notification for them later. */
    private val blocksSeen: (Instant) -> Unit = {},
    /** Just paired with an appliance: what it had before counts as read. */
    private val paired: () -> Unit = {},
    /** The way to the appliance away from home (null: none, e.g. in tests). */
    private val awayRoute: AwayRoute? = null,
    /** Roaming protection is on (it's offered once after pairing when it isn't). */
    private val protectOn: () -> Boolean = { true },
) : ViewModel() {

    private fun newApi(pairing: Pairing) = FltrApi(pairing, route = awayRoute)


    private val _openActivity = MutableStateFlow(false)
    /** A notification asked to show the Activity tab; FltrApp goes there, then calls [activityOpened]. */
    val openActivity: StateFlow<Boolean> = _openActivity.asStateFlow()

    /** Shows the Activity tab, narrowed to [person] and [kind] (see [alertKind]) when given. */
    fun showActivity(person: String? = null, kind: String? = null) {
        _activityFilter.value = ActivityFilter(person, kind)
        _openActivity.value = true
    }

    fun activityOpened() { _openActivity.value = false }

    private val _activityFilter = MutableStateFlow<ActivityFilter?>(null)
    /** What a notification asked the Activity tab to show; it applies it, then calls [activityFiltered]. */
    val activityFilter: StateFlow<ActivityFilter?> = _activityFilter.asStateFlow()

    fun activityFiltered() { _activityFilter.value = null }

    private val _openBlock = MutableStateFlow<BlockEntry?>(null)
    /** A notification asked to show this block's details; FltrApp shows them on the Family tab, then calls [blockOpened]. */
    val openBlock: StateFlow<BlockEntry?> = _openBlock.asStateFlow()

    fun showBlock(entry: BlockEntry) { _openBlock.value = entry }

    fun blockOpened() { _openBlock.value = null }

    private val _openDevices = MutableStateFlow(false)
    /** A new device notification asked to show the Devices tab; FltrApp goes there, then calls [devicesOpened]. */
    val openDevices: StateFlow<Boolean> = _openDevices.asStateFlow()

    fun showDevices() { _openDevices.value = true }

    fun devicesOpened() { _openDevices.value = false }

    private val _openUser = MutableStateFlow<String?>(null)
    /** A notification asked to show a person's page; FltrApp goes there, then calls [userOpened]. */
    val openUser: StateFlow<String?> = _openUser.asStateFlow()

    fun showUser(name: String) { _openUser.value = name }

    fun userOpened() { _openUser.value = null }

    private val _pairing = MutableStateFlow(credentials.load())
    val pairing: StateFlow<Pairing?> = _pairing.asStateFlow()

    private val _pairState = MutableStateFlow<PairState>(PairState.Idle)
    val pairState: StateFlow<PairState> = _pairState.asStateFlow()

    private val _home = MutableStateFlow(HomeState())
    val home: StateFlow<HomeState> = _home.asStateFlow()

    private val _older = MutableStateFlow(OlderBlocks())
    val olderBlocks: StateFlow<OlderBlocks> = _older.asStateFlow()
    private var rangeJob: Job? = null

    private val _metrics = MutableStateFlow(MetricsState())
    val metrics: StateFlow<MetricsState> = _metrics.asStateFlow()

    /** One-off messages for the snackbar. */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private var api: FltrApi? = _pairing.value?.let(::newApi)
    private var pairJob: Job? = null

    // ---- Pairing -------------------------------------------------------

    /** From the scanner or the paste box: the person chose this, so check it straight away. */
    fun pair(raw: String) = parseThen(raw) { verifyAndSave(it) }

    /** From a fltr:// link opened elsewhere: confirm first, a web page could have sent it. */
    /** A pairing link from outside the app: ask first, unless it's the appliance this phone is already paired with. */
    fun pairFromLink(raw: String) = parseThen(raw) {
        if (it != _pairing.value) _pairState.value = PairState.Confirm(it)
    }

    fun confirmPairing(pairing: Pairing) = verifyAndSave(pairing)

    /** Looks on the Wi-Fi for an appliance no app has paired with yet, so no QR code is needed. */
    fun findAppliance() {
        pairJob?.cancel()
        val subnet = homeNetwork.subnet()
        if (!homeNetwork.onLocalNetwork() || subnet == null) {
            _pairState.value = PairState.Failed(
                "Connect this phone to your home Wi-Fi, then try again.", null, false, canSearchAgain = true,
            )
            return
        }
        if (!homeNetwork.localNetworkAllowed()) {
            _pairState.value = PairState.Failed(LOCAL_NETWORK_BLOCKED, null, false, canSearchAgain = true)
            return
        }
        _pairState.value = PairState.Searching
        pairJob = viewModelScope.launch {
            val appliances = finder.find(subnet)
            val open = appliances.firstOrNull { it.open }
            _pairState.value = when {
                open != null -> PairState.Found(open)
                appliances.any { it.expired } -> PairState.Failed(PAIRING_CLOSED, null, false, canSearchAgain = true)
                appliances.isNotEmpty() -> PairState.Failed(ALREADY_PAIRED, null, false, canSearchAgain = true)
                else -> PairState.Failed(
                    "Couldn't find an FLTR appliance on this Wi-Fi. Check that it's on and connected to the same " +
                        "network as this phone, or scan the QR code from its log.",
                    null, false, canSearchAgain = true,
                )
            }
        }
    }

    /** Pairs with an appliance [findAppliance] found, after the person confirmed it. */
    fun claimAppliance(appliance: FoundAppliance) {
        pairJob?.cancel()
        _pairState.value = PairState.Checking
        pairJob = viewModelScope.launch {
            try {
                // The appliance closes pairing as it hands over the token, so a
                // Cancel mid-way must not drop it: finish and save regardless.
                savePairing(withContext(NonCancellable) {
                    val claimed = finder.claim(appliance)
                    // If the trade fails, the next refresh at home tries again.
                    try { PhoneToken.ensure(claimed, phoneName()) } catch (_: ApiException) { claimed }
                })
            } catch (e: ApiException) {
                val message = when (e) {
                    is ApiException.AlreadyPaired -> ALREADY_PAIRED
                    is ApiException.WrongAppliance -> "The device at ${appliance.displayHost} changed while pairing. Search again."
                    is ApiException.Unreachable, is ApiException.NotHome ->
                        if (!homeNetwork.localNetworkAllowed()) LOCAL_NETWORK_BLOCKED
                        else "Lost the connection to FLTR at ${appliance.displayHost}. Is this phone still on your home Wi-Fi?"
                    else -> e.message ?: "Pairing failed."
                }
                _pairState.value = PairState.Failed(message, null, false, canSearchAgain = true)
            }
        }
    }

    fun savePairingAnyway(pairing: Pairing) = savePairing(pairing)

    fun dismissPairing() {
        pairJob?.cancel()
        _pairState.value = PairState.Idle
    }

    fun forgetAppliance() {
        // Unpair this phone on the appliance too, if it can be reached: its token stops working there.
        val old = api
        val phoneId = _pairing.value?.phoneId
        viewModelScope.launch {
            if (old != null && phoneId != null) {
                try { withTimeoutOrNull(10_000) { old.removePhone(phoneId) } } catch (_: ApiException) {}
            }
            awayRoute?.tunnel?.stop()
        }
        credentials.clear()
        events?.clear()
        backgroundAlerts(false)
        api = null
        _pairing.value = null
        _home.value = HomeState()
        clearBlockRange()
        _older.value = OlderBlocks()
        _pairState.value = PairState.Idle
    }

    /**
     * Resets the appliance to factory settings for a new owner, then forgets
     * it here: the reset unpairs every phone anyway.
     */
    fun resetAppliance() {
        val api = api ?: return
        viewModelScope.launch {
            try {
                api.resetAppliance()
            } catch (_: ApiException.NotFound) {
                _messages.send("This FLTR appliance is too old to reset from the app. Hold its RST button while it powers on instead.")
                return@launch
            } catch (e: ApiException) {
                _messages.send(messageFor(e))
                return@launch
            }
            forgetAppliance()
            _messages.send("FLTR is resetting. It's ready for its new owner in about a minute.")
        }
    }

    private inline fun parseThen(raw: String, next: (Pairing) -> Unit) {
        try {
            next(Pairing.parse(raw))
        } catch (e: InvalidPairingException) {
            _pairState.value = PairState.Failed(e.message ?: "That code didn't work.", null, false)
        }
    }

    private fun verifyAndSave(pairing: Pairing) {
        pairJob?.cancel()
        _pairState.value = PairState.Checking
        pairJob = viewModelScope.launch {
            try {
                val own = PhoneToken.ensure(pairing, phoneName())
                FltrApi(own).status()
                savePairing(own)
            } catch (e: ApiException) {
                val offline = e is ApiException.Unreachable || e is ApiException.NotHome
                val message = when {
                    offline && !homeNetwork.onLocalNetwork() ->
                        "Connect this phone to your home Wi-Fi, then try again."
                    offline && !homeNetwork.localNetworkAllowed() -> LOCAL_NETWORK_BLOCKED
                    offline -> "Couldn't reach FLTR at ${pairing.displayHost}. Is this phone on your home Wi-Fi?"
                    e is ApiException.Unauthorized ->
                        "That code has expired or been used. Show a fresh one on a paired phone, or with “ramekin restart fltr”."
                    e is ApiException.AlreadyPaired ->
                        "Too many phones are paired with FLTR. Remove one on a paired phone first."
                    else -> e.message ?: "Pairing failed."
                }
                _pairState.value = PairState.Failed(message, pairing, canSaveAnyway = offline)
            }
        }
    }

    /** Just paired: give the appliance this phone's timezone, unless a parent already chose one. */
    private var adoptPhoneZone = false

    /** Just paired: once the first refresh shows remote access is offered, ask about it. */
    private var offerRemoteOnce = false

    /** Just paired: ask about roaming protection once the remote access question is answered. */
    private var offerProtectOnce = false

    private fun savePairing(pairing: Pairing) {
        adoptPhoneZone = true
        offerRemoteOnce = true
        offerProtectOnce = true
        paired()
        credentials.save(pairing)
        events?.clear()
        backgroundAlerts(true)
        api = newApi(pairing)
        _home.value = HomeState()
        clearBlockRange()
        _older.value = OlderBlocks()
        _pairing.value = pairing
        _pairState.value = PairState.Idle
        viewModelScope.launch {
            _messages.send("Paired with FLTR at ${pairing.displayHost}")
        }
    }

    // ---- Loading -------------------------------------------------------

    /**
     * Refreshes status and users every 30 s while the UI is visible. FLTR
     * measures use once a minute, so polling faster shows nothing new.
     */
    suspend fun pollWhileVisible() {
        while (true) {
            refresh(showSpinner = false)
            delay(POLL_MILLIS)
        }
    }

    fun refreshNow() {
        viewModelScope.launch { refresh(showSpinner = true) }
    }

    /**
     * Android 17's local network permission was just granted: refresh, and
     * once more shortly after, as connections can take a moment to be let
     * through.
     */
    fun localNetworkAllowed() {
        viewModelScope.launch {
            refresh(showSpinner = true)
            if (_home.value.problem != null) {
                delay(LOCAL_NETWORK_RETRY_MILLIS)
                refresh(showSpinner = true)
            }
        }
    }

    // Refreshes overlap (the poll, a pull to refresh, a permission just
    // granted): a failure from one that started before a later one
    // succeeded is stale, e.g. a connection Android held back until the
    // permission was granted, and mustn't replace the fresh data's state.
    private var refreshStarted = 0L
    private var refreshSucceeded = 0L

    /** Answers a request from FLTR's page; [until] ends a let-in guest's stay (null: midnight). */
    fun decide(request: FltrRequest, decision: String, until: Instant? = null) = launchCall { api ->
        val done = api.decide(request.id, decision, until)
        _home.update { state -> state.copy(requests = state.requests.map { if (it.id == done.id) done else it }) }
        if (done.kind == FltrRequest.KIND_TIME && done.status == FltrRequest.STATUS_ALLOWED) reloadUsers(api)
        if (done.kind == FltrRequest.KIND_GUEST) reloadSessions(api)
        if (done.kind == FltrRequest.KIND_DEVICE && done.status == FltrRequest.STATUS_ALLOWED) {
            reloadUsers(api)
            refreshDevicesNow(api)
        }
        val who = if (request.kind == FltrRequest.KIND_GUEST) request.guest ?: "the guest"
        else request.user?.let(::displayName) ?: request.name ?: request.ip
        _messages.send(
            when {
                decision == FltrRequest.DECISION_DENY -> "Said no to $who"
                done.isSite -> "Unblocked ${done.domain ?: done.host} for $who"
                done.kind == FltrRequest.KIND_DEVICE ->
                    "Gave ${_home.value.devices.firstOrNull { it.mac.equals(done.mac, ignoreCase = true) }?.title ?: "the device"} to ${displayName(done.forUser.orEmpty())}"
                done.kind == FltrRequest.KIND_GUEST ->
                    "Let $who in until ${parseTime(done.until)?.let(::formatUntil) ?: "midnight"}"
                else -> "Gave $who ${done.minutes} more minutes"
            }
        )
    }

    /** Blocks IPv6 on the home network, or lets it through (filtered) again. */
    fun setIpv6Blocked(blocked: Boolean) = launchCall { api ->
        val now = api.setIpv6Blocked(blocked).blocked
        _home.update { it.copy(ipv6Blocked = now) }
        _messages.send(if (now) "IPv6 is now blocked on your home network" else "IPv6 is allowed again, and filtered")
    }

    /** Blocks malware and trackers with OISD Big, the default, or only basic ads with OISD Small. */
    fun setOisdBig(big: Boolean) = launchCall { api ->
        val now = api.setOisdBig(big).big
        _home.update { it.copy(oisdBig = now) }
        _messages.send(if (now) "FLTR blocks malware and trackers again" else "FLTR now blocks only basic ads")
    }

    /** Turns watching for devices behaving as if taken over on or off. */
    /**
     * Turns remote access on for this phone (only on the home network: the
     * appliance learns the phone's peer ID there) or off. On, the app
     * reaches the appliance through FLTR's relays when it's away from home.
     */
    fun setRemoteAccess(on: Boolean) = launchCall { api ->
        val pairing = _pairing.value ?: return@launchCall
        val tunnel = awayRoute?.tunnel ?: return@launchCall
        if (on) {
            if (!homeNetwork.onLocalNetwork()) {
                _messages.send("Connect to your home Wi-Fi to turn this on.")
                return@launchCall
            }
            val (key, peer) = pairing.away?.let { it.key to it.peerId } ?: try {
                withContext(Dispatchers.IO) { tunnel.newKey() }
            } catch (e: java.io.IOException) {
                _messages.send("Couldn't set up remote access on this phone.")
                return@launchCall
            }
            val status = api.addRemotePhone(peer, android.os.Build.MODEL.take(64))
            val appliance = status.peerId ?: return@launchCall
            saveAway(pairing.copy(away = AwayAccess(key, peer, appliance)))
            _home.update { it.copy(remote = status) }
            _messages.send("You can now manage FLTR away from home on this phone")
        } else {
            pairing.away?.let { away ->
                try {
                    _home.update { it.copy(remote = api.removeRemotePhone(away.peerId)) }
                } catch (e: ApiException.NotFound) {
                    // The appliance had already forgotten it (a new token or a reset).
                }
            }
            tunnel.stop()
            saveAway(pairing.copy(away = null))
            _messages.send("Remote access is off on this phone")
        }
    }

    private val tokenLock = Mutex()

    /** The appliance is from before FLTR 0.6.0: this phone keeps the pairing code's token. */
    private var ownTokenUnsupported = false

    /**
     * A phone paired before FLTR 0.6.0 trades the pairing code's token for
     * its own, at home, and returns the API with it; null if there's nothing
     * to do, or it can't now (the refresh then says why).
     */
    private suspend fun ownToken(): FltrApi? = tokenLock.withLock {
        val pairing = _pairing.value ?: return null
        if (pairing.phoneId != null || ownTokenUnsupported || !homeNetwork.onLocalNetwork()) return null
        val own = try {
            PhoneToken.ensure(pairing, phoneName())
        } catch (e: ApiException) {
            return null
        }
        if (own.phoneId == null) {
            ownTokenUnsupported = true
            return null
        }
        if (_pairing.value != pairing) return null // forgotten or paired again meanwhile
        saveAway(own)
        val api = this.api ?: return null
        // Remote access turned on with the old token is off on FLTR 0.6.0: turn it on again.
        own.away?.let { away ->
            try {
                api.addRemotePhone(away.peerId, phoneName())
            } catch (_: ApiException) {
            }
        }
        api
    }

    private fun phoneName() = android.os.Build.MODEL.take(64)

    /** Says no to the question after pairing; Settings can still turn remote access on. */
    fun dismissRemoteOffer() {
        _home.update { it.copy(offerRemote = false) }
        offerProtectNow()
    }

    private fun offerProtectNow() {
        if (!offerProtectOnce) return
        offerProtectOnce = false
        if (!protectOn()) _home.update { it.copy(offerProtect = true) }
    }

    fun dismissProtectOffer() = _home.update { it.copy(offerProtect = false) }

    /** Unpairs another admin phone: it can't manage FLTR any more, at home or away. */
    fun removePhone(phone: AdminPhone) = launchCall { api ->
        val list = api.removePhone(phone.id)
        _home.update { it.copy(phones = list) }
        val name = org.ascensionassociation.fltr.ui.appliance.phoneTitle(phone, _home.value.devices)
        _messages.send("Removed $name. It can no longer manage FLTR.")
    }

    /**
     * Makes the pairing link another phone scans: with FLTR 0.6.0, a code that
     * pairs one phone within 10 minutes; before, this phone's own pairing.
     * [onLink] gets null if it couldn't.
     */
    fun invitePhone(onLink: (String?) -> Unit) {
        val pairing = _pairing.value ?: return onLink(null)
        if (pairing.phoneId == null) return onLink(pairing.toLink())
        val api = api ?: return onLink(null)
        viewModelScope.launch {
            try {
                val invite = api.invitePhone()
                onLink(Pairing(url = pairing.url, token = invite.token, pin = pairing.pin).toLink())
            } catch (e: ApiException) {
                _messages.send(messageFor(e))
                onLink(null)
            }
        }
    }

    /** Makes the link [user]'s phone scans in Roam Companion; [onLink] gets null if it couldn't. */
    fun inviteCompanion(user: FltrUser, onLink: (String?) -> Unit) {
        val pairing = _pairing.value ?: return onLink(null)
        val api = api ?: return onLink(null)
        viewModelScope.launch {
            try {
                onLink(pairing.toCompanionLink(api.inviteCompanion(user.name).token))
            } catch (e: ApiException) {
                _messages.send(messageFor(e))
                onLink(null)
            }
        }
    }

    /** Loads the linked phones again, quietly: the link code polls it until a phone has used the code. */
    fun checkCompanions() {
        val api = api ?: return
        viewModelScope.launch {
            val list = try {
                api.companions()
            } catch (e: ApiException) {
                return@launch
            }
            _home.update { it.copy(companions = list) }
        }
    }

    fun companionLinked(phone: LinkedPhone) {
        viewModelScope.launch { _messages.send("${phone.title} is linked to ${displayName(phone.user)}") }
    }

    /** Names a linked phone in the Devices tab, and makes it one of its person's devices. */
    fun nameCompanion(phone: LinkedPhone, name: String) {
        val mac = phone.mac ?: return
        val device = _home.value.devices.firstOrNull { it.mac.equals(mac, ignoreCase = true) } ?: SeenDevice(ip = "", mac = mac)
        assignDevice(device, DeviceBody("mac", mac), phone.user, name)
    }

    /** Has a linked phone release itself, at its next check-in. */
    fun releaseCompanion(phone: LinkedPhone) = launchCall { api ->
        val list = api.removeCompanion(phone.id, forget = false)
        _home.update { it.copy(companions = list) }
        _messages.send("${phone.title} is released once it's on your home Wi-Fi and in use")
    }

    /** Drops a linked phone that's lost or was reset. */
    fun forgetCompanion(phone: LinkedPhone) = launchCall { api ->
        val list = api.removeCompanion(phone.id, forget = true)
        _home.update { it.copy(companions = list) }
        _messages.send("Forgot ${phone.title}")
    }

    /** Loads remote access status again, quietly: the card polls it while the relays connect. */
    fun checkRemote() {
        val api = api ?: return
        viewModelScope.launch {
            val status = try {
                api.remote()
            } catch (e: ApiException) {
                return@launch
            }
            _home.update { it.copy(remote = status) }
        }
    }

    private fun saveAway(pairing: Pairing) {
        credentials.save(pairing)
        _pairing.value = pairing
        api = newApi(pairing)
    }

    fun setThreatAlerts(on: Boolean) = launchCall { api ->
        val now = api.setThreatAlerts(on).on
        _home.update { it.copy(threatAlerts = now) }
        _messages.send(if (now) "FLTR watches for devices behaving unusually again" else "FLTR no longer watches for devices behaving unusually")
    }

    /**
     * "That was expected", for a threat alert: for many addresses, no more
     * such alerts for the device for a week, and it's let go if kept; for a
     * risky connection, none for that risk on those sites again; for a
     * large upload, that much is the device's usual hour now.
     */
    fun alertExpected(event: ProtectionEvent) = launchCall { api ->
        val mac = event.mac ?: return@launchCall
        val who = event.devices.firstOrNull() ?: "it"
        if (event.kind == ProtectionEvent.KIND_RISKY_CONNECTION) {
            val risk = event.risks.firstOrNull() ?: return@launchCall
            api.expected(mac, event.kind, risk, event.sites)
            _messages.send("Got it: no such alerts for $who on " + (if (event.sites.size == 1) "that site" else "those sites"))
            return@launchCall
        }
        api.expected(mac, event.kind)
        refreshDevicesNow(api)
        if (event.kind == ProtectionEvent.KIND_LARGE_UPLOAD) {
            _messages.send("Got it: FLTR takes that much as usual for $who now")
            return@launchCall
        }
        _messages.send("Got it: no such alerts for $who for a week")
    }

    /** Blocks the device a threat alert is about from the internet (PUT /blocked/{mac}). */
    fun blockFromAlert(event: ProtectionEvent) = launchCall { api ->
        val mac = event.mac ?: return@launchCall
        api.setBlocked(mac, true)
        refreshDevicesNow(api)
        _messages.send("${event.devices.firstOrNull() ?: "The device"} is blocked from the internet. Let it back online from the Devices tab.")
    }

    /** Lets a device FLTR keeps to its usual sites reach any site again. */
    fun letGo(event: ProtectionEvent) = launchCall { api ->
        val mac = event.mac ?: return@launchCall
        try {
            api.releaseKept(mac)
        } catch (e: ApiException.NotFound) {
            // Already let go (a day passed, or another phone did it).
        }
        refreshDevicesNow(api)
        _messages.send("${event.devices.firstOrNull() ?: "The device"} can reach any site again")
    }

    /** Turns sign-in for new devices on or off. */
    fun setSignIn(enabled: Boolean) = launchCall { api ->
        val now = api.setSignIn(enabled).enabled
        _home.update { it.copy(signIn = now) }
        _messages.send(if (now) "New devices now sign in on FLTR's page" else "New devices no longer need to sign in")
    }

    /** Sets [user]'s sign-in PIN, or with null removes it. */
    fun setPin(user: FltrUser, pin: String?) = launchCall { api ->
        replaceUser(api.setPin(user.name, pin))
        _messages.send(if (pin == null) "Removed ${displayName(user.name)}'s PIN" else "Saved ${displayName(user.name)}'s PIN")
    }

    /** A guest can stay until [until] instead. */
    fun extendSession(session: SignInSession, until: Instant) = launchCall { api ->
        api.setSessionEnd(session.id, until)
        reloadSessions(api)
        _messages.send("${session.guest ?: "The guest"} can stay until ${formatUntil(until)}")
    }

    /** Signs a device out: it must sign in again. */
    fun signOut(session: SignInSession) = launchCall { api ->
        api.signOut(session.id)
        reloadSessions(api)
        reloadUsers(api)
        refreshDevicesNow(api)
        val who = session.guest ?: session.user?.let(::displayName) ?: "The device"
        _messages.send("Signed out $who")
    }

    private suspend fun reloadSessions(api: FltrApi) {
        val sessions = try {
            api.sessions()
        } catch (e: ApiException.NotFound) {
            emptyList()
        }
        _home.update { it.copy(sessions = sessions) }
    }

    /** The parent read the new protection events: stop showing them. */
    fun dismissEvents() {
        val newest = _home.value.newEvents.maxOfOrNull { it.id } ?: return
        events?.markSeen(newest)
        _home.update { it.copy(newEvents = emptyList()) }
    }

    /** Seen devices, with the router marked, also by the phone's own gateway. */
    private suspend fun loadDevices(api: FltrApi): List<SeenDevice> =
        markRouter(api.devices(), homeNetwork.subnet()?.gateways.orEmpty().mapNotNull { it.hostAddress })

    fun refreshDevices() = launchCall { api ->
        val devices = loadDevices(api)
        _home.update { it.copy(devices = devices) }
        if (_home.value.signIn != null) reloadSessions(api)
    }

    fun loadProtocols() = launchCall { api ->
        try {
            val list = api.protocols()
            _home.update { it.copy(protocols = list, protocolsUnsupported = false) }
        } catch (e: ApiException.NotFound) {
            _home.update { it.copy(protocolsUnsupported = true) }
        }
    }

    /** Replaces what FLTR manages; null goes back to the appliance's default. */
    fun saveProtocols(list: List<String>?, onDone: () -> Unit) = launchCall { api ->
        val saved = api.setProtocols(list)
        val status = api.status()
        _home.update { it.copy(protocols = saved, status = status) }
        onDone()
        _messages.send(if (list == null) "Screen time categories are back to FLTR's default" else "Saved screen time categories")
    }

    /**
     * The appliance's timezone follows this phone's when the appliance has none (UTC by
     * default) or was just paired, unless a parent chose one in the app.
     */
    private suspend fun adoptPhoneTimeZone(api: FltrApi, status: FltrStatus): FltrStatus {
        val source = status.timezoneSource ?: return status // an appliance from before timezones
        val justPaired = adoptPhoneZone
        adoptPhoneZone = false
        if (source == FltrStatus.TZ_APP || !(justPaired || source == FltrStatus.TZ_DEFAULT)) return status
        val phone = java.time.ZoneId.systemDefault().id
        if (phone == status.timezone && source != FltrStatus.TZ_DEFAULT) return status
        return try {
            api.setTimeZone(phone).also { _messages.send("Set FLTR's time zone to this phone's ($phone)") }
        } catch (e: ApiException) {
            status
        }
    }

    /** Sets the appliance's timezone; "" goes back to the appliance's own. */
    fun setTimeZone(name: String) = launchCall { api ->
        val status = api.setTimeZone(name)
        _home.update { it.copy(status = status) }
        _messages.send(if (name.isEmpty()) "FLTR uses its own time zone again" else "FLTR's time zone is now $name")
    }

    fun loadAllowlist() = launchCall { api ->
        try {
            val list = api.allowlist().domains
            _home.update { it.copy(allowlist = list) }
        } catch (e: ApiException.NotFound) {
            _home.update { it.copy(allowlist = null) } // an appliance from before allowed sites
        }
    }

    /** Allows [domain] on every device, although a domain list blocks it. */
    fun allowSite(domain: String, onDone: () -> Unit = {}) = launchCall { api ->
        val list = try {
            api.allowSite(domain).domains
        } catch (e: ApiException.NotFound) {
            _messages.send("Update your FLTR appliance to allow sites from the app")
            return@launchCall
        }
        _home.update { it.copy(allowlist = list) }
        onDone()
        _messages.send("Allowed ${domain.trim().lowercase()} on every device")
    }

    /** Looks up whether [domain] is blocked, and why; null when that failed, which a message says. */
    fun checkSite(domain: String, onResult: (SiteCheck?) -> Unit) = launchCall { api ->
        var result: SiteCheck? = null
        try {
            result = api.checkSite(domain)
        } catch (e: ApiException.NotFound) {
            _messages.send("Update your FLTR appliance to check sites")
        } finally {
            onResult(result)
        }
    }

    fun unallowSite(domain: String) = launchCall { api ->
        val list = api.unallowSite(domain).domains
        _home.update { it.copy(allowlist = list) }
        _messages.send("$domain is blocked again")
    }

    fun refreshBlocks() = launchCall { api -> refreshBlocksNow(api) }

    private suspend fun refreshBlocksNow(api: FltrApi): List<BlockEntry> {
        val blocks = api.blocks(limit = BLOCKS_PAGE).asReversed()
        _home.update { it.copy(blocks = blocks) }
        blocks.firstOrNull()?.let { parseTime(it.time) }?.let(blocksSeen)
        return blocks
    }

    /** Loads the Blocked tab: the newest blocks, then the rest of its days. */
    fun loadBlocked() = launchCall { api ->
        val newest = refreshBlocksNow(api)
        val zone = ZoneId.systemDefault()
        val start = firstBlockedDay(LocalDate.now(zone)).atStartOfDay(zone).toInstant()
        val oldest = newest.lastOrNull()?.let { parseTime(it.time) }
        val rest = if (newest.size == BLOCKS_PAGE && oldest?.isAfter(start) == true) api.blocksBetween(start, oldest).blocks else emptyList()
        _older.update { it.copy(week = rest) }
    }

    /** Loads the blocks of the days [from] to [to] for the Blocked tab. */
    fun loadBlockRange(from: LocalDate, to: LocalDate) {
        rangeJob?.cancel()
        _older.update { it.copy(from = from, to = to, picked = null) }
        rangeJob = launchCall { api ->
            val zone = ZoneId.systemDefault()
            var pages: BlockPages? = null
            try {
                pages = api.blocksBetween(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant())
            } finally {
                // Didn't work (a message says why): as if nothing was picked. Not if other days were picked since.
                _older.update {
                    if (it.from != from || it.to != to || it.picked != null) it
                    else if (pages == null) it.copy(from = null, to = null)
                    else it.copy(picked = pages)
                }
            }
        }
    }

    /** Takes the picked days off the Blocked tab. */
    fun clearBlockRange() {
        rangeJob?.cancel()
        _older.update { it.copy(from = null, to = null, picked = null) }
    }

    private suspend fun refresh(showSpinner: Boolean) {
        val api = ownToken() ?: api ?: return
        val started = ++refreshStarted
        if (showSpinner) _home.update { it.copy(refreshing = true) }
        try {
            val status = adoptPhoneTimeZone(api, api.status())
            val users = api.users()
            // Requests have their own card, so they aren't shown again as events.
            val unseen = events?.unseen(status.events).orEmpty().filter { it.kind != ProtectionEvent.KIND_REQUEST }
            val requests = try {
                api.requests()
            } catch (e: ApiException.NotFound) {
                emptyList() // an appliance from before FLTR's page
            }
            val signIn = try {
                api.signIn().enabled
            } catch (e: ApiException.NotFound) {
                null // an appliance without sign-in
            }
            val sessions = if (signIn == null) emptyList() else api.sessions()
            val ipv6Blocked = try {
                api.ipv6().blocked
            } catch (e: ApiException.NotFound) {
                null // an appliance without the switch
            }
            val oisdBig = try {
                api.oisd().big
            } catch (e: ApiException.NotFound) {
                null // an appliance without the switch
            }
            val threatAlerts = try {
                api.threatAlerts().on
            } catch (e: ApiException.NotFound) {
                null // an appliance from before threat alerts
            }
            val homePause = try {
                api.homePause()
            } catch (e: ApiException.NotFound) {
                null // an appliance from before the home pause
            }
            val remote = if (awayRoute?.tunnel?.available != true) null else try {
                api.remote()
            } catch (e: ApiException.NotFound) {
                null // an appliance from before remote access
            }
            val phones = if (_pairing.value?.phoneId == null) null else try {
                api.phones()
            } catch (e: ApiException.NotFound) {
                null // an appliance from before a token for each phone
            }
            val companions = try {
                api.companions()
            } catch (e: ApiException.NotFound) {
                null // an appliance from before Roam Companion
            }
            // On screen counts as told: no notification for these later.
            events?.takeUnnotified(status.events)
            refreshSucceeded = maxOf(refreshSucceeded, started)
            _home.update {
                it.copy(
                    status = status, users = users, loaded = true, problem = null, lastUpdated = Instant.now(),
                    newEvents = unseen, requests = requests, signIn = signIn, sessions = sessions, ipv6Blocked = ipv6Blocked,
                    oisdBig = oisdBig, threatAlerts = threatAlerts, homePause = homePause, remote = remote,
                    phones = phones, companions = companions,
                )
            }
            if (offerRemoteOnce) {
                offerRemoteOnce = false
                if (remote?.available == true && _pairing.value?.away == null && homeNetwork.onLocalNetwork()) {
                    _home.update { it.copy(offerRemote = true) }
                } else {
                    offerProtectNow()
                }
            }
        } catch (e: ApiException) {
            if (started > refreshSucceeded) _home.update { it.copy(problem = problemFor(e)) }
        } finally {
            if (showSpinner) _home.update { it.copy(refreshing = false) }
        }
    }

    // ---- Actions -------------------------------------------------------

    fun setPaused(user: FltrUser, paused: Boolean) = launchCall { api ->
        replaceUser(api.setPaused(user.name, paused))
        _messages.send(
            if (paused) "${displayName(user.name)} is paused until the daily reset"
            else "${displayName(user.name)} can continue"
        )
    }

    /** Pauses the whole home's internet for [seconds], or with 0 until resumed. */
    fun pauseHome(seconds: Long) = launchCall { api ->
        val now = api.pauseHome(seconds)
        _home.update { it.copy(homePause = now) }
        _messages.send(
            now.untilTime?.let { "Internet paused for the whole home until ${formatClock(it)}" }
                ?: "Internet paused for the whole home until you resume it"
        )
    }

    /** Resumes the whole home's internet. */
    fun resumeHome() = launchCall { api ->
        val now = api.resumeHome()
        _home.update { it.copy(homePause = now) }
        _messages.send("Internet is back on for the whole home")
    }

    /** Sets or (with null) removes [user]'s bedtime. */
    fun setBedtime(user: FltrUser, bedtime: Bedtime?) = launchCall { api ->
        val updated = try {
            api.setBedtime(user.name, bedtime)
        } catch (e: ApiException.NotFound) {
            if (_home.value.user(user.name) != null) {
                _messages.send("Update your FLTR appliance to use bedtimes")
                return@launchCall
            }
            throw e
        } catch (e: ApiException.BadRequest) {
            // Appliances before 0.4.10 refuse nights of their own.
            if (bedtime?.days != null && e.message.orEmpty().contains("unknown field")) {
                _messages.send("Update your FLTR appliance to set bedtime night by night")
                return@launchCall
            }
            throw e
        }
        replaceUser(updated)
        _messages.send(
            when {
                bedtime == null -> "${displayName(user.name)} has no bedtime now"
                bedtime.days != null -> "Saved ${displayName(user.name)}'s bedtimes"
                else -> "${displayName(user.name)}'s bedtime is ${formatClockText(bedtime.from)} to ${formatClockText(bedtime.to)}"
            }
        )
    }

    fun addExtra(user: FltrUser, seconds: Long) = launchCall { api ->
        replaceUser(api.addExtra(user.name, seconds))
        _messages.send(
            if (seconds > 0) "Gave ${displayName(user.name)} ${formatDuration(seconds)} more today"
            else "Took back ${formatDuration(-seconds)} from ${displayName(user.name)}"
        )
    }

    /**
     * [seconds] null means "no override": the rules file and -allowance
     * decide. [days] are the days with an allowance of their own (FLTR
     * 0.4.10); they're only sent when there are some or the user had some,
     * as older appliances refuse them.
     */
    fun setAllowance(user: FltrUser, seconds: Long?, days: Map<String, Long> = emptyMap()) = launchCall { api ->
        val devices = user.settingsDevices.map { it.toBody() }
        val sendDays = days.takeIf { it.isNotEmpty() || user.allowanceDays != null }
        if (seconds == null && devices.isEmpty()) {
            if (user.managed) api.deleteUser(user.name)
        } else {
            try {
                api.putUser(user.name, PutUserBody(allowanceSeconds = seconds, allowanceDays = sendDays, devices = devices))
            } catch (e: ApiException.BadRequest) {
                if (sendDays != null && e.message.orEmpty().contains("unknown field")) {
                    _messages.send("Update your FLTR appliance to set time day by day")
                    return@launchCall
                }
                throw e
            }
        }
        reloadUsers(api)
        _messages.send("Saved ${displayName(user.name)}'s daily time")
    }

    fun createUser(
        name: String,
        allowanceSeconds: Long,
        devices: List<DeviceBody>,
        deviceNames: Map<DeviceBody, String> = emptyMap(),
        onDone: () -> Unit,
    ) =
        launchCall { api ->
            detachFromOtherUsers(api, name, devices)
            api.putUser(name, PutUserBody(allowanceSeconds = allowanceSeconds, devices = devices))
            saveDeviceNames(api, deviceNames)
            reloadUsers(api)
            onDone()
            _messages.send("Added ${displayName(name)}")
        }

    /** One PUT for all of them: PUT replaces the device list, so separate calls would race. */
    fun addDevices(user: FltrUser, devices: List<DeviceBody>, names: Map<DeviceBody, String> = emptyMap()) = launchCall { api ->
        if (devices.isEmpty()) return@launchCall
        detachFromOtherUsers(api, user.name, devices)
        val current = user.settingsDevices.map { it.toBody() }
        val added = devices.filterNot { new -> current.any { it.matches(new) } }
        api.putUser(user.name, bodyWithDevices(user, current + added))
        saveDeviceNames(api, names)
        reloadUsers(api)
        _messages.send(
            if (devices.size == 1) "Added the device to ${displayName(user.name)}"
            else "Added ${devices.size} devices to ${displayName(user.name)}"
        )
    }

    fun removeDevice(user: FltrUser, device: DeviceBody) = launchCall { api ->
        val remaining = user.settingsDevices.map { it.toBody() }.filterNot { it.matches(device) }
        val body = bodyWithDevices(user, remaining)
        if (body.allowanceSeconds == null && remaining.isEmpty()) api.deleteUser(user.name)
        else api.putUser(user.name, body)
        reloadUsers(api)
        _messages.send("Removed the device from ${displayName(user.name)}")
    }

    /** Assigns a device seen on the network to an existing user. */
    /**
     * Names [device] by its MAC address when it has one, so the name stays
     * when its IP address changes. A blank [name] removes the name, under
     * either address.
     */
    /** Blocks [device] from the internet entirely, or with false lets it back online. */
    fun setDeviceBlocked(device: SeenDevice, blocked: Boolean) = launchCall { api ->
        val mac = device.mac ?: return@launchCall
        try {
            api.setBlocked(mac, blocked)
        } catch (e: ApiException.NotFound) {
            _messages.send("Update your FLTR appliance to block devices")
            return@launchCall
        }
        refreshDevicesNow(api)
        val what = device.title ?: "The device"
        _messages.send(if (blocked) "$what is blocked from the internet" else "$what is back online")
    }

    /**
     * Marks [device] as smart home gear, or with false makes it an ordinary
     * device. Marked, it's taken off its person (the appliance does that,
     * and signs it out). Marked again, the appliance trusts what it now says
     * about itself: "It's really this device" after an impostor alert.
     */
    fun setSmartHome(device: SeenDevice, on: Boolean, again: Boolean = false) = launchCall { api ->
        val mac = device.mac ?: return@launchCall
        try {
            api.setSmartHome(mac, on)
        } catch (e: ApiException.NotFound) {
            _messages.send("Update your FLTR appliance to mark smart home devices")
            return@launchCall
        } catch (e: ApiException.BadRequest) {
            _messages.send(e.message ?: "FLTR said no")
            return@launchCall
        }
        if (device.user != null) reloadUsers(api)
        if (device.session != null) reloadSessions(api)
        refreshDevicesNow(api)
        val what = device.title ?: "The device"
        _messages.send(
            when {
                again -> "Got it: FLTR now knows $what as it is"
                on -> "$what is a smart home device"
                else -> "$what is an ordinary device again"
            }
        )
    }

    /**
     * Makes [device] a shared device called [label] (the living room TV,
     * say): a user of its own, with the default bedtime and no daily limit
     * to start with, both changeable on its page.
     */
    fun makeShared(device: SeenDevice, label: String) = launchCall { api ->
        val mac = device.mac ?: return@launchCall
        val base = sharedUserName(label).ifEmpty { "Shared" }
        val taken = _home.value.users.map { it.name.lowercase() }.toSet()
        val name = generateSequence(1) { it + 1 }.map { if (it == 1) base else "${base.take(29)}_$it" }.first { it.lowercase() !in taken }
        val body = DeviceBody("mac", mac)
        detachFromOtherUsers(api, name, listOf(body))
        try {
            api.putUser(name, PutUserBody(allowanceSeconds = 24 * 3600L, devices = listOf(body), shared = true))
        } catch (e: ApiException.BadRequest) {
            _messages.send(e.message ?: "FLTR said no")
            return@launchCall
        }
        api.setBedtime(name, Bedtime.SYSTEM)
        // The name typed for it, or its old title when it had none: saved as the device's name too.
        if (label.isNotBlank() && label.trim() != device.name.orEmpty()) api.setName("mac", mac, label.trim())
        reloadUsers(api)
        refreshDevicesNow(api)
        _messages.send("${displayName(name)} is a shared device, offline 10:30 PM to 4:30 AM")
    }

    /** Says [device] is really itself after an impostor alert (a reset or update changed it). */
    fun trustDevice(device: SeenDevice) = launchCall { api ->
        val mac = device.mac ?: return@launchCall
        if (device.smartHome) api.setSmartHome(mac, true) else api.trust(mac)
        refreshDevicesNow(api)
        _messages.send("Got it: FLTR now knows ${device.title ?: "the device"} as it is")
    }

    /**
     * The latest blocks, for one device's sheet: unlike [refreshBlocks], it
     * leaves the Activity list and what counts as seen alone.
     */
    suspend fun recentBlocks(): List<BlockEntry> {
        val api = api ?: return emptyList()
        return try {
            api.blocks(limit = 500)
        } catch (_: ApiException) {
            emptyList()
        }
    }

    /** Allows [domain] on the device with [mac] only, or with false takes it back. */
    fun allowOnDevice(mac: String, what: String, domain: String, allow: Boolean, onDone: () -> Unit = {}) = launchCall { api ->
        val d = domain.trim().lowercase()
        try {
            api.allowOnDevice(mac, d, allow)
        } catch (e: ApiException.NotFound) {
            _messages.send("Update your FLTR appliance to allow sites on one device")
            return@launchCall
        } catch (e: ApiException.BadRequest) {
            _messages.send(e.message ?: "FLTR said no")
            return@launchCall
        }
        refreshDevicesNow(api)
        onDone()
        _messages.send(if (allow) "Allowed $d on $what" else "$d is blocked on $what again")
    }

    /**
     * Removes a device from the list (a guest's, say); it's listed again if
     * it comes back. The appliance keeps someone's device and a blocked one
     * (409), so it's first signed out, taken off its person and unblocked.
     */
    fun forgetDevice(device: SeenDevice) = launchCall { api ->
        val what = device.title ?: "The device"
        _home.value.session(device.session)?.let { api.signOut(it.id) }
        if (device.user != null) {
            val bodies = listOfNotNull(device.mac?.let { DeviceBody("mac", it) }, DeviceBody("ip", device.ip))
            detachFromOtherUsers(api, keep = "", devices = bodies)
        }
        if (device.blocked && device.mac != null) api.setBlocked(device.mac, false)
        try {
            api.forgetDevice(device.mac ?: device.ip)
        } catch (e: ApiException.Server) {
            // Older appliances only answer GET on /devices.
            if (e.code != 405) throw e
            _messages.send("Update your FLTR appliance to remove devices")
            return@launchCall
        } catch (_: ApiException.AlreadyPaired) {
            // 409: still someone's, by FLTR's rules file (which the app can't
            // change), or given to someone or blocked on another phone meanwhile.
            reloadUsers(api)
            refreshDevicesNow(api)
            _messages.send("$what can't be removed: it's still someone's, maybe in FLTR's rules file")
            return@launchCall
        } catch (_: ApiException.NotFound) {
            // Already gone.
        }
        _home.update { s -> s.copy(devices = s.devices.filterNot { it.ip == device.ip && it.mac == device.mac }) }
        if (device.session != null) reloadSessions(api)
        if (device.user != null) reloadUsers(api)
        refreshDevicesNow(api)
        _messages.send("Removed $what from the list")
    }

    fun renameDevice(device: SeenDevice, name: String) = launchCall { api ->
        val trimmed = name.trim()
        setSeenName(api, device, trimmed)
        reloadUsers(api)
        refreshDevicesNow(api)
        _messages.send(if (trimmed.isEmpty()) "Removed the device's name" else "Renamed to $trimmed")
    }

    /**
     * Saves a seen device's name on FLTR: by MAC when known (it survives IP
     * changes), else by IP. An empty name clears it under both addresses.
     */
    private suspend fun setSeenName(api: FltrApi, device: SeenDevice, name: String) {
        if (name.isEmpty()) {
            device.mac?.let { api.setName("mac", it, "") }
            api.setName("ip", device.ip, "")
        } else if (device.mac != null) {
            api.setName("mac", device.mac, name)
        } else {
            api.setName("ip", device.ip, name)
        }
    }

    /**
     * Names devices just added, by the address they were added with (the
     * device chooser prefers MAC, so names survive IP changes).
     */
    private suspend fun saveDeviceNames(api: FltrApi, names: Map<DeviceBody, String>) {
        if (names.isEmpty()) return
        names.forEach { (body, name) -> api.setName(body.type, body.value, name) }
        refreshDevicesNow(api)
    }

    private suspend fun refreshDevicesNow(api: FltrApi) {
        val devices = loadDevices(api)
        _home.update { it.copy(devices = devices) }
    }

    /**
     * Gives a seen device to [userName] (recognized by [body]) and, in the same
     * step, saves [name] for it when that differs from the name FLTR has.
     */
    fun assignDevice(device: SeenDevice, body: DeviceBody, userName: String, name: String) = launchCall { api ->
        val trimmed = name.trim()
        val user = _home.value.user(userName)
        detachFromOtherUsers(api, userName, listOf(body))
        if (user != null) {
            val current = user.settingsDevices.map { it.toBody() }
            if (current.none { it.matches(body) }) api.putUser(userName, bodyWithDevices(user, current + body))
        } else {
            api.putUser(userName, PutUserBody(devices = listOf(body)))
        }
        val renamed = trimmed != device.name.orEmpty()
        if (renamed) setSeenName(api, device, trimmed)
        reloadUsers(api)
        if (renamed) refreshDevicesNow(api)
        _messages.send("Added ${trimmed.ifEmpty { "the device" }} to ${displayName(userName)}")
    }

    fun deleteUser(user: FltrUser, onDone: () -> Unit) = launchCall { api ->
        api.deleteUser(user.name)
        reloadUsers(api)
        onDone()
        _messages.send(
            if (user.devices.any { !it.editable })
                "Removed the app's settings for ${displayName(user.name)}; rules.txt still lists them"
            else "Removed ${displayName(user.name)}"
        )
    }

    // ---- Helpers -------------------------------------------------------

    /**
     * PUT replaces all of a user's settings, so a device change has to resend
     * the allowance. The API doesn't say whether a managed user's allowance is
     * an override or comes from rules.txt, so for managed users the current
     * value is sent, which keeps it as it is today. For users only in
     * rules.txt nothing is sent, so their rules allowance keeps applying.
     * With days of their own, the every-day value is the one most days have
     * (today's may be a weekend's); the days are kept by leaving them out.
     */
    private fun bodyWithDevices(user: FltrUser, devices: List<DeviceBody>) = PutUserBody(
        allowanceSeconds = if (user.managed) baseAndOverrides(allowanceWeek(user)).first else null,
        devices = devices,
        shared = user.shared.takeIf { it },
    )

    /** A device should belong to one person: take it out of anyone else's app settings first. */
    private suspend fun detachFromOtherUsers(api: FltrApi, keep: String, devices: List<DeviceBody>) {
        for (other in _home.value.users) {
            if (other.name == keep) continue
            val theirs = other.settingsDevices.map { it.toBody() }
            val left = theirs.filterNot { mine -> devices.any { it.matches(mine) } }
            if (left.size == theirs.size) continue
            val body = bodyWithDevices(other, left)
            if (body.allowanceSeconds == null && left.isEmpty()) api.deleteUser(other.name)
            else api.putUser(other.name, body)
        }
    }

    /** After a change: reload people, and the seen devices too, since each shows its owner. */
    private suspend fun reloadUsers(api: FltrApi) {
        val users = api.users()
        _home.update { it.copy(users = users, lastUpdated = Instant.now()) }
        if (_home.value.devices.isNotEmpty()) {
            val devices = loadDevices(api)
            _home.update { it.copy(devices = devices) }
        }
    }

    private fun replaceUser(user: FltrUser) {
        _home.update { state -> state.copy(users = state.users.map { if (it.name == user.name) user else it }) }
    }

    // ---- Metrics -------------------------------------------------------

    fun setMetricsPeriod(period: MetricsPeriod) = _metrics.update { it.copy(period = period) }

    /** Loads the Usage tab: the week's history, blocked domains, the last speed test. */
    fun loadMetrics() = launchCall { api ->
        _metrics.update { it.copy(loading = true) }
        try {
            val metrics = try {
                api.metrics()
            } catch (e: ApiException.NotFound) {
                _metrics.update { it.copy(unsupported = true) }
                null
            }
            val since = MetricsPeriod.Week.start(Instant.now(), ZoneId.systemDefault())
            val hours = try { api.history(since) } catch (_: ApiException.NotFound) { emptyList() }
            val protocols = _metrics.value.protocols ?: try { api.protocols() } catch (_: ApiException.NotFound) { null }
            _metrics.update {
                it.copy(hours = hours, metrics = metrics ?: it.metrics, protocols = protocols, testing = it.testing || metrics?.speedTest?.running == true)
            }
            if (metrics?.speedTest?.running == true) pollSpeedTest(api)
        } finally {
            _metrics.update { it.copy(loading = false) }
        }
    }

    /** How many sites are blocked by kind, for the Protected badge. Without them (an older appliance, no connection) it just doesn't show any. */
    fun loadBlockedSites() {
        val api = api ?: return
        viewModelScope.launch {
            try {
                val m = api.metrics()
                _metrics.update { it.copy(metrics = m) }
            } catch (_: ApiException) {
            }
        }
    }

    /** Starts a speed test on the appliance and waits for its result. */
    fun runSpeedTest() = launchCall { api ->
        _metrics.update { it.copy(testing = true) }
        try {
            api.startSpeedTest()
        } catch (e: ApiException) {
            _metrics.update { it.copy(testing = false) }
            throw e
        }
        pollSpeedTest(api)
    }

    private suspend fun pollSpeedTest(api: FltrApi) {
        try {
            // Usually under a minute; give up on watching after 3 minutes.
            repeat(90) {
                kotlinx.coroutines.delay(2_000)
                val m = api.metrics()
                _metrics.update { it.copy(metrics = m) }
                if (!m.speedTest.running) {
                    m.speedTest.error?.let { _messages.send("The speed test didn't finish: $it") }
                    return
                }
            }
        } finally {
            _metrics.update { it.copy(testing = false) }
        }
    }

    private fun launchCall(block: suspend (FltrApi) -> Unit): Job = viewModelScope.launch {
        val api = api ?: return@launch
        try {
            block(api)
        } catch (e: ApiException) {
            val problem = problemFor(e)
            if (problem is Problem.Unpaired || problem is Problem.WrongAppliance) {
                _home.update { it.copy(problem = problem) }
            }
            _messages.send(messageFor(e))
        }
    }

    private fun problemFor(e: ApiException): Problem = when (e) {
        is ApiException.Unreachable, is ApiException.NotHome ->
            if (homeNetwork.onLocalNetwork() && !homeNetwork.localNetworkAllowed()) Problem.LocalNetworkBlocked
            else if (_pairing.value?.away != null && awayRoute?.tunnel?.available == true) Problem.AwayUnreachable
            else Problem.OffHomeNetwork(homeNetwork.onLocalNetwork())
        is ApiException.Unauthorized -> Problem.Unpaired
        is ApiException.WrongAppliance -> Problem.WrongAppliance
        is ApiException.RateLimited -> Problem.RateLimited(e.retryAfterSeconds)
        else -> Problem.Other(e.message ?: "Something went wrong.")
    }

    private fun messageFor(e: ApiException): String = when (e) {
        is ApiException.Unreachable, is ApiException.NotHome ->
            if (homeNetwork.onLocalNetwork() && !homeNetwork.localNetworkAllowed()) LOCAL_NETWORK_BLOCKED
            else if (_pairing.value?.away != null || homeNetwork.onLocalNetwork()) "Couldn't reach FLTR. Try again in a moment."
            else "Connect to your home Wi-Fi to make changes."
        else -> e.message ?: "Something went wrong."
    }

    companion object {
        private const val POLL_MILLIS = 30_000L
        private const val LOCAL_NETWORK_RETRY_MILLIS = 2_000L
        const val LOCAL_NETWORK_BLOCKED =
            "Android needs your OK for FLTR to reach devices on your home Wi-Fi. In the phone's Settings, go to " +
                "Apps, then FLTR, then Permissions, and allow Nearby devices."
        private const val ALREADY_PAIRED =
            "Your FLTR appliance is already paired with another phone, so this one needs its QR code: on that " +
                "phone, open Settings, then Pair another admin phone. If you didn't pair another phone, someone " +
                "else on your Wi-Fi may have: reset the appliance, which erases its settings (hold its RST button while " +
                "you plug it in), then search again."

        private const val PAIRING_CLOSED =
            "No phone paired with your FLTR appliance in the days after it was set up, so it no longer pairs " +
                "this way, to keep others on your Wi-Fi from taking it over. To start again, unplug it, hold its " +
                "RST button while you plug it back in, and let go when its SYS light goes out. Then search again."

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FltrApplication
                FltrViewModel(
                    app.credentials, app.homeNetwork, app.events,
                    backgroundAlerts = { on -> if (on) ProtectionAlerts.schedule(app) else ProtectionAlerts.cancel(app) },
                    blocksSeen = { AlertPrefs.get(app).markBlocksSeen(it) },
                    paired = { AlertPrefs.get(app).startAlertsNow() },
                    awayRoute = app.awayRoute,
                    protectOn = { ProtectPrefs.get(app).on },
                )
            }
        }
    }
}

/** Device values are normalized by FLTR (lowercase MAC, IP with prefix); compare loosely. */
fun DeviceBody.matches(other: DeviceBody): Boolean =
    type == other.type && normalized(value) == normalized(other.value)

private fun normalized(v: String) = v.lowercase().removeSuffix("/32").removeSuffix("/128")

/** The Activity tab's filters, as a notification asks for them: null shows everyone, or every kind. */
data class ActivityFilter(val person: String? = null, val kind: String? = null)
