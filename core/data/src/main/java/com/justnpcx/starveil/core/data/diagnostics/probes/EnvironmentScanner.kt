package com.justnpcx.starveil.core.data.diagnostics.probes

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import com.justnpcx.starveil.core.data.diagnostics.doctor.Finding
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the parts of the environment that can make a working tunnel look
 * broken: another VPN holding the route, a private DNS resolver, a hosts file,
 * and an OS that is free to freeze the app.
 *
 * The reading is the only Android part; [EnvironmentRules] decides what it
 * means, so the decisions are testable and the platform calls are three lines
 * each.
 *
 * Two of the report's items are deliberately not here. DPI tools and "foreign
 * proxies" have no reliable public API — an app cannot see what else is
 * installed in any meaningful way, and guessing would be worse than silence.
 */
@Singleton
class EnvironmentScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * [ownTunnelActive] comes from the caller that owns the tunnel: the
     * platform only says "a VPN is the default route", not whose.
     */
    open suspend fun scan(ownTunnelActive: Boolean = false): List<Finding> =
        withContext(Dispatchers.IO) {
            EnvironmentRules.evaluate(readSignals(ownTunnelActive))
        }

    private fun readSignals(ownTunnelActive: Boolean): EnvironmentSignals {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager?.activeNetwork
        val capabilities = network?.let { manager.getNetworkCapabilities(it) }
        val link = network?.let { manager.getLinkProperties(it) }

        val vpnActive =
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

        val privateDnsHost = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            link?.isPrivateDnsActive == true
        ) {
            link.privateDnsServerName
        } else {
            null
        }

        val power = context.getSystemService(PowerManager::class.java)
        val batteryOptimized =
            power?.isIgnoringBatteryOptimizations(context.packageName) == false

        return EnvironmentSignals(
            vpnActive = vpnActive,
            ownTunnelActive = ownTunnelActive,
            privateDnsHost = privateDnsHost,
            hostsEntries = countHostsEntries(),
            batteryOptimized = batteryOptimized,
        )
    }

    /**
     * The hosts file's non-default mappings.
     *
     * The stock entries point localhost names at loopback and are not a finding.
     * The file is readable on most devices; when it is not, zero is the honest
     * answer — "we could not look" is not "there is nothing".
     */
    private fun countHostsEntries(): Int = runCatching {
        File(HOSTS).readLines().count { line ->
            val text = line.substringBefore('#').trim()
            text.isNotEmpty() &&
                !text.contains("localhost") &&
                !text.contains("ip6-localhost") &&
                !text.contains("ip6-loopback")
        }
    }.getOrDefault(0)

    private companion object {
        const val HOSTS = "/system/etc/hosts"
    }
}
