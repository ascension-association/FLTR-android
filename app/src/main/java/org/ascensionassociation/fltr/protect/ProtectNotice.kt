package org.ascensionassociation.fltr.protect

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

/** Tells the person when Android's VPN settings keep Protect this phone from working. */
object ProtectNotice {
    private const val CHANNEL = "protect"
    private const val LOCKDOWN_ID = 7001

    const val LOCKDOWN_TITLE = "Turn off “Block connections without VPN”"
    const val LOCKDOWN_TEXT =
        "With it on, Android blocks every connection that doesn't pass through FLTR's VPN. FLTR's VPN only " +
            "carries lookups, so websites and apps can't connect. In VPN settings, tap the gear next to FLTR to " +
            "turn it off, and leave Always-on VPN on."

    fun lockdown(context: Context) {
        if (!ProtectionAlerts.allowed(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Protect this phone", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When a phone setting keeps Protect this phone from working"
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

    fun clear(context: Context) {
        NotificationManagerCompat.from(context).cancel(LOCKDOWN_ID)
    }
}
