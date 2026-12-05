package com.example.feature.diagnostics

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.EmptyStateCard
import com.example.core.designsystem.components.ErrorBannerCard
import com.example.core.designsystem.components.InfoNoticeBanner
import com.example.core.designsystem.components.LoadingPulseCard
import com.example.core.designsystem.components.ResponsiveContentContainer
import com.example.core.designsystem.components.SapphireCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.domain.model.DiagnosticReport
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.text.DateFormat
import java.util.Date

@Composable
fun DiagnosticsScreen(
    uiState: DiagnosticsUiState,
    history: List<DiagnosticReport>,
    onRunDiagnostics: () -> Unit,
    onClearHistory: () -> Unit
) {
    ResponsiveContentContainer(modifier = Modifier.fillMaxSize()) { _ ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("diagnostics_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "Network Diagnostics",
                    subtitle = "Safe gateway reachability, DNS resolution, latency & internet check",
                    trailing = {
                        Button(
                            onClick = onRunDiagnostics,
                            enabled = !uiState.isRunning,
                            modifier = Modifier.testTag("diagnostics_run_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Run Suite")
                        }
                    }
                )
            }

            if (uiState.isRunning) {
                item {
                    LoadingPulseCard(
                        title = "Running Safe Diagnostics",
                        subtitle = "Measuring gateway reachability, DNS lookup, and HTTPS internet validation..."
                    )
                }
            }

            uiState.errorMessage?.let { err ->
                item {
                    ErrorBannerCard(
                        title = "Diagnostics Failed",
                        message = err,
                        actionLabel = "Retry",
                        onRetry = onRunDiagnostics
                    )
                }
            }

            val report = uiState.latestReport ?: history.firstOrNull()
            if (report == null && !uiState.isRunning) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.NetworkCheck,
                        title = "No Diagnostic Runs Yet",
                        description = "Run a non-intrusive diagnostic check to measure gateway latency, DNS resolution, and WAN reachability.",
                        actionLabel = "Run Diagnostics",
                        onAction = onRunDiagnostics
                    )
                }
            } else if (report != null) {
                item {
                    SapphireCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Latest Report", style = MaterialTheme.typography.titleMedium)
                                StatusPill(
                                    text = report.averageLatencyMs?.let { "Avg ${it} ms" } ?: "Complete",
                                    color = if (report.internetReachable && report.gatewayReachable) StatusSuccess else StatusWarning
                                )
                            }
                            Text(
                                text = "SSID: ${report.networkSsid ?: "Unavailable"}  •  Gateway: ${report.gatewayIp ?: "None"}",
                                style = MonoTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            report.checks.forEach { check ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = when (check.passed) {
                                            true -> Icons.Rounded.CheckCircle
                                            false -> Icons.Rounded.ErrorOutline
                                            null -> Icons.Rounded.HelpOutline
                                        },
                                        contentDescription = null,
                                        tint = when (check.passed) {
                                            true -> StatusSuccess
                                            false -> StatusError
                                            null -> StatusInfo
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(check.name, style = MaterialTheme.typography.titleSmall)
                                            check.latencyMs?.let {
                                                Text("${it} ms", style = MonoTextStyle, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Text(
                                            text = check.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        check.remediation?.let { rem ->
                                            Text(
                                                text = "Tip: $rem",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = StatusWarning
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (report.troubleshootingTips.isNotEmpty()) {
                    item {
                        InfoNoticeBanner(
                            title = "Connection Troubleshooting",
                            message = report.troubleshootingTips.joinToString("\n• ", prefix = "• ")
                        )
                    }
                }
            }

            if (history.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Diagnostic History (${history.size})",
                        subtitle = "Persisted locally via Room",
                        trailing = {
                            IconButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("diagnostics_clear_history")
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear diagnostic history")
                            }
                        }
                    )
                }

                items(history, key = { "${it.id}_${it.timestampMs}" }) { past ->
                    SapphireCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                        .format(Date(past.timestampMs)),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "GW: ${if (past.gatewayReachable) "OK" else "Fail"} • DNS: ${if (past.dnsResolved) "OK" else "Fail"} • Net: ${if (past.internetReachable) "OK" else "Fail"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = past.averageLatencyMs?.let { "${it} ms" } ?: "--",
                                style = MonoTextStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
