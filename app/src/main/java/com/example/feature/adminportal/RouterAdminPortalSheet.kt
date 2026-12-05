package com.example.feature.adminportal

import android.net.http.SslError
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.SapphireCard
import com.example.core.domain.model.RouterCredentials
import com.example.core.router.portal.RouterPortalPreset
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusWarning

internal data class HttpAuthPromptState(
    val host: String,
    val realm: String,
    val handler: HttpAuthHandler
)

internal data class SslPromptState(
    val host: String,
    val url: String,
    val primaryError: Int,
    val handler: SslErrorHandler
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BrandPortalPresetsSheet(
    presets: List<RouterPortalPreset>,
    onSelectUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(presets, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) presets
        else presets.filter {
            it.brand.lowercase().contains(q) ||
                it.defaultUrls.any { u -> u.lowercase().contains(q) } ||
                it.notes.lowercase().contains(q)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("admin_portal_presets_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "All Router Admin Portals (${presets.size})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Tap any brand address to open its local configuration panel, or check documented default login hints.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search router brand or IP (e.g. TP-Link, Tenda, 192.168.0.1)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_portal_presets_search")
            )
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { "${it.adapterId}_${it.brand}" }) { preset ->
                    SapphireCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = preset.brand,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                preset.defaultUrls.forEach { url ->
                                    AssistChip(
                                        onClick = {
                                            onSelectUrl(url)
                                            onDismiss()
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Language,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(url, style = MonoTextStyle) }
                                    )
                                }
                            }
                            Text(
                                text = "Default User: ${preset.defaultUsername}  •  Default Pass: ${preset.defaultPasswordHint}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = preset.notes,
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

@Composable
internal fun RouterHttpAuthDialog(
    state: HttpAuthPromptState,
    vaultCredentials: RouterCredentials?,
    onSubmit: (username: String, password: String) -> Unit,
    onDismiss: () -> Unit
) {
    var username by remember(state) { mutableStateOf(vaultCredentials?.username ?: "admin") }
    var password by remember(state) { mutableStateOf(vaultCredentials?.password ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Key, contentDescription = null) },
        title = { Text("Router Authentication Required") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Router at ${state.host} requested HTTP login (${state.realm.ifBlank { "Admin Panel" }}).",
                    style = MaterialTheme.typography.bodySmall
                )
                if (vaultCredentials != null) {
                    OutlinedButton(
                        onClick = {
                            username = vaultCredentials.username
                            password = vaultCredentials.password
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Use Unlocked Vault Credentials")
                    }
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(username, password) }) {
                Text("Sign In")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun LocalSslConsentDialog(
    state: SslPromptState,
    onTrustForSession: () -> Unit,
    onCancel: () -> Unit
) {
    val reasonText = when (state.primaryError) {
        SslError.SSL_UNTRUSTED -> "Self-signed or non-CA router certificate"
        SslError.SSL_IDMISMATCH -> "Router IP/hostname does not match certificate CN"
        SslError.SSL_EXPIRED -> "Router certificate has expired"
        else -> "Certificate could not be verified against Android system CAs"
    }
    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = StatusWarning
            )
        },
        title = { Text("Local Router HTTPS Certificate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Your local router at ${state.host} presented an unverified HTTPS certificate ($reasonText). This is common on ASUS, UniFi, OpenWrt, GL.iNet, and MikroTik local portals.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Proceed only if you are on your own trusted local Wi-Fi network.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusWarning
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onTrustForSession,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Trust Local Router")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun VaultQuickCopyDialog(
    credentials: RouterCredentials?,
    onCopyText: (label: String, value: String) -> Unit,
    onOpenSecurityCenter: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Key, contentDescription = null) },
        title = { Text("Encrypted Vault Quick-Copy") },
        text = {
            if (credentials == null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "No unlocked credentials are currently active in your Keystore vault. Save or unlock your router login in Security Center for one-tap copying.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Gateway ${credentials.gatewayIp} • Tap to copy into router login form:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = { onCopyText("Username", credentials.username) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Copy Username (${credentials.username})")
                    }
                    OutlinedButton(
                        onClick = { onCopyText("Password", credentials.password) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Copy Admin Password")
                    }
                }
            }
        },
        confirmButton = {
            if (credentials == null) {
                Button(onClick = {
                    onDismiss()
                    onOpenSecurityCenter()
                }) {
                    Text("Open Security Center")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
