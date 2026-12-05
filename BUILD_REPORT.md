# Build Report

## Environment
- **JDK**: OpenJDK 21.0.13.1 (Temurin)
- **Gradle**: 9.3.1
- **Android Gradle Plugin**: 9.1.1
- **Kotlin**: 2.4.21 (with AGP built-in Kotlin & KSP `2.3.14`)
- **Compile / Target SDK**: 36 (Android 15+ compatibility)
- **Min SDK**: 24 (runtime API 29+ / Android 10–15 Wi-Fi privacy handling)
- **Application ID**: `com.aistudio.universalmasterwifi.xkmqzp`

## Build Verification
- **Command**: `gradle :app:testDebugUnitTest assembleDebug --console=plain`
- **Status**: `BUILD SUCCESSFUL`
- **Debug APK Output**: `app/build/outputs/apk/debug/app-debug.apk` (22,073,856 bytes)
- **Release APK Status**: **Not generated** — `my-upload-key.jks` and `STORE_PASSWORD` / `KEY_PASSWORD` environment variables are not provisioned in this build container.

## Verification Boundaries
- **Implemented & Tested (JVM / Robolectric)**: OUI matching, confidence classification, adapter selection, `SecureLogger` redaction, AES-GCM encryption, mock router API flows (OpenWrt/MikroTik auth, failure, timeout, post-write verification, confirmation gating), and Compose UI tests (Dashboard, Discovery error state, Confirmation Dialog, Theme switching).
- **Implemented, Not Hardware-Tested**: Physical Wi-Fi chip RSSI/SSID reads, real multicast SSDP/mDNS on a live LAN, and live hardware router writes (no physical router or Android emulator/ADB is attached in the container).
