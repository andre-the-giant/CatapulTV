package com.catapultv.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class NetworkKind { WIFI, ETHERNET, OFFLINE }

/** Type de la connexion par défaut, mis à jour en direct. */
fun networkKindFlow(context: Context): Flow<NetworkKind> = callbackFlow {
    val cm = context.getSystemService(ConnectivityManager::class.java)

    fun kindOf(caps: NetworkCapabilities?): NetworkKind = when {
        caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkKind.OFFLINE
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.ETHERNET
        else -> NetworkKind.WIFI
    }

    trySend(kindOf(cm.getNetworkCapabilities(cm.activeNetwork)))
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            trySend(kindOf(caps))
        }
        override fun onLost(network: Network) {
            trySend(NetworkKind.OFFLINE)
        }
    }
    cm.registerDefaultNetworkCallback(callback)
    awaitClose { cm.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()
