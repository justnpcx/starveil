package com.justnpcx.starveil.core.ui.util

import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Whether the device currently has a default network.
 *
 * Observed, not sampled once: the dashboard's "offline" state has to appear
 * and clear while the page is on screen. A default-network callback is the
 * cheapest thing that answers the question — it does not open a socket, and
 * the app already holds ACCESS_NETWORK_STATE.
 */
@Composable
fun rememberNetworkAvailable(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) {
        context.getSystemService(ConnectivityManager::class.java)
    }
    var available by remember(manager) {
        mutableStateOf(manager?.activeNetwork != null)
    }
    DisposableEffect(manager) {
        if (manager == null) return@DisposableEffect onDispose { }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                available = true
            }

            override fun onLost(network: Network) {
                available = manager.activeNetwork != null
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return available
}
