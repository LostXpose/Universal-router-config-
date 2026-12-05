# Security Architecture

## Credential Storage & Encryption
- Router admin passwords are encrypted using **AES-256-GCM** (`KeyProperties.KEY_ALGORITHM_AES`, `BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`) backed by `AndroidKeyStore` (`AndroidKeystoreCryptoManager`).
- Encrypted payloads are persisted in Jetpack DataStore Preferences (`CredentialVaultRepository`). Plaintext passwords are never written to disk or backups (`android:allowBackup="false"`).
- Stored sessions enforce a configurable **session timeout** (5–60 minutes, default 15 minutes) and can be locked or wiped immediately from the Security Center.

## Transport & Certificate Validation
- `TlsClientFactory` enforces strict system `TrustManagerFactory` X.509 certificate verification over HTTPS (`network_security_config.xml` sets `cleartextTrafficPermitted="false"`).
- Hostname verification and TLS trust validation are **never** disabled.

## Logging & Confirmations
- `SecureLogger` sanitizes `Bearer`, `Basic`, `password`, `passphrase`, `psk`, `token`, `secret`, `cookie`, and `authorization` values before logging.
- Every router mutation (`Wi-Fi`, `Advanced`, `Device Blocking`, `Reboot`) requires explicit confirmation in `RouterConfirmationDialog` and repository-level `userConfirmed = true`.

## Least-Privilege Permissions
- Uses only `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`, and optional foreground `ACCESS_FINE_LOCATION` / `NEARBY_WIFI_DEVICES` (`neverForLocation`) solely for Android 10–15 SSID/BSSID visibility.
- No storage, background location, or package-query permissions are requested.
