package com.example.navigation

import kotlinx.serialization.Serializable

@Serializable
data object SplashRoute

@Serializable
data object OnboardingRoute

@Serializable
data object DashboardRoute

@Serializable
data object DiscoveryRoute

@Serializable
data object RouterDetailsRoute

@Serializable
data object WifiManagementRoute

@Serializable
data object AdvancedSettingsRoute

@Serializable
data object ConnectedDevicesRoute

@Serializable
data object MeshManagementRoute

@Serializable
data object SecurityCenterRoute

@Serializable
data object DiagnosticsRoute

@Serializable
data object AppSettingsRoute

@Serializable
data class RouterAdminPortalRoute(val initialUrl: String? = null)
