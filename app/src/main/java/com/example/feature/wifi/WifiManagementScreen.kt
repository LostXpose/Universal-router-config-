package com.example.feature.wifi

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.EmptyStateCard
import com.example.core.designsystem.components.ErrorBannerCard
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.LoadingPulseCard
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.RouterConfirmationDialog
import com.example.core.designsystem.components.SapphireCard
import com.example.core.designsystem.components.StatusPill
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.RouterCapability
import com.example.core.domain.model.WifiUpdateRequest
import com.example.core.security.SessionAuthState
import com.example.feature.router.RouterControlUiState
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiManagementScreen(
    router: DetectedRouter?,
    adapter: AdapterDescriptor,
    sessionState: SessionAuthState,
    uiState: RouterControlUiState,
    onBack: () -> Unit,
    onLoadWifi: () -> Unit,
    onApplyWifiUpdate: (WifiUpdateRequest) -> Unit,
    onOpenSecurityCenter: () -> Unit,
    onOpenAdminPortal: (String?) -> Unit = {}
) {
    val supportsRead = RouterCapability.READ_WIFI in adapter.supportedReadOperations
    val supportsWrite = RouterCapability.WRITE_WIFI in adapter.supportedWriteOperations

    var selectedBand by remember { mutableStateOf("2.4 GHz") }
    var ssidInput by remember { mutableStateOf("") }
    var passphraseInput by remember { mutableStateOf("") }
    var securityMode by remember { mutableStateOf("WPA2/WPA3") }
    var channelInput by remember { mutableStateOf("Auto") }
    var bandwidthInput by remember { mutableStateOf("80 MHz") }
    var guestEnabled by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(router?.id) {
        if (router != null && supportsRead && sessionState.isSessionActive) {
            onLoadWifi()
        }
    }

    RouterConfirmationDialog(
        visible = showConfirmDialog,
        title = "Apply Wi-Fi Configuration?",
        description = "Send updated $selectedBand settings (SSID: ${ssidInput.ifBlank { "unchanged" }}) to ${adapter.displayName} and run post-write read-back verification?",
        onConfirm = {
            showConfirmDialog = false
            onApplyWifiUpdate(
                WifiUpdateRequest(
                    bandLabel = selectedBand,
                    newSsid = ssidInput.trim().takeIf { it.isNotBlank() },
                    newPassphrase = passphraseInput.takeIf { it.isNotBlank() },
                    securityMode = securityMode,
                    channel = channelInput,
                    bandwidth = bandwidthInput,
                    guestWifiEnabled = guestEnabled
                )
            )
        },
        onDismiss = { showConfirmDialog = false }
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Wi-Fi Management") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("wifi_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onLoadWifi,
                        enabled = !uiState.isBusy,
                        modifier = Modifier.testTag("wifi_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reload Wi-Fi configuration")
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
                    .testTag("wifi_management_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (uiState.isBusy) {
                    item {
                        LoadingPulseCard(
                            title = "Communicating with Router",
                            subtitle = "Querying or verifying Wi-Fi state via ${adapter.displayName}..."
                        )
                    }
                }

                if (!sessionState.isSessionActive) {
                    item {
                        InfoNoticeBanner(
                            title = "Router Session Required",
                            message = "Authenticate in Security Center to read or verify Wi-Fi radio profiles on ${adapter.displayName}.",
                            accent = StatusWarning
                        )
                        Spacer(Modifier.size(8.dp))
                        OutlinedButton(
                            onClick = onOpenSecurityCenter,
                            modifier = Modifier.testTag("wifi_open_auth_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Authenticate Router")
                        }
                    }
                }

                if (!supportsWrite) {
                    item {
                        InfoNoticeBanner(
                            title = "Native API Read-Only for ${adapter.displayName}",
                            message = "${adapter.documentationNotes} Use the built-in Web Admin Panel below to configure SSID, password, guest Wi-Fi, and channels directly on this router.",
                            accent = StatusWarning
                        )
                        Spacer(Modifier.size(8.dp))
                        Button(
                            onClick = { onOpenAdminPortal(router?.managementUrl ?: router?.gatewayIp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wifi_open_admin_portal")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Configure via Router Admin Panel")
                        }
                    }
                }

                uiState.wifiOutcome?.let { outcome ->
                    if (!outcome.isSuccess) {
                        item {
                            ErrorBannerCard(
                                title = outcome.status.label,
                                message = outcome.message,
                                actionLabel = "Retry",
                                onRetry = onLoadWifi
                            )
                        }
                    } else {
                        val bands = outcome.data?.bands.orEmpty()
                        if (bands.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Wifi,
                                    title = "No Wireless Radios Returned",
                                    description = outcome.data?.note ?: "Router did not return wireless radio blocks."
                                )
                            }
                        } else {
                            items(bands) { band ->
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
                                            Text(band.bandLabel, style = MaterialTheme.typography.titleMedium)
                                            StatusPill(
                                                text = if (band.enabled) "Enabled" else "Disabled",
                                                color = if (band.enabled) StatusSuccess else StatusWarning
                                            )
                                        }
                                        Text("SSID: ${band.ssid ?: "Unavailable"}", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "Security: ${band.securityMode ?: "N/A"} • Channel: ${band.channel ?: "Auto"} • Width: ${band.bandwidth ?: "Auto"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                            Text("Radio & Guest Configuration", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("2.4 GHz", "5 GHz", "6 GHz").forEach { band ->
                                    FilterChip(
                                        selected = selectedBand == band,
                                        onClick = { selectedBand = band },
                                        label = { Text(band) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = ssidInput,
                                onValueChange = { ssidInput = it },
                                label = { Text("New SSID") },
                                singleLine = true,
                                enabled = supportsWrite,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_ssid_input")
                            )
                            OutlinedTextField(
                                value = passphraseInput,
                                onValueChange = { passphraseInput = it },
                                label = { Text("Wi-Fi Passphrase (8+ chars)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                enabled = supportsWrite,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_password_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("WPA3-SAE", "WPA2/WPA3", "WPA2-PSK").forEach { mode ->
                                    FilterChip(
                                        selected = securityMode == mode,
                                        onClick = { if (supportsWrite) securityMode = mode },
                                        label = { Text(mode) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = channelInput,
                                    onValueChange = { channelInput = it },
                                    label = { Text("Channel") },
                                    singleLine = true,
                                    enabled = supportsWrite,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = bandwidthInput,
                                    onValueChange = { bandwidthInput = it },
                                    label = { Text("Bandwidth") },
                                    singleLine = true,
                                    enabled = supportsWrite,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Guest Wi-Fi Network", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = guestEnabled,
                                    onCheckedChange = { guestEnabled = it },
                                    enabled = RouterCapability.WRITE_GUEST_WIFI in adapter.supportedWriteOperations
                                )
                            }
                            Button(
                                onClick = { showConfirmDialog = true },
                                enabled = supportsWrite && sessionState.isSessionActive && !uiState.isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_apply_button")
                            ) {
                                Text("Review & Apply Wi-Fi Changes")
                            }
                        }
                    }
                }
            }
        }
    }
}
