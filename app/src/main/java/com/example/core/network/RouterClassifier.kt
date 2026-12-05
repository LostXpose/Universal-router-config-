package com.example.core.network

import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.DiscoveryMethod
import com.example.core.domain.model.IdentificationConfidence
import com.example.core.domain.model.IdentificationEvidence

data class RouterFingerprintSignals(
    val gatewayIp: String?,
    val gatewayMac: String?,
    val serverBanner: String? = null,
    val wwwAuthenticateHeader: String? = null,
    val htmlTitle: String? = null,
    val upnpFriendlyName: String? = null,
    val upnpManufacturer: String? = null,
    val upnpModelName: String? = null,
    val upnpModelNumber: String? = null,
    val upnpModelDescription: String? = null,
    val mdnsServiceNames: List<String> = emptyList(),
    val supportsHttps: Boolean = false,
    val preferredManagementUrl: String? = null
)

/**
 * Pure confidence-based router identification engine.
 * Enforces strict separation:
 * - CONFIRMED: Documented model-specific signature from UPnP model/manufacturer or explicit server/API banner.
 * - PROBABLE: Consistent brand signals (e.g. OUI + realm/banner) without verified model identifier.
 * - UNKNOWN: Insufficient evidence. Never fabricates brand or model.
 */
object RouterClassifier {

    private data class BrandSignature(
        val brand: String,
        val adapterId: String,
        val keywords: List<String>
    )

    private val signatures = listOf(
        BrandSignature("TP-Link Deco", "deco", listOf("deco", "tp-link deco")),
        BrandSignature("TP-Link", "tplink", listOf("tp-link", "tplink", "archer", "omada")),
        BrandSignature("ASUS", "asus", listOf("asus", "asuswrt", "rt-ax", "rt-ac", "zenwifi", "aimesh")),
        BrandSignature("NETGEAR", "netgear", listOf("netgear", "orbi", "nighthawk", "rax", "rbr")),
        BrandSignature("Linksys", "linksys", listOf("linksys", "velop", "smart wi-fi")),
        BrandSignature("Tenda", "tenda", listOf("tenda", "nova", "mw6", "ac1200")),
        BrandSignature("D-Link", "dlink", listOf("d-link", "dlink", "dir-", "covr")),
        BrandSignature("Huawei", "huawei", listOf("huawei", "hilink", "ax3", "hg8")),
        BrandSignature("Xiaomi", "xiaomi", listOf("xiaomi", "miwifi", "mi router", "redmi router")),
        BrandSignature("Mercusys", "mercusys", listOf("mercusys", "halo")),
        BrandSignature("MikroTik", "mikrotik", listOf("mikrotik", "routeros", "rb", "hap")),
        BrandSignature("Ubiquiti UniFi", "unifi", listOf("ubiquiti", "unifi", "ubnt", "udm")),
        BrandSignature("Apple AirPort", "apple_airport", listOf("airport", "apple")),
        BrandSignature("Zyxel", "zyxel", listOf("zyxel", "zywall", "armor")),
        BrandSignature("ZTE", "zte", listOf("zte", "zxhn")),
        BrandSignature("Nokia", "nokia", listOf("nokia", "beacon", "fastmile")),
        BrandSignature("FiberHome", "fiberhome", listOf("fiberhome", "an5506", "hg6")),
        BrandSignature("TOTOLINK", "totolink", listOf("totolink", "totolink_")),
        BrandSignature("Ruijie", "ruijie", listOf("ruijie", "reyee")),
        BrandSignature("GL.iNet", "glinet", listOf("gl.inet", "gl-mt", "gl-axt", "gl-ax")),
        BrandSignature("OpenWrt", "openwrt", listOf("openwrt", "luci", "uhttpd"))
    )

    fun classify(signals: RouterFingerprintSignals): DetectedRouter {
        val evidence = mutableListOf<IdentificationEvidence>()
        val ouiVendor = OuiDatabase.lookupVendor(signals.gatewayMac)
        if (ouiVendor != null && !ouiVendor.startsWith("Locally Administered")) {
            evidence += IdentificationEvidence(
                method = DiscoveryMethod.OUI_LOOKUP,
                detail = "Gateway MAC OUI matches $ouiVendor",
                weight = 2
            )
        }
        if (!signals.serverBanner.isNullOrBlank()) {
            evidence += IdentificationEvidence(
                method = DiscoveryMethod.HTTP_HEADER,
                detail = "Server header: ${signals.serverBanner}",
                weight = 2
            )
        }
        if (!signals.wwwAuthenticateHeader.isNullOrBlank()) {
            evidence += IdentificationEvidence(
                method = DiscoveryMethod.HTTP_HEADER,
                detail = "Auth realm: ${signals.wwwAuthenticateHeader}",
                weight = 2
            )
        }
        if (!signals.upnpManufacturer.isNullOrBlank() || !signals.upnpModelName.isNullOrBlank()) {
            val detail = listOfNotNull(signals.upnpManufacturer, signals.upnpModelName, signals.upnpModelNumber)
                .joinToString(" ")
            evidence += IdentificationEvidence(
                method = DiscoveryMethod.UPNP,
                detail = "UPnP XML reported: $detail",
                weight = 4
            )
        }
        if (signals.mdnsServiceNames.isNotEmpty()) {
            evidence += IdentificationEvidence(
                method = DiscoveryMethod.MDNS,
                detail = "mDNS services: ${signals.mdnsServiceNames.take(3).joinToString(", ")}",
                weight = 1
            )
        }

        val corpus = listOfNotNull(
            signals.upnpManufacturer,
            signals.upnpModelName,
            signals.upnpModelNumber,
            signals.upnpFriendlyName,
            signals.upnpModelDescription,
            signals.serverBanner,
            signals.wwwAuthenticateHeader,
            signals.htmlTitle,
            ouiVendor,
            signals.mdnsServiceNames.joinToString(" ")
        ).joinToString(" ").lowercase()

        val matchedSig = signatures.firstOrNull { sig ->
            sig.keywords.any { keyword -> corpus.contains(keyword) }
        }

        val confirmedModel: String? = when {
            !signals.upnpModelName.isNullOrBlank() && !signals.upnpManufacturer.isNullOrBlank() ->
                listOfNotNull(signals.upnpModelName, signals.upnpModelNumber).distinct().joinToString(" ").trim()
            !signals.upnpModelName.isNullOrBlank() && matchedSig != null ->
                signals.upnpModelName.trim()
            else -> null
        }

        val totalWeight = evidence.sumOf { it.weight }
        val confidence = when {
            confirmedModel != null && matchedSig != null -> IdentificationConfidence.CONFIRMED
            matchedSig != null && (totalWeight >= 2 || evidence.size >= 2) -> IdentificationConfidence.PROBABLE
            matchedSig != null -> IdentificationConfidence.PROBABLE
            else -> IdentificationConfidence.UNKNOWN
        }

        val resolvedBrand = matchedSig?.brand ?: ouiVendor?.takeUnless { it.startsWith("Locally Administered") }
        val resolvedAdapterId = matchedSig?.adapterId ?: "generic"
        val gw = signals.gatewayIp
        val mgmtUrl = signals.preferredManagementUrl ?: gw?.let { if (signals.supportsHttps) "https://$it" else "http://$it" }

        return DetectedRouter(
            id = "${gw ?: "unknown"}_${resolvedAdapterId}",
            brand = resolvedBrand,
            model = if (confidence == IdentificationConfidence.CONFIRMED) confirmedModel else null,
            gatewayIp = gw,
            macAddress = signals.gatewayMac,
            manufacturerFromOui = ouiVendor,
            confidence = confidence,
            evidence = evidence,
            adapterId = resolvedAdapterId,
            managementUrl = mgmtUrl,
            supportsHttps = signals.supportsHttps,
            serverBanner = signals.serverBanner,
            upnpFriendlyName = signals.upnpFriendlyName,
            upnpModelDescription = signals.upnpModelDescription
        )
    }
}
