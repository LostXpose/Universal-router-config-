package com.example.feature.discovery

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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.ConfidenceBadge
import com.example.core.designsystem.components.EmptyStateCard
import com.example.core.designsystem.components.ErrorBannerCard
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.LoadingPulseCard
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.SapphireCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.DetectedRouter
import com.example.feature.main.DiscoveryUiState
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun DiscoveryScreen(
    discoveryState: DiscoveryUiState,
    recentRouters: List<DetectedRouter>,
    adapters: List<AdapterDescriptor>,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onOpenRouterDetails: () -> Unit,
    onOpenAdminPortal: (String?) -> Unit = {}
) {
    ResponsiveContentContainer(modifier = Modifier.fillMaxSize()) { _ ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("discovery_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "Local Network Discovery",
                    subtitle = "Read-only mDNS, SSDP/UPnP, HTTP/HTTPS banner & IEEE OUI engine",
                    trailing = {
                        if (discoveryState.isScanning) {
                            OutlinedButton(
                                onClick = onCancelScan,
                                modifier = Modifier.testTag("discovery_cancel_button")
                            ) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Cancel")
                            }
                        } else {
                            Button(
                                onClick = onStartScan,
                                modifier = Modifier.testTag("discovery_scan_button")
                            ) {
                                Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Scan Now")
                            }
                        }
                    }
                )
            }

            if (discoveryState.isScanning) {
                item {
                    LoadingPulseCard(
                        title = "Discovery Running",
                        subtitle = "Probing default gateway, listening for SSDP/UPnP and mDNS announcements..."
                    )
                }
            }

            discoveryState.errorMessage?.let { err ->
                item {
                    ErrorBannerCard(
                        title = "Discovery Error",
                        message = err,
                        actionLabel = "Retry",
                        onRetry = onStartScan
                    )
                }
            }

            val result = discoveryState.result
            if (result == null && !discoveryState.isScanning) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Radar,
                        title = "No Discovery Snapshot Yet",
                        description = "Tap Scan Now to inspect your active gateway, UPnP descriptors, and OUI manufacturer signals.",
                        actionLabel = "Run Discovery",
                        onAction = onStartScan
                    )
                }
            } else if (result != null) {
                if (result.limitationNotes.isNotEmpty()) {
                    item {
                        InfoNoticeBanner(
                            title = "Android Sandbox & Discovery Notes",
                            message = result.limitationNotes.joinToString("\n• ", prefix = "• "),
                            accent = StatusWarning
                        )
                    }
                }

                item {
                    val router = result.detectedRouter
                    if (router == null) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Router,
                            title = "No Active Gateway Found",
                            description = "Connect to a Wi-Fi or local Ethernet network to detect the default gateway."
                        )
                    } else {
                        SapphireCard(
                            onClick = onOpenRouterDetails,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("discovered_router_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = router.brand ?: "Unidentified Gateway",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    ConfidenceBadge(confidence = router.confidence)
                                }
                                Text(
                                    text = "Model: ${router.model ?: "Unconfirmed (insufficient model-level evidence)"}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Gateway: ${router.gatewayIp ?: "Unavailable"}  •  MAC: ${router.macAddress ?: "Unavailable"}",
                                    style = MonoTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Selected Adapter: ${router.adapterId}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                if (router.evidence.isNotEmpty()) {
                                    Text(
                                        text = "Identification Evidence:",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    router.evidence.forEach { ev ->
                                        Text(
                                            text = "• [${ev.method.label}] ${ev.detail}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "No vendor banners or UPnP descriptors responded. Classified honestly as UNKNOWN.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onOpenAdminPortal(router.managementUrl ?: router.gatewayIp) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("discovery_open_admin_portal")
                                    ) {
                                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Open Admin Panel")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenRouterDetails,
                                        modifier = Modifier.weight(0.8f)
                                    ) {
                                        Text("Adapter Info")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SapphireCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Protocol Telemetry", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "ARP Table: ${if (result.arpAccessible) "Accessible" else "Restricted by Android 10+ SELinux"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "mDNS Services Found: ${if (result.mdnsServices.isEmpty()) "None within timeout" else result.mdnsServices.joinToString()}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "SSDP HTTPS Locations: ${if (result.ssdpLocations.isEmpty()) "None" else result.ssdpLocations.joinToString()}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (recentRouters.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Cached Router History",
                        subtitle = "Saved locally in Room"
                    )
                }
                items(recentRouters.take(5), key = { it.id }) { past ->
                    SapphireCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = listOfNotNull(past.brand, past.model).joinToString(" ").ifBlank { "Gateway ${past.gatewayIp}" },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = past.gatewayIp ?: "Unknown IP",
                                    style = MonoTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ConfidenceBadge(confidence = past.confidence)
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Supported Router Adapters (${adapters.size})",
                    subtitle = "Modular capability matrix"
                )
            }

            items(adapters, key = { it.adapterId }) { adapter ->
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
                            Text(adapter.displayName, style = MaterialTheme.typography.titleSmall)
                            StatusPill(
                                text = if (adapter.supportedWriteOperations.isNotEmpty()) "Read + Verified Write" else "Read-Only",
                                color = if (adapter.supportedWriteOperations.isNotEmpty()) StatusSuccess else StatusInfo,
                                icon = Icons.Rounded.Verified
                            )
                        }
                        Text(
                            text = "Models: ${adapter.supportedModelIdentifiers.joinToString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = adapter.documentationNotes,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
