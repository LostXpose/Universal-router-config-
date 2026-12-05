package com.example.feature.router

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.OperationStatus
import com.example.core.domain.model.AdvancedRouterConfig
import com.example.core.domain.model.AdvancedUpdateRequest
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.MeshTopology
import com.example.core.domain.model.RouterCredentials
import com.example.core.domain.model.RouterDevice
import com.example.core.domain.model.RouterOperationOutcome
import com.example.core.domain.model.WifiSettingsState
import com.example.core.domain.model.WifiUpdateRequest
import com.example.core.security.CredentialVaultRepository
import com.example.data.repository.RouterManagementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RouterControlUiState(
    val isBusy: Boolean = false,
    val wifiOutcome: RouterOperationOutcome<WifiSettingsState>? = null,
    val advancedOutcome: RouterOperationOutcome<AdvancedRouterConfig>? = null,
    val routerDevicesOutcome: RouterOperationOutcome<List<RouterDevice>>? = null,
    val meshOutcome: RouterOperationOutcome<MeshTopology>? = null,
    val lastActionBanner: String? = null,
    val lastActionStatus: OperationStatus? = null
)

@HiltViewModel
class RouterManagementViewModel @Inject constructor(
    private val repository: RouterManagementRepository,
    private val credentialVault: CredentialVaultRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RouterControlUiState())
    val uiState: StateFlow<RouterControlUiState> = _uiState.asStateFlow()

    fun clearBanner() {
        _uiState.value = _uiState.value.copy(lastActionBanner = null, lastActionStatus = null)
    }

    fun authenticateRouter(
        router: DetectedRouter?,
        gatewayIp: String,
        username: String,
        password: String,
        port: Int
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val routerId = router?.id ?: "${gatewayIp}_generic"
            val creds = RouterCredentials(
                routerId = routerId,
                gatewayIp = gatewayIp.trim(),
                username = username.trim(),
                password = password,
                useHttps = true,
                port = port
            )
            val outcome = repository.authenticateAndStore(creds)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                lastActionBanner = "${outcome.status.label}: ${outcome.message}",
                lastActionStatus = outcome.status
            )
        }
    }

    fun savePortalCredentials(
        router: DetectedRouter?,
        gatewayIp: String,
        username: String,
        password: String,
        port: Int,
        useHttps: Boolean
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val routerId = router?.id ?: "${gatewayIp}_generic"
            val creds = RouterCredentials(
                routerId = routerId,
                gatewayIp = gatewayIp.trim(),
                username = username.trim(),
                password = password,
                useHttps = useHttps,
                port = port
            )
            val outcome = repository.savePortalCredentialsForWeb(creds)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                lastActionBanner = outcome.message,
                lastActionStatus = outcome.status
            )
        }
    }

    suspend fun getActiveVaultCredentials(): RouterCredentials? =
        repository.getActiveVaultCredentials()

    fun lockSession() {
        viewModelScope.launch {
            credentialVault.lockSession()
            _uiState.value = _uiState.value.copy(
                lastActionBanner = "Router session locked.",
                lastActionStatus = OperationStatus.SUCCESS
            )
        }
    }

    fun clearCredentials() {
        viewModelScope.launch {
            credentialVault.clearAllCredentials()
            _uiState.value = _uiState.value.copy(
                lastActionBanner = "All stored router credentials removed from device vault.",
                lastActionStatus = OperationStatus.SUCCESS
            )
        }
    }

    fun loadWifiSettings(router: DetectedRouter?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val outcome = repository.readWifiSettings(router)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                wifiOutcome = outcome,
                lastActionBanner = if (!outcome.isSuccess) "${outcome.status.label}: ${outcome.message}" else null,
                lastActionStatus = outcome.status
            )
        }
    }

    fun updateWifiSettings(
        router: DetectedRouter?,
        request: WifiUpdateRequest,
        userConfirmed: Boolean
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val outcome = repository.updateWifiSettings(router, request, userConfirmed)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                wifiOutcome = outcome,
                lastActionBanner = "${outcome.status.label}: ${outcome.message}",
                lastActionStatus = outcome.status
            )
        }
    }

    fun loadAdvancedSettings(router: DetectedRouter?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val outcome = repository.readAdvancedSettings(router)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                advancedOutcome = outcome,
                lastActionBanner = if (!outcome.isSuccess) "${outcome.status.label}: ${outcome.message}" else null,
                lastActionStatus = outcome.status
            )
        }
    }

    fun updateAdvancedSettings(
        router: DetectedRouter?,
        request: AdvancedUpdateRequest,
        userConfirmed: Boolean
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val outcome = repository.updateAdvancedSettings(router, request, userConfirmed)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                advancedOutcome = outcome,
                lastActionBanner = "${outcome.status.label}: ${outcome.message}",
                lastActionStatus = outcome.status
            )
        }
    }

    fun loadRouterClients(router: DetectedRouter?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val outcome = repository.readRouterClients(router)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                routerDevicesOutcome = outcome
            )
        }
    }

    fun setDeviceBlocked(
        router: DetectedRouter?,
        macAddress: String,
        blocked: Boolean,
        userConfirmed: Boolean
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val outcome = repository.setDeviceBlocked(router, macAddress, blocked, userConfirmed)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                lastActionBanner = "${outcome.status.label}: ${outcome.message}",
                lastActionStatus = outcome.status
            )
        }
    }

    fun loadMeshTopology(router: DetectedRouter?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val outcome = repository.readMeshTopology(router)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                meshOutcome = outcome
            )
        }
    }

    fun rebootRouter(router: DetectedRouter?, userConfirmed: Boolean) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val outcome = repository.rebootRouter(router, userConfirmed)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                lastActionBanner = "${outcome.status.label}: ${outcome.message}",
                lastActionStatus = outcome.status
            )
        }
    }
}
