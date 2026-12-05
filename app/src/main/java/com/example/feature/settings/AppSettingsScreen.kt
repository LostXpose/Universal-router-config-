package com.example.feature.settings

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
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.database.AppPreferences
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.SapphireCard
import com.example.ui.theme.AppThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    preferences: AppPreferences,
    onBack: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDiscoveryTimeoutChange: (Int) -> Unit,
    onSessionTimeoutChange: (Int) -> Unit,
    onStrictHttpsChange: (Boolean) -> Unit,
    onAutoVerifyChange: (Boolean) -> Unit,
    onReplayOnboarding: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Application Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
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
                    .testTag("app_settings_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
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
                                Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = preferences.themeMode == mode,
                                        onClick = { onThemeModeChange(mode) },
                                        label = {
                                            Text(
                                                when (mode) {
                                                    AppThemeMode.SYSTEM -> "System"
                                                    AppThemeMode.LIGHT -> "Light"
                                                    AppThemeMode.DARK -> "Dark"
                                                }
                                            )
                                        },
                                        modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Material You Dynamic Color", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Blend wallpaper colors on Android 12+ (off = signature sapphire theme)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = preferences.dynamicColor,
                                    onCheckedChange = onDynamicColorChange,
                                    modifier = Modifier.testTag("settings_dynamic_color_switch")
                                )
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
                                Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Discovery & Session Timeouts", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Discovery Timeout: ${preferences.discoveryTimeoutSeconds} seconds",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = preferences.discoveryTimeoutSeconds.toFloat(),
                                onValueChange = { onDiscoveryTimeoutChange(it.roundToInt()) },
                                valueRange = 2f..15f,
                                steps = 12
                            )
                            Text(
                                text = "Vault Session Timeout: ${preferences.sessionTimeoutMinutes} minutes",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(5, 15, 30, 60).forEach { mins ->
                                    FilterChip(
                                        selected = preferences.sessionTimeoutMinutes == mins,
                                        onClick = { onSessionTimeoutChange(mins) },
                                        label = { Text("${mins}m") }
                                    )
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
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Verification & Safety Defaults", style = MaterialTheme.typography.titleMedium)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Strict HTTPS Certificate Validation", style = MaterialTheme.typography.bodyMedium)
                                    Text("Never bypass TLS validation for router calls", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = preferences.strictHttpsOnly,
                                    onCheckedChange = onStrictHttpsChange
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Read-Back Verification After Writes", style = MaterialTheme.typography.bodyMedium)
                                    Text("Only report Success after reading updated state", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = preferences.autoVerifyAfterWrite,
                                    onCheckedChange = onAutoVerifyChange
                                )
                            }
                            OutlinedButton(
                                onClick = onReplayOnboarding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_replay_onboarding")
                            ) {
                                Icon(Icons.Rounded.Replay, contentDescription = null)
                                Text("  Review Onboarding & Permissions")
                            }
                        }
                    }
                }
            }
        }
    }
}
