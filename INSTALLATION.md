# Installation Instructions

## Installing the Debug APK
1. Locate the compiled debug APK at:
   `app/build/outputs/apk/debug/app-debug.apk`
2. Enable **Install unknown apps** or developer **USB Debugging** on an Android 10–15 device (minSdk 24 supported, Android 10+ recommended for modern network APIs).
3. Install via ADB from a workstation:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   Or copy `app-debug.apk` to your Android device and open it from Files.

## Building from Source
- Build debug APK: `gradle assembleDebug`
- Run unit, integration, and Robolectric UI tests: `gradle :app:testDebugUnitTest`
- Build release APK (requires signing keystore & `STORE_PASSWORD` / `KEY_PASSWORD` env vars):
  `gradle assembleRelease`

## First-Run Permissions
- Grant **Location / Wi-Fi Identity** permission during onboarding (or on the Dashboard) if you want Android 10–15 to display your connected Wi-Fi SSID and BSSID. Declining keeps SSID hidden while gateway, IP, DNS, and diagnostics still operate.
