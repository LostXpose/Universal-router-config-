package com.example.core.domain.model

enum class IdentificationConfidence {
    CONFIRMED,
    PROBABLE,
    UNKNOWN
}

enum class DiscoveryMethod(val label: String) {
    CONNECTIVITY_MANAGER("ConnectivityManager"),
    DHCP_GATEWAY("DHCP Gateway"),
    ARP_NEIGHBOR("ARP Neighbor"),
    MDNS("mDNS / NSD"),
    SSDP("SSDP"),
    UPNP("UPnP Device Description"),
    HTTP_HEADER("HTTP/HTTPS Server Header"),
    OUI_LOOKUP("IEEE OUI Lookup")
}

enum class DeviceSource(val label: String) {
    ROUTER_REPORTED("Router-reported client"),
    LOCAL_DISCOVERY("Local network discovery")
}

enum class ConnectionType(val label: String) {
    WIFI_2_4_GHZ("Wi-Fi 2.4 GHz"),
    WIFI_5_GHZ("Wi-Fi 5 GHz"),
    WIFI_6_GHZ("Wi-Fi 6 GHz"),
    ETHERNET("Ethernet"),
    UNKNOWN("Unknown")
}

data class LocalNetworkSnapshot(
    val isConnected: Boolean = false,
    val isWifiTransport: Boolean = false,
    val hasInternetValidation: Boolean = false,
    val ssid: String? = null,
    val bssid: String? = null,
    val localIpv4: String? = null,
    val localIpv6: String? = null,
    val gatewayIp: String? = null,
    val gatewayMac: String? = null,
    val subnetMask: String? = null,
    val dnsServers: List<String> = emptyList(),
    val interfaceName: String? = null,
    val rssiDbm: Int? = null,
    val linkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val locationPermissionGranted: Boolean = false,
    val restrictionsNote: String? = null,
    val capturedAtMs: Long = System.currentTimeMillis()
)

data class IdentificationEvidence(
    val method: DiscoveryMethod,
    val detail: String,
    val weight: Int
)

data class DetectedRouter(
    val id: String,
    val brand: String?,
    val model: String?,
    val firmwareVersion: String? = null,
    val gatewayIp: String?,
    val macAddress: String? = null,
    val manufacturerFromOui: String? = null,
    val confidence: IdentificationConfidence,
    val evidence: List<IdentificationEvidence> = emptyList(),
    val adapterId: String,
    val managementUrl: String? = null,
    val supportsHttps: Boolean = false,
    val serverBanner: String? = null,
    val upnpFriendlyName: String? = null,
    val upnpModelDescription: String? = null,
    val uptimeSeconds: Long? = null,
    val detectedAtMs: Long = System.currentTimeMillis()
)

data class RouterDevice(
    val id: String,
    val name: String?,
    val ipAddress: String?,
    val macAddress: String?,
    val manufacturer: String?,
    val connectionType: ConnectionType,
    val isOnline: Boolean,
    val source: DeviceSource,
    val isBlocked: Boolean = false,
    val signalStrengthDbm: Int? = null
)

data class MeshNode(
    val id: String,
    val name: String,
    val role: String,
    val ipAddress: String?,
    val macAddress: String?,
    val isOnline: Boolean,
    val backhaulType: String?,
    val signalQualityDbm: Int?,
    val connectedClients: Int?,
    val firmwareVersion: String?
)

data class MeshTopology(
    val systemName: String,
    val controller: MeshNode?,
    val nodes: List<MeshNode>,
    val statusNote: String? = null
)

data class WifiBandConfig(
    val bandLabel: String,
    val enabled: Boolean,
    val ssid: String?,
    val securityMode: String?,
    val channel: String?,
    val bandwidth: String?,
    val hiddenSsid: Boolean = false
)

data class WifiSettingsState(
    val bands: List<WifiBandConfig> = emptyList(),
    val guestWifiEnabled: Boolean? = null,
    val guestSsid: String? = null,
    val meshEnabled: Boolean? = null,
    val note: String? = null
)

data class PortForwardRule(
    val id: String,
    val name: String,
    val protocol: String,
    val externalPort: Int,
    val internalIp: String,
    val internalPort: Int,
    val enabled: Boolean
)

data class DhcpReservation(
    val macAddress: String,
    val ipAddress: String,
    val hostName: String?
)

data class AdvancedRouterConfig(
    val lanIp: String? = null,
    val lanSubnetMask: String? = null,
    val dhcpEnabled: Boolean? = null,
    val dhcpStartIp: String? = null,
    val dhcpEndIp: String? = null,
    val primaryDns: String? = null,
    val secondaryDns: String? = null,
    val wanIp: String? = null,
    val wanProtocol: String? = null,
    val ipv6Enabled: Boolean? = null,
    val ipv6Address: String? = null,
    val upnpEnabled: Boolean? = null,
    val firewallEnabled: Boolean? = null,
    val parentalControlsEnabled: Boolean? = null,
    val qosMode: String? = null,
    val firmwareVersion: String? = null,
    val uptimeText: String? = null,
    val portForwards: List<PortForwardRule> = emptyList(),
    val staticReservations: List<DhcpReservation> = emptyList(),
    val note: String? = null
)

data class DiagnosticCheckResult(
    val name: String,
    val passed: Boolean?,
    val latencyMs: Long? = null,
    val summary: String,
    val remediation: String? = null
)

data class DiagnosticReport(
    val id: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val networkSsid: String?,
    val gatewayIp: String?,
    val internetReachable: Boolean,
    val gatewayReachable: Boolean,
    val dnsResolved: Boolean,
    val averageLatencyMs: Long?,
    val checks: List<DiagnosticCheckResult>,
    val troubleshootingTips: List<String>
)
