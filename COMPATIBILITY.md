# Router Compatibility Matrix

Each adapter explicitly declares supported models, firmware ranges, authentication requirements, and verified read/write capabilities. Unsupported operations fail honestly and never fabricate success.

| Adapter ID | Brand / Family | Classification Status | Read Support | Write Support | Notes / Requirements |
|---|---|---|---|---|---|
| `openwrt` | OpenWrt / LuCI | Documented Integration | System, Wi-Fi, Clients, LAN/WAN/DHCP | Wi-Fi, DNS, Reboot | Requires `luci-mod-rpc` + HTTPS; post-write read-back verified |
| `mikrotik` | MikroTik RouterOS v7+ | Documented Integration | System, Wi-Fi, DHCP Leases, DNS | Wi-Fi, DNS | Requires RouterOS v7.1+ with `www-ssl` over HTTPS |
| `unifi` | Ubiquiti UniFi OS / Network | Documented Integration | System, Clients, Mesh APs | None (Read-Only) | Queries `/api/auth/login`, `stat/sta`, `stat/device` over HTTPS |
| `glinet` | GL.iNet (Firmware 3.x/4.x) | Documented Integration | System, Wi-Fi, Clients, LAN/WAN/DHCP | Wi-Fi, DNS, Reboot | Uses OpenWrt LuCI JSON-RPC when enabled |
| `tplink` | TP-Link Archer / Tether | Read-Only Detection | System Info (UPnP/HTTP/OUI) | None | Requires model-specific RSA/AES `stok` keys; requires official Tether app for writes |
| `deco` | TP-Link Deco Mesh | Read-Only Detection | System Info | None | Requires TP-Link Cloud / Deco App protocol |
| `asus` | ASUSWRT / AiMesh | Read-Only Detection | System Info | None | Requires stateful NVRAM/CSRF session; requires ASUS Router app |
| `netgear` | NETGEAR Nighthawk / Orbi | Read-Only Detection | System Info | None | Modern SOAP/app sessions require signed Nighthawk/Orbi app |
| `linksys` | Linksys Smart Wi-Fi / Velop | Read-Only Detection | System Info | None | JNAP CoreTransaction requires model-verified auth |
| `tenda` | Tenda / Nova Mesh | Read-Only Detection | System Info | None | Hardware-revision-specific `goform` CGI |
| `dlink` | D-Link HNAP / Eagle Pro | Read-Only Detection | System Info | None | HNAP challenge/HMAC varies by model |
| `huawei` | Huawei HiLink / HarmonyOS | Read-Only Detection | System Info | None | SCRAM-SHA256 / carrier ONT restrictions |
| `xiaomi` | Xiaomi MiWiFi / Redmi | Read-Only Detection | System Info | None | Custom SHA256-nonce `stok` LuCI fork |
| `mercusys` | Mercusys / Halo Mesh | Read-Only Detection | System Info | None | Proprietary encrypted local session |
| `apple_airport` | Apple AirPort | Read-Only Detection | System Info | None | Discontinued proprietary binary ACP protocol |
| `zyxel` | Zyxel Armor / Nebula / VMG | Read-Only Detection | System Info | None | Varies across TR-069 and Nebula firmware |
| `zte` | ZTE ZXHN | Read-Only Detection | System Info | None | Carrier-provisioned ONT firmware |
| `nokia` | Nokia Beacon / FastMile | Read-Only Detection | System Info | None | ISP-managed gateway restrictions |
| `fiberhome` | FiberHome GPON ONT | Read-Only Detection | System Info | None | Carrier-managed optical gateway |
| `totolink` | TOTOLINK | Read-Only Detection | System Info | None | Revision-specific `cstecgi.cgi` |
| `ruijie` | Ruijie / Reyee | Read-Only Detection | System Info | None | Encrypted `eWeb` / Ruijie Cloud |
| `generic` | Generic Gateway Fallback | Read-Only Fallback | System Info | None | Never pretends to support configuration writes |
