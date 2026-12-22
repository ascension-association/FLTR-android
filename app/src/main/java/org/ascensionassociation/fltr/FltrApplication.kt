package org.ascensionassociation.fltr

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.AwayRoute
import org.ascensionassociation.fltr.data.AwayTunnel
import org.ascensionassociation.fltr.data.CredentialStore
import org.ascensionassociation.fltr.data.EventStore
import org.ascensionassociation.fltr.data.HomeNetwork
import org.ascensionassociation.fltr.protect.ProtectService
import org.ascensionassociation.fltr.protect.unlockedSinceStart

class FltrApplication : Application() {
    val credentials by lazy { CredentialStore(this) }
    val homeNetwork by lazy { HomeNetwork(this) }
    val events by lazy { EventStore(this) }
    val away by lazy { AwayTunnel(this) }
    val awayRoute by lazy { AwayRoute(away) { homeNetwork.onLocalNetwork() } }

    override fun onCreate() {
        super.onCreate()
        if (unlockedSinceStart()) scheduleAlerts() else onFirstUnlock()
    }

    private fun scheduleAlerts() {
        if (credentials.load() != null) ProtectionAlerts.schedule(this)
    }

    /**
     * Roaming protection starts the app before the phone is first unlocked
     * after a restart, when the pairing can't be read yet: what needs it waits.
     */
    private fun onFirstUnlock() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                unregisterReceiver(this)
                scheduleAlerts()
                ProtectService.unlocked()
            }
        }
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_USER_UNLOCKED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}
