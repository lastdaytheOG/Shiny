package com.shiny.music.home

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Whether the device has an internet-capable default network, starting with the answer
 * right now. (The shared `NetworkConnectivityObserver` only reports changes, so a launch
 * without a network would never hear "offline".)
 */
fun Context.hasUsableConnection(): Boolean = runCatching {
    val manager = getSystemService(ConnectivityManager::class.java)
    manager.activeNetwork?.let(manager::getNetworkCapabilities)?.usable() == true
}.getOrDefault(true)

private fun NetworkCapabilities.usable() =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

fun Context.homeOnlineFlow(): Flow<Boolean> = callbackFlow {
    val manager = getSystemService(ConnectivityManager::class.java)
    fun current() = hasUsableConnection()

    trySend(current())
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(current())
        }

        override fun onLost(network: Network) {
            trySend(current())
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(current())
        }
    }
    val registered = runCatching { manager.registerDefaultNetworkCallback(callback) }.isSuccess
    if (!registered) trySend(current())
    awaitClose { if (registered) runCatching { manager.unregisterNetworkCallback(callback) } }
}.distinctUntilChanged()
