package com.anoxymoron.tuples.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.util.concurrent.Executors

data class DiscoveredLanRoom(
    val serviceName: String,
    val displayName: String,
    val hostAddress: String,
    val port: Int,
)

class LanDiscoveryManager(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    private val _discoveredRooms = MutableStateFlow<List<DiscoveredLanRoom>>(emptyList())
    val discoveredRooms: StateFlow<List<DiscoveredLanRoom>> = _discoveredRooms.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val activeInfoCallbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()

    fun registerHostService(roomName: String, port: Int) {
        unregisterHostService()
        val sanitized = roomName.replace(Regex("[^A-Za-z0-9 '\\-_]"), "").trim()
            .ifEmpty { "Tuples Room" }
            .take(40)

        val serviceInfo = NsdServiceInfo().apply {
            serviceName = sanitized
            serviceType = LanNetworkUtils.NSD_SERVICE_TYPE
            setPort(port)
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = listener
        runCatching {
            nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun unregisterHostService() {
        val listener = registrationListener ?: return
        registrationListener = null
        runCatching { nsdManager.unregisterService(listener) }
    }

    fun startDiscovery() {
        stopDiscovery()
        _discoveredRooms.value = emptyList()

        runCatching {
            multicastLock = wifiManager?.createMulticastLock("tuples_nsd_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _isScanning.value = true
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolveDiscoveredService(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                removeService(serviceInfo.serviceName)
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _isScanning.value = false
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isScanning.value = false
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isScanning.value = false
            }
        }

        discoveryListener = listener
        runCatching {
            nsdManager.discoverServices(
                LanNetworkUtils.NSD_SERVICE_TYPE,
                NsdManager.PROTOCOL_DNS_SD,
                listener,
            )
        }.onFailure {
            _isScanning.value = false
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null) {
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            synchronized(activeInfoCallbacks) {
                activeInfoCallbacks.values.forEach { cb ->
                    runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
                }
                activeInfoCallbacks.clear()
            }
        }
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        multicastLock = null
        _isScanning.value = false
    }

    private fun resolveDiscoveredService(serviceInfo: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val name = serviceInfo.serviceName
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit

                override fun onServiceUpdated(updated: NsdServiceInfo) {
                    val host = updated.hostAddresses
                        .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                        ?: updated.hostAddresses.firstOrNull()
                        ?: return
                    val ip = host.hostAddress ?: return
                    if (updated.port > 0) {
                        upsertRoom(
                            DiscoveredLanRoom(
                                serviceName = updated.serviceName,
                                displayName = updated.serviceName,
                                hostAddress = ip,
                                port = updated.port,
                            )
                        )
                    }
                }

                override fun onServiceLost() {
                    removeService(name)
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            synchronized(activeInfoCallbacks) {
                activeInfoCallbacks[name]?.let { old ->
                    runCatching { nsdManager.unregisterServiceInfoCallback(old) }
                }
                activeInfoCallbacks[name] = callback
            }
            runCatching {
                nsdManager.registerServiceInfoCallback(serviceInfo, callbackExecutor, callback)
            }
        } else {
            @Suppress("DEPRECATION")
            nsdManager.resolveService(
                serviceInfo,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit

                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val ip = resolved.host?.hostAddress ?: return
                        if (resolved.port > 0) {
                            upsertRoom(
                                DiscoveredLanRoom(
                                    serviceName = resolved.serviceName,
                                    displayName = resolved.serviceName,
                                    hostAddress = ip,
                                    port = resolved.port,
                                )
                            )
                        }
                    }
                },
            )
        }
    }

    private fun upsertRoom(room: DiscoveredLanRoom) {
        val current = _discoveredRooms.value.toMutableList()
        val existingIdx = current.indexOfFirst {
            it.serviceName == room.serviceName ||
                (it.hostAddress == room.hostAddress && it.port == room.port)
        }
        if (existingIdx >= 0) {
            current[existingIdx] = room
        } else {
            current.add(room)
        }
        _discoveredRooms.value = current.sortedBy { it.displayName.lowercase() }
    }

    private fun removeService(serviceName: String) {
        _discoveredRooms.value = _discoveredRooms.value.filterNot { it.serviceName == serviceName }
    }

    fun release() {
        stopDiscovery()
        unregisterHostService()
        callbackExecutor.shutdownNow()
    }
}
