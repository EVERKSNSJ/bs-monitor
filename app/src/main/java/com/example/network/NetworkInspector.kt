package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.data.model.NetworkSnapshot
import com.example.data.model.NetworkTransport
import java.net.NetworkInterface

class NetworkInspector(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun currentSnapshot(): NetworkSnapshot {
        val activeNetwork = connectivityManager.activeNetwork
        val activeCaps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }

        val isVpnForApp = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

        val cellularNetwork = findNonVpnCellularNetwork()
        val hasCellular = cellularNetwork != null ||
            activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

        val transport = resolvePhysicalTransport(activeCaps, hasCellular)

        return NetworkSnapshot(
            transport = transport,
            isVpnActiveForApp = isVpnForApp,
            hasCellularInterface = hasCellular,
        )
    }

    @Suppress("DEPRECATION")
    fun isAnyVpnSlotActive(): Boolean {
        val activeCaps = connectivityManager.activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
            return true
        }
        val networks = runCatching { connectivityManager.allNetworks }.getOrDefault(emptyArray())
        val hasVpnNetwork = networks.any { network ->
            connectivityManager.getNetworkCapabilities(network)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
        if (hasVpnNetwork) return true

        // Fallback for split-tunneled UID: inspect active TUN interface presence
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            interfaces.any { iface ->
                iface.isUp && (
                    iface.name.startsWith("tun", ignoreCase = true) ||
                        iface.name.startsWith("ppp", ignoreCase = true)
                    )
            }
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    fun findNonVpnCellularNetwork(): Network? {
        val active = connectivityManager.activeNetwork
        if (active != null) {
            val caps = connectivityManager.getNetworkCapabilities(active)
            if (caps != null &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            ) {
                return active
            }
        }

        val networks = runCatching { connectivityManager.allNetworks }.getOrDefault(emptyArray())
        return networks.firstOrNull { network ->
            val caps = connectivityManager.getNetworkCapabilities(network) ?: return@firstOrNull false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolvePhysicalTransport(
        activeCaps: NetworkCapabilities?,
        hasCellular: Boolean,
    ): NetworkTransport {
        if (activeCaps == null) {
            return if (hasCellular) NetworkTransport.CELLULAR else NetworkTransport.NONE
        }

        if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return NetworkTransport.WIFI
        }
        if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            return NetworkTransport.ETHERNET
        }
        if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            return NetworkTransport.CELLULAR
        }

        // If activeNetwork only reports TRANSPORT_VPN, inspect underlying non-VPN networks.
        if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            val networks = runCatching { connectivityManager.allNetworks }.getOrDefault(emptyArray())
            val hasWifi = networks.any { net ->
                val caps = connectivityManager.getNetworkCapabilities(net)
                caps != null &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
            if (hasWifi) return NetworkTransport.WIFI
            if (hasCellular) return NetworkTransport.CELLULAR
        }

        return NetworkTransport.NONE
    }

    fun registerNetworkCallback(callback: ConnectivityManager.NetworkCallback) {
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
        }
    }

    fun unregisterNetworkCallback(callback: ConnectivityManager.NetworkCallback) {
        runCatching {
            connectivityManager.unregisterNetworkCallback(callback)
        }
    }
}
