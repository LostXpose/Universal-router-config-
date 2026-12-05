package com.example.feature.routerdetails

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.ConfidenceBadge
import com.example.core.designsystem.components.EmptyStateCard
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.SapphireCard
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.DetectedRouter
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterDetailsScreen(
    router: DetectedRouter?,
    adapterDescriptor: AdapterDescriptor,
    onBack: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenAdvanced: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenAdminPortal: (String?) -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Router Details & Capabilities") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("router_details_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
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
                    .testTag("router_details_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (router == null) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Router,
                            title = "No Active Router Detected",
                            description = "Run Local Network Discovery while connected to Wi-Fi to inspect router hardware and protocol compatibility."
                        )
                    }
                } else {
                    item {
                        SapphireCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = router.brand ?: "Unidentified Gateway",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    ConfidenceBadge(confidence = router.confidence)
                                }
                                DetailRow("Confirmed Model", router.model ?: "Unconfirmed")
                                DetailRow("Gateway IP", router.gatewayIp ?: "Unavailable", mono = true)
                                DetailRow("Gateway MAC", router.macAddress ?: "Unavailable", mono = true)
                                DetailRow("OUI Vendor", router.manufacturerFromOui ?: "Unavailable")
                                DetailRow("HTTPS Admin", if (router.supportsHttps) "Reachable on 443" else "Not verified over HTTPS")
                                DetailRow("Server Banner", router.serverBanner ?: "None")
                                DetailRow("Management URL", router.managementUrl ?: "Unavailable", mono = true)
                            }
                        }
                    }
                }

                item {
                    SapphireCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Selected Adapter: ${adapterDescriptor.displayName}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            DetailRow("Firmware Range", adapterDescriptor.supportedFirmwareRanges)
                            DetailRow("Authentication", adapterDescriptor.authRequirement.label)
                            DetailRow("Protocols", adapterDescriptor.protocolRequirements.joinToString())

                            Text("Supported Read Operations", style = MaterialTheme.typography.titleSmall)
                            adapterDescriptor.supportedReadOperations.forEach { cap ->
                                CapabilityLine(cap.label, supported = true)
                            }

                            Text("Supported Write Operations", style = MaterialTheme.typography.titleSmall)
                            if (adapterDescriptor.supportedWriteOperations.isEmpty()) {
                                Text(
                                    text = "None — this adapter operates in strict read-only mode on unverified firmware.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                adapterDescriptor.supportedWriteOperations.forEach { cap ->
                                    CapabilityLine(cap.label, supported = true, isWrite = true)
                                }
                            }

                            Text("Unsupported Operations", style = MaterialTheme.typography.titleSmall)
                            adapterDescriptor.unsupportedOperations.forEach { op ->
                                CapabilityLine(op, supported = false)
                            }
                        }
                    }
                }

                item {
                    InfoNoticeBanner(
                        title = "Protocol Transparency",
                        message = adapterDescriptor.documentationNotes
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onOpenAdminPortal(router?.managementUrl ?: router?.gatewayIp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("router_details_open_admin_portal")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null)
                            Text("  Open Router Web Admin Panel")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(onClick = onOpenWifi, modifier = Modifier.weight(1f)) {
                                Text("Wi-Fi Config")
                            }
                            OutlinedButton(onClick = onOpenAdvanced, modifier = Modifier.weight(1f)) {
                                Text("Advanced")
                            }
                            OutlinedButton(onClick = onOpenSecurity, modifier = Modifier.weight(1f)) {
                                Text("Auth Vault")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (mono) MonoTextStyle else MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun CapabilityLine(text: String, supported: Boolean, isWrite: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = when {
                !supported -> Icons.Rounded.Block
                isWrite -> Icons.Rounded.Edit
                else -> Icons.Rounded.CheckCircle
            },
            contentDescription = null,
            tint = if (supported) StatusSuccess else StatusError
        )
        Text(text = text, style = MaterialTheme.typography.bodySmall)
    }
}
