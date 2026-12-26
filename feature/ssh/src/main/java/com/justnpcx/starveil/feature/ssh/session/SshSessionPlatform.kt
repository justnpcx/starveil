package com.justnpcx.starveil.feature.ssh.session

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.coroutines.resume

/** App foreground signal used for keepalive 15s/30s switching (no DB deps). */
object SshAppForeground {
    val foreground = MutableStateFlow(false)

    fun set(value: Boolean) {
        foreground.value = value
    }
}

/**
 * Platform services the connection manager needs: the specialUse FGS and
 * network availability events. Kept behind an interface so JVM tests run
 * without Android services.
 */
interface SshSessionPlatform {
    /** Start the ssh-terminal specialUse FGS (called only after a user tap). */
    fun startForegroundService()

    /** Stop the FGS (no active sessions left). */
    fun stopForegroundService()

    /** Suspends until a network is available (event driven, no polling). */
    suspend fun awaitNetworkAvailable()
}

class NoopSshSessionPlatform : SshSessionPlatform {
    override fun startForegroundService() = Unit
    override fun stopForegroundService() = Unit
    override suspend fun awaitNetworkAvailable() = Unit
}

class AndroidSshSessionPlatform(
    private val context: Context,
) : SshSessionPlatform {

    override fun startForegroundService() {
        val intent = android.content.Intent(context, SshForegroundService::class.java)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    override fun stopForegroundService() {
        runCatching { context.stopService(android.content.Intent(context, SshForegroundService::class.java)) }
    }

    override suspend fun awaitNetworkAvailable() {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        if (hasNetwork(cm)) return
        suspendCancellableCoroutine { cont ->
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runCatching { cm.unregisterNetworkCallback(this) }
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        runCatching { cm.unregisterNetworkCallback(this) }
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
            cont.invokeOnCancellation { runCatching { cm.unregisterNetworkCallback(callback) } }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            runCatching { cm.registerNetworkCallback(request, callback) }
                .onFailure { if (cont.isActive) cont.resume(Unit) }
        }
    }

    private fun hasNetwork(cm: ConnectivityManager): Boolean {
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
