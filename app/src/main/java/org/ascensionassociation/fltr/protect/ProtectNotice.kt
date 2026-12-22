package org.ascensionassociation.fltr.protect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.ascensionassociation.fltr.R
import org.ascensionassociation.fltr.alerts.ProtectionAlerts

/** Roaming protection's notifications: a phone setting keeps it from working, or it's starting after a restart. */
object ProtectNotice {
    private const val CHANNEL = "protect"
    private const val LOCKDOWN_ID = 7001
    private const val STARTING_CHANNEL = "protect_starting"
    const val STARTING_ID = 7002

    const val LOCKDOWN_TITLE = "Turn off “Block connections without VPN”"
    const val LOCKDOWN_TEXT =
        "With it on, Android blocks every connection that doesn't pass through FLTR's VPN. FLTR's VPN only " +
            "carries lookups, so websites and apps can't connect. In VPN settings, tap the gear next to FLTR to " +
            "turn it off, and leave Always-on VPN on."

    fun lockdown(context: Context) {
        if (!ProtectionAlerts.allowed(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Roaming protection", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When a phone setting keeps roaming protection from working"
            }
        )
        val open = PendingIntent.getActivity(
            context, LOCKDOWN_ID,
            Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(LOCKDOWN_TITLE)
            .setContentText(LOCKDOWN_TEXT)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$LOCKDOWN_TEXT Tap here to open VPN settings."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(LOCKDOWN_ID, n)
        } catch (_: SecurityException) {
        }
    }

    /** Android wants one to start protection after a restart; it's gone once protection is on. */
    fun starting(context: Context): Notification {
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(STARTING_CHANNEL, "Roaming protection starting", NotificationManager.IMPORTANCE_MIN).apply {
                description = "For a moment after the phone restarts"
            }
        )
        return NotificationCompat.Builder(context, STARTING_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Turning on roaming protection")
            .build()
    }

    fun clear(context: Context) {
        NotificationManagerCompat.from(context).cancel(LOCKDOWN_ID)
    }
}
