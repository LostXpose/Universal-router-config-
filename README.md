# Universal Master WiFi – All Router Manager

Native Android application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Hilt**, **Navigation Compose**, **Room**, **DataStore**, **OkHttp**, and **Android Keystore**.

## Architecture
- **UI & Design System (`ui/theme`, `core/designsystem`)**: Sapphire-blue and electric-cyan Light/Dark themes with custom bundled fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`), adaptive `NavigationBar` / `NavigationRail`, and edge-to-edge safe insets.
- **Network & Discovery Engine (`core/network`)**:
  - `AndroidNetworkMonitor`: Reads live state via `ConnectivityManager`, `LinkProperties`, `NetworkCapabilities`, and `WifiManager` while respecting Android 10–15 location/Wi-Fi privacy rules.
  - `LocalDiscoveryEngine`: Read-only discovery combining gateway HTTPS/HTTP banner checks, SSDP/UPnP XML inspection, mDNS (`NsdManager`), best-effort ARP check (with explicit Android 10+ restriction notice), and `OuiDatabase`.
  - `RouterClassifier`: Confidence-based identification (`CONFIRMED`, `PROBABLE`, `UNKNOWN`) that never promotes a probable brand to a confirmed model.
  - `DiagnosticsEngine`: Safe gateway reachability, DNS resolution, HTTPS internet check, and Wi-Fi link evaluation.
- **Router Adapter Layer (`core/router`)**: Modular `RouterAdapter` contracts for 22 router brands (`OpenWrt`, `MikroTik`, `UniFi`, `GL.iNet`, `TP-Link`, `TP-Link Deco`, `Tenda`, `D-Link`, `ASUS`, `NETGEAR`, `Linksys`, `Huawei`, `Xiaomi`, `Mercusys`, `Apple AirPort`, `Zyxel`, `ZTE`, `Nokia`, `FiberHome`, `TOTOLINK`, `Ruijie`, and `GenericRouterAdapter`).
- **Security (`core/security`)**: AES-256-GCM credential encryption via `AndroidKeystoreCryptoManager`, `CredentialVaultRepository` with automatic session timeout, strict system TLS verification in `TlsClientFactory`, and `SecureLogger` secret redaction.
- **Persistence (`core/database`, `data/repository`)**: Room database for diagnostic history & cached discovered routers; DataStore Preferences for theme, timeouts, and verification toggles.

## 12 Implemented Screens
1. Splash Screen
2. Onboarding
3. Home Dashboard
4. Router Discovery
5. Router Details
6. Wi-Fi Management
7. Advanced Router Settings
8. Connected Devices
9. Mesh Management
10. Security Center
11. Network Diagnostics
12. Application Settings
