# Test Report

## Execution Summary
- **Command**: `gradle :app:testDebugUnitTest assembleDebug --console=plain`
- **Total Tests**: 19
- **Passed**: 19
- **Failed**: 0
- **Skipped**: 0

## Test Suites
| Suite | Tests | Passed | Coverage |
|---|---:|---:|---|
| `OuiAndClassifierTest` | 7 | 7 | IEEE OUI normalization, randomized MACs, `CONFIRMED`/`PROBABLE`/`UNKNOWN` classifier rules, 22-adapter registry, `SecureLogger` redaction, AES-GCM encrypt/decrypt |
| `MockRouterIntegrationTest` | 6 | 6 | `MockRouterTransport` OpenWrt LuCI RPC auth & verified Wi-Fi write, unverified write (`VERIFICATION_UNAVAILABLE`), 401 auth failure, MikroTik 404 `UNSUPPORTED_FIRMWARE`, `SocketTimeoutException` -> `CONNECTION_TIMEOUT`, repository confirmation gating |
| `ComposeUiRobolectricTest` | 4 | 4 | Dashboard disconnected/unavailable states, Discovery error/retry UI, `RouterConfirmationDialog` confirm action, `AppSettingsScreen` Dark/Light theme chip switching |
| `ExampleRobolectricTest` | 1 | 1 | Application context & `app_name` resource verification |
| `ExampleUnitTest` | 1 | 1 | Baseline JVM assertion |

## Android Device / Emulator Tests
- Not executed on physical devices or emulators because no Android Emulator or ADB runtime is available in this build environment.
