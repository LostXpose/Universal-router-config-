package com.example.feature.security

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.database.AppPreferences
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.RouterConfirmationDialog
import com.example.core.designsystem.components.SapphireCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.domain.model.DetectedRouter
import com.example.core.security.SessionAuthState
import com.example.feature.router.RouterControlUiState
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.text.DateFormat
import java.util.Date

@Composable
fun SecurityCenterScreen(
    router: DetectedRouter?,
    gatewayIp: String?,
    sessionState: SessionAuthState,
    preferences: AppPreferences,
    uiState: RouterControlUiState,
    hasWifiPermission: Boolean,
    onAuthenticate: (gatewayIp: String, username: String, password: String, port: Int) -> Unit,
    onLockSession: () -> Unit,
    onClearCredentials: () -> Unit,
    onSavePortalCredentials: (gatewayIp: String, username: String, password: String, port: Int) -> Unit = { _, _, _, _ -> },
    onOpenAdminPortal: (String?) -> Unit = {}
) {
    var gatewayInput by remember(gatewayIp) { mutableStateOf(gatewayIp.orEmpty()) }
    var usernameInput by remember { mutableStateOf("root") }
    var passwordInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf("443") }
    var showClearDialog by remember { mutableStateOf(false) }

    RouterConfirmationDialog(
        visible = showClearDialog,
        title = "Clear Encrypted Vault?",
        description = "Delete all encrypted router credentials stored in Android Keystore on this device?",
        confirmLabel = "Delete Credentials",
        isDestructive = true,
        onConfirm = {
            showClearDialog = false
            onClearCredentials()
        },
        onDismiss = { showClearDialog = false }
    )

    ResponsiveContentContainer(modifier = Modifier.fillMaxSize()) { _ ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("security_center_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "Security Center",
                    subtitle = "Android Keystore vault, TLS validation & session controls"
                )
            }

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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Security Posture", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusPill(
                                text = if (sessionState.isSessionActive) "Session Active" else "Locked",
                                color = if (sessionState.isSessionActive) StatusSuccess else StatusWarning
                            )
                        }
                        SecurityCheckLine(
                            "Credential Encryption",
                            if (sessionState.keystoreBacked) "Android Keystore AES-256-GCM active" else "AES-256-GCM fallback"
                        )
                        SecurityCheckLine(
                            "HTTPS Certificate Validation",
                            if (preferences.strictHttpsOnly) "Strict system TrustManager (TLS verification enforced)" else "Strict TLS enforced"
                        )
                        SecurityCheckLine(
                            "Plaintext Passwords",
                            "Zero plaintext storage; passwords redacted in SecureLogger"
                        )
                        SecurityCheckLine(
                            "Session Timeout",
                            "${preferences.sessionTimeoutMinutes} min auto-lock" +
                                (sessionState.sessionExpiresAtMs?.let {
                                    " (expires ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it))})"
                                } ?: "")
                        )
                        SecurityCheckLine(
                            "Wi-Fi SSID Permission",
                            if (hasWifiPermission) "Granted (foreground only)" else "Not granted (privacy-restricted mode)"
                        )
                    }
                }
            }

            item {
                SapphireCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Router Admin Authentication", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Authenticates over HTTPS against your router's documented API and encrypts credentials with Android Keystore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = gatewayInput,
                            onValueChange = { gatewayInput = it },
                            label = { Text("Router Gateway IP (e.g. 192.168.1.1)") },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_gateway_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = usernameInput,
                                onValueChange = { usernameInput = it },
                                label = { Text("Admin Username") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("security_username_input")
                            )
                            OutlinedTextField(
                                value = portInput,
                                onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                                label = { Text("HTTPS Port") },
                                singleLine = true,
                                modifier = Modifier.weight(0.55f)
                            )
                        }
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text("Admin Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_password_input")
                        )

                        Button(
                            onClick = {
                                val port = portInput.toIntOrNull()?.coerceIn(1, 65535) ?: 443
                                onAuthenticate(gatewayInput, usernameInput, passwordInput, port)
                                passwordInput = ""
                            },
                            enabled = gatewayInput.isNotBlank() && passwordInput.isNotBlank() && !uiState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_login_button")
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Verify API & Unlock Session")
                        }

                        OutlinedButton(
                            onClick = {
                                val port = portInput.toIntOrNull()?.coerceIn(1, 65535) ?: 80
                                onSavePortalCredentials(gatewayInput, usernameInput, passwordInput, port)
                                passwordInput = ""
                            },
                            enabled = gatewayInput.isNotBlank() && passwordInput.isNotBlank() && !uiState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_save_portal_vault_button")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Save in Vault for Web Admin Panel")
                        }

                        OutlinedButton(
                            onClick = { onOpenAdminPortal(router?.managementUrl ?: gatewayInput.takeIf { it.isNotBlank() }) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_open_admin_portal_button")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Open Router Web Admin Panel")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLockSession,
                                enabled = sessionState.isSessionActive,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("security_lock_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Lock Session")
                            }
                            OutlinedButton(
                                onClick = { showClearDialog = true },
                                enabled = sessionState.hasStoredCredentials,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("security_clear_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Clear Vault")
                            }
                        }
                    }
                }
            }

            item {
                InfoNoticeBanner(
                    title = "Zero Bypass Policy",
                    message = "This app never bypasses router authentication, never disables TLS certificate verification, and requires explicit confirmation before applying any router change. Detected adapter: ${router?.adapterId ?: "generic"}."
                )
            }
        }
    }
}

@Composable
private fun SecurityCheckLine(label: String, detail: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = StatusSuccess,
            modifier = Modifier.size(18.dp)
        )
        Column {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
