package com.example.core.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.core.common.SecureLogger
import com.example.core.domain.model.LocalNetworkSnapshot
import java.net.Inet4Address
import java.net.Inet6Address

interface NetworkMonitor {
    fun captureSnapshot(): LocalNetworkSnapshot
    fun hasWifiIdentityPermission(): Boolean
}

class AndroidNetworkMonitor(
    private val context: Context
) : NetworkMonitor {

    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    override fun hasWifiIdentityPermission(): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val nearbyGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
        return fineGranted || nearbyGranted
    }

    @Suppress("DEPRECATION")
    override fun captureSnapshot(): LocalNetworkSnapshot {
        val cm = connectivityManager
        if (cm == null) {
            return LocalNetworkSnapshot(
                isConnected = false,
                restrictionsNote = "ConnectivityManager unavailable on this device."
            )
        }

        val activeNetwork: Network? = cm.activeNetwork
        val capabilities: NetworkCapabilities? = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProperties: LinkProperties? = activeNetwork?.let { cm.getLinkProperties(it) }

        if (activeNetwork == null || capabilities == null) {
            return LocalNetworkSnapshot(
                isConnected = false,
                locationPermissionGranted = hasWifiIdentityPermission(),
                restrictionsNote = "No active network connection detected."
            )
        }

        val isWifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        var localIpv4: String? = null
        var localIpv6: String? = null
        var subnetMask: String? = null
        if (linkProperties != null) {
            for (linkAddr in linkProperties.linkAddresses) {
                val addr = linkAddr.address
                if (addr is Inet4Address && !addr.isLoopbackAddress && localIpv4 == null) {
                    localIpv4 = addr.hostAddress
                    subnetMask = prefixLengthToSubnetMask(linkAddr.prefixLength)
                } else if (addr is Inet6Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress && localIpv6 == null) {
                    localIpv6 = addr.hostAddress?.substringBefore("%")
                }
            }
        }

        val gatewayFromRoutes = linkProperties?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress
            ?: linkProperties?.routes
                ?.firstOrNull { it.gateway is Inet4Address && !it.gateway!!.isAnyLocalAddress }
                ?.gateway
                ?.hostAddress

        val dnsServers = linkProperties?.dnsServers
            ?.mapNotNull { it.hostAddress?.substringBefore("%") }
            ?.distinct()
            ?: emptyList()

        val permGranted = hasWifiIdentityPermission()
        var ssid: String? = null
        var bssid: String? = null
        var rssi: Int? = null
        var linkSpeed: Int? = null
        var frequency: Int? = null
        var gatewayFromDhcp: String? = null
        var note: String? = null

        if (isWifi) {
            val capWifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                capabilities.transportInfo as? WifiInfo
            } else {
                null
            }
            val legacyWifiInfo: WifiInfo? = runCatching { wifiManager?.connectionInfo }.getOrNull()
            val wifiInfo = capWifiInfo ?: legacyWifiInfo

            if (wifiInfo != null) {
                val rawSsid = wifiInfo.ssid?.trim('"')
                if (!rawSsid.isNullOrBlank() && rawSsid != "<unknown ssid>") {
                    ssid = rawSsid
                }
                val rawBssid = OuiDatabase.normalizeMac(wifiInfo.bssid)
                if (rawBssid != null && rawBssid != "02:00:00:00:00:00") {
                    bssid = rawBssid
                }
                if (wifiInfo.rssi in -120..-1) {
                    rssi = wifiInfo.rssi
                }
                if (wifiInfo.linkSpeed > 0) {
                    linkSpeed = wifiInfo.linkSpeed
                }
                if (wifiInfo.frequency > 0) {
                    frequency = wifiInfo.frequency
                }
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                val dhcp = runCatching { wifiManager?.dhcpInfo }.getOrNull()
                if (dhcp != null && dhcp.gateway != 0) {
                    gatewayFromDhcp = intToIpv4(dhcp.gateway)
                }
            }

            if (ssid == null && !permGranted) {
                note = "Wi-Fi SSID and BSSID are hidden by Android 10–15 privacy rules until Location permission is granted."
            }
        } else {
            note = "Connected via non-Wi-Fi transport (${transportLabel(capabilities)})."
        }

        val resolvedGateway = gatewayFromRoutes ?: gatewayFromDhcp
        val gatewayMac = readGatewayMacFromArp(resolvedGateway)

        return LocalNetworkSnapshot(
            isConnected = true,
            isWifiTransport = isWifi,
            hasInternetValidation = hasInternet,
            ssid = ssid,
            bssid = bssid,
            localIpv4 = localIpv4,
            localIpv6 = localIpv6,
            gatewayIp = resolvedGateway,
            gatewayMac = gatewayMac ?: bssid,
            subnetMask = subnetMask,
            dnsServers = dnsServers,
            interfaceName = linkProperties?.interfaceName,
            rssiDbm = rssi,
            linkSpeedMbps = linkSpeed,
            frequencyMhz = frequency,
            locationPermissionGranted = permGranted,
            restrictionsNote = note
        )
    }

    private fun readGatewayMacFromArp(gatewayIp: String?): String? {
        if (gatewayIp.isNullOrBlank()) return null
        return try {
            val file = java.io.File("/proc/net/arp")
            if (!file.exists() || !file.canRead()) return null
            file.useLines { lines ->
                lines.drop(1).firstNotNullOfOrNull { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4 && cols[0] == gatewayIp) {
                        val mac = OuiDatabase.normalizeMac(cols[3])
                        if (mac != null && mac != "00:00:00:00:00:00") mac else null
                    } else null
                }
            }
        } catch (t: Throwable) {
            SecureLogger.d("NetworkMonitor", "ARP table inaccessible under Android sandbox: ${t.javaClass.simpleName}")
            null
        }
    }

    private fun transportLabel(caps: NetworkCapabilities): String = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "Other"
    }

    private fun intToIpv4(ip: Int): String {
        return "${ip and 0xFF}.${ip shr 8 and 0xFF}.${ip shr 16 and 0xFF}.${ip shr 24 and 0xFF}"
    }

    private fun prefixLengthToSubnetMask(prefixLength: Int): String? {
        if (prefixLength !in 0..32) return null
        val mask = if (prefixLength == 0) 0 else (-1 shl (32 - prefixLength))
        return "${mask ushr 24 and 0xFF}.${mask ushr 16 and 0xFF}.${mask ushr 8 and 0xFF}.${mask and 0xFF}"
    }
}
