package com.eazyverse.testtrack.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * What the phone says about its connection, in two strengths that are used for different things.
 *
 * [hasNetwork] is the loose one: some network is active and meant to carry traffic. It is what
 * gates starting a sign-in, because VALIDATED can be false while the internet works (some OEM
 * ROMs, private DNS, some VPNs and carriers), and blocking on it would shut those phones out.
 *
 * [isOnline] is the strict one: Android also got a reply from the internet over it. A Wi-Fi with
 * no uplink has the first flag and not the second, so this is only for sorting a failure after
 * the fact, never for refusing to try.
 */
object Connectivity {
    // Some phones throw a RuntimeException (SecurityException etc.) from ConnectivityManager, so treat that as online.
    fun hasNetwork(context: Context): Boolean {
        try {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val caps = manager.getNetworkCapabilities(manager.activeNetwork ?: return false) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: RuntimeException) {
            return true
        }
    }

    /** [hasNetwork] from now on, each time it changes. Silent on a phone that will not say. */
    fun network(context: Context): Flow<Boolean> =
        callbackFlow {
            val watch =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        trySend(networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
                    }

                    override fun onLost(network: Network) {
                        trySend(false)
                    }
                }
            val manager = context.getSystemService(ConnectivityManager::class.java)
            try {
                manager?.registerDefaultNetworkCallback(watch)
            } catch (_: RuntimeException) {
                // As above: it stays as it was first read.
            }
            awaitClose { runCatching { manager?.unregisterNetworkCallback(watch) } }
        }

    // Same guard as hasNetwork: a throwing ConnectivityManager must never block or crash, so it counts as online.
    fun isOnline(context: Context): Boolean {
        try {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val caps = manager.getNetworkCapabilities(manager.activeNetwork ?: return false) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: RuntimeException) {
            return true
        }
    }
}
