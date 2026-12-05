package com.example.core.network

/**
 * Curated IEEE OUI (Organizationally Unique Identifier) lookup table for router
 * manufacturers and common local network client vendors.
 */
object OuiDatabase {

    private val ouiMap: Map<String, String> = mapOf(
        // TP-Link & Deco & Mercusys
        "14:CC:20" to "TP-Link",
        "50:C7:BF" to "TP-Link",
        "98:DA:C4" to "TP-Link",
        "B0:BE:76" to "TP-Link",
        "C0:06:C3" to "TP-Link",
        "D8:07:B6" to "TP-Link",
        "E8:94:F6" to "TP-Link",
        "F4:F2:6D" to "TP-Link",
        "3C:84:6A" to "TP-Link Deco",
        "B0:95:75" to "TP-Link Deco",
        "1C:61:B4" to "TP-Link",
        "78:8C:B5" to "Mercusys",
        "AC:15:A2" to "Mercusys",

        // ASUS
        "04:92:26" to "ASUS",
        "08:60:6E" to "ASUS",
        "1C:87:2C" to "ASUS",
        "2C:FD:A1" to "ASUS",
        "38:D5:47" to "ASUS",
        "50:46:5D" to "ASUS",
        "74:D0:2B" to "ASUS",
        "AC:9E:17" to "ASUS",
        "B0:6E:BF" to "ASUS",
        "F0:2F:74" to "ASUS",

        // NETGEAR
        "00:14:6C" to "NETGEAR",
        "20:4E:7F" to "NETGEAR",
        "28:C6:8E" to "NETGEAR",
        "44:94:FC" to "NETGEAR",
        "6C:B0:CE" to "NETGEAR",
        "9C:3D:CF" to "NETGEAR",
        "A4:2B:8C" to "NETGEAR",
        "B0:7F:B9" to "NETGEAR",
        "C4:04:15" to "NETGEAR",
        "E4:F4:C6" to "NETGEAR",

        // Linksys
        "00:14:BF" to "Linksys",
        "14:91:82" to "Linksys",
        "20:AA:4B" to "Linksys",
        "58:EF:68" to "Linksys",
        "60:38:E0" to "Linksys",
        "C0:56:27" to "Linksys",
        "EC:1A:59" to "Linksys",

        // Tenda
        "C8:3A:35" to "Tenda",
        "D8:32:14" to "Tenda",
        "50:0F:F5" to "Tenda",
        "04:95:E6" to "Tenda",
        "CC:2D:21" to "Tenda",

        // D-Link
        "00:1B:11" to "D-Link",
        "1C:7E:E5" to "D-Link",
        "28:10:7B" to "D-Link",
        "3C:1E:04" to "D-Link",
        "84:C9:B2" to "D-Link",
        "B8:A3:86" to "D-Link",
        "C8:BE:19" to "D-Link",

        // Huawei
        "00:E0:FC" to "Huawei",
        "24:69:A5" to "Huawei",
        "48:46:FB" to "Huawei",
        "70:72:3C" to "Huawei",
        "88:E3:AB" to "Huawei",
        "CC:A2:23" to "Huawei",
        "E4:68:A3" to "Huawei",

        // Xiaomi
        "0C:1D:AF" to "Xiaomi",
        "28:6C:07" to "Xiaomi",
        "34:CE:00" to "Xiaomi",
        "50:8E:49" to "Xiaomi",
        "64:09:80" to "Xiaomi",
        "78:11:DC" to "Xiaomi",
        "F0:B4:29" to "Xiaomi",

        // MikroTik
        "00:0C:42" to "MikroTik",
        "2C:C8:1B" to "MikroTik",
        "48:A9:8A" to "MikroTik",
        "4C:5E:0C" to "MikroTik",
        "64:D1:54" to "MikroTik",
        "74:4D:28" to "MikroTik",
        "B8:69:F4" to "MikroTik",
        "D4:01:C3" to "MikroTik",
        "DC:2C:6E" to "MikroTik",

        // Ubiquiti / UniFi
        "00:27:22" to "Ubiquiti UniFi",
        "04:18:D6" to "Ubiquiti UniFi",
        "18:E8:29" to "Ubiquiti UniFi",
        "24:5A:4C" to "Ubiquiti UniFi",
        "44:D9:E7" to "Ubiquiti UniFi",
        "68:D7:9A" to "Ubiquiti UniFi",
        "74:83:C2" to "Ubiquiti UniFi",
        "80:2A:A8" to "Ubiquiti UniFi",
        "B4:FB:E4" to "Ubiquiti UniFi",
        "DC:9F:DB" to "Ubiquiti UniFi",
        "F0:9F:C2" to "Ubiquiti UniFi",

        // Apple / AirPort & Client Devices
        "00:17:F2" to "Apple",
        "00:26:BB" to "Apple",
        "28:CF:E9" to "Apple",
        "3C:15:C2" to "Apple",
        "68:5B:35" to "Apple",
        "A4:83:E7" to "Apple",
        "F0:18:98" to "Apple",

        // Zyxel
        "00:13:49" to "Zyxel",
        "10:7B:EF" to "Zyxel",
        "40:4A:03" to "Zyxel",
        "5C:F4:AB" to "Zyxel",
        "B0:B2:DC" to "Zyxel",
        "CC:5D:4E" to "Zyxel",

        // ZTE
        "00:1E:73" to "ZTE",
        "34:4B:50" to "ZTE",
        "68:1A:B2" to "ZTE",
        "98:F5:37" to "ZTE",
        "CC:7B:35" to "ZTE",
        "F4:B8:A7" to "ZTE",

        // Nokia
        "00:1D:6A" to "Nokia",
        "2C:26:17" to "Nokia",
        "48:5A:B6" to "Nokia",
        "68:A8:6D" to "Nokia",
        "9C:D2:1E" to "Nokia",

        // FiberHome
        "00:0A:C2" to "FiberHome",
        "18:97:FF" to "FiberHome",
        "4C:1F:CC" to "FiberHome",
        "84:DB:AC" to "FiberHome",
        "D0:7A:B5" to "FiberHome",

        // TOTOLINK
        "78:44:76" to "TOTOLINK",
        "C8:9C:DC" to "TOTOLINK",
        "E4:95:6E" to "TOTOLINK",

        // Ruijie
        "00:74:9C" to "Ruijie",
        "58:69:6C" to "Ruijie",
        "80:05:88" to "Ruijie",
        "EC:B9:70" to "Ruijie",

        // GL.iNet
        "94:83:C4" to "GL.iNet",
        "E4:95:6E" to "GL.iNet",

        // Common Client Vendors
        "00:50:56" to "VMware",
        "08:00:27" to "VirtualBox",
        "B8:27:EB" to "Raspberry Pi",
        "DC:A6:32" to "Raspberry Pi",
        "E4:5F:01" to "Raspberry Pi",
        "24:0A:C4" to "Espressif",
        "30:AE:A4" to "Espressif",
        "3C:5A:B4" to "Google",
        "F4:F5:D8" to "Google",
        "00:1B:63" to "Apple",
        "88:71:E5" to "Samsung",
        "AC:5F:3E" to "Samsung",
        "00:1E:64" to "Intel",
        "48:51:B7" to "Intel",
        "D4:3D:7E" to "Micro-Star"
    )

    fun normalizeMac(mac: String?): String? {
        if (mac.isNullOrBlank()) return null
        val hex = mac.uppercase().replace("-", ":").trim()
        val parts = hex.split(":").filter { it.isNotBlank() }
        if (parts.size != 6 || parts.any { it.length != 2 || it.any { ch -> ch !in '0'..'9' && ch !in 'A'..'F' } }) {
            return null
        }
        return parts.joinToString(":")
    }

    fun lookupVendor(mac: String?): String? {
        val normalized = normalizeMac(mac) ?: return null
        val prefix = normalized.substring(0, 8)
        ouiMap[prefix]?.let { return it }

        // Check locally administered MAC bit (randomized MACs on Android 10+ / iOS 14+)
        val firstByte = prefix.substring(0, 2).toIntOrNull(16) ?: return null
        if ((firstByte and 0x02) != 0) {
            return "Locally Administered / Randomized MAC"
        }
        return null
    }
}
