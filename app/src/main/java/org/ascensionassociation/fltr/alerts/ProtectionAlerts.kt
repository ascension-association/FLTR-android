package org.ascensionassociation.fltr.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.ascensionassociation.fltr.FltrApplication
import org.ascensionassociation.fltr.MainActivity
import org.ascensionassociation.fltr.R
import org.ascensionassociation.fltr.data.ApiException
import org.ascensionassociation.fltr.data.FltrApi
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.ascensionassociation.fltr.data.SeenDevice
import org.ascensionassociation.fltr.data.description
import org.ascensionassociation.fltr.data.parseTime
import org.ascensionassociation.fltr.ui.activity.AlertItem
import org.ascensionassociation.fltr.ui.activity.alertKind
import org.ascensionassociation.fltr.ui.activity.nightOf
import org.ascensionassociation.fltr.ui.activity.sameBlock
import org.ascensionassociation.fltr.ui.appliance.friendlyCategories
import org.ascensionassociation.fltr.util.displayName
import java.time.Instant
import java.time.Duration
import java.time.ZoneId

/**
 * Tells the parent what happened while the app is closed: a job checks FLTR
 * about every 15 minutes while the phone is on Wi-Fi (FLTR only answers on
 * the home network, and can't push). Only what a parent needs to hear about
 * right away is notified ([pushes]): someone online late at night, something
 * posing as a smart home device, one
 * notification summing up settings changes, going online at bedtime and
 * adult sites, and one for devices new on the home network ([newDevices]).
 * Everything else is in the app's Alerts and Activity.
 * Each kind can be turned off (AlertPrefs).
 */
object ProtectionAlerts {
    private const val JOB_ID = 4269
    private const val CHANNEL = "protection"
    private const val BLOCKS_CHANNEL = "blocks"
    private const val BLOCKS_ID = 4270

    /** Extra on the notification's intent: open the Activity tab. */
    const val EXTRA_OPEN_ACTIVITY = "open_activity"

    /** Extras with [EXTRA_OPEN_ACTIVITY]: show only this person's alerts, or only this kind (see alertKind). */
    const val EXTRA_ACTIVITY_PERSON = "activity_person"
    const val EXTRA_ACTIVITY_KIND = "activity_kind"

    /** Extra on a one-block notification's intent: that block (JSON), to show its details. */
    const val EXTRA_OPEN_BLOCK = "open_block"

    /** Extra on a new device notification's intent: open the Devices tab. */
    const val EXTRA_OPEN_DEVICES = "open_devices"
    private const val DEVICES_CHANNEL = "devices"
    private const val DEVICES_ID = 4271

    /** Extra on a late-night notification's intent: open this person's page. */
    const val EXTRA_OPEN_USER = "open_user"
    private const val PERIOD_MILLIS = 15 * 60 * 1000L

    /** Starts the periodic check; scheduling it again just replaces it. */
    fun schedule(context: Context) {
        val js = context.getSystemService(JobScheduler::class.java) ?: return
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, ProtectionCheckService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setPeriodic(PERIOD_MILLIS)
            .setPersisted(true)
            .build()
        js.schedule(job)
    }

    fun cancel(context: Context) {
        context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
    }

    /** Whether the app may post notifications (Android 13 asks the person). */
    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Whether [e] gets a notification: someone online late at night, or
     * something posing as a smart home device, a device trying to reach
     * many internet addresses, or a risky connection. VPN or proxy lookups FLTR
     * blocked ([ProtectionEvent.KIND_BYPASS]) don't: they're usually a
     * phone's own privacy feature, and there's nothing to do about them.
     */
    fun pushes(e: ProtectionEvent): Boolean =
        e.kind == ProtectionEvent.KIND_NIGHT || e.kind == ProtectionEvent.KIND_IMPOSTOR || e.kind == ProtectionEvent.KIND_MANY_ADDRESSES ||
            e.kind == ProtectionEvent.KIND_RISKY_CONNECTION || e.kind == ProtectionEvent.KIND_LARGE_UPLOAD

    /** Whether [e] gets a notification: a settings change, going online at bedtime, or an adult site. */
    fun pushes(e: BlockEntry): Boolean =
        !e.allowed && !e.routine && (
            e.isChange ||
                e.reason == BlockEntry.REASON_BEDTIME ||
                (e.reason == BlockEntry.REASON_BLOCKLIST && e.category == ADULT_CONTENT)
            )

    /** The appliance's domain-list category for adult sites. */
    private const val ADULT_CONTENT = "Adult content"

    fun notify(context: Context, all: List<ProtectionEvent>) {
        val events = all.filter(::pushes)
        if (events.isEmpty() || !allowed(context) || !AlertPrefs.get(context).protection) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Late at night, and smart home devices", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "When someone without a bedtime is online late at night, something may be posing as a smart home device, a device tries to reach many addresses, or makes a risky connection"
            }
        )
        for (e in events) if (!post(context, e, quietly = false)) return
    }

    /**
     * Brings notifications still showing up to date with [events] the appliance
     * updated since (a night online late grows as it goes on), without a
     * sound or buzz. Dismissed ones stay dismissed.
     */
    fun refresh(context: Context, events: List<ProtectionEvent>) {
        if (!allowed(context) || !AlertPrefs.get(context).protection) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val showing = nm.activeNotifications.associateBy { it.id }
        for (e in events) {
            val shown = showing[e.id.hashCode()] ?: continue
            if (shown.notification.channelId != CHANNEL) continue
            val text = shown.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
            if (text != e.text && !post(context, e, quietly = true)) return
        }
    }

    /** Posts [e]'s notification; false when the permission was withdrawn meanwhile. */
    private fun post(context: Context, e: ProtectionEvent, quietly: Boolean): Boolean {
        // A late-night alert opens the person's page, to set a bedtime.
        val user = e.user?.takeIf { e.kind == ProtectionEvent.KIND_NIGHT }
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (user != null) intent.putExtra(EXTRA_OPEN_USER, user)
        val open = PendingIntent.getActivity(
            context, if (user != null) e.id.hashCode() else 0, intent,
            PendingIntent.FLAG_IMMUTABLE or (if (user != null) PendingIntent.FLAG_UPDATE_CURRENT else 0),
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title(e))
            .setContentText(e.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(e.text))
            .setPriority(if (e.warning) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(open)
            .setOnlyAlertOnce(quietly)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(e.id.hashCode(), n)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * The [pushes] entries in [all] to notify: not those within [REPEAT] of
     * the last one notified alike ([sameBlock]), which are the same try (a
     * device's IPv4 and IPv6 lookups, a browser retrying), but a try again
     * later is. [notified] holds "key\ttime" of the last notified of each;
     * returns the entries, and what to remember (the last day's only, so
     * it stays short).
     */
    fun newBlocks(
        all: List<BlockEntry>,
        notified: Set<String>,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Instant = Instant.now(),
    ): Pair<List<BlockEntry>, Set<String>> {
        val last = notified.mapNotNull { line ->
            val (k, t) = line.split('\t').takeIf { it.size == 2 } ?: return@mapNotNull null
            runCatching { k to Instant.parse(t) }.getOrNull()
        }.toMap().toMutableMap()
        val out = all.filter(::pushes).filter { e ->
            val k = notifyKey(e, zone) ?: return@filter true
            val t = parseTime(e.time) ?: return@filter true
            val prev = last[k]
            val repeat = if (e.reason == BlockEntry.REASON_BEDTIME) BEDTIME_REPEAT else REPEAT
            if (prev != null && Duration.between(prev, t).abs() < repeat) return@filter false
            last[k] = t
            true
        }
        val keep = last.filterValues { Duration.between(it, now) < Duration.ofDays(1) }
        return out to keep.map { (k, t) -> "$k\t$t" }.toSet()
    }

    /** Alike blocks this close together are one try: one notification. */
    private val REPEAT: Duration = Duration.ofMinutes(10)

    /**
     * A person's tries at bedtime this close together, on any of their
     * devices, are one notification: the appliance logs a device's tries
     * every 15 minutes, and one evening of them is one thing to hear about.
     */
    private val BEDTIME_REPEAT: Duration = Duration.ofHours(1)

    /** What makes entries one notification: [sameBlock], but a person's tries at bedtime are alike across devices and the night. */
    private fun notifyKey(e: BlockEntry, zone: ZoneId): String? =
        if (e.reason == BlockEntry.REASON_BEDTIME && e.user != null) {
            parseTime(e.time)?.let { "bedtime|${e.user}|${nightOf(it, zone)}" }
        } else {
            sameBlock(e, zone)
        }

    /**
     * One notification summing up the new [pushes] entries in [all], oldest
     * first, each try once (see [newBlocks]). [devices] name the
     * devices that aren't anyone's (see [needsDevices]).
     */
    fun notifyBlocks(context: Context, all: List<BlockEntry>, devices: List<SeenDevice> = emptyList()) {
        val prefs = AlertPrefs.get(context)
        if (!allowed(context) || !prefs.blocks) return
        val (entries, keys) = newBlocks(all, prefs.notifiedBlocks)
        prefs.notifiedBlocks = keys
        if (entries.isEmpty()) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(BLOCKS_CHANNEL, "Settings, bedtime and adult sites", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When someone changes FLTR's settings, goes online at bedtime, or tries an adult site"
            }
        )
        // One block opens its details, as tapping it in the app does; several, the Activity tab,
        // narrowed to their person and kind when they share them.
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (entries.size == 1) {
            intent.putExtra(EXTRA_OPEN_BLOCK, FltrApi.JSON.encodeToString(BlockEntry.serializer(), entries[0]))
        } else {
            intent.putExtra(EXTRA_OPEN_ACTIVITY, true)
            entries.map { it.user }.distinct().singleOrNull()?.let { intent.putExtra(EXTRA_ACTIVITY_PERSON, it) }
            entries.map { alertKind(AlertItem.Block(it, 0)) }.distinct().singleOrNull()?.let { intent.putExtra(EXTRA_ACTIVITY_KIND, it) }
        }
        val open = PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val lines = entries.asReversed().map { blockLine(it, devices) }
        val changes = entries.count { it.isChange }
        val title = when {
            entries.size == 1 -> lines[0]
            changes == entries.size -> "${entries.size} settings changes"
            changes > 0 -> "${entries.size - changes} blocks and $changes settings changes"
            else -> "${entries.size} new blocks"
        }
        val n = NotificationCompat.Builder(context, BLOCKS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(
                when {
                    entries.size > 1 -> lines.first()
                    entries[0].isChange -> "From " + entries[0].deviceLabel(devices)
                    entries[0].sites.isNotEmpty() -> "Looked up " + entries[0].sites.joinToString(", ")
                    else -> entries[0].host ?: ""
                },
            )
            .setStyle(NotificationCompat.InboxStyle().also { s -> lines.take(6).forEach { s.addLine(it) } })
            .setNumber(entries.size)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(BLOCKS_ID, n)
        } catch (_: SecurityException) {
            // permission withdrawn meanwhile
        }
    }

    /**
     * Whether naming [all]'s notified entries needs the devices list: some
     * device isn't anyone's and has no name from the appliance.
     */
    fun needsDevices(all: List<BlockEntry>): Boolean =
        all.any { pushes(it) && (it.user == null || it.isChange) && it.clientName.isNullOrBlank() }

    /**
     * The devices in [devices] not in [known] (by [deviceKey]), and the keys
     * to remember: those of every device listed now. The router isn't news.
     * With [known] null (the first check), nothing is new.
     */
    fun newDevices(devices: List<SeenDevice>, known: Set<String>?): Pair<List<SeenDevice>, Set<String>> {
        val listed = devices.filterNot { it.router }
        val keys = listed.map(::deviceKey).toSet()
        if (known == null) return emptyList<SeenDevice>() to keys
        return listed.filter { deviceKey(it) !in known } to keys
    }

    /** One notification for devices that joined the home network since the last check. */
    fun notifyDevices(context: Context, new: List<SeenDevice>) {
        if (new.isEmpty() || !allowed(context) || !AlertPrefs.get(context).devices) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(DEVICES_CHANNEL, "New devices", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When a device joins your home network for the first time"
            }
        )
        val open = PendingIntent.getActivity(
            context, 2,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_DEVICES, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val lines = new.map(::deviceLine)
        val n = NotificationCompat.Builder(context, DEVICES_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (new.size == 1) "New device: ${lines[0]}" else "${new.size} new devices")
            .setContentText(if (new.size == 1) "Joined your home network. Tap to say whose it is." else lines.joinToString(", "))
            .setStyle(NotificationCompat.InboxStyle().also { s -> lines.take(6).forEach { s.addLine(it) } })
            .setNumber(new.size)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(DEVICES_ID, n)
        } catch (_: SecurityException) {
            // permission withdrawn meanwhile
        }
    }

    /** Its name or what it seems to be, else its address. */
    private fun deviceLine(d: SeenDevice): String =
        d.title ?: d.description.ifEmpty { null }?.let { "$it (${d.ip})" } ?: d.ip

    /** Who did it: the person, else the device's name, else its IPv4 address, else its IPv6 one. */
    private fun blockLine(e: BlockEntry, devices: List<SeenDevice>): String {
        val who = e.user?.let(::displayName) ?: e.deviceLabel(devices)
        return when {
            e.isChange -> "Settings changed: " + (e.detail?.let(::friendlyCategories) ?: "")
            e.fromList -> "$who: ${e.app}" + (e.host?.let { " ($it)" } ?: "")
            e.reason == BlockEntry.REASON_ALLOWANCE -> "$who: out of time for ${e.app}"
            e.reason == BlockEntry.REASON_PAUSED -> "$who: ${e.app} while paused"
            e.reason == BlockEntry.REASON_BEDTIME -> "$who tried to go online at bedtime"
            else -> "$who: ${e.app} blocked"
        }
    }

    fun title(e: ProtectionEvent): String = when (e.kind) {
        ProtectionEvent.KIND_OFFLINE -> "FLTR was off"
        ProtectionEvent.KIND_WAITING -> "FLTR stopped protecting your home"
        ProtectionEvent.KIND_ROUTER_SIDE -> "Something was plugged into FLTR"
        ProtectionEvent.KIND_REQUEST -> "New request"
        ProtectionEvent.KIND_NIGHT -> "Online late at night"
        ProtectionEvent.KIND_BYPASS -> "VPN or proxy blocked"
        ProtectionEvent.KIND_IMPOSTOR -> "Something may be posing as ${e.devices.firstOrNull() ?: "a smart home device"}"
        ProtectionEvent.KIND_MANY_ADDRESSES ->
            if (e.held) "${e.devices.firstOrNull() ?: "A device"} is kept to its usual sites"
            else "${e.devices.firstOrNull() ?: "A device"} tried to reach many addresses"
        ProtectionEvent.KIND_RISKY_CONNECTION -> (e.devices.firstOrNull() ?: "A device") + when (e.risks.firstOrNull()) {
            ProtectionEvent.RISK_EXPLOIT -> " sent a known exploit pattern"
            ProtectionEvent.RISK_PASSWORD -> " sent a password unencrypted"
            ProtectionEvent.RISK_MADE_UP_NAME -> " reached a machine-made name"
            ProtectionEvent.RISK_KNOWN_MALWARE -> " matched known unwanted software"
            ProtectionEvent.RISK_TESTING_TOOL -> " ran a security testing tool"
            else -> " made an unusual connection"
        }
        ProtectionEvent.KIND_LARGE_UPLOAD -> "${e.devices.firstOrNull() ?: "A smart home device"} sent far more than usual"
        ProtectionEvent.KIND_IPV6 -> "IPv6 gets around FLTR"
        ProtectionEvent.KIND_IPV6_OFF -> "IPv6 no longer gets around FLTR"
        ProtectionEvent.KIND_ONE_WAY -> "FLTR fixed a way around it"
        ProtectionEvent.KIND_SIGNIN -> "Signed in on a new device"
        ProtectionEvent.KIND_PIN_LOCKED -> "Too many wrong PINs"
        ProtectionEvent.KIND_STEER_CONFLICT -> "Another device is redirecting traffic"
        ProtectionEvent.KIND_LARGE_NETWORK -> "Some devices may not be protected"
        ProtectionEvent.KIND_STEERING, ProtectionEvent.KIND_BRIDGE -> "FLTR's protection changed"
        // From an appliance newer than this app: its message says what happened.
        else -> "New kind of alert"
    }
}

/** The periodic check [ProtectionAlerts.schedule] runs. */
class ProtectionCheckService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as FltrApplication
        val pairing = app.credentials.load()
        if (pairing == null) return false
        // Away from home (or on another Wi-Fi), the check goes through the relays if this phone has remote access.
        val away = pairing.away != null && app.away.available
        if (!away && (!app.homeNetwork.onLocalNetwork() || !app.homeNetwork.localNetworkAllowed())) return false
        running = scope.launch {
            try {
                val api = FltrApi(pairing, route = app.awayRoute)
                val status = api.status()
                ProtectionAlerts.notify(app, app.events.takeUnnotified(status.events))
                ProtectionAlerts.refresh(app, status.events.filter { it.grows })
                val prefs = AlertPrefs.get(app)
                if (prefs.blocks) {
                    val since = prefs.blocksSince
                    if (since == null) {
                        prefs.blocksSince = Instant.now() // start from now: old blocks aren't news
                    } else {
                        // Oldest first; notifyBlocks keeps only what's worth a notification.
                        val new = api.blocks(since = since, limit = 100)
                        new.mapNotNull { parseTime(it.time) }.maxOrNull()?.let { prefs.blocksSince = it }
                        val devices = if (ProtectionAlerts.needsDevices(new)) {
                            try { api.devices() } catch (_: ApiException) { emptyList() }
                        } else emptyList()
                        ProtectionAlerts.notifyBlocks(app, new, devices)
                    }
                }
                if (prefs.devices) {
                    val (new, keys) = ProtectionAlerts.newDevices(api.devices(), prefs.knownDevices)
                    ProtectionAlerts.notifyDevices(app, new)
                    prefs.knownDevices = keys
                }
            } catch (_: ApiException) {
                // Not home, or the appliance is down: try again next time.
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }
}

/** How the new device check tells devices apart: MAC address, else IP address. */
fun deviceKey(d: SeenDevice): String = d.mac?.lowercase() ?: d.ip
