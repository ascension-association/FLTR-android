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
import org.ascensionassociation.fltr.data.ProtectionEvent

/**
 * Tells the parent when FLTR's protection changes while the app is closed:
 * a job checks GET /status about every 15 minutes while the phone is on
 * Wi-Fi (FLTR only answers on the home network) and posts a notification
 * for each new event.
 */
object ProtectionAlerts {
    private const val JOB_ID = 4269
    private const val CHANNEL = "protection"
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

    fun notify(context: Context, events: List<ProtectionEvent>) {
        if (events.isEmpty() || !allowed(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Protection changes", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "When FLTR stops protecting your home network, or how it protects it changes"
            }
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val mgr = NotificationManagerCompat.from(context)
        for (e in events) {
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title(e))
                .setContentText(e.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(e.message))
                .setPriority(if (e.warning) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            try {
                mgr.notify(e.id.hashCode(), n)
            } catch (_: SecurityException) {
                return // permission withdrawn meanwhile
            }
        }
    }

    fun title(e: ProtectionEvent): String = when (e.kind) {
        ProtectionEvent.KIND_OFFLINE -> "FLTR was off"
        ProtectionEvent.KIND_WAITING -> "FLTR stopped protecting your home"
        ProtectionEvent.KIND_ROUTER_SIDE -> "Something was plugged into FLTR"
        ProtectionEvent.KIND_REQUEST -> "New request"
        else -> "FLTR's protection changed"
    }
}

/** The periodic check [ProtectionAlerts.schedule] runs. */
class ProtectionCheckService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as FltrApplication
        val pairing = app.credentials.load()
        if (pairing == null || !app.homeNetwork.onLocalNetwork()) return false
        running = scope.launch {
            try {
                val status = FltrApi(pairing).status()
                ProtectionAlerts.notify(app, app.events.takeUnnotified(status.events))
            } catch (_: ApiException) {
                // Not home, or the box is down: try again next time.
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
