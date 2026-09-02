package com.seeker.app.core.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import com.seeker.app.core.extension.connectivityManager
import com.seeker.app.core.extension.wifiManager
import com.seeker.app.core.model.ConnectedNetwork
import com.seeker.app.core.model.SignalLevel
import com.seeker.app.core.model.TransportType
import com.seeker.app.core.model.WifiBand
import com.seeker.app.core.model.WifiStandard
import java.net.Inet4Address

private const val TAG = "SeekerConnMon"

/**
 * Monitor della connessione di rete attuale.
 * Supporta sia Wi-Fi che Ethernet (USB-C).
 */
object ConnectionMonitor {

    /** Nomi di interfaccia che identificano connessioni dati mobili, non Ethernet reale */
    private val MOBILE_DATA_INTERFACES = listOf(
        "rmnet", "ccmni", "wwan", "pdp", "uwb"
    ).map { it.lowercase() }

    /** Verifica se un nome di interfaccia è una connessione dati mobile */
    private fun isMobileDataInterface(iface: String?): Boolean {
        if (iface == null) return false
        val name = iface.lowercase().trim()
        return MOBILE_DATA_INTERFACES.any { name.startsWith(it) }
    }

    /**
     * Ottiene la connessione di rete attuale, con preferenza per WiFi.
     */
    fun getActiveNetwork(context: Context): ConnectedNetwork? {
        val connectivityManager: ConnectivityManager = context.connectivityManager
        val networks = connectivityManager.allNetworks

        // Raccogli tutte le reti validate, con priorità
        data class NetCandidate(
            val score: Int,          // più basso = migliore priorità
            val caps: android.net.NetworkCapabilities,
            val lp: android.net.LinkProperties?,
            val transport: TransportType
        )

        val candidates = mutableListOf<NetCandidate>()

        for (net in networks) {
            val caps = connectivityManager.getNetworkCapabilities(net) ?: continue

            val lp = connectivityManager.getLinkProperties(net)
            val iface = lp?.interfaceName ?: ""

            // Determina trasporto
            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val isUsbTransport = Build.VERSION.SDK_INT >= 31 && caps.hasTransport(NetworkCapabilities.TRANSPORT_USB)
            val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)

            // WiFi: non richiede VALIDATED, priorità massima
            if (isWifi) {
                candidates.add(NetCandidate(0, caps, lp, TransportType.WIFI))
                continue
            }

            // Rete mobile (CELLULAR): priorità bassa, richiede validazione
            if (isCellular) {
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) continue
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
                candidates.add(NetCandidate(2, caps, lp, TransportType.CELLULAR))
                continue
            }

            // Per altre reti: devono essere validate
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue

            // Ethernet via USB-C hub: priorità media
            if (isEthernet) {
                val hasIpv4 = lp?.linkAddresses?.any {
                    it.address is Inet4Address && !it.address.isLoopbackAddress
                } == true
                if (!hasIpv4) continue
                candidates.add(NetCandidate(1, caps, lp, TransportType.ETHERNET))
                continue
            }

            // USB/RNDIS/debug: priorità bassissima (solo se nulla altro disponibile)
            val isUsbIface = iface.startsWith("usb") || iface.startsWith("rndis") || iface.startsWith("enx")
            if (isUsbTransport || isUsbIface) {
                candidates.add(NetCandidate(3, caps, lp, TransportType.ETHERNET))
                continue
            }
        }

        // Se nessuna rete trovata, prova la rete attiva (es. cellulare)
        if (candidates.isEmpty()) {
            val active = tryActiveNetwork(context, connectivityManager)
            if (active != null) return active
            Log.d(TAG, "Nessuna rete valida trovata")
            return null
        }

        // Scegli la rete con priorità più alta (score minore)
        // e con IP host valido (non indirizzo di rete)
        candidates.sortBy { it.score }
        
        val best = candidates.firstOrNull { candidate ->
            val ip = getFirstIpv4FromLp(candidate.lp)
            ip == null || !isNetworkAddress(ip, prefixLengthToSubnetMask(
                getPrefixFromLp(candidate.lp) ?: 24
            ))
        } ?: return null

        Log.d(TAG, "Scelta rete: ${best.transport} (score ${best.score})")

        val result = when (best.transport) {
            TransportType.WIFI -> buildWifiNetwork(context, best.lp, best.caps)
            TransportType.ETHERNET -> buildEthernetNetwork(best.lp)
            else -> buildGenericNetwork(best.lp, best.transport)
        }

        // Se la WiFi non ha IP valido, prova le altre reti
        if (result == null && best.transport == TransportType.WIFI) {
            val remaining = candidates.drop(1).firstOrNull { it.transport != TransportType.WIFI }
            if (remaining != null) {
                return when (remaining.transport) {
                    TransportType.ETHERNET -> buildEthernetNetwork(remaining.lp)
                    else -> buildGenericNetwork(remaining.lp, remaining.transport)
                }
            }
        }

        return result
    }

    /** Fallback: prova la rete attiva direttamente via ConnectivityManager.activeNetwork */
    private fun tryActiveNetwork(context: Context, cm: ConnectivityManager): ConnectedNetwork? {
        val network = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(network) ?: return null
        val lp = cm.getLinkProperties(network)
        val iface = lp?.interfaceName ?: ""

        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val isUsbTransport = Build.VERSION.SDK_INT >= 31 && caps.hasTransport(NetworkCapabilities.TRANSPORT_USB)

        val transport = when {
            isWifi -> TransportType.WIFI
            isEthernet -> TransportType.ETHERNET
            isCellular -> TransportType.CELLULAR
            isUsbTransport -> TransportType.ETHERNET // USB debug, ma lo mostriamo lo stesso
            else -> TransportType.UNKNOWN
        }

        return when (transport) {
            TransportType.WIFI -> buildWifiNetwork(context, lp, caps)
            TransportType.ETHERNET -> buildEthernetNetwork(lp)
            else -> buildGenericNetwork(lp, transport)
        }
    }

    /**
     * Verifica se c'è almeno una rete attiva e validata.
     */
    fun isConnected(context: Context): Boolean {
        return getActiveNetwork(context) != null
    }

    /**
     * Verifica se c'è una rete Wi-Fi attiva (connessa, non necessariamente con internet).
     */
    fun isWifi(context: Context): Boolean {
        val connectivityManager: ConnectivityManager = context.connectivityManager
        val networks = connectivityManager.allNetworks ?: return false
        for (net in networks) {
            val caps = connectivityManager.getNetworkCapabilities(net) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return true
            }
        }
        return false
    }

    private fun buildWifiNetwork(context: Context, lp: LinkProperties?, caps: NetworkCapabilities? = null): ConnectedNetwork? {
        val wifiManager: WifiManager = context.wifiManager
        val wifiInfo = wifiManager.connectionInfo

        val ssid = wifiInfo?.ssid?.removeSurrounding("\"") ?: ""
        val bssid = wifiInfo?.bssid ?: ""
        val rssi = wifiInfo?.rssi ?: 0
        val linkSpeed = wifiInfo?.linkSpeed ?: 0
        val frequency = wifiInfo?.frequency ?: 0
        val txSpeed = if (Build.VERSION.SDK_INT >= 31) wifiInfo?.txLinkSpeedMbps else null
        val rxSpeed = if (Build.VERSION.SDK_INT >= 31) wifiInfo?.rxLinkSpeedMbps else null
        val wifiStd = if (Build.VERSION.SDK_INT >= 31) {
            wifiInfo?.let { WifiStandard.fromWifiInfoStandard(it.wifiStandard) }
        } else null

        // IP: priorità a WifiManager, poi NetworkInterface, infine LinkProperties
        val (ipFromLp, subnet, gateway, dns, iface) = readNetworkConfig(lp)

        val actualIp = resolveWifiIp(context, wifiInfo, iface, ipFromLp, subnet)

        // Se non abbiamo un IP host valido, non mostriamo la connessione
        if (actualIp == null) {
            Log.d(TAG, "WiFi senza IP valido — skip")
            return null
        }

        return ConnectedNetwork(
            transport = TransportType.WIFI,
            ssid = ssid,
            bssid = bssid,
            signalStrengthDbm = rssi,
            signalLevel = SignalLevel.fromDbm(rssi),
            ipAddress = actualIp,
            subnetMask = subnet,
            defaultGateway = gateway,
            dnsServers = dns,
            linkSpeedMbps = linkSpeed,
            frequencyMhz = frequency,
            band = WifiBand.fromFrequencyMhz(frequency),
            channelWidthMhz = 0, // Non facilmente ottenibile senza scan
            wifiStandard = wifiStd,
            isConnected = true,
            txLinkSpeedMbps = txSpeed,
            rxLinkSpeedMbps = rxSpeed,
            interfaceName = iface
        )
    }

    private fun buildEthernetNetwork(lp: LinkProperties?): ConnectedNetwork {
        val (ip, subnet, gateway, dns, iface) = readNetworkConfig(lp)

        return ConnectedNetwork(
            transport = TransportType.ETHERNET,
            ipAddress = ip,
            subnetMask = subnet,
            defaultGateway = gateway,
            dnsServers = dns,
            isConnected = true,
            interfaceName = iface
        )
    }

    private fun buildGenericNetwork(lp: LinkProperties?, transport: TransportType): ConnectedNetwork {
        val (ip, subnet, gateway, dns, iface) = readNetworkConfig(lp)

        return ConnectedNetwork(
            transport = transport,
            ipAddress = ip,
            subnetMask = subnet,
            defaultGateway = gateway,
            dnsServers = dns,
            isConnected = true,
            interfaceName = iface
        )
    }

    /**
     * Legge la configurazione di rete da LinkProperties.
     */
    private fun readNetworkConfig(lp: LinkProperties?): NetworkConfig {
        if (lp == null) return NetworkConfig()

        var ip = "0.0.0.0"
        var prefixLength = 24
        var gateway = "0.0.0.0"
        var iface = lp.interfaceName ?: ""

        // IP e subnet
        for (addr in lp.linkAddresses) {
            if (addr.address is Inet4Address && !addr.address.isLoopbackAddress) {
                ip = addr.address.hostAddress ?: ip
                prefixLength = addr.prefixLength
                break
            }
        }

        val subnetMask = prefixLengthToSubnetMask(prefixLength)

        // Gateway
        for (route in lp.routes) {
            if (route.isDefaultRoute && route.gateway is Inet4Address) {
                gateway = route.gateway?.hostAddress ?: gateway
                break
            }
        }

        // DNS
        val dns = lp.dnsServers
            .filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }

        return NetworkConfig(ip, subnetMask, gateway, dns, iface)
    }

    /** Ottiene il primo IPv4 non-loopback da LinkProperties. */
    private fun getFirstIpv4FromLp(lp: LinkProperties?): String? {
        return lp?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        }?.address?.hostAddress
    }

    /** Ottiene il prefix length da LinkProperties. */
    private fun getPrefixFromLp(lp: LinkProperties?): Int? {
        return lp?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        }?.prefixLength
    }

    /** Verifica se un IP è l'indirizzo di rete (es. 192.168.1.0) e non un host. */
    private fun isNetworkAddress(ip: String, subnetMask: String): Boolean {
        try {
            val ipBytes = java.net.InetAddress.getByName(ip).address
            val maskBytes = java.net.InetAddress.getByName(subnetMask).address
            for (i in 0..3) {
                if ((ipBytes[i].toInt() and maskBytes[i].toInt()) != ipBytes[i].toInt()) {
                    return false // non è un indirizzo di rete
                }
            }
            // Se tutti i bit host sono 0, è un indirizzo di rete
            val hostBits = (ipBytes[0].toLong() and 0xFF shl 24) or
                    (ipBytes[1].toLong() and 0xFF shl 16) or
                    (ipBytes[2].toLong() and 0xFF shl 8) or
                    (ipBytes[3].toLong() and 0xFF)
            val maskBits = (maskBytes[0].toLong() and 0xFF shl 24) or
                    (maskBytes[1].toLong() and 0xFF shl 16) or
                    (maskBytes[2].toLong() and 0xFF shl 8) or
                    (maskBytes[3].toLong() and 0xFF)
            return (hostBits and maskBits.inv()) == 0L
        } catch (_: Exception) { return false }
    }

    /** Ottiene l'indirizzo IPv4 da un'interfaccia di rete. */
    private fun getInterfaceIp(ifaceName: String): String? {
        return try {
            val intf = java.net.NetworkInterface.getByName(ifaceName) ?: return null
            for (addr in intf.inetAddresses) {
                if (addr is java.net.Inet4Address && !addr.isLoopbackAddress) {
                    return addr.hostAddress
                }
            }
            null
        } catch (_: Exception) { null }
    }

    /**
     * Risolve l'indirizzo IPv4 locale con priorità (WiFi).
     * Restituisce null se non trova un IP host valido.
     *
     * 1. Da WifiInfo.ipAddress (deprecato ma spesso funzionante)
     * 2. Scansione NetworkInterface.getAll() (escluse mobile/USB/loopback)
     * 3. Fallback a LinkProperties (solo se IP host valido)
     */
    private fun resolveWifiIp(context: Context, wifiInfo: android.net.wifi.WifiInfo?,
                              iface: String, fallbackIp: String, subnetMask: String): String? {
        // 1) Da WifiInfo.ipAddress
        val fromWifiInfo = wifiInfo?.let { info ->
            try {
                val ipInt = info.ipAddress
                if (ipInt != 0) {
                    val ip = String.format("%d.%d.%d.%d",
                        ipInt and 0xFF,
                        (ipInt shr 8) and 0xFF,
                        (ipInt shr 16) and 0xFF,
                        (ipInt shr 24) and 0xFF
                    )
                    if (ip != "0.0.0.0" && !isNetworkAddress(ip, subnetMask)) ip else null
                } else null
            } catch (_: Exception) { null }
        }
        if (fromWifiInfo != null) {
            Log.d(TAG, "IP da WifiInfo: $fromWifiInfo")
            return fromWifiInfo
        }

        // 2) Scansiona NetworkInterface.getAll()
        try {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp) continue
                if (intf.isLoopback) continue
                val name = intf.name.lowercase()
                if (isMobileDataInterface(name)) continue
                if (name.startsWith("usb") || name.startsWith("rndis") || name.startsWith("enx")) continue

                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ip != "0.0.0.0" && !ip.startsWith("169.")
                            && !isNetworkAddress(ip, subnetMask)) {
                            Log.d(TAG, "IP da NetworkInterface ${intf.name}: $ip")
                            return ip
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // 3) Fallback a LinkProperties solo se IP host valido
        if (fallbackIp != "0.0.0.0" && !isNetworkAddress(fallbackIp, subnetMask)) {
            Log.d(TAG, "IP da LinkProperties (fallback): $fallbackIp")
            return fallbackIp
        }

        Log.d(TAG, "Nessun IP valido trovato per WiFi")
        return null
    }

    private fun prefixLengthToSubnetMask(prefixLength: Int): String {
        if (prefixLength <= 0 || prefixLength > 32) return "255.255.255.0"
        val mask = if (prefixLength == 0) 0L else (0xFFFFFFFFL shl (32 - prefixLength))
        return String.format(
            "%d.%d.%d.%d",
            (mask shr 24) and 0xFF,
            (mask shr 16) and 0xFF,
            (mask shr 8) and 0xFF,
            mask and 0xFF
        )
    }

    private data class NetworkConfig(
        val ipAddress: String = "0.0.0.0",
        val subnetMask: String = "255.255.255.0",
        val defaultGateway: String = "0.0.0.0",
        val dnsServers: List<String> = emptyList(),
        val interfaceName: String = ""
    )
}
