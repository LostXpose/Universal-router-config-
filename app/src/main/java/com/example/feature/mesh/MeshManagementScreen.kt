package com.example.feature.mesh

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.EmptyStateCard
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.LoadingPulseCard
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.SapphireCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.RouterCapability
import com.example.core.security.SessionAuthState
import com.example.feature.router.RouterControlUiState
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeshManagementScreen(
    router: DetectedRouter?,
    adapter: AdapterDescriptor,
    sessionState: SessionAuthState,
    uiState: RouterControlUiState,
    onBack: () -> Unit,
    onRefreshMesh: () -> Unit
) {
    val supportsMeshRead = RouterCapability.READ_MESH in adapter.supportedReadOperations

    LaunchedEffect(router?.id, sessionState.isSessionActive) {
        if (router != null && supportsMeshRead && sessionState.isSessionActive) {
            onRefreshMesh()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mesh Management") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("mesh_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onRefreshMesh, modifier = Modifier.testTag("mesh_refresh_button")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh mesh nodes")
                    }
                }
            )
        }
    ) { padding ->
        ResponsiveContentContainer(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) { _ ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("mesh_management_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (uiState.isBusy) {
                    item {
                        LoadingPulseCard(
                            title = "Querying Mesh Controller",
                            subtitle = "Reading satellite nodes, backhaul links, and client counts..."
                        )
                    }
                }

                item {
                    InfoNoticeBanner(
                        title = "Supported Mesh Ecosystems",
                        message = "Integrates with TP-Link Deco, ASUS AiMesh, NETGEAR Orbi, Tenda Nova, Ubiquiti UniFi, and OpenWrt mesh nodes. Live node telemetry is shown only when the router exposes a documented local API."
                    )
                }

                val mesh = uiState.meshOutcome?.data
                if (mesh == null) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Hub,
                            title = "Mesh Topology Unavailable",
                            description = uiState.meshOutcome?.message ?: if (!supportsMeshRead) {
                                "${adapter.displayName} does not expose an open local mesh API without proprietary cloud/app sessions."
                            } else {
                                "Authenticate in Security Center and tap Refresh to query mesh nodes."
                            }
                        )
                    }
                } else {
                    mesh.controller?.let { ctrl ->
                        item {
                            SectionHeader(title = "Primary Mesh Controller", subtitle = mesh.systemName)
                            SapphireCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(ctrl.name, style = MaterialTheme.typography.titleMedium)
                                    Text("IP: ${ctrl.ipAddress ?: "N/A"} • MAC: ${ctrl.macAddress ?: "N/A"}", style = MonoTextStyle)
                                    Text("Firmware: ${ctrl.firmwareVersion ?: "Unavailable"} • Clients: ${ctrl.connectedClients ?: 0}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(title = "Mesh Nodes (${mesh.nodes.size})")
                    }

                    items(mesh.nodes, key = { it.id }) { node ->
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
                                    Text(node.name, style = MaterialTheme.typography.titleSmall)
                                    StatusPill(
                                        text = if (node.isOnline) "Online" else "Offline",
                                        color = if (node.isOnline) StatusSuccess else StatusWarning
                                    )
                                }
                                Text("Role: ${node.role} • Backhaul: ${node.backhaulType ?: "Unknown"}", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "Clients: ${node.connectedClients ?: "N/A"} • Signal: ${node.signalQualityDbm?.let { "$it dBm" } ?: "N/A"} • FW: ${node.firmwareVersion ?: "N/A"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
