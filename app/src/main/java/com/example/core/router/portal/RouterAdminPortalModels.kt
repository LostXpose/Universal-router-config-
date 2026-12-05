package com.example.core.router.portal

import java.net.URI

data class RouterPortalPreset(
    val brand: String,
    val adapterId: String,
    val defaultUrls: List<String>,
    val defaultUsername: String,
    val defaultPasswordHint: String,
    val notes: String
)

sealed interface PortalUrlValidationResult {
    data class ValidLocalRouterUrl(
        val normalizedUrl: String,
        val host: String,
        val isHttps: Boolean
    ) : PortalUrlValidationResult

    data class InvalidInput(val reason: String) : PortalUrlValidationResult
    data class BlockedExternalHost(val host: String, val attemptedUrl: String) : PortalUrlValidationResult
}

object AdminPanelUrlValidator {

    private val knownRouterDomains = setOf(
        "tplinkwifi.net",
        "tplinklogin.net",
        "tplinkrepeater.net",
        "tplinkextender.net",
        "tplinkdeco.net",
        "tendawifi.com",
        "router.asus.com",
        "asusrouter.com",
        "routerlogin.net",
        "routerlogin.com",
        "orbilogin.com",
        "orbilogin.net",
        "miwifi.com",
        "fritz.box",
        "mwlogin.net",
        "linksyssmartwifi.com",
        "myrouter.local",
        "dlinkrouter.local",
        "totolink.net",
        "cudy.net",
        "wavlink.com",
        "wifi.wavlink.com",
        "setup.ampedwireless.com",
        "ap.setup",
        "unifi.local",
        "openwrt.lan",
        "glinet.lan"
    )

    fun normalizeUserInput(rawInput: String, preferHttps: Boolean = false): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            val scheme = if (preferHttps) "https://" else "http://"
            "$scheme$trimmed"
        }
    }

    fun validate(rawInput: String, preferHttps: Boolean = false): PortalUrlValidationResult {
        val normalized = normalizeUserInput(rawInput, preferHttps)
        if (normalized.isBlank()) {
            return PortalUrlValidationResult.InvalidInput("Enter a local router IP address or portal hostname (e.g. 192.168.1.1).")
        }
        val uri = runCatching { URI(normalized) }.getOrNull()
            ?: return PortalUrlValidationResult.InvalidInput("Malformed router address.")
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return PortalUrlValidationResult.InvalidInput("Only HTTP and HTTPS protocols are supported.")
        }
        val rawHost = uri.host?.lowercase()?.trimEnd('.')
            ?: return PortalUrlValidationResult.InvalidInput("Missing router IP or hostname in address.")
        val host = rawHost.removePrefix("[").removeSuffix("]")
        return if (isLocalRouterHost(host)) {
            PortalUrlValidationResult.ValidLocalRouterUrl(
                normalizedUrl = uri.toString(),
                host = host,
                isHttps = scheme == "https"
            )
        } else {
            PortalUrlValidationResult.BlockedExternalHost(
                host = host,
                attemptedUrl = uri.toString()
            )
        }
    }

    fun isLocalRouterHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().removePrefix("[").removeSuffix("]").trimEnd('.')
        if (host.isBlank()) return false
        if (host == "localhost") return true
        if (host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home") || host.endsWith(".arpa")) {
            return true
        }
        if (host in knownRouterDomains) return true

        // Check IPv4 private / link-local / loopback / CGNAT ranges
        val ipv4Parts = host.split(".")
        if (ipv4Parts.size == 4 && ipv4Parts.all { part ->
                val num = part.toIntOrNull()
                num != null && num in 0..255
            }
        ) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return when {
                a == 10 -> true // 10.0.0.0/8
                a == 192 && b == 168 -> true // 192.168.0.0/16
                a == 172 && b in 16..31 -> true // 172.16.0.0/12
                a == 169 && b == 254 -> true // 169.254.0.0/16 link-local
                a == 127 -> true // 127.0.0.0/8 loopback
                a == 100 && b in 64..127 -> true // 100.64.0.0/10 carrier/ONT bridge
                else -> false
            }
        }

        // Check IPv6 link-local (fe80::) or ULA (fc00:: / fd00::)
        if (host.contains(":")) {
            if (host == "::1" || host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")) {
                return true
            }
        }
        return false
    }
}

object RouterPortalDirectory {

    val allPresets: List<RouterPortalPreset> = listOf(
        RouterPortalPreset(
            brand = "TP-Link Archer / Tether",
            adapterId = "tplink",
            defaultUrls = listOf("http://tplinkwifi.net", "http://192.168.0.1", "http://192.168.1.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "admin (or password created on first setup)",
            notes = "Archer/TL-WR routers open full Wireless, DHCP, MAC Filter & Reboot controls via local web UI."
        ),
        RouterPortalPreset(
            brand = "TP-Link Deco Mesh",
            adapterId = "deco",
            defaultUrls = listOf("http://tplinkdeco.net", "http://192.168.68.1", "http://192.168.0.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "TP-Link ID password (web status & LAN tools)",
            notes = "Some Deco models expose web status/reboot on 192.168.68.1; full mesh pairing is via Deco App."
        ),
        RouterPortalPreset(
            brand = "Tenda / Nova Mesh",
            adapterId = "tenda",
            defaultUrls = listOf("http://tendawifi.com", "http://192.168.0.1", "http://192.168.1.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "Password set at initial setup (or label on bottom)",
            notes = "Supports full SSID, Wi-Fi password, bandwidth control, and repeater/bridge setup via local web UI."
        ),
        RouterPortalPreset(
            brand = "ASUS / AiMesh",
            adapterId = "asus",
            defaultUrls = listOf("http://router.asus.com", "https://router.asus.com:8443", "http://192.168.50.1", "http://192.168.1.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "admin (or user-defined password on setup)",
            notes = "ASUSWRT exposes full AiMesh, Guest Network, QoS, and DDNS inside the web admin portal."
        ),
        RouterPortalPreset(
            brand = "NETGEAR / Nighthawk / Orbi",
            adapterId = "netgear",
            defaultUrls = listOf("http://routerlogin.net", "http://192.168.1.1", "http://orbilogin.com"),
            defaultUsername = "admin",
            defaultPasswordHint = "password (legacy) or label/setup password",
            notes = "Uses HTTP Basic/Web form authentication on routerlogin.net or gateway IP."
        ),
        RouterPortalPreset(
            brand = "D-Link / Eagle Pro",
            adapterId = "dlink",
            defaultUrls = listOf("http://192.168.0.1", "http://dlinkrouter.local", "http://192.168.1.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "Blank or printed Admin Password on router label",
            notes = "Check underside label for device-specific PIN/password on newer DIR/Eagle Pro models."
        ),
        RouterPortalPreset(
            brand = "Linksys / Velop",
            adapterId = "linksys",
            defaultUrls = listOf("http://192.168.1.1", "http://myrouter.local", "http://linksyssmartwifi.com"),
            defaultUsername = "admin",
            defaultPasswordHint = "admin or recovery key printed on base label",
            notes = "For Velop local access, tap 'CA' / 'Local Access' link if redirected to cloud prompt."
        ),
        RouterPortalPreset(
            brand = "Huawei HiLink / ONT",
            adapterId = "huawei",
            defaultUrls = listOf("http://192.168.3.1", "http://192.168.8.1", "http://192.168.100.1"),
            defaultUsername = "admin / Epuser",
            defaultPasswordHint = "Printed on bottom sticker or user-configured Wi-Fi password",
            notes = "AX3/HiLink routers commonly use 192.168.3.1; LTE CPEs use 192.168.8.1; fiber ONTs use 192.168.100.1."
        ),
        RouterPortalPreset(
            brand = "Xiaomi / Redmi MiWiFi",
            adapterId = "xiaomi",
            defaultUrls = listOf("http://miwifi.com", "http://192.168.31.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "Same as Wi-Fi password or custom admin password",
            notes = "Default subnet on Xiaomi/Redmi routers is 192.168.31.1 or miwifi.com."
        ),
        RouterPortalPreset(
            brand = "Mercusys / Halo",
            adapterId = "mercusys",
            defaultUrls = listOf("http://mwlogin.net", "http://192.168.1.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "Created during first-time quick setup",
            notes = "MW/MR series use mwlogin.net or 192.168.1.1 for full local management."
        ),
        RouterPortalPreset(
            brand = "MikroTik RouterOS",
            adapterId = "mikrotik",
            defaultUrls = listOf("http://192.168.88.1", "https://192.168.88.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "Blank (older) or sticker password (newer RouterBOARDs)",
            notes = "Opens MikroTik WebFig for bridge, firewall, queues, wireless, and DHCP configuration."
        ),
        RouterPortalPreset(
            brand = "Ubiquiti UniFi",
            adapterId = "unifi",
            defaultUrls = listOf("https://192.168.1.1", "https://192.168.1.1:8443"),
            defaultUsername = "admin / ui-account",
            defaultPasswordHint = "Local UniFi OS console admin credentials",
            notes = "UniFi OS consoles serve HTTPS on port 443 with a local self-signed certificate."
        ),
        RouterPortalPreset(
            brand = "OpenWrt / LuCI",
            adapterId = "openwrt",
            defaultUrls = listOf("http://192.168.1.1", "https://192.168.1.1", "http://openwrt.lan"),
            defaultUsername = "root",
            defaultPasswordHint = "Blank until first password is set",
            notes = "Full LuCI web interface for radios, firewall, SQM, VPN, and opkg packages."
        ),
        RouterPortalPreset(
            brand = "GL.iNet",
            adapterId = "glinet",
            defaultUrls = listOf("http://192.168.8.1", "https://192.168.8.1"),
            defaultUsername = "root",
            defaultPasswordHint = "Set during initial wizard",
            notes = "Opens GL.iNet Admin Panel 4.x with WireGuard/OpenVPN, repeater, and Wi-Fi controls."
        ),
        RouterPortalPreset(
            brand = "ZTE ZXHN ONT / Router",
            adapterId = "zte",
            defaultUrls = listOf("http://192.168.1.1", "http://192.168.0.1", "http://192.168.100.1"),
            defaultUsername = "admin / user",
            defaultPasswordHint = "admin, user, or ISP sticker password on ONT",
            notes = "Fiber GPON ONTs often use 192.168.1.1 or 192.168.100.1; check ISP label."
        ),
        RouterPortalPreset(
            brand = "Nokia Beacon / ONT",
            adapterId = "nokia",
            defaultUrls = listOf("http://192.168.1.254", "http://192.168.1.1", "https://192.168.18.1"),
            defaultUsername = "AdminGPON / admin",
            defaultPasswordHint = "Printed on bottom sticker (varies by ISP)",
            notes = "Nokia ONTs and Beacon gateways expose local web UI on the gateway IP."
        ),
        RouterPortalPreset(
            brand = "FiberHome GPON ONT",
            adapterId = "fiberhome",
            defaultUrls = listOf("http://192.168.1.1", "http://192.168.1.1:8080"),
            defaultUsername = "admin / user",
            defaultPasswordHint = "Printed on bottom label or ISP-assigned",
            notes = "Some FiberHome ONTs expose web admin on port 80 or 8080."
        ),
        RouterPortalPreset(
            brand = "TOTOLINK",
            adapterId = "totolink",
            defaultUrls = listOf("http://192.168.0.1", "http://192.168.1.1", "http://totolink.net"),
            defaultUsername = "admin",
            defaultPasswordHint = "admin (all lowercase)",
            notes = "Full cstecgi web panel for SSID, password, MAC filter, and repeater mode."
        ),
        RouterPortalPreset(
            brand = "Ruijie / Reyee",
            adapterId = "ruijie",
            defaultUrls = listOf("http://192.168.110.1", "http://192.168.1.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "Created on first setup",
            notes = "Reyee eWeb local portal defaults to 192.168.110.1."
        ),
        RouterPortalPreset(
            brand = "Zyxel",
            adapterId = "zyxel",
            defaultUrls = listOf("http://192.168.1.1", "https://192.168.1.1"),
            defaultUsername = "admin",
            defaultPasswordHint = "1234 or unique label password",
            notes = "Check Zyxel label for unique Admin Password on VMG/Armor models."
        ),
        RouterPortalPreset(
            brand = "FRITZ!Box / AVM",
            adapterId = "generic",
            defaultUrls = listOf("http://fritz.box", "http://192.168.178.1", "https://192.168.178.1"),
            defaultUsername = "fritz-user (optional)",
            defaultPasswordHint = "FRITZ!Box password on bottom sticker",
            notes = "FRITZ!OS web interface defaults to fritz.box or 192.168.178.1."
        )
    )

    fun presetsFor(adapterId: String?, gatewayIp: String?): List<RouterPortalPreset> {
        val sorted = if (!adapterId.isNullOrBlank()) {
            allPresets.sortedByDescending { it.adapterId == adapterId }
        } else {
            allPresets
        }
        if (gatewayIp.isNullOrBlank()) return sorted
        val detectedEntry = RouterPortalPreset(
            brand = "Detected Active Gateway ($gatewayIp)",
            adapterId = adapterId ?: "generic",
            defaultUrls = listOf("http://$gatewayIp", "https://$gatewayIp", "http://$gatewayIp:8080", "https://$gatewayIp:8443"),
            defaultUsername = "admin",
            defaultPasswordHint = "Your router admin password (or Vault)",
            notes = "Directly targets the live DHCP gateway detected on your current connection."
        )
        return listOf(detectedEntry) + sorted
    }
}
