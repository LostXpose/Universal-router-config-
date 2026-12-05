package com.example.core.router.adapters

import com.example.core.common.OperationStatus
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.AdvancedRouterConfig
import com.example.core.domain.model.AdvancedUpdateRequest
import com.example.core.domain.model.AuthRequirement
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.MeshTopology
import com.example.core.domain.model.RouterCapability
import com.example.core.domain.model.RouterCredentials
import com.example.core.domain.model.RouterDevice
import com.example.core.domain.model.RouterOperationOutcome
import com.example.core.domain.model.WifiSettingsState
import com.example.core.domain.model.WifiUpdateRequest
import com.example.core.router.api.RouterAdapter

/**
 * Base class for brand adapters whose local firmware uses proprietary, model-specific,
 * or non-public encryption/session protocols that cannot be safely verified without vendor SDKs.
 * Never fabricates write success or bypasses authentication.
 */
abstract class ReadOnlyOrProprietaryVendorAdapter : RouterAdapter {

    protected fun unsupportedOutcome(
        operationName: String,
        requiredProtocol: String
    ): OperationStatus = OperationStatus.UNSUPPORTED_MODEL

    override suspend fun authenticate(credentials: RouterCredentials): RouterOperationOutcome<String> {
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_FIRMWARE,
            message = "${descriptor.displayName} requires proprietary local session signing (${descriptor.protocolRequirements.joinToString()}).",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun readWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<WifiSettingsState> {
        if (credentials == null) {
            return RouterOperationOutcome(
                status = OperationStatus.AUTHENTICATION_REQUIRED,
                message = "Authentication required for ${descriptor.displayName}.",
                adapterId = descriptor.adapterId
            )
        }
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_FIRMWARE,
            message = "${descriptor.displayName}: ${descriptor.documentationNotes}",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun updateWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: WifiUpdateRequest
    ): RouterOperationOutcome<WifiSettingsState> {
        if (credentials == null) {
            return RouterOperationOutcome(
                status = OperationStatus.AUTHENTICATION_REQUIRED,
                message = "Authentication required before modifying ${descriptor.displayName}.",
                adapterId = descriptor.adapterId
            )
        }
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "${descriptor.displayName} write API is not verified for ${router.model ?: "this firmware"}. No changes were sent.",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun readAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<AdvancedRouterConfig> {
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "${descriptor.displayName}: ${descriptor.documentationNotes}",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun updateAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: AdvancedUpdateRequest
    ): RouterOperationOutcome<AdvancedRouterConfig> {
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "${descriptor.displayName} advanced write operations require official vendor management app or verified web session.",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun readConnectedDevices(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<List<RouterDevice>> {
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_FIRMWARE,
            message = "Router-reported client table unavailable via ${descriptor.displayName}; showing local discovery devices only.",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun setDeviceBlocked(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        macAddress: String,
        blocked: Boolean
    ): RouterOperationOutcome<Unit> {
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Device blocking is not supported on ${descriptor.displayName} without a documented vendor ACL endpoint.",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun readMeshTopology(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<MeshTopology> {
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Mesh telemetry is unavailable for ${descriptor.displayName}: ${descriptor.documentationNotes}",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun rebootRouter(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<Unit> {
        return RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Remote reboot is disabled for ${descriptor.displayName} unless verified on supported firmware.",
            adapterId = descriptor.adapterId
        )
    }
}

class TPLinkAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "tplink",
        displayName = "TP-Link Archer / Tether",
        supportedManufacturers = listOf("TP-Link"),
        supportedModelIdentifiers = listOf("Archer AX50/AX55/AX73", "Archer C6/C7/A7", "TL-WR series"),
        supportedFirmwareRanges = "TP-Link stock firmware (model-dependent encrypted stok)",
        authRequirement = AuthRequirement.CLOUD_OR_PROPRIETARY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Encrypted RSA/AES stok mutation without hardware model key", "Device blocking"),
        protocolRequirements = listOf("HTTPS/HTTP local web UI", "Model-specific RSA/AES encryption"),
        documentationNotes = "TP-Link stock firmware encrypts local web payloads with model-specific keys; use TP-Link Tether or flash OpenWrt for LuCI RPC."
    )
}

class DecoAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "deco",
        displayName = "TP-Link Deco Mesh",
        supportedManufacturers = listOf("TP-Link Deco", "Deco"),
        supportedModelIdentifiers = listOf("Deco X20", "Deco X50", "Deco X60", "Deco XE75", "Deco BE65", "Deco M4/M5"),
        supportedFirmwareRanges = "Deco OS 1.x+",
        authRequirement = AuthRequirement.CLOUD_OR_PROPRIETARY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Mesh node editing", "Wi-Fi password write", "Client blocking"),
        protocolRequirements = listOf("TP-Link Cloud / Deco Mobile App protocol"),
        documentationNotes = "TP-Link Deco exposes read-only gateway/UPnP discovery locally; full mesh node management requires the official TP-Link Deco app."
    )
}

class TendaAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "tenda",
        displayName = "Tenda / Nova Mesh",
        supportedManufacturers = listOf("Tenda"),
        supportedModelIdentifiers = listOf("Nova MW3/MW6/MW12", "RX3/RX9", "AC10/AC23"),
        supportedFirmwareRanges = "Tenda V15.x / V16.x",
        authRequirement = AuthRequirement.PASSWORD_ONLY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Unverified goform CGI writes", "Nova Mesh node topology"),
        protocolRequirements = listOf("Tenda local web UI / Tenda WiFi App"),
        documentationNotes = "Tenda routers use varying goform CGI endpoints across hardware revisions without a unified documented HTTPS schema."
    )
}

class DLinkAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "dlink",
        displayName = "D-Link HNAP / Eagle Pro",
        supportedManufacturers = listOf("D-Link"),
        supportedModelIdentifiers = listOf("DIR-X1860", "DIR-882", "COVR-X1870", "R15/M15"),
        supportedFirmwareRanges = "HNAP 1.x / D-Link Eagle Pro",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("HMAC-MD5 HNAP write actions without model challenge verification"),
        protocolRequirements = listOf("HNAP SOAP/XML over local gateway"),
        documentationNotes = "D-Link HNAP endpoints vary between legacy DIR and Eagle Pro AI models; read-only discovery is supported."
    )
}

class AsusAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "asus",
        displayName = "ASUSWRT / AiMesh",
        supportedManufacturers = listOf("ASUS", "ASUSTeK"),
        supportedModelIdentifiers = listOf("RT-AX55/AX58U/AX86U/AX88U", "GT-AX11000", "ZenWiFi XT8/ET8"),
        supportedFirmwareRanges = "ASUSWRT 386.x / 388.x / 3.0.0.6",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("AiMesh topology write", "NVRAM applyapp.cgi without local HTTPS session cookie"),
        protocolRequirements = listOf("ASUSWRT HTTPS web portal (port 8443)", "ASUS Router App"),
        documentationNotes = "ASUSWRT local JSON/NVRAM endpoints require stateful login cookies and firmware-specific CSRF rules; read-only detection supported."
    )
}

class NetgearAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "netgear",
        displayName = "NETGEAR Nighthawk / Orbi",
        supportedManufacturers = listOf("NETGEAR", "Orbi"),
        supportedModelIdentifiers = listOf("RAX40/RAX50/RAX80", "Orbi RBK50/RBK752/RBK852", "R7000"),
        supportedFirmwareRanges = "NETGEAR SOAP/Gen2 Firmware",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Orbi satellite telemetry", "NETGEAR SOAP/5000 writes"),
        protocolRequirements = listOf("NETGEAR HTTPS/SOAP interface"),
        documentationNotes = "NETGEAR Nighthawk & Orbi restrict SOAP management APIs on modern firmware to signed Nighthawk/Orbi app sessions."
    )
}

class LinksysAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "linksys",
        displayName = "Linksys JNAP / Velop",
        supportedManufacturers = listOf("Linksys"),
        supportedModelIdentifiers = listOf("Velop MX4200/WHW03", "MR7350/MR9600", "EA7500/EA8300"),
        supportedFirmwareRanges = "Linksys Smart Wi-Fi JNAP 2.x",
        authRequirement = AuthRequirement.PASSWORD_ONLY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Velop node backhaul mutation", "JNAP CoreTransaction without verified X-JNAP-Authorization"),
        protocolRequirements = listOf("Linksys JNAP HTTP/HTTPS endpoint"),
        documentationNotes = "Linksys Smart Wi-Fi / Velop uses JNAP JSON-RPC; read-only gateway & UPnP discovery enabled."
    )
}

class HuaweiAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "huawei",
        displayName = "Huawei HiLink / HarmonyOS Mesh",
        supportedManufacturers = listOf("Huawei"),
        supportedModelIdentifiers = listOf("WiFi AX3 / AX3 Pro", "HG8145V5", "EchoLife", "Q2 Pro"),
        supportedFirmwareRanges = "Huawei HiLink / HarmonyOS Mesh+",
        authRequirement = AuthRequirement.CLOUD_OR_PROPRIETARY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("SCRAM-SHA256 HiLink session writes", "GPON ONT optical settings"),
        protocolRequirements = listOf("Huawei AI Life App / HTTPS local portal"),
        documentationNotes = "Huawei HiLink routers require SCRAM-SHA256 challenge authentication; ISP ONTs lock advanced parameters."
    )
}

class XiaomiAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "xiaomi",
        displayName = "Xiaomi MiWiFi / Redmi",
        supportedManufacturers = listOf("Xiaomi", "Redmi"),
        supportedModelIdentifiers = listOf("AX3000", "AX3600", "AX6000", "BE3600", "Mi Router 4A"),
        supportedFirmwareRanges = "MiWiFi 3.x / 4.x",
        authRequirement = AuthRequirement.PASSWORD_ONLY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("stok SHA256-nonce signed LuCI fork writes"),
        protocolRequirements = listOf("Mi Home / Mi Wi-Fi App or local web portal"),
        documentationNotes = "Xiaomi routers use custom SHA256-nonce token signing on /cgi-bin/luci/; read-only identification supported."
    )
}

class MercusysAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "mercusys",
        displayName = "Mercusys / Halo Mesh",
        supportedManufacturers = listOf("Mercusys"),
        supportedModelIdentifiers = listOf("Halo H50G/H80X", "MR50G/MR80X", "MW305R"),
        supportedFirmwareRanges = "Mercusys Stock Firmware",
        authRequirement = AuthRequirement.CLOUD_OR_PROPRIETARY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Halo mesh management", "Encrypted web token mutations"),
        protocolRequirements = listOf("MERCUSYS App"),
        documentationNotes = "Mercusys Halo & MR series use proprietary encrypted local sessions."
    )
}

class AppleAirPortAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "apple_airport",
        displayName = "Apple AirPort",
        supportedManufacturers = listOf("Apple", "Apple AirPort"),
        supportedModelIdentifiers = listOf("AirPort Extreme A1521", "AirPort Time Capsule", "AirPort Express A1392"),
        supportedFirmwareRanges = "AirPort Firmware 7.6.x – 7.9.1 (Discontinued)",
        authRequirement = AuthRequirement.CLOUD_OR_PROPRIETARY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Proprietary ACP binary management protocol", "Time Capsule disk config"),
        protocolRequirements = listOf("Apple AirPort Utility (proprietary ACP binary protocol)"),
        documentationNotes = "Apple AirPort uses the proprietary binary ACP protocol with no HTTP/REST API."
    )
}

class ZyxelAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "zyxel",
        displayName = "Zyxel Armor / Nebula / VMG",
        supportedManufacturers = listOf("Zyxel"),
        supportedModelIdentifiers = listOf("AX7501", "VMG3925", "Armor G5", "Multy X"),
        supportedFirmwareRanges = "Zyxel V5.x+",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("ISP-customized TR-069 settings", "Nebula cloud overrides"),
        protocolRequirements = listOf("Zyxel HTTPS local management / Nebula"),
        documentationNotes = "Zyxel ISP gateways and Armor series differ across TR-069 and Nebula firmware."
    )
}

class ZTEAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "zte",
        displayName = "ZTE ZXHN ONT / Router",
        supportedManufacturers = listOf("ZTE"),
        supportedModelIdentifiers = listOf("ZXHN F670L", "ZXHN H298A", "ZXHN H3600"),
        supportedFirmwareRanges = "ISP-provisioned ZXHN firmware",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Carrier-locked TR-069 WAN/GPON parameters"),
        protocolRequirements = listOf("ISP-assigned local admin portal"),
        documentationNotes = "ZTE ONTs are typically carrier-provisioned with varying XML/JSON session schemas."
    )
}

class NokiaAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "nokia",
        displayName = "Nokia WiFi Beacon / FastMile",
        supportedManufacturers = listOf("Nokia"),
        supportedModelIdentifiers = listOf("Beacon 1/2/3/6", "FastMile 5G Gateway", "G-2425G-A"),
        supportedFirmwareRanges = "Nokia WiFi Mesh / FastMile OS",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Carrier 5G/GPON radio settings", "Beacon mesh provisioning"),
        protocolRequirements = listOf("Nokia WiFi Mobile App / HTTPS web UI"),
        documentationNotes = "Nokia Beacon & FastMile units expose read-only discovery; ISP-managed units restrict write APIs."
    )
}

class FiberHomeAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "fiberhome",
        displayName = "FiberHome GPON ONT",
        supportedManufacturers = listOf("FiberHome"),
        supportedModelIdentifiers = listOf("AN5506", "HG6145F", "SR1041Y"),
        supportedFirmwareRanges = "ISP GPON Firmware",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("ISP superadmin GPON/VLAN changes"),
        protocolRequirements = listOf("Carrier local portal"),
        documentationNotes = "FiberHome ONTs are carrier-managed optical gateways with no open public REST configuration API."
    )
}

class TOTOLINKAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "totolink",
        displayName = "TOTOLINK",
        supportedManufacturers = listOf("TOTOLINK"),
        supportedModelIdentifiers = listOf("X5000R", "X6000R", "A3002RU", "T10 Mesh"),
        supportedFirmwareRanges = "TOTOLINK V9.x+",
        authRequirement = AuthRequirement.PASSWORD_ONLY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("cstecgi.cgi writes without model-verified auth hash"),
        protocolRequirements = listOf("TOTOLINK local web console"),
        documentationNotes = "TOTOLINK uses hardware-revision-specific cstecgi.cgi payloads; read-only identification supported."
    )
}

class RuijieAdapter : ReadOnlyOrProprietaryVendorAdapter() {
    override val descriptor = AdapterDescriptor(
        adapterId = "ruijie",
        displayName = "Ruijie / Reyee",
        supportedManufacturers = listOf("Ruijie", "Reyee"),
        supportedModelIdentifiers = listOf("RG-EW1200G", "RG-EW3200GX", "RG-EG series"),
        supportedFirmwareRanges = "ReyeeOS 1.x+",
        authRequirement = AuthRequirement.CLOUD_OR_PROPRIETARY,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf("Ruijie Cloud / Reyee eWeb encrypted RPC"),
        protocolRequirements = listOf("Reyee Router App / eWeb"),
        documentationNotes = "Ruijie Reyee uses eWeb encrypted sessions and Ruijie Cloud synchronization."
    )
}

class GenericRouterAdapter : RouterAdapter {
    override val descriptor = AdapterDescriptor(
        adapterId = "generic",
        displayName = "Generic Read-Only Gateway Adapter",
        supportedManufacturers = listOf("Generic / Unidentified"),
        supportedModelIdentifiers = listOf("Any RFC1918 IPv4 Gateway"),
        supportedFirmwareRanges = "Standard UPnP / HTTP / HTTPS banner discovery",
        authRequirement = AuthRequirement.NONE,
        supportedReadOperations = setOf(RouterCapability.READ_SYSTEM_INFO),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf(
            "Wi-Fi SSID / password modification",
            "Advanced DHCP / DNS / Firewall changes",
            "Device blocking / unblocking",
            "Mesh topology inspection",
            "Router reboot"
        ),
        protocolRequirements = listOf("Standard local IPv4 gateway / UPnP / HTTPS"),
        documentationNotes = "Strict read-only fallback adapter. Never pretends to support router write operations on unidentified hardware."
    )

    override suspend fun authenticate(credentials: RouterCredentials): RouterOperationOutcome<String> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Generic adapter does not implement brand-specific authentication. Select or confirm a supported router model.",
            adapterId = descriptor.adapterId
        )

    override suspend fun readWifiSettings(router: DetectedRouter, credentials: RouterCredentials?): RouterOperationOutcome<WifiSettingsState> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Wi-Fi management requires a confirmed vendor adapter (e.g. OpenWrt, GL.iNet, MikroTik).",
            adapterId = descriptor.adapterId
        )

    override suspend fun updateWifiSettings(router: DetectedRouter, credentials: RouterCredentials?, request: WifiUpdateRequest): RouterOperationOutcome<WifiSettingsState> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Generic adapter is strictly read-only and cannot modify Wi-Fi settings.",
            adapterId = descriptor.adapterId
        )

    override suspend fun readAdvancedSettings(router: DetectedRouter, credentials: RouterCredentials?): RouterOperationOutcome<AdvancedRouterConfig> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Advanced router configuration is unavailable for unidentified gateways.",
            adapterId = descriptor.adapterId
        )

    override suspend fun updateAdvancedSettings(router: DetectedRouter, credentials: RouterCredentials?, request: AdvancedUpdateRequest): RouterOperationOutcome<AdvancedRouterConfig> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Generic adapter is strictly read-only and cannot modify advanced settings.",
            adapterId = descriptor.adapterId
        )

    override suspend fun readConnectedDevices(router: DetectedRouter, credentials: RouterCredentials?): RouterOperationOutcome<List<RouterDevice>> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Router-reported client list requires a supported brand adapter.",
            adapterId = descriptor.adapterId
        )

    override suspend fun setDeviceBlocked(router: DetectedRouter, credentials: RouterCredentials?, macAddress: String, blocked: Boolean): RouterOperationOutcome<Unit> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Device blocking is unsupported on generic gateways.",
            adapterId = descriptor.adapterId
        )

    override suspend fun readMeshTopology(router: DetectedRouter, credentials: RouterCredentials?): RouterOperationOutcome<MeshTopology> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Mesh management requires a supported mesh adapter.",
            adapterId = descriptor.adapterId
        )

    override suspend fun rebootRouter(router: DetectedRouter, credentials: RouterCredentials?): RouterOperationOutcome<Unit> =
        RouterOperationOutcome(
            status = OperationStatus.UNSUPPORTED_MODEL,
            message = "Router reboot is unsupported on generic gateways.",
            adapterId = descriptor.adapterId
        )
}
