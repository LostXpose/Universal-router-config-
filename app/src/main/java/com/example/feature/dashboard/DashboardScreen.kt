package com.example.feature.dashboard

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalWifi4Bar
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.designsystem.components.ConfidenceBadge
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.LoadingPulseCard
import com.example.core.designsystem.components.MetricTileCard
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.SapphireCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.IdentificationConfidence
import com.example.core.domain.model.LocalNetworkSnapshot
import com.example.core.network.LocalDiscoveryResult
import com.example.core.security.SessionAuthState
import com.example.ui.theme.HeroNavyStart
import com.example.ui.theme.HeroSapphireMid
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun DashboardScreen(
    snapshot: LocalNetworkSnapshot,
    discoveryResult: LocalDiscoveryResult?,
    isScanning: Boolean,
    sessionState: SessionAuthState,
    onRefresh: () -> Unit,
    onPermissionGranted: () -> Unit,
    onOpenDiscovery: () -> Unit,
    onOpenRouterDetails: () -> Unit,
    onOpenWifiManagement: () -> Unit,
    onOpenAdvancedSettings: () -> Unit,
    onOpenConnectedDevices: () -> Unit,
    onOpenMeshManagement: () -> Unit,
    onOpenSecurityCenter: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenAdminPortal: () -> Unit = {}
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        onPermissionGranted()
    }

    val router: DetectedRouter? = discoveryResult?.detectedRouter
    val deviceCount = discoveryResult?.localDevices?.size

    ResponsiveContentContainer(modifier = Modifier.fillMaxSize()) { isWide ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dashboard_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                DashboardHeroCard(
                    snapshot = snapshot,
                    router = router,
                    isScanning = isScanning,
                    onRefresh = onRefresh,
                    onOpenDiscovery = onOpenDiscovery,
                    onOpenRouterDetails = onOpenRouterDetails,
                    onOpenAppSettings = onOpenAppSettings,
                    onOpenAdminPortal = onOpenAdminPortal
                )
            }

            if (isScanning) {
                item {
                    LoadingPulseCard(
                        title = "Scanning Local Network",
                        subtitle = "Checking gateway HTTP/HTTPS headers, SSDP/UPnP descriptors, mDNS services, and OUI vendors..."
                    )
                }
            }

            if (snapshot.isWifiTransport && !snapshot.locationPermissionGranted) {
                item {
                    SapphireCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "SSID & BSSID Restricted by Android",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Grant Location permission so Android exposes your connected Wi-Fi SSID and access point BSSID.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    val perms = buildList {
                                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            add(Manifest.permission.NEARBY_WIFI_DEVICES)
                                        }
                                    }.toTypedArray()
                                    permissionLauncher.launch(perms)
                                },
                                modifier = Modifier.testTag("dashboard_grant_location_button")
                            ) {
                                Text("Enable SSID Visibility")
                            }
                        }
                    }
                }
            }

            if (!snapshot.restrictionsNote.isNullOrBlank()) {
                item {
                    InfoNoticeBanner(
                        title = "Network Environment Note",
                        message = snapshot.restrictionsNote
                    )
                }
            }

            item {
                SectionHeader(
                    title = "Live Network Telemetry",
                    subtitle = "Unavailable fields are never fabricated",
                    trailing = {
                        StatusPill(
                            text = if (snapshot.hasInternetValidation) "Internet Online" else "No Internet Validation",
                            color = if (snapshot.hasInternetValidation) StatusSuccess else StatusWarning,
                            icon = Icons.Rounded.Public
                        )
                    }
                )
            }

            item {
                val metrics = listOf(
                    MetricSpec("Gateway IP", snapshot.gatewayIp ?: "Unavailable", Icons.Rounded.Router, true),
                    MetricSpec("Local IPv4", snapshot.localIpv4 ?: "Unavailable", Icons.Rounded.Lan, true),
                    MetricSpec("Router MAC / BSSID", router?.macAddress ?: snapshot.bssid ?: "Unavailable", Icons.Rounded.Dns, true),
                    MetricSpec("Wi-Fi SSID", snapshot.ssid ?: if (snapshot.isWifiTransport) "Hidden (Permission)" else "Unavailable", Icons.Rounded.Wifi, false),
                    MetricSpec(
                        "Signal & Link",
                        snapshot.rssiDbm?.let { "$it dBm" } ?: "Unavailable",
                        Icons.Rounded.SignalWifi4Bar,
                        false,
                        subtitle = listOfNotNull(
                            snapshot.frequencyMhz?.let { if (it < 3000) "2.4 GHz" else if (it < 5900) "5 GHz" else "6 GHz" },
                            snapshot.linkSpeedMbps?.let { "$it Mbps" }
                        ).joinToString(" • ").takeIf { it.isNotBlank() }
                    ),
                    MetricSpec(
                        "Discovered Nodes",
                        deviceCount?.let { "$it local host(s)" } ?: "Scan pending",
                        Icons.Rounded.Devices,
                        false,
                        subtitle = if (discoveryResult?.arpAccessible == false) "ARP restricted on Android 10+" else null
                    ),
                    MetricSpec(
                        "Router Uptime",
                        router?.uptimeSeconds?.let { formatUptime(it) } ?: "Unavailable (Auth/API)",
                        Icons.Rounded.Schedule,
                        false
                    ),
                    MetricSpec(
                        "Vault Session",
                        if (sessionState.isSessionActive) "Authenticated" else "Locked / Guest",
                        Icons.Rounded.Security,
                        false,
                        accent = if (sessionState.isSessionActive) StatusSuccess else StatusInfo
                    )
                )

                val cols = if (isWide) 4 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    metrics.chunked(cols).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { m ->
                                MetricTileCard(
                                    label = m.label,
                                    value = m.value,
                                    icon = m.icon,
                                    isMonospace = m.mono,
                                    accentColor = m.accent ?: MaterialTheme.colorScheme.primary,
                                    subtitle = m.subtitle,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(cols - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Router & Management Tools",
                    subtitle = "All actions enforce capability & confirmation checks"
                )
            }

            item {
                val shortcuts = listOf(
                    ShortcutSpec("Admin Web Panel", "Configure any router", Icons.Rounded.AdminPanelSettings, "shortcut_admin_portal", onOpenAdminPortal),
                    ShortcutSpec("Router Details", "Capabilities & evidence", Icons.Rounded.Info, "shortcut_router_details", onOpenRouterDetails),
                    ShortcutSpec("Wi-Fi Config", "2.4 / 5 / 6 GHz & Guest", Icons.Rounded.Wifi, "shortcut_wifi", onOpenWifiManagement),
                    ShortcutSpec("Advanced", "DHCP, DNS, LAN/WAN, Reboot", Icons.Rounded.Tune, "shortcut_advanced", onOpenAdvancedSettings),
                    ShortcutSpec("Connected Devices", "Router & local hosts", Icons.Rounded.Devices, "shortcut_devices", onOpenConnectedDevices),
                    ShortcutSpec("Mesh Network", "Deco, AiMesh, Orbi, UniFi", Icons.Rounded.Hub, "shortcut_mesh", onOpenMeshManagement),
                    ShortcutSpec("Diagnostics", "Ping, DNS & WAN checks", Icons.Rounded.NetworkCheck, "shortcut_diagnostics", onOpenDiagnostics),
                    ShortcutSpec("Security Center", "Keystore vault & TLS", Icons.Rounded.Security, "shortcut_security", onOpenSecurityCenter),
                    ShortcutSpec("Router Discovery", "Probe & 22 adapters", Icons.Rounded.Radar, "shortcut_discovery", onOpenDiscovery)
                )

                val cols = if (isWide) 4 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shortcuts.chunked(cols).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            row.forEach { item ->
                                ShortcutCard(item, modifier = Modifier.weight(1f))
                            }
                            repeat(cols - row.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardHeroCard(
    snapshot: LocalNetworkSnapshot,
    router: DetectedRouter?,
    isScanning: Boolean,
    onRefresh: () -> Unit,
    onOpenDiscovery: () -> Unit,
    onOpenRouterDetails: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenAdminPortal: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_router_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                HeroNavyStart.copy(alpha = 0.94f),
                                HeroSapphireMid.copy(alpha = 0.80f),
                                HeroNavyStart.copy(alpha = 0.65f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = if (snapshot.isConnected) "Connected to Gateway" else "Disconnected",
                        color = if (snapshot.isConnected) StatusSuccess else StatusError,
                        icon = Icons.Rounded.CellTower
                    )
                    Row {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !isScanning,
                            modifier = Modifier.testTag("dashboard_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh network status",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = onOpenAppSettings,
                            modifier = Modifier.testTag("dashboard_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open application settings",
                                tint = Color.White
                            )
                        }
                    }
                }

                val routerTitle = when {
                    router == null -> "Scanning gateway..."
                    router.model != null -> "${router.brand.orEmpty()} ${router.model}".trim()
                    router.brand != null -> "${router.brand} Router (Model Unconfirmed)"
                    else -> "Unidentified Local Gateway"
                }

                Text(
                    text = routerTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConfidenceBadge(
                        confidence = router?.confidence ?: IdentificationConfidence.UNKNOWN
                    )
                    Text(
                        text = snapshot.gatewayIp?.let { "Gateway $it" } ?: "No gateway IP",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenAdminPortal,
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("dashboard_admin_portal_button")
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Admin Panel")
                    }
                    FilledTonalButton(
                        onClick = onOpenDiscovery,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_discovery_button")
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Discover")
                    }
                    IconButton(
                        onClick = onOpenRouterDetails,
                        modifier = Modifier.testTag("dashboard_router_details_button")
                    ) {
                        Icon(
                            Icons.Rounded.Speed,
                            contentDescription = "Router Adapter Details",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutCard(
    spec: ShortcutSpec,
    modifier: Modifier = Modifier
) {
    SapphireCard(
        onClick = spec.onClick,
        modifier = modifier.testTag(spec.testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = spec.title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = spec.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = spec.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

private data class MetricSpec(
    val label: String,
    val value: String,
    val icon: ImageVector,
    val mono: Boolean,
    val subtitle: String? = null,
    val accent: Color? = null
)

private data class ShortcutSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit
)

private fun formatUptime(seconds: Long): String {
    val days = seconds / 86400
    val hours = (seconds % 86400) / 3600
    val mins = (seconds % 3600) / 60
    return when {
        days > 0 -> "${days}d ${hours}h ${mins}m"
        hours > 0 -> "${hours}h ${mins}m"
        else -> "${mins}m"
    }
}
