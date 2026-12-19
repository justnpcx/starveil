package com.justnpcx.starveil.core.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet6Address
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The subnets of the network the phone is on right now.
 *
 * One question, answered from the platform: "which addresses are on the same
 * link as me". The routing config needs it to tell two private ranges apart —
 * the one the phone is standing in, where the router and the NAS are one hop
 * away, and every other private range, which is only reachable through the
 * node.
 */
interface LocalSubnets {
    /** CIDR strings, e.g. `192.168.50.0/24`. Empty when there is no network. */
    fun current(): List<String>

    /**
     * Whether the network **under** the tunnel has a global or ULA IPv6
     * address.
     *
     * Deliberately not `current().any { ':' in it }`: once the VPN is up the
     * active network is the tun, and the tun's own address would make IPv6
     * sticky across a move to an IPv4-only network. The answer has to come
     * from the physical network the tunnel rides on.
     */
    fun hasIpv6(): Boolean = current().any { it.contains(':') }
}

@Singleton
class AndroidLocalSubnets @Inject constructor(
    @ApplicationContext private val context: Context,
) : LocalSubnets {

    override fun current(): List<String> {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return emptyList()
        // The tunnel is not the network the phone is standing in: once the
        // VPN is up the active network is the tun, and its 172.19.0.1/30
        // would replace the LAN subnet this answer exists to report — the
        // config built during a rebuild would then call the tunnel direct,
        // and the next evaluation would read a "change" on every connect.
        val network = physicalNetwork(manager) ?: return emptyList()
        val properties = manager.getLinkProperties(network) ?: return emptyList()
        return properties.linkAddresses.mapNotNull { link ->
            val address = link.address ?: return@mapNotNull null
            // Loopback and link-local are already always direct, and carrying
            // them here would only make the rule longer.
            if (address.isLoopbackAddress || address.isLinkLocalAddress) return@mapNotNull null
            // A scoped IPv6 address formats as `fe80::1%wlan0`; the zone is a
            // local naming detail, not part of the CIDR.
            val host = address.hostAddress?.substringBefore('%') ?: return@mapNotNull null
            "$host/${link.prefixLength}"
        }
            // Sorted, because the caller compares two readings to decide
            // whether the network changed. LinkProperties makes no promise
            // about order, and an order-only difference would rebuild the
            // tunnel for nothing.
            .distinct()
            .sorted()
    }

    override fun hasIpv6(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = underlyingNetwork(manager) ?: return false
        val properties = manager.getLinkProperties(network) ?: return false
        return properties.linkAddresses.any { link ->
            val address = link.address ?: return@any false
            address is Inet6Address && !address.isLoopbackAddress && !address.isLinkLocalAddress
        }
    }

    /**
     * The non-VPN network the phone is actually on.
     *
     * Prefers the active network when it is not a VPN; otherwise finds the
     * internet-capable network underneath. Returns null when the only network
     * is the tunnel, so a reading is never taken from the tun itself.
     */
    private fun physicalNetwork(manager: ConnectivityManager): Network? {
        val active = manager.activeNetwork
        if (active != null) {
            val capabilities = manager.getNetworkCapabilities(active)
            if (capabilities != null &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            ) {
                return active
            }
        }
        return manager.allNetworks.firstOrNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@firstOrNull false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
    }

    /**
     * The physical network the tunnel rides on.
     *
     * Once the tunnel is up the active network is the VPN itself, so look for
     * a non-VPN network with internet instead. Same rule as the local DNS
     * transport; a network change rebuilds the config, so this is read fresh
     * every time.
     */
    private fun underlyingNetwork(manager: ConnectivityManager): Network? {
        val active = manager.activeNetwork
        if (active != null) {
            val capabilities = manager.getNetworkCapabilities(active)
            if (capabilities != null &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            ) {
                return active
            }
        }
        return manager.allNetworks.firstOrNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@firstOrNull false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
    }
}
