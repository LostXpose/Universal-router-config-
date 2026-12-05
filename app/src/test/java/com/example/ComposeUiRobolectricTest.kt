package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
}
