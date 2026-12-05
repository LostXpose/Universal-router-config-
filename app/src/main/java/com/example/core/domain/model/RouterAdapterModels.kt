package com.example.core.domain.model

import com.example.core.common.OperationStatus

enum class RouterCapability(val label: String) {
    READ_SYSTEM_INFO("Read System Info"),
    READ_WIFI("Read Wi-Fi Config"),
    WRITE_WIFI("Modify Wi-Fi Config"),
    READ_GUEST_WIFI("Read Guest Wi-Fi"),
    WRITE_GUEST_WIFI("Modify Guest Wi-Fi"),
    READ_DEVICES("Read Router Clients"),
    BLOCK_DEVICE("Block / Unblock Devices"),
    READ_MESH("Read Mesh Topology"),
    READ_ADVANCED("Read Advanced LAN/WAN/DNS"),
    WRITE_ADVANCED("Modify Advanced Settings"),
    REBOOT("Reboot Router")
}

enum class AuthRequirement(val label: String) {
    NONE("No authentication (read-only UPnP/HTTP banners)"),
    BASIC_OR_TOKEN("Username & Password / HTTPS Session Token"),
    PASSWORD_ONLY("Router Admin Password"),
    SSH_OR_REST_KEY("REST API / Admin Credentials"),
    CLOUD_OR_PROPRIETARY("Proprietary App / Local Token Required")
}

data class AdapterDescriptor(
    val adapterId: String,
    val displayName: String,
    val supportedManufacturers: List<String>,
    val supportedModelIdentifiers: List<String>,
    val supportedFirmwareRanges: String,
    val authRequirement: AuthRequirement,
    val supportedReadOperations: Set<RouterCapability>,
    val supportedWriteOperations: Set<RouterCapability>,
    val unsupportedOperations: List<String>,
    val protocolRequirements: List<String>,
    val documentationNotes: String
)

data class RouterCredentials(
    val routerId: String,
    val gatewayIp: String,
    val username: String,
    val password: String,
    val useHttps: Boolean = true,
    val port: Int = 443
)

data class RouterOperationOutcome<T>(
    val status: OperationStatus,
    val data: T? = null,
    val verifiedAfterWrite: Boolean = false,
    val message: String,
    val adapterId: String
) {
    val isSuccess: Boolean get() = status == OperationStatus.SUCCESS
}

data class WifiUpdateRequest(
    val bandLabel: String,
    val newSsid: String? = null,
    val newPassphrase: String? = null,
    val securityMode: String? = null,
    val channel: String? = null,
    val bandwidth: String? = null,
    val guestWifiEnabled: Boolean? = null
)

data class AdvancedUpdateRequest(
    val primaryDns: String? = null,
    val secondaryDns: String? = null,
    val dhcpEnabled: Boolean? = null,
    val upnpEnabled: Boolean? = null,
    val firewallEnabled: Boolean? = null,
    val parentalControlsEnabled: Boolean? = null
)
