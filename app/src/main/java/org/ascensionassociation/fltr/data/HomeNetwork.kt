package org.ascensionassociation.fltr.data

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import java.net.Inet4Address

/** Tells "you're on mobile data" apart from "the appliance isn't answering". */
class HomeNetwork(private val context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    /**
     * False when Android 17 or later keeps the app off the home network:
     * apps that target it need [LOCAL_NETWORK_PERMISSION] ("Nearby devices")
     * to reach the appliance, and connections fail as unreachable without it.
     */
    fun localNetworkAllowed(): Boolean = !needsLocalNetworkPermission() ||
        context.checkSelfPermission(LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** True when the active network is Wi-Fi or Ethernet, the only ways to reach FLTR. */
    fun onLocalNetwork(): Boolean {
        val caps = connectivity?.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /** True when Android found the active network to reach the internet. */
    fun online(): Boolean =
        connectivity?.getNetworkCapabilities(connectivity.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    /** The phone's IPv4 subnet on the active network, where an FLTR appliance would be, or null. */
    fun subnet(): Subnet? {
        val cm = connectivity ?: return null
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        val own = props.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
        val gateways = props.routes.filter { it.isDefaultRoute }.mapNotNull { it.gateway as? Inet4Address }
        return Subnet(own.address as Inet4Address, own.prefixLength, gateways)
    }
}

/** Android 17's permission to reach devices on the home network. */
const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

/** True where the app has to ask for [LOCAL_NETWORK_PERMISSION]: Android 17 (API 37) and later. */
fun needsLocalNetworkPermission(): Boolean = Build.VERSION.SDK_INT >= 37

/** An IPv4 address with its prefix length, and the network's default gateways. */
data class Subnet(val address: Inet4Address, val prefixLength: Int, val gateways: List<Inet4Address>)
