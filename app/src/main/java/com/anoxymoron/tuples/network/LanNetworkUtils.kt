package com.anoxymoron.tuples.network

import java.net.Inet4Address
import java.net.NetworkInterface

object LanNetworkUtils {
    const val DEFAULT_PORT = 27420
    const val NSD_SERVICE_TYPE = "_tuples._tcp."

    /**
     * Finds the best local Wi-Fi/LAN IPv4 address for display so guests can
     * connect manually if a router blocks mDNS/NSD discovery.
     */
    fun getLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            var fallback: String? = null
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val isWifi = iface.name.startsWith("wlan", ignoreCase = true) ||
                    iface.name.startsWith("ap", ignoreCase = true)
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val hostAddress = addr.hostAddress ?: continue
                        if (isWifi && addr.isSiteLocalAddress) {
                            return hostAddress
                        }
                        if (fallback == null && addr.isSiteLocalAddress) {
                            fallback = hostAddress
                        }
                    }
                }
            }
            fallback
        }.getOrNull()
    }
}
