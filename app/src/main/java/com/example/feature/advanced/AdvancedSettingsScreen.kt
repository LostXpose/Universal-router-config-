package com.example.feature.advanced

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.ErrorBannerCard
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.LoadingPulseCard
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.RouterConfirmationDialog
import com.example.core.designsystem.components.SapphireCard
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.AdvancedUpdateRequest
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.RouterCapability
import com.example.core.security.SessionAuthState
import com.example.feature.router.RouterControlUiState
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedSettingsScreen(
    router: DetectedRouter?,
    adapter: AdapterDescriptor,
    sessionState: SessionAuthState,
    uiState: RouterControlUiState,
    onBack: () -> Unit,
    onLoadAdvanced: () -> Unit,
    onApplyAdvanced: (AdvancedUpdateRequest) -> Unit,
    onRebootRouter: () -> Unit,
    onOpenAdminPortal: (String?) -> Unit = {}
) {
    val supportsRead = RouterCapability.READ_ADVANCED in adapter.supportedReadOperations
    val supportsWrite = RouterCapability.WRITE_ADVANCED in adapter.supportedWriteOperations
    val supportsReboot = RouterCapability.REBOOT in adapter.supportedWriteOperations

    var primaryDns by remember { mutableStateOf("") }
    var secondaryDns by remember { mutableStateOf("") }
    var upnpEnabled by remember { mutableStateOf(false) }
    var firewallEnabled by remember { mutableStateOf(true) }
    var parentalEnabled by remember { mutableStateOf(false) }
    var showApplyDialog by remember { mutableStateOf(false) }
    var showRebootDialog by remember { mutableStateOf(false) }

    LaunchedEffect(router?.id) {
        if (router != null && supportsRead && sessionState.isSessionActive) {
            onLoadAdvanced()
        }
    }

    RouterConfirmationDialog(
        visible = showApplyDialog,
        title = "Apply Advanced Network Changes?",
        description = "Update DNS (${primaryDns.ifBlank { "unchanged" }}) via ${adapter.displayName} and verify via router read-back?",
        onConfirm = {
            showApplyDialog = false
            onApplyAdvanced(
                AdvancedUpdateRequest(
                    primaryDns = primaryDns.trim().takeIf { it.isNotBlank() },
                    secondaryDns = secondaryDns.trim().takeIf { it.isNotBlank() },
                    upnpEnabled = upnpEnabled,
                    firewallEnabled = firewallEnabled,
                    parentalControlsEnabled = parentalEnabled
                )
            )
        },
        onDismiss = { showApplyDialog = false }
    )

    RouterConfirmationDialog(
        visible = showRebootDialog,
        title = "Reboot Router Now?",
        description = "All Wi-Fi and wired devices will temporarily lose connectivity while ${router?.brand ?: "the router"} restarts.",
        confirmLabel = "Reboot Router",
        isDestructive = true,
        onConfirm = {
            showRebootDialog = false
            onRebootRouter()
        },
        onDismiss = { showRebootDialog = false }
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Advanced Router Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("advanced_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onLoadAdvanced,
                        enabled = !uiState.isBusy,
                        modifier = Modifier.testTag("advanced_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh advanced settings")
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
                    .testTag("advanced_settings_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (uiState.isBusy) {
                    item {
                        LoadingPulseCard(
                            title = "Querying Router Subsystems",
                            subtitle = "Fetching LAN, WAN, DHCP, DNS, and firewall state..."
                        )
                    }
                }

                if (!supportsWrite) {
                    item {
                        InfoNoticeBanner(
                            title = "Native API Read-Only for ${adapter.displayName}",
                            message = "Direct JSON/REST writes are disabled for ${adapter.displayName}. Open the Router Web Admin Panel below to configure DHCP, DNS, LAN/WAN, port forwarding, and reboot directly.",
                            accent = StatusWarning
                        )
                        Spacer(Modifier.size(8.dp))
                        Button(
                            onClick = { onOpenAdminPortal(router?.managementUrl ?: router?.gatewayIp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("advanced_open_admin_portal")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Open Router Web Admin Panel")
                        }
                    }
                }

                uiState.advancedOutcome?.let { outcome ->
                    if (!outcome.isSuccess) {
                        item {
                            ErrorBannerCard(
                                title = outcome.status.label,
                                message = outcome.message
                            )
                        }
                    } else {
                        val cfg = outcome.data
                        if (cfg != null) {
                            item {
                                SapphireCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("LAN, WAN & DHCP Telemetry", style = MaterialTheme.typography.titleMedium)
                                        AdvRow("LAN IP / Mask", "${cfg.lanIp ?: "Unavailable"} / ${cfg.lanSubnetMask ?: "N/A"}")
                                        AdvRow("DHCP Server", cfg.dhcpEnabled?.let { if (it) "Enabled" else "Disabled" } ?: "Unavailable")
                                        AdvRow("DHCP Pool", if (cfg.dhcpStartIp != null) "${cfg.dhcpStartIp} – ${cfg.dhcpEndIp}" else "Unavailable")
                                        AdvRow("WAN Protocol / IP", "${cfg.wanProtocol ?: "Unavailable"} • ${cfg.wanIp ?: "Hidden"}")
                                        AdvRow("Primary / Secondary DNS", "${cfg.primaryDns ?: "Auto"} / ${cfg.secondaryDns ?: "Auto"}")
                                        AdvRow("IPv6", cfg.ipv6Enabled?.let { if (it) "Enabled (${cfg.ipv6Address ?: "Active"})" else "Disabled" } ?: "Unavailable")
                                        AdvRow("UPnP / Firewall", "${cfg.upnpEnabled ?: "Unavailable"} / ${cfg.firewallEnabled ?: "Unavailable"}")
                                        AdvRow("QoS / Parental", "${cfg.qosMode ?: "Unavailable"} / ${cfg.parentalControlsEnabled ?: "Unavailable"}")
                                        AdvRow("Firmware / Uptime", "${cfg.firmwareVersion ?: "Unavailable"} • ${cfg.uptimeText ?: "Unavailable"}")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SapphireCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("DNS, Firewall, UPnP & Access Controls", style = MaterialTheme.typography.titleMedium)
                            }
                            OutlinedTextField(
                                value = primaryDns,
                                onValueChange = { primaryDns = it },
                                label = { Text("Primary DNS (e.g. 1.1.1.1)") },
                                singleLine = true,
                                enabled = supportsWrite,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("advanced_primary_dns_input")
                            )
                            OutlinedTextField(
                                value = secondaryDns,
                                onValueChange = { secondaryDns = it },
                                label = { Text("Secondary DNS (e.g. 9.9.9.9)") },
                                singleLine = true,
                                enabled = supportsWrite,
                                modifier = Modifier.fillMaxWidth()
                            )
                            ToggleRow("UPnP Port Mapping", upnpEnabled, supportsWrite) { upnpEnabled = it }
                            ToggleRow("Stateful SPI Firewall", firewallEnabled, supportsWrite) { firewallEnabled = it }
                            ToggleRow("Parental & Access Schedule", parentalEnabled, supportsWrite) { parentalEnabled = it }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { showApplyDialog = true },
                                    enabled = supportsWrite && sessionState.isSessionActive && !uiState.isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("advanced_apply_button")
                                ) {
                                    Text("Apply & Verify")
                                }
                                OutlinedButton(
                                    onClick = { showRebootDialog = true },
                                    enabled = supportsReboot && sessionState.isSessionActive && !uiState.isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                                    modifier = Modifier.testTag("advanced_reboot_button")
                                ) {
                                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Reboot")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdvRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MonoTextStyle)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
