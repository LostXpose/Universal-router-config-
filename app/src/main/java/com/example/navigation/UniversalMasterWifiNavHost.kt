package com.example.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.feature.adminportal.RouterAdminPortalScreen
import com.example.feature.advanced.AdvancedSettingsScreen
import com.example.feature.dashboard.DashboardScreen
import com.example.feature.devices.ConnectedDevicesScreen
import com.example.feature.diagnostics.DiagnosticsScreen
import com.example.feature.diagnostics.DiagnosticsViewModel
import com.example.feature.discovery.DiscoveryScreen
import com.example.feature.main.MainViewModel
import com.example.feature.mesh.MeshManagementScreen
import com.example.feature.onboarding.OnboardingScreen
import com.example.feature.onboarding.SplashScreen
import com.example.feature.router.RouterManagementViewModel
import com.example.feature.routerdetails.RouterDetailsScreen
import com.example.feature.security.SecurityCenterScreen
import com.example.feature.settings.AppSettingsScreen
import com.example.feature.wifi.WifiManagementScreen

private data class TopLevelNavItem(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topLevelItems = listOf(
    TopLevelNavItem("Home", DashboardRoute, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    TopLevelNavItem("Discovery", DiscoveryRoute, Icons.Rounded.Radar, Icons.Outlined.Radar, "nav_discovery"),
    TopLevelNavItem("Devices", ConnectedDevicesRoute, Icons.Rounded.Devices, Icons.Outlined.Devices, "nav_devices"),
    TopLevelNavItem("Diagnostics", DiagnosticsRoute, Icons.Rounded.NetworkCheck, Icons.Outlined.NetworkCheck, "nav_diagnostics"),
    TopLevelNavItem("Security", SecurityCenterRoute, Icons.Rounded.Security, Icons.Outlined.Security, "nav_security")
)

private enum class LaunchStage {
    SPLASH,
    ONBOARDING,
    MAIN
}

@Composable
fun UniversalMasterWifiRoot(
    mainViewModel: MainViewModel = hiltViewModel(),
    routerViewModel: RouterManagementViewModel = hiltViewModel(),
    diagnosticsViewModel: DiagnosticsViewModel = hiltViewModel(),
    startDestination: Any = DashboardRoute
) {
    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    var launchStage by rememberSaveable { mutableStateOf(LaunchStage.SPLASH) }

    Crossfade(targetState = launchStage, label = "launch_stage") { stage ->
        when (stage) {
            LaunchStage.SPLASH -> {
                SplashScreen(
                    onboardingCompleted = preferences.onboardingCompleted,
                    onNavigateNext = { goToOnboarding ->
                        launchStage = if (goToOnboarding) LaunchStage.ONBOARDING else LaunchStage.MAIN
                    }
                )
            }
            LaunchStage.ONBOARDING -> {
                OnboardingScreen(
                    hasLocationPermission = mainViewModel.hasWifiPermission(),
                    onPermissionResult = { mainViewModel.refreshNetworkAndDiscover() },
                    onContinue = {
                        mainViewModel.completeOnboarding()
                        launchStage = LaunchStage.MAIN
                    }
                )
            }
            LaunchStage.MAIN -> {
                MainNavShell(
                    mainViewModel = mainViewModel,
                    routerViewModel = routerViewModel,
                    diagnosticsViewModel = diagnosticsViewModel,
                    startDestination = startDestination,
                    onReplayOnboarding = {
                        mainViewModel.resetOnboarding()
                        launchStage = LaunchStage.ONBOARDING
                    }
                )
            }
        }
    }
}

@Composable
private fun MainNavShell(
    mainViewModel: MainViewModel,
    routerViewModel: RouterManagementViewModel,
    diagnosticsViewModel: DiagnosticsViewModel,
    startDestination: Any,
    onReplayOnboarding: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val snapshot by mainViewModel.networkSnapshot.collectAsStateWithLifecycle()
    val discoveryState by mainViewModel.discoveryState.collectAsStateWithLifecycle()
    val recentRouters by mainViewModel.recentRouters.collectAsStateWithLifecycle()
    val sessionState by mainViewModel.sessionState.collectAsStateWithLifecycle()
    val routerUiState by routerViewModel.uiState.collectAsStateWithLifecycle()
    val diagUiState by diagnosticsViewModel.uiState.collectAsStateWithLifecycle()
    val diagHistory by diagnosticsViewModel.history.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(routerUiState.lastActionBanner) {
        val msg = routerUiState.lastActionBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            routerViewModel.clearBanner()
        }
    }

    val activeRouter = discoveryState.result?.detectedRouter
    val activeAdapter = mainViewModel.getSelectedAdapterDescriptor(activeRouter)

    val showChrome = currentDest?.let { dest ->
        listOf(
            DashboardRoute::class,
            DiscoveryRoute::class,
            ConnectedDevicesRoute::class,
            DiagnosticsRoute::class,
            SecurityCenterRoute::class
        ).any { dest.hasRoute(it) }
    } ?: true

    fun navigateTopLevel(route: Any) {
        if (currentDest?.hasRoute(route::class) == true) return
        navController.navigate(route) {
            popUpTo<DashboardRoute> {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showChrome && !useNavRail) {
                    NavigationBar {
                        topLevelItems.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useNavRail) {
                    NavigationRail {
                        topLevelItems.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<DashboardRoute> {
                        DashboardScreen(
                            snapshot = snapshot,
                            discoveryResult = discoveryState.result,
                            isScanning = discoveryState.isScanning,
                            sessionState = sessionState,
                            onRefresh = { mainViewModel.refreshNetworkAndDiscover() },
                            onPermissionGranted = { mainViewModel.refreshNetworkAndDiscover() },
                            onOpenDiscovery = { navigateTopLevel(DiscoveryRoute) },
                            onOpenRouterDetails = { navController.navigate(RouterDetailsRoute) },
                            onOpenWifiManagement = { navController.navigate(WifiManagementRoute) },
                            onOpenAdvancedSettings = { navController.navigate(AdvancedSettingsRoute) },
                            onOpenConnectedDevices = { navigateTopLevel(ConnectedDevicesRoute) },
                            onOpenMeshManagement = { navController.navigate(MeshManagementRoute) },
                            onOpenSecurityCenter = { navigateTopLevel(SecurityCenterRoute) },
                            onOpenDiagnostics = { navigateTopLevel(DiagnosticsRoute) },
                            onOpenAppSettings = { navController.navigate(AppSettingsRoute) },
                            onOpenAdminPortal = {
                                val target = activeRouter?.managementUrl ?: snapshot.gatewayIp
                                navController.navigate(RouterAdminPortalRoute(initialUrl = target))
                            }
                        )
                    }
                    composable<DiscoveryRoute> {
                        DiscoveryScreen(
                            discoveryState = discoveryState,
                            recentRouters = recentRouters,
                            adapters = mainViewModel.allAdapters,
                            onStartScan = { mainViewModel.refreshNetworkAndDiscover() },
                            onCancelScan = { mainViewModel.cancelDiscovery() },
                            onOpenRouterDetails = { navController.navigate(RouterDetailsRoute) },
                            onOpenAdminPortal = { target ->
                                navController.navigate(RouterAdminPortalRoute(initialUrl = target ?: snapshot.gatewayIp))
                            }
                        )
                    }
                    composable<RouterDetailsRoute> {
                        RouterDetailsScreen(
                            router = activeRouter,
                            adapterDescriptor = activeAdapter,
                            onBack = { navController.popBackStack() },
                            onOpenWifi = { navController.navigate(WifiManagementRoute) },
                            onOpenAdvanced = { navController.navigate(AdvancedSettingsRoute) },
                            onOpenSecurity = { navigateTopLevel(SecurityCenterRoute) },
                            onOpenAdminPortal = { target ->
                                navController.navigate(RouterAdminPortalRoute(initialUrl = target ?: snapshot.gatewayIp))
                            }
                        )
                    }
                    composable<WifiManagementRoute> {
                        WifiManagementScreen(
                            router = activeRouter,
                            adapter = activeAdapter,
                            sessionState = sessionState,
                            uiState = routerUiState,
                            onBack = { navController.popBackStack() },
                            onLoadWifi = { routerViewModel.loadWifiSettings(activeRouter) },
                            onApplyWifiUpdate = { req ->
                                routerViewModel.updateWifiSettings(activeRouter, req, userConfirmed = true)
                            },
                            onOpenSecurityCenter = { navigateTopLevel(SecurityCenterRoute) },
                            onOpenAdminPortal = { target ->
                                navController.navigate(RouterAdminPortalRoute(initialUrl = target ?: snapshot.gatewayIp))
                            }
                        )
                    }
                    composable<AdvancedSettingsRoute> {
                        AdvancedSettingsScreen(
                            router = activeRouter,
                            adapter = activeAdapter,
                            sessionState = sessionState,
                            uiState = routerUiState,
                            onBack = { navController.popBackStack() },
                            onLoadAdvanced = { routerViewModel.loadAdvancedSettings(activeRouter) },
                            onApplyAdvanced = { req ->
                                routerViewModel.updateAdvancedSettings(activeRouter, req, userConfirmed = true)
                            },
                            onRebootRouter = {
                                routerViewModel.rebootRouter(activeRouter, userConfirmed = true)
                            },
                            onOpenAdminPortal = { target ->
                                navController.navigate(RouterAdminPortalRoute(initialUrl = target ?: snapshot.gatewayIp))
                            }
                        )
                    }
                    composable<ConnectedDevicesRoute> {
                        ConnectedDevicesScreen(
                            router = activeRouter,
                            adapter = activeAdapter,
                            discoveryResult = discoveryState.result,
                            sessionState = sessionState,
                            uiState = routerUiState,
                            onRefreshDiscovery = { mainViewModel.refreshNetworkAndDiscover() },
                            onLoadRouterClients = { routerViewModel.loadRouterClients(activeRouter) },
                            onSetBlocked = { mac, blocked ->
                                routerViewModel.setDeviceBlocked(activeRouter, mac, blocked, userConfirmed = true)
                            }
                        )
                    }
                    composable<MeshManagementRoute> {
                        MeshManagementScreen(
                            router = activeRouter,
                            adapter = activeAdapter,
                            sessionState = sessionState,
                            uiState = routerUiState,
                            onBack = { navController.popBackStack() },
                            onRefreshMesh = { routerViewModel.loadMeshTopology(activeRouter) }
                        )
                    }
                    composable<SecurityCenterRoute> {
                        SecurityCenterScreen(
                            router = activeRouter,
                            gatewayIp = snapshot.gatewayIp,
                            sessionState = sessionState,
                            preferences = preferences,
                            uiState = routerUiState,
                            hasWifiPermission = mainViewModel.hasWifiPermission(),
                            onAuthenticate = { gw, user, pass, port ->
                                routerViewModel.authenticateRouter(activeRouter, gw, user, pass, port)
                            },
                            onLockSession = { routerViewModel.lockSession() },
                            onClearCredentials = { routerViewModel.clearCredentials() },
                            onSavePortalCredentials = { gw, user, pass, port ->
                                routerViewModel.savePortalCredentials(
                                    router = activeRouter,
                                    gatewayIp = gw,
                                    username = user,
                                    password = pass,
                                    port = port,
                                    useHttps = activeRouter?.supportsHttps == true
                                )
                            },
                            onOpenAdminPortal = { target ->
                                navController.navigate(RouterAdminPortalRoute(initialUrl = target ?: snapshot.gatewayIp))
                            }
                        )
                    }
                    composable<DiagnosticsRoute> {
                        DiagnosticsScreen(
                            uiState = diagUiState,
                            history = diagHistory,
                            onRunDiagnostics = { diagnosticsViewModel.runDiagnostics() },
                            onClearHistory = { diagnosticsViewModel.clearHistory() }
                        )
                    }
                    composable<AppSettingsRoute> {
                        AppSettingsScreen(
                            preferences = preferences,
                            onBack = { navController.popBackStack() },
                            onThemeModeChange = { mainViewModel.setThemeMode(it) },
                            onDynamicColorChange = { mainViewModel.setDynamicColor(it) },
                            onDiscoveryTimeoutChange = { mainViewModel.setDiscoveryTimeoutSeconds(it) },
                            onSessionTimeoutChange = { mainViewModel.setSessionTimeoutMinutes(it) },
                            onStrictHttpsChange = { mainViewModel.setStrictHttpsOnly(it) },
                            onAutoVerifyChange = { mainViewModel.setAutoVerifyAfterWrite(it) },
                            onReplayOnboarding = onReplayOnboarding
                        )
                    }
                    composable<RouterAdminPortalRoute> { entry ->
                        val route = entry.toRoute<RouterAdminPortalRoute>()
                        RouterAdminPortalScreen(
                            router = activeRouter,
                            gatewayIp = snapshot.gatewayIp,
                            initialUrlOverride = route.initialUrl,
                            sessionState = sessionState,
                            onLoadVaultCredentials = { routerViewModel.getActiveVaultCredentials() },
                            onBack = { navController.popBackStack() },
                            onOpenSecurityCenter = { navigateTopLevel(SecurityCenterRoute) }
                        )
                    }
                }
            }
        }
    }
}
