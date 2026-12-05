package com.example.core.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.core.common.SecureLogger
import com.example.core.domain.model.RouterCredentials
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class EncryptedCredentialPayload(
    val routerId: String,
    val gatewayIp: String,
    val username: String,
    val passwordCipher: String,
    val useHttps: Boolean,
    val port: Int
)

data class SessionAuthState(
    val hasStoredCredentials: Boolean = false,
    val isSessionActive: Boolean = false,
    val activeRouterId: String? = null,
    val activeGatewayIp: String? = null,
    val activeUsername: String? = null,
    val sessionExpiresAtMs: Long? = null,
    val keystoreBacked: Boolean = true
)

class CredentialVaultRepository(
    private val dataStore: DataStore<Preferences>,
    private val cryptoManager: KeystoreCryptoManager,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private val storedPayloadKey = stringPreferencesKey("encrypted_router_creds_json")
    private val sessionExpiresKey = longPreferencesKey("router_session_expires_ms")
    private val sessionTimeoutMinutesKey = longPreferencesKey("router_session_timeout_min")

    val sessionStateFlow: Flow<SessionAuthState> = dataStore.data.map { prefs ->
        val raw = prefs[storedPayloadKey]
        val expiresAt = prefs[sessionExpiresKey] ?: 0L
        val now = System.currentTimeMillis()
        if (raw.isNullOrBlank()) {
            SessionAuthState(
                hasStoredCredentials = false,
                isSessionActive = false,
                keystoreBacked = cryptoManager.isHardwareOrKeystoreBacked()
            )
        } else {
            val payload = runCatching { json.decodeFromString<EncryptedCredentialPayload>(raw) }.getOrNull()
            if (payload == null) {
                SessionAuthState(keystoreBacked = cryptoManager.isHardwareOrKeystoreBacked())
            } else {
                val active = expiresAt > now
                SessionAuthState(
                    hasStoredCredentials = true,
                    isSessionActive = active,
                    activeRouterId = payload.routerId,
                    activeGatewayIp = payload.gatewayIp,
                    activeUsername = payload.username,
                    sessionExpiresAtMs = if (active) expiresAt else null,
                    keystoreBacked = cryptoManager.isHardwareOrKeystoreBacked()
                )
            }
        }
    }

    suspend fun saveCredentials(credentials: RouterCredentials, sessionTimeoutMinutes: Int = 15) {
        val encryptedPassword = cryptoManager.encrypt(credentials.password)
        val payload = EncryptedCredentialPayload(
            routerId = credentials.routerId,
            gatewayIp = credentials.gatewayIp,
            username = credentials.username,
            passwordCipher = encryptedPassword,
            useHttps = credentials.useHttps,
            port = credentials.port
        )
        val serialized = json.encodeToString(payload)
        val timeoutMs = sessionTimeoutMinutes.coerceIn(1, 120) * 60_000L
        dataStore.edit { prefs ->
            prefs[storedPayloadKey] = serialized
            prefs[sessionExpiresKey] = System.currentTimeMillis() + timeoutMs
            prefs[sessionTimeoutMinutesKey] = sessionTimeoutMinutes.toLong()
        }
        SecureLogger.d("CredentialVault", "Saved encrypted router credentials for gateway ${credentials.gatewayIp}")
    }

    suspend fun getActiveCredentials(): RouterCredentials? {
        val prefs = dataStore.data.first()
        val expiresAt = prefs[sessionExpiresKey] ?: 0L
        if (expiresAt <= System.currentTimeMillis()) {
            return null
        }
        val raw = prefs[storedPayloadKey] ?: return null
        val payload = runCatching { json.decodeFromString<EncryptedCredentialPayload>(raw) }.getOrNull()
            ?: return null
        val decryptedPassword = cryptoManager.decrypt(payload.passwordCipher) ?: return null
        return RouterCredentials(
            routerId = payload.routerId,
            gatewayIp = payload.gatewayIp,
            username = payload.username,
            password = decryptedPassword,
            useHttps = payload.useHttps,
            port = payload.port
        )
    }

    suspend fun refreshSessionWindow(timeoutMinutes: Int = 15) {
        val prefs = dataStore.data.first()
        if (!prefs[storedPayloadKey].isNullOrBlank()) {
            dataStore.edit {
                it[sessionExpiresKey] = System.currentTimeMillis() + timeoutMinutes.coerceIn(1, 120) * 60_000L
            }
        }
    }

    suspend fun lockSession() {
        dataStore.edit { prefs ->
            prefs[sessionExpiresKey] = 0L
        }
        SecureLogger.d("CredentialVault", "Session locked by user or timeout")
    }

    suspend fun clearAllCredentials() {
        dataStore.edit { prefs ->
            prefs.remove(storedPayloadKey)
            prefs.remove(sessionExpiresKey)
        }
        SecureLogger.d("CredentialVault", "Cleared stored encrypted credentials")
    }
}
