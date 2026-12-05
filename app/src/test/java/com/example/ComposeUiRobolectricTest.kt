package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.feature.adminportal.RouterAdminPortalScreen
import com.example.navigation.DashboardRoute
import com.example.navigation.DiscoveryRoute
import com.example.navigation.RouterAdminPortalRoute
import com.example.core.common.OperationStatus
import com.example.core.database.AppPreferences
import com.example.core.designsystem.components.RouterConfirmationDialog
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.IdentificationConfidence
import com.example.core.domain.model.LocalNetworkSnapshot
import com.example.core.network.LocalDiscoveryResult
import com.example.core.router.adapters.GenericRouterAdapter
import com.example.core.router.detection.RouterAdapterRegistry
import com.example.core.security.SessionAuthState
import com.example.core.testing.MockRouterTransport
import com.example.feature.dashboard.DashboardScreen
import com.example.feature.discovery.DiscoveryScreen
import com.example.feature.main.DiscoveryUiState
import com.example.feature.settings.AppSettingsScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.UniversalMasterWifiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposeUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `dashboard renders unavailable states honestly when disconnected`() {
        composeRule.setContent {
            UniversalMasterWifiTheme {
                DashboardScreen(
                    snapshot = LocalNetworkSnapshot(
                        isConnected = false,
                        restrictionsNote = "No active network connection detected."
                    ),
                    discoveryResult = null,
                    isScanning = false,
                    sessionState = SessionAuthState(),
                    onRefresh = {},
                    onPermissionGranted = {},
                    onOpenDiscovery = {},
                    onOpenRouterDetails = {},
                    onOpenWifiManagement = {},
                    onOpenAdvancedSettings = {},
                    onOpenConnectedDevices = {},
                    onOpenMeshManagement = {},
                    onOpenSecurityCenter = {},
                    onOpenDiagnostics = {},
                    onOpenAppSettings = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Disconnected").assertIsDisplayed()
        composeRule.onNodeWithText("No active network connection detected.").assertIsDisplayed()
    }

    @Test
    fun `discovery screen displays error state and retry button`() {
        var retried = false
        composeRule.setContent {
            UniversalMasterWifiTheme {
                DiscoveryScreen(
                    discoveryState = DiscoveryUiState(
                        isScanning = false,
                        result = null,
                        errorMessage = "Gateway probe timed out"
                    ),
                    recentRouters = emptyList(),
                    adapters = RouterAdapterRegistry(MockRouterTransport()).allDescriptors(),
                    onStartScan = { retried = true },
                    onCancelScan = {},
                    onOpenRouterDetails = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discovery_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Gateway probe timed out").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        assertTrue(retried)
    }

    @Test
    fun `confirmation dialog requires explicit confirm click`() {
        var confirmed = false
        composeRule.setContent {
            UniversalMasterWifiTheme {
                RouterConfirmationDialog(
                    visible = true,
                    title = "Confirm Change",
                    description = "Apply DNS update?",
                    onConfirm = { confirmed = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("router_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_confirm_button").performClick()
        assertTrue(confirmed)
    }

    @Test
    fun `theme mode chips switch between light and dark in settings`() {
        var selectedMode = AppThemeMode.SYSTEM
        composeRule.setContent {
            UniversalMasterWifiTheme(themeMode = selectedMode) {
                AppSettingsScreen(
                    preferences = AppPreferences(themeMode = selectedMode),
                    onBack = {},
                    onThemeModeChange = { selectedMode = it },
                    onDynamicColorChange = {},
                    onDiscoveryTimeoutChange = {},
                    onSessionTimeoutChange = {},
                    onStrictHttpsChange = {},
                    onAutoVerifyChange = {},
                    onReplayOnboarding = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_dark").performClick()
        assertEquals(AppThemeMode.DARK, selectedMode)
        composeRule.onNodeWithTag("theme_chip_light").performClick()
        assertEquals(AppThemeMode.LIGHT, selectedMode)
    }

    @Test
    fun `navigation graph switches top level tabs without missing start destination`() {
        composeRule.setContent {
            UniversalMasterWifiTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = DashboardRoute
                ) {
                    composable<DashboardRoute> {
                        DashboardScreen(
                            snapshot = LocalNetworkSnapshot(isConnected = true, gatewayIp = "192.168.1.1"),
                            discoveryResult = null,
                            isScanning = false,
                            sessionState = SessionAuthState(),
                            onRefresh = {},
                            onPermissionGranted = {},
                            onOpenDiscovery = {
                                navController.navigate(DiscoveryRoute) {
                                    popUpTo<DashboardRoute> { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenRouterDetails = {},
                            onOpenWifiManagement = {},
                            onOpenAdvancedSettings = {},
                            onOpenConnectedDevices = {},
                            onOpenMeshManagement = {},
                            onOpenSecurityCenter = {},
                            onOpenDiagnostics = {},
                            onOpenAppSettings = {}
                        )
                    }
                    composable<DiscoveryRoute> {
                        DiscoveryScreen(
                            discoveryState = DiscoveryUiState(),
                            recentRouters = emptyList(),
                            adapters = RouterAdapterRegistry(MockRouterTransport()).allDescriptors(),
                            onStartScan = {},
                            onCancelScan = {},
                            onOpenRouterDetails = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_discovery_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discovery_screen").assertIsDisplayed()
    }

    @Test
    fun `router admin portal blocks external hosts and selects brand presets`() {
        composeRule.setContent {
            UniversalMasterWifiTheme {
                RouterAdminPortalScreen(
                    router = DetectedRouter(
                        id = "192.168.0.1_tplink",
                        brand = "TP-Link",
                        model = null,
                        gatewayIp = "192.168.0.1",
                        confidence = IdentificationConfidence.PROBABLE,
                        adapterId = "tplink",
                        managementUrl = "http://192.168.0.1"
                    ),
                    gatewayIp = "192.168.0.1",
                    initialUrlOverride = null,
                    sessionState = SessionAuthState(),
                    onLoadVaultCredentials = { null },
                    onBack = {},
                    onOpenSecurityCenter = {},
                    enableEmbeddedWebView = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_portal_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Ready for http://192.168.0.1").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_portal_url_input").performTextReplacement("https://evil.example.com")
        composeRule.onNodeWithTag("admin_portal_go_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_portal_blocked_banner").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_portal_presets_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_portal_presets_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_portal_presets_search").performTextReplacement("tplinkwifi")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("http://tplinkwifi.net").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ready for http://tplinkwifi.net").assertIsDisplayed()
    }

    @Test
    fun `dashboard admin panel button navigates to RouterAdminPortalRoute`() {
        composeRule.setContent {
            UniversalMasterWifiTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = DashboardRoute
                ) {
                    composable<DashboardRoute> {
                        DashboardScreen(
                            snapshot = LocalNetworkSnapshot(isConnected = true, gatewayIp = "192.168.1.1"),
                            discoveryResult = null,
                            isScanning = false,
                            sessionState = SessionAuthState(),
                            onRefresh = {},
                            onPermissionGranted = {},
                            onOpenDiscovery = {},
                            onOpenRouterDetails = {},
                            onOpenWifiManagement = {},
                            onOpenAdvancedSettings = {},
                            onOpenConnectedDevices = {},
                            onOpenMeshManagement = {},
                            onOpenSecurityCenter = {},
                            onOpenDiagnostics = {},
                            onOpenAppSettings = {},
                            onOpenAdminPortal = { navController.navigate(RouterAdminPortalRoute("http://192.168.1.1")) }
                        )
                    }
                    composable<RouterAdminPortalRoute> {
                        RouterAdminPortalScreen(
                            router = null,
                            gatewayIp = "192.168.1.1",
                            initialUrlOverride = "http://192.168.1.1",
                            sessionState = SessionAuthState(),
                            onLoadVaultCredentials = { null },
                            onBack = { navController.popBackStack() },
                            onOpenSecurityCenter = {},
                            enableEmbeddedWebView = false
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_admin_portal_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_portal_screen").assertIsDisplayed()
    }
}
