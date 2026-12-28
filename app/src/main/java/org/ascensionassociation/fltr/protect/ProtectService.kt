package org.ascensionassociation.fltr.protect

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import org.ascensionassociation.fltr.FltrApplication
import org.ascensionassociation.fltr.MainActivity
import org.ascensionassociation.fltr.data.PinnedTls
import kotlinx.serialization.json.Json
import org.ascensionassociation.fltr.filter.mobile.Mobile
import org.ascensionassociation.fltr.filter.mobile.Protection

/**
 * Roaming protection (FLTR 0.6.3): a VPN for lookups. It routes the resolver
 * address, which is also its DNS server, the few networks it blocks
 * ([Mobile.blockedRoutes]), where it refuses every connection, and those it
 * passes on for WhatsApp's calls ([Mobile.carriedRoutes]). Every other packet
 * goes around it, and the app itself is left out of it so the filter's own
 * lookups, list downloads and passed-on connections go straight to the network.
 * FLTR-appliance's filter, bound into the app ([Protection]), answers each
 * lookup with the appliance's default lists, refreshed once a day.
 *
 * On the home Wi-Fi of the appliance this phone is paired with, lookups go
 * to the appliance unfiltered, since it filters them already, with this
 * phone's own rules there.
 */
class ProtectService : VpnService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vpn: Job? = null
    private var homeCheck: Job? = null
    private var watching: ConnectivityManager.NetworkCallback? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ProtectPrefs.get(this).on = false
            shutDown()
            stopSelf()
            return START_NOT_STICKY
        }
        // Android gives a foreground service a few seconds to say so, whatever happens next.
        if (intent?.action == ACTION_RESUME) goForeground()
        // Started by the app, after a restart, or by Android's always-on VPN.
        if (prepare(this) != null) {
            // Android no longer lets FLTR run a VPN: another VPN app took over.
            ProtectPrefs.get(this).on = false
            fail("Another VPN app is on. Turn on protection again to use FLTR's instead.")
            stopSelf()
            return START_NOT_STICKY
        }
        ProtectPrefs.get(this).on = true
        if (vpn?.isActive != true) vpn = scope.launch { run() }
        return START_STICKY
    }

    private fun goForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else {
            0
        }
        runCatching { ServiceCompat.startForeground(this, ProtectNotice.STARTING_ID, ProtectNotice.starting(this), type) }
            .onFailure { Log.w(TAG, "starting in the foreground", it) }
    }

    private suspend fun run() {
        _status.update { it.copy(state = ProtectState.Starting, problem = null) }
        val p = try {
            filter(this)
        } catch (e: Exception) {
            Log.w(TAG, "loading the filter", e)
            fail("FLTR couldn't load its filter.")
            return
        }
        val tun = try {
            Builder()
                .setSession("FLTR")
                .setMtu(MTU)
                // WhatsApp sends its calls from this address, or without one here from
                // the mobile network's even on Wi-Fi. Answers only find their way back
                // if the calls go through this VPN: see carriedRoutes below.
                .addAddress(Mobile.ClientV4, 32)
                .addAddress(Mobile.ClientV6, 128)
                .addRoute(Mobile.ResolverV6, 128)
                .addDnsServer(Mobile.ResolverV6)
                .addDisallowedApplication(packageName)
                .apply {
                    for (route in (Mobile.blockedRoutes() + ' ' + Mobile.carriedRoutes()).split(' ')) {
                        val (address, bits) = route.split('/')
                        addRoute(address, bits.toInt())
                    }
                    // Metered or not as the network underneath is.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setMetered(false)
                    setConfigureIntent(
                        PendingIntent.getActivity(
                            this@ProtectService, 0,
                            Intent(this@ProtectService, MainActivity::class.java),
                            PendingIntent.FLAG_IMMUTABLE,
                        )
                    )
                }
                .establish()
        } catch (e: Exception) {
            Log.w(TAG, "starting the VPN", e)
            null
        }
        if (tun == null) {
            fail("Android didn't let FLTR start its VPN.")
            return
        }
        try {
            p.start(tun.detachFd().toLong(), MTU.toLong())
        } catch (e: Exception) {
            Log.w(TAG, "starting the filter", e)
            fail("FLTR couldn't start its filter.")
            return
        }
        _status.update { it.copy(state = ProtectState.On, problem = null) }
        // Android itself keeps a VPN's service going from here.
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        checkVpnSettings()
        watchNetwork()
        // Lists a day old or more are downloaded again; a failure is tried again sooner.
        while (scope.isActive) {
            val ok = runCatching { p.refreshLists() }
                .onFailure { Log.i(TAG, "list refresh: ${it.message}") }
                .isSuccess
            delay(if (ok) REFRESH_EVERY else RETRY_AFTER)
        }
    }

    /** Follows the phone's network (this app's, outside the VPN) to step aside at home. */
    private fun watchNetwork() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = recheckHome()
            override fun onLost(network: Network) = recheckHome()
            override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) = recheckHome()
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }.onSuccess { watching = cb }
        recheckHome()
    }

    /**
     * Reads Android's always-on VPN settings for FLTR (Android 10 and later
     * can tell). "Block connections without VPN" stops every connection
     * that doesn't pass through FLTR's VPN, and it carries little but lookups, so
     * hardly anything could connect: say so, in the app and with a notification.
     */
    private fun checkVpnSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val alwaysOn = isAlwaysOn
        val lockdown = isLockdownEnabled
        val was = _status.value.lockdown
        _status.update { it.copy(alwaysOn = alwaysOn, lockdown = lockdown) }
        if (lockdown && !was) ProtectNotice.lockdown(this)
        if (!lockdown && was) ProtectNotice.clear(this)
    }

    private fun recheckHome() {
        checkVpnSettings()
        homeCheck?.cancel()
        // Filter here at once: the appliance may be out of reach on the new
        // network, and each lookup would wait for it first.
        current?.setHomeResolver("")
        _status.update { it.copy(atHome = false) }
        homeCheck = scope.launch {
            delay(1_500) // let a new network settle
            val home = homeResolver()
            current?.setHomeResolver(home.orEmpty())
            _status.update { it.copy(atHome = home != null) }
        }
    }

    /**
     * The paired appliance's address when the phone is on its home network,
     * proven by the appliance's pinned certificate; null elsewhere.
     */
    private fun homeResolver(): String? {
        // The pairing can't be read before the first unlock; [unlocked] looks again then.
        if (!unlockedSinceStart()) return null
        val app = application as FltrApplication
        val pairing = app.credentials.load() ?: return null
        if (!app.homeNetwork.onLocalNetwork() || !app.homeNetwork.localNetworkAllowed()) return null
        val client = PinnedTls.client(pairing.pin).newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
        return try {
            // Any answer over the pinned certificate is the appliance; no token needed.
            client.newCall(Request.Builder().url("${pairing.url}/api/v1/status").build()).execute().close()
            pairing.address
        } catch (_: IOException) {
            null
        }
    }

    private fun fail(problem: String) {
        shutDown()
        _status.update { it.copy(state = ProtectState.Off, problem = problem, atHome = false) }
    }

    private fun shutDown() {
        watching?.let { cb -> runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } }
        watching = null
        homeCheck?.cancel()
        vpn?.cancel()
        vpn = null
        current?.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        _status.update { it.copy(state = ProtectState.Off, atHome = false) }
    }

    /** Another VPN app took over, or someone turned FLTR's off in Android's settings. */
    override fun onRevoke() {
        ProtectPrefs.get(this).on = false
        shutDown()
        stopSelf()
    }

    override fun onCreate() {
        super.onCreate()
        running = this
    }

    override fun onDestroy() {
        running = null
        shutDown()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "fltr-protect"
        private const val MTU = 1500
        private const val ACTION_STOP = "org.ascensionassociation.fltr.protect.STOP"
        private const val ACTION_RESUME = "org.ascensionassociation.fltr.protect.RESUME"
        private const val REFRESH_EVERY = 6 * 60 * 60 * 1000L
        private const val RETRY_AFTER = 15 * 60 * 1000L

        private val _status = MutableStateFlow(ProtectStatus())
        val status: StateFlow<ProtectStatus> = _status.asStateFlow()

        @Volatile private var current: Protection? = null

        @Volatile private var running: ProtectService? = null

        /** Reads Android's VPN settings again, e.g. back from changing them. */
        fun recheckSettings() {
            running?.takeIf { _status.value.state == ProtectState.On }?.checkVpnSettings()
        }

        /** The phone was unlocked for the first time since it started, so the pairing can be read. */
        fun unlocked() {
            running?.takeIf { _status.value.state == ProtectState.On }?.recheckHome()
        }

        /** The filter, loading its lists from disk the first time (about a second). */
        @Synchronized
        private fun filter(context: Context): Protection =
            current ?: Mobile.newProtection(protectDir(context).path).also { current = it }

        /** Today's count and what the lists hold, or null before the filter has loaded. */
        fun numbers(): ProtectNumbers? = current?.let {
            ProtectNumbers(
                blockedToday = it.blockedToday(),
                blockedSites = runCatching { Json.decodeFromString<Map<String, Int>>(it.categories()) }.getOrDefault(emptyMap()),
                listsUpdated = it.listsUpdated(),
            )
        }

        /** Starts protection; the app has asked Android's permission ([VpnService.prepare]) first. */
        fun start(context: Context) {
            context.startService(Intent(context, ProtectService::class.java))
        }

        /**
         * Starts protection again if it should be on and isn't: after a
         * restart or an update, or when the app opens and finds it off.
         * As a foreground service, which Android allows in the background
         * after a restart; Android 8 to 11 refuse any other kind then.
         */
        fun resume(context: Context) {
            if (!ProtectPrefs.get(context).on || _status.value.state != ProtectState.Off || prepare(context) != null) return
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, ProtectService::class.java).setAction(ACTION_RESUME))
            }.onFailure { Log.w(TAG, "turning protection back on", it) }
        }

        fun stop(context: Context) {
            ProtectPrefs.get(context).on = false
            if (_status.value.state != ProtectState.Off) {
                context.startService(Intent(context, ProtectService::class.java).setAction(ACTION_STOP))
            }
        }
    }
}

enum class ProtectState { Off, Starting, On }

data class ProtectStatus(
    val state: ProtectState = ProtectState.Off,
    /** On the paired appliance's home network, which filters the phone instead. */
    val atHome: Boolean = false,
    val problem: String? = null,
    /** Android starts FLTR's VPN by itself (Android 10 and later can tell). */
    val alwaysOn: Boolean = false,
    /** "Block connections without VPN" is on, which keeps FLTR from its lists and resolvers. */
    val lockdown: Boolean = false,
)

/** [blockedSites]: how many sites the lists block by category. */
data class ProtectNumbers(val blockedToday: Long, val blockedSites: Map<String, Int>, val listsUpdated: Long)
