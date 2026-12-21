package org.ascensionassociation.fltr

import android.app.Application
import org.ascensionassociation.fltr.alerts.ProtectionAlerts
import org.ascensionassociation.fltr.data.AwayRoute
import org.ascensionassociation.fltr.data.AwayTunnel
import org.ascensionassociation.fltr.data.CredentialStore
import org.ascensionassociation.fltr.data.EventStore
import org.ascensionassociation.fltr.data.HomeNetwork

class FltrApplication : Application() {
    val credentials by lazy { CredentialStore(this) }
    val homeNetwork by lazy { HomeNetwork(this) }
    val events by lazy { EventStore(this) }
    val away by lazy { AwayTunnel(this) }
    val awayRoute by lazy { AwayRoute(away) { homeNetwork.onLocalNetwork() } }

    override fun onCreate() {
        super.onCreate()
        if (credentials.load() != null) ProtectionAlerts.schedule(this)
    }
}
