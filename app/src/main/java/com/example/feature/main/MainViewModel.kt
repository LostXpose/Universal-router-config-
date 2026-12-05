package com.example.feature.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.AppPreferences
import com.example.core.database.AppPreferencesRepository
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.LocalNetworkSnapshot
import com.example.core.network.LocalDiscoveryResult
import com.example.core.network.NetworkMonitor
import com.example.core.security.CredentialVaultRepository
import com.example.core.security.SessionAuthState
import com.example.data.repository.NetworkRepository
import com.example.data.repository.RouterManagementRepository
import com.example.ui.theme.AppThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiscoveryUiState(
    val isScanning: Boolean = false,
    val result: LocalDiscoveryResult? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val networkRepository: NetworkRepository,
    private val routerManagementRepository: RouterManagementRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val credentialVault: CredentialVaultRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val sessionState: StateFlow<SessionAuthState> = credentialVault.sessionStateFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionAuthState())

    val networkSnapshot: StateFlow<LocalNetworkSnapshot> = networkRepository.latestSnapshot

    val recentRouters: StateFlow<List<DetectedRouter>> = networkRepository.recentRouters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _discoveryState = MutableStateFlow(DiscoveryUiState())
    val discoveryState: StateFlow<DiscoveryUiState> = _discoveryState.asStateFlow()

    val allAdapters: List<AdapterDescriptor> = routerManagementRepository.getAllAdapters()

    private var activeScanJob: Job? = null

    init {
        refreshNetworkAndDiscover()
    }

    fun refreshSnapshotOnly() {
        networkRepository.refreshSnapshot()
    }

    fun hasWifiPermission(): Boolean = networkMonitor.hasWifiIdentityPermission()

    fun refreshNetworkAndDiscover() {
        if (_discoveryState.value.isScanning) return
        activeScanJob = viewModelScope.launch {
            _discoveryState.value = _discoveryState.value.copy(isScanning = true, errorMessage = null)
            runCatching {
                networkRepository.runDiscovery()
            }.onSuccess { result ->
                _discoveryState.value = DiscoveryUiState(
                    isScanning = false,
                    result = result,
                    errorMessage = null
                )
            }.onFailure { err ->
                _discoveryState.value = _discoveryState.value.copy(
                    isScanning = false,
                    errorMessage = err.message ?: "Local network discovery failed."
                )
            }
        }
    }

    fun cancelDiscovery() {
        activeScanJob?.cancel()
        activeScanJob = null
        _discoveryState.value = _discoveryState.value.copy(isScanning = false)
    }

    fun getSelectedAdapterDescriptor(router: DetectedRouter?): AdapterDescriptor =
        routerManagementRepository.getAdapterForRouter(router)

    fun completeOnboarding() {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(true) }
    }

    fun resetOnboarding() {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(false) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColor(enabled) }
    }

    fun setSessionTimeoutMinutes(minutes: Int) {
        viewModelScope.launch { preferencesRepository.setSessionTimeoutMinutes(minutes) }
    }

    fun setDiscoveryTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setDiscoveryTimeoutSeconds(seconds) }
    }

    fun setStrictHttpsOnly(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setStrictHttpsOnly(enabled) }
    }

    fun setAutoVerifyAfterWrite(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoVerifyAfterWrite(enabled) }
    }
}
