package com.example.data.repository

import com.example.core.common.OperationStatus
import com.example.core.database.AppPreferencesRepository
import com.example.core.database.DiagnosticHistoryDao
import com.example.core.database.DiagnosticHistoryEntity
import com.example.core.database.DiscoveredRouterDao
import com.example.core.database.DiscoveredRouterEntity
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.AdvancedRouterConfig
import com.example.core.domain.model.AdvancedUpdateRequest
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.DiagnosticCheckResult
import com.example.core.domain.model.DiagnosticReport
import com.example.core.domain.model.IdentificationConfidence
import com.example.core.domain.model.LocalNetworkSnapshot
import com.example.core.domain.model.MeshTopology
import com.example.core.domain.model.RouterCapability
import com.example.core.domain.model.RouterCredentials
import com.example.core.domain.model.RouterDevice
import com.example.core.domain.model.RouterOperationOutcome
import com.example.core.domain.model.WifiSettingsState
import com.example.core.domain.model.WifiUpdateRequest
import com.example.core.network.DiagnosticsEngine
import com.example.core.network.LocalDiscoveryEngine
import com.example.core.network.LocalDiscoveryResult
import com.example.core.network.NetworkMonitor
import com.example.core.router.detection.RouterAdapterRegistry
import com.example.core.security.CredentialVaultRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class NetworkRepository(
    private val networkMonitor: NetworkMonitor,
    private val discoveryEngine: LocalDiscoveryEngine,
    private val discoveredRouterDao: DiscoveredRouterDao,
    private val preferencesRepository: AppPreferencesRepository
) {
    private val _latestSnapshot = MutableStateFlow(networkMonitor.captureSnapshot())
    val latestSnapshot: StateFlow<LocalNetworkSnapshot> = _latestSnapshot.asStateFlow()

    private val _latestDiscovery = MutableStateFlow<LocalDiscoveryResult?>(null)
    val latestDiscovery: StateFlow<LocalDiscoveryResult?> = _latestDiscovery.asStateFlow()

    val recentRouters: Flow<List<DetectedRouter>> = discoveredRouterDao.observeRecentRouters().map { entities ->
        entities.map { entity ->
            DetectedRouter(
                id = entity.id,
                brand = entity.brand,
                model = entity.model,
                firmwareVersion = entity.firmwareVersion,
                gatewayIp = entity.gatewayIp,
                macAddress = entity.macAddress,
                manufacturerFromOui = entity.manufacturerFromOui,
                confidence = runCatching { IdentificationConfidence.valueOf(entity.confidence) }
                    .getOrDefault(IdentificationConfidence.UNKNOWN),
                adapterId = entity.adapterId,
                managementUrl = entity.managementUrl,
                supportsHttps = entity.supportsHttps,
                serverBanner = entity.serverBanner,
                detectedAtMs = entity.detectedAtMs
            )
        }
    }

    fun refreshSnapshot(): LocalNetworkSnapshot {
        val snap = networkMonitor.captureSnapshot()
        _latestSnapshot.value = snap
        return snap
    }

    suspend fun runDiscovery(): LocalDiscoveryResult {
        val timeout = preferencesRepository.preferencesFlow.first().discoveryTimeoutSeconds
        val result = discoveryEngine.discover(timeoutSeconds = timeout)
        _latestSnapshot.value = result.snapshot
        _latestDiscovery.value = result
        result.detectedRouter?.let { router ->
            discoveredRouterDao.upsert(
                DiscoveredRouterEntity(
                    id = router.id,
                    brand = router.brand,
                    model = router.model,
                    firmwareVersion = router.firmwareVersion,
                    gatewayIp = router.gatewayIp,
                    macAddress = router.macAddress,
                    manufacturerFromOui = router.manufacturerFromOui,
                    confidence = router.confidence.name,
                    adapterId = router.adapterId,
                    managementUrl = router.managementUrl,
                    supportsHttps = router.supportsHttps,
                    serverBanner = router.serverBanner,
                    detectedAtMs = router.detectedAtMs
                )
            )
        }
        return result
    }
}

class RouterManagementRepository(
    private val adapterRegistry: RouterAdapterRegistry,
    private val credentialVault: CredentialVaultRepository,
    private val preferencesRepository: AppPreferencesRepository
) {
    fun getAllAdapters(): List<AdapterDescriptor> = adapterRegistry.allDescriptors()

    fun getAdapterForRouter(router: DetectedRouter?): AdapterDescriptor =
        adapterRegistry.selectAdapter(router).descriptor

    suspend fun authenticateAndStore(credentials: RouterCredentials): RouterOperationOutcome<String> {
        val dummyRouter = DetectedRouter(
            id = credentials.routerId,
            brand = null,
            model = null,
            gatewayIp = credentials.gatewayIp,
            confidence = IdentificationConfidence.UNKNOWN,
            adapterId = credentials.routerId.substringAfterLast("_", "generic")
        )
        val adapter = adapterRegistry.selectAdapter(dummyRouter)
        val outcome = adapter.authenticate(credentials)
        if (outcome.isSuccess) {
            val timeout = preferencesRepository.preferencesFlow.first().sessionTimeoutMinutes
            credentialVault.saveCredentials(credentials, timeout)
        }
        return outcome
    }

    suspend fun savePortalCredentialsForWeb(credentials: RouterCredentials): RouterOperationOutcome<String> {
        val timeout = preferencesRepository.preferencesFlow.first().sessionTimeoutMinutes
        credentialVault.saveCredentials(credentials, timeout)
        return RouterOperationOutcome(
            status = OperationStatus.SUCCESS,
            data = "vault_portal_ready",
            message = "Credentials encrypted in Android Keystore for Admin Web Portal & HTTP Auth auto-fill.",
            adapterId = credentials.routerId.substringAfterLast("_", "generic")
        )
    }

    suspend fun getActiveVaultCredentials(): RouterCredentials? =
        credentialVault.getActiveCredentials()

    suspend fun readWifiSettings(router: DetectedRouter?): RouterOperationOutcome<WifiSettingsState> {
        if (router == null) {
            return RouterOperationOutcome(OperationStatus.UNSUPPORTED_MODEL, message = "No router detected.", adapterId = "generic")
        }
        val adapter = adapterRegistry.selectAdapter(router)
        val creds = credentialVault.getActiveCredentials()
        return adapter.readWifiSettings(router, creds)
    }

    suspend fun updateWifiSettings(
        router: DetectedRouter?,
        request: WifiUpdateRequest,
        userConfirmed: Boolean
    ): RouterOperationOutcome<WifiSettingsState> {
        if (!userConfirmed) {
            return RouterOperationOutcome(
                status = OperationStatus.REQUEST_FAILED,
                message = "Explicit user confirmation is required before changing Wi-Fi settings.",
                adapterId = router?.adapterId ?: "generic"
            )
        }
        if (router == null) {
            return RouterOperationOutcome(OperationStatus.UNSUPPORTED_MODEL, message = "No router detected.", adapterId = "generic")
        }
        val adapter = adapterRegistry.selectAdapter(router)
        if (!adapter.supportsCapability(RouterCapability.WRITE_WIFI)) {
            return RouterOperationOutcome(
                status = OperationStatus.UNSUPPORTED_MODEL,
                message = "${adapter.descriptor.displayName} does not support verified Wi-Fi writes.",
                adapterId = adapter.descriptor.adapterId
            )
        }
        val creds = credentialVault.getActiveCredentials()
            ?: return RouterOperationOutcome(
                status = OperationStatus.AUTHENTICATION_REQUIRED,
                message = "Active authenticated router session required. Sign in via Security Center.",
                adapterId = adapter.descriptor.adapterId
            )
        return adapter.updateWifiSettings(router, creds, request)
    }

    suspend fun readAdvancedSettings(router: DetectedRouter?): RouterOperationOutcome<AdvancedRouterConfig> {
        if (router == null) {
            return RouterOperationOutcome(OperationStatus.UNSUPPORTED_MODEL, message = "No router detected.", adapterId = "generic")
        }
        val adapter = adapterRegistry.selectAdapter(router)
        val creds = credentialVault.getActiveCredentials()
        return adapter.readAdvancedSettings(router, creds)
    }

    suspend fun updateAdvancedSettings(
        router: DetectedRouter?,
        request: AdvancedUpdateRequest,
        userConfirmed: Boolean
    ): RouterOperationOutcome<AdvancedRouterConfig> {
        if (!userConfirmed) {
            return RouterOperationOutcome(
                status = OperationStatus.REQUEST_FAILED,
                message = "Explicit user confirmation is required before modifying advanced settings.",
                adapterId = router?.adapterId ?: "generic"
            )
        }
        if (router == null) {
            return RouterOperationOutcome(OperationStatus.UNSUPPORTED_MODEL, message = "No router detected.", adapterId = "generic")
        }
        val adapter = adapterRegistry.selectAdapter(router)
        if (!adapter.supportsCapability(RouterCapability.WRITE_ADVANCED)) {
            return RouterOperationOutcome(
                status = OperationStatus.UNSUPPORTED_MODEL,
                message = "${adapter.descriptor.displayName} does not support verified advanced setting writes.",
                adapterId = adapter.descriptor.adapterId
            )
        }
        val creds = credentialVault.getActiveCredentials()
            ?: return RouterOperationOutcome(
                status = OperationStatus.AUTHENTICATION_REQUIRED,
                message = "Active authenticated session required.",
                adapterId = adapter.descriptor.adapterId
            )
        return adapter.updateAdvancedSettings(router, creds, request)
    }

    suspend fun readRouterClients(router: DetectedRouter?): RouterOperationOutcome<List<RouterDevice>> {
        if (router == null) {
            return RouterOperationOutcome(OperationStatus.UNSUPPORTED_MODEL, message = "No router detected.", adapterId = "generic")
        }
        val adapter = adapterRegistry.selectAdapter(router)
        val creds = credentialVault.getActiveCredentials()
        return adapter.readConnectedDevices(router, creds)
    }

    suspend fun setDeviceBlocked(
        router: DetectedRouter?,
        macAddress: String,
        blocked: Boolean,
        userConfirmed: Boolean
    ): RouterOperationOutcome<Unit> {
        if (!userConfirmed) {
            return RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "User confirmation required.", adapterId = router?.adapterId ?: "generic")
        }
        if (router == null) {
            return RouterOperationOutcome(OperationStatus.UNSUPPORTED_MODEL, message = "No router detected.", adapterId = "generic")
        }
        val adapter = adapterRegistry.selectAdapter(router)
        val creds = credentialVault.getActiveCredentials()
            ?: return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Active session required.", adapterId = adapter.descriptor.adapterId)
        return adapter.setDeviceBlocked(router, creds, macAddress, blocked)
    }

    suspend fun readMeshTopology(router: DetectedRouter?): RouterOperationOutcome<MeshTopology> {
        if (router == null) {
            return RouterOperationOutcome(OperationStatus.UNSUPPORTED_MODEL, message = "No router detected.", adapterId = "generic")
        }
        val adapter = adapterRegistry.selectAdapter(router)
        val creds = credentialVault.getActiveCredentials()
        return adapter.readMeshTopology(router, creds)
    }

    suspend fun rebootRouter(router: DetectedRouter?, userConfirmed: Boolean): RouterOperationOutcome<Unit> {
        if (!userConfirmed) {
            return RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "Explicit confirmation required before rebooting.", adapterId = router?.adapterId ?: "generic")
        }
        if (router == null) {
            return RouterOperationOutcome(OperationStatus.UNSUPPORTED_MODEL, message = "No router detected.", adapterId = "generic")
        }
        val adapter = adapterRegistry.selectAdapter(router)
        val creds = credentialVault.getActiveCredentials()
            ?: return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Active session required.", adapterId = adapter.descriptor.adapterId)
        return adapter.rebootRouter(router, creds)
    }
}

@Serializable
private data class SerializedCheck(
    val name: String,
    val passed: Boolean? = null,
    val latencyMs: Long? = null,
    val summary: String,
    val remediation: String? = null
)

class DiagnosticsRepository(
    private val diagnosticsEngine: DiagnosticsEngine,
    private val historyDao: DiagnosticHistoryDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    val historyFlow: Flow<List<DiagnosticReport>> = historyDao.observeHistory().map { entities ->
        entities.map { entity ->
            DiagnosticReport(
                id = entity.id,
                timestampMs = entity.timestampMs,
                networkSsid = entity.networkSsid,
                gatewayIp = entity.gatewayIp,
                internetReachable = entity.internetReachable,
                gatewayReachable = entity.gatewayReachable,
                dnsResolved = entity.dnsResolved,
                averageLatencyMs = entity.averageLatencyMs,
                checks = decodeChecks(entity.checksJson),
                troubleshootingTips = decodeTips(entity.tipsJson)
            )
        }
    }

    suspend fun runAndRecord(): DiagnosticReport {
        val report = diagnosticsEngine.runDiagnostics()
        historyDao.insert(
            DiagnosticHistoryEntity(
                timestampMs = report.timestampMs,
                networkSsid = report.networkSsid,
                gatewayIp = report.gatewayIp,
                internetReachable = report.internetReachable,
                gatewayReachable = report.gatewayReachable,
                dnsResolved = report.dnsResolved,
                averageLatencyMs = report.averageLatencyMs,
                checksJson = encodeChecks(report.checks),
                tipsJson = json.encodeToString(report.troubleshootingTips)
            )
        )
        return report
    }

    suspend fun clearHistory() = historyDao.clearAll()

    private fun encodeChecks(checks: List<DiagnosticCheckResult>): String =
        json.encodeToString(
            checks.map {
                SerializedCheck(
                    name = it.name,
                    passed = it.passed,
                    latencyMs = it.latencyMs,
                    summary = it.summary,
                    remediation = it.remediation
                )
            }
        )

    private fun decodeChecks(raw: String): List<DiagnosticCheckResult> =
        runCatching {
            json.decodeFromString<List<SerializedCheck>>(raw).map {
                DiagnosticCheckResult(
                    name = it.name,
                    passed = it.passed,
                    latencyMs = it.latencyMs,
                    summary = it.summary,
                    remediation = it.remediation
                )
            }
        }.getOrDefault(emptyList())

    private fun decodeTips(raw: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
}
