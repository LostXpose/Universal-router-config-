package com.example.feature.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.EmptyStateCard
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.RouterConfirmationDialog
import com.example.core.designsystem.components.SapphireCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.RouterCapability
import com.example.core.domain.model.RouterDevice
import com.example.core.network.LocalDiscoveryResult
import com.example.core.security.SessionAuthState
import com.example.feature.router.RouterControlUiState
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun ConnectedDevicesScreen(
    router: DetectedRouter?,
    adapter: AdapterDescriptor,
    discoveryResult: LocalDiscoveryResult?,
    sessionState: SessionAuthState,
    uiState: RouterControlUiState,
    onRefreshDiscovery: () -> Unit,
    onLoadRouterClients: () -> Unit,
    onSetBlocked: (mac: String, blocked: Boolean) -> Unit
) {
    val supportsRouterClients = RouterCapability.READ_DEVICES in adapter.supportedReadOperations
    val supportsBlocking = RouterCapability.BLOCK_DEVICE in adapter.supportedWriteOperations

    var pendingBlockDevice by remember { mutableStateOf<RouterDevice?>(null) }

    LaunchedEffect(router?.id, sessionState.isSessionActive) {
        if (router != null && supportsRouterClients && sessionState.isSessionActive) {
            onLoadRouterClients()
        }
    }

    pendingBlockDevice?.let { target ->
        RouterConfirmationDialog(
            visible = true,
            title = if (target.isBlocked) "Unblock Device?" else "Block Device?",
            description = "Target MAC ${target.macAddress} (${target.name ?: "Unnamed"}). Requires supported router ACL API.",
            confirmLabel = if (target.isBlocked) "Unblock" else "Block",
            isDestructive = !target.isBlocked,
            onConfirm = {
                val mac = target.macAddress
                val nextBlocked = !target.isBlocked
                pendingBlockDevice = null
                if (!mac.isNullOrBlank()) onSetBlocked(mac, nextBlocked)
            },
            onDismiss = { pendingBlockDevice = null }
        )
    }

    val routerReported = uiState.routerDevicesOutcome?.data.orEmpty()
    val localDiscovered = discoveryResult?.localDevices.orEmpty()

    ResponsiveContentContainer(modifier = Modifier.fillMaxSize()) { _ ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("connected_devices_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "Connected Devices",
                    subtitle = "Separates router-reported clients from local discovery",
                    trailing = {
                        Button(
                            onClick = {
                                onRefreshDiscovery()
                                if (supportsRouterClients && sessionState.isSessionActive) {
                                    onLoadRouterClients()
                                }
                            },
                            modifier = Modifier.testTag("devices_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Refresh")
                        }
                    }
                )
            }

            if (discoveryResult?.arpAccessible == false) {
                item {
                    InfoNoticeBanner(
                        title = "Android 10+ Neighbor Table Restriction",
                        message = "Direct OS ARP scanning is restricted on Android 10–15. Only this device, the active gateway, and authenticated router-reported clients are shown — never fabricated.",
                        accent = StatusWarning
                    )
                }
            }

            item {
                SectionHeader(
                    title = "Router-Reported Clients (${routerReported.size})",
                    subtitle = "From ${adapter.displayName}"
                )
            }

            if (!supportsRouterClients) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Router,
                        title = "Router Client API Unsupported",
                        description = "${adapter.displayName} does not expose an authenticated client table over public HTTPS APIs."
                    )
                }
            } else if (!sessionState.isSessionActive) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Router,
                        title = "Router Sign-In Required",
                        description = "Authenticate with your ${adapter.displayName} gateway in Security Center to query live DHCP leases and associated clients."
                    )
                }
            } else if (routerReported.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Devices,
                        title = "No Router-Reported Clients Loaded",
                        description = uiState.routerDevicesOutcome?.message ?: "Tap Refresh to query connected clients from your router.",
                        actionLabel = "Query Router",
                        onAction = onLoadRouterClients
                    )
                }
            } else {
                items(routerReported, key = { it.id }) { dev ->
                    DeviceCard(
                        device = dev,
                        canBlock = supportsBlocking && !dev.macAddress.isNullOrBlank(),
                        onBlockToggle = { pendingBlockDevice = dev }
                    )
                }
            }

            item {
                SectionHeader(
                    title = "Locally Discovered Nodes (${localDiscovered.size})",
                    subtitle = "Observed from Android ConnectivityManager & local discovery"
                )
            }

            if (localDiscovered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Devices,
                        title = "No Local Hosts Observed",
                        description = "Connect to Wi-Fi and run Discovery to observe local interface and gateway entries.",
                        actionLabel = "Scan Now",
                        onAction = onRefreshDiscovery
                    )
                }
            } else {
                items(localDiscovered, key = { it.id }) { dev ->
                    DeviceCard(
                        device = dev,
                        canBlock = false,
                        onBlockToggle = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(
    device: RouterDevice,
    canBlock: Boolean,
    onBlockToggle: () -> Unit
) {
    SapphireCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = device.name ?: "Unnamed Device",
                    style = MaterialTheme.typography.titleSmall
                )
                StatusPill(
                    text = if (device.isOnline) "Online" else "Offline",
                    color = if (device.isOnline) StatusSuccess else StatusWarning
                )
            }
            Text(
                text = "IP: ${device.ipAddress ?: "Unavailable"}  •  MAC: ${device.macAddress ?: "Unavailable"}",
                style = MonoTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Vendor: ${device.manufacturer ?: "Unknown"} • ${device.connectionType.label}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Source: ${device.source.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = StatusInfo
                    )
                }
                if (canBlock) {
                    OutlinedButton(onClick = onBlockToggle) {
                        Icon(Icons.Rounded.Block, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(if (device.isBlocked) "Unblock" else "Block")
                    }
                }
            }
        }
    }
}
