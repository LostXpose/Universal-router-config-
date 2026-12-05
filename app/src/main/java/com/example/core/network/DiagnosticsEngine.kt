package com.example.core.network

import com.example.core.common.DispatcherProvider
import com.example.core.domain.model.DiagnosticCheckResult
import com.example.core.domain.model.DiagnosticReport
import com.example.core.domain.model.LocalNetworkSnapshot
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

class DiagnosticsEngine(
    private val networkMonitor: NetworkMonitor,
    private val httpClient: OkHttpClient,
    private val dispatchers: DispatcherProvider
) {
    suspend fun runDiagnostics(): DiagnosticReport = withContext(dispatchers.io) {
        val snapshot = networkMonitor.captureSnapshot()
        val checks = mutableListOf<DiagnosticCheckResult>()
        val tips = mutableListOf<String>()

        // 1. Gateway Reachability (TCP 443 / 80 / 53 conservative probe)
        val gatewayResult = checkGatewayReachability(snapshot.gatewayIp)
        checks += gatewayResult
        if (gatewayResult.passed == false) {
            tips += "Verify Wi-Fi association and confirm the router at ${snapshot.gatewayIp ?: "gateway"} is powered on."
        }

        // 2. DNS Resolution Check
        val dnsResult = checkDnsResolution()
        checks += dnsResult
        if (dnsResult.passed == false) {
            tips += "DNS resolution failed. Check router WAN DNS servers or test switching to 1.1.1.1 / 8.8.8.8."
        }

        // 3. Internet Connectivity Check (ConnectivityManager + HTTPS HEAD)
        val internetResult = checkInternetConnectivity(snapshot)
        checks += internetResult
        if (internetResult.passed == false) {
            tips += "Local network is active, but internet reachability failed. Inspect router WAN link or ISP status."
        }

        // 4. Wi-Fi Link Quality Assessment
        val wifiLinkResult = evaluateWifiLink(snapshot)
        checks += wifiLinkResult
        if (wifiLinkResult.passed == false) {
            tips += "Weak Wi-Fi signal (${snapshot.rssiDbm} dBm). Move closer to the router/mesh node or switch to 2.4 GHz for longer range."
        }

        val latencies = checks.mapNotNull { it.latencyMs }
        val avgLatency = if (latencies.isNotEmpty()) latencies.average().toLong() else null

        if (tips.isEmpty()) {
            tips += "Gateway, DNS resolution, and internet connectivity all passed conservative latency checks."
        }

        DiagnosticReport(
            timestampMs = System.currentTimeMillis(),
            networkSsid = snapshot.ssid,
            gatewayIp = snapshot.gatewayIp,
            internetReachable = internetResult.passed == true,
            gatewayReachable = gatewayResult.passed == true,
            dnsResolved = dnsResult.passed == true,
            averageLatencyMs = avgLatency,
            checks = checks,
            troubleshootingTips = tips
        )
    }

    private fun checkGatewayReachability(gatewayIp: String?): DiagnosticCheckResult {
        if (gatewayIp.isNullOrBlank()) {
            return DiagnosticCheckResult(
                name = "Gateway Reachability",
                passed = false,
                summary = "No default gateway IP reported by ConnectivityManager.",
                remediation = "Reconnect to a Wi-Fi network with DHCP enabled."
            )
        }
        val candidatePorts = listOf(443, 80, 53)
        for (port in candidatePorts) {
            val start = System.currentTimeMillis()
            val reachable = try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(gatewayIp, port), 1500)
                    true
                }
            } catch (_: Throwable) {
                false
            }
            if (reachable) {
                val rtt = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                return DiagnosticCheckResult(
                    name = "Gateway Reachability",
                    passed = true,
                    latencyMs = rtt,
                    summary = "Gateway $gatewayIp responded on TCP/$port in ${rtt} ms."
                )
            }
        }
        return DiagnosticCheckResult(
            name = "Gateway Reachability",
            passed = false,
            summary = "Gateway $gatewayIp did not respond on TCP/443, 80, or 53 within 1.5s.",
            remediation = "Router admin ports may be firewalled or device is isolated on a guest VLAN."
        )
    }

    private fun checkDnsResolution(): DiagnosticCheckResult {
        val start = System.currentTimeMillis()
        return try {
            val addresses = InetAddress.getAllByName("connectivitycheck.gstatic.com")
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            if (addresses.isNotEmpty()) {
                DiagnosticCheckResult(
                    name = "DNS Resolution",
                    passed = true,
                    latencyMs = elapsed,
                    summary = "Resolved hostname to ${addresses.first().hostAddress} in ${elapsed} ms."
                )
            } else {
                DiagnosticCheckResult(
                    name = "DNS Resolution",
                    passed = false,
                    summary = "DNS returned empty address list.",
                    remediation = "Verify upstream DNS configuration on the router."
                )
            }
        } catch (t: Throwable) {
            DiagnosticCheckResult(
                name = "DNS Resolution",
                passed = false,
                summary = "DNS lookup failed (${t.javaClass.simpleName}).",
                remediation = "Check WAN connection or DNS server reachability."
            )
        }
    }

    private fun checkInternetConnectivity(snapshot: LocalNetworkSnapshot): DiagnosticCheckResult {
        val start = System.currentTimeMillis()
        return try {
            val request = Request.Builder()
                .url("https://connectivitycheck.gstatic.com/generate_204")
                .head()
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val ok = resp.code in 200..399
                DiagnosticCheckResult(
                    name = "Internet Connectivity",
                    passed = ok,
                    latencyMs = elapsed,
                    summary = if (ok) {
                        "HTTPS check succeeded (HTTP ${resp.code}) in ${elapsed} ms."
                    } else {
                        "Unexpected HTTP ${resp.code} from connectivity endpoint."
                    }
                )
            }
        } catch (t: Throwable) {
            DiagnosticCheckResult(
                name = "Internet Connectivity",
                passed = snapshot.hasInternetValidation,
                summary = if (snapshot.hasInternetValidation) {
                    "Android reports validated internet; direct HTTPS probe timed out (${t.javaClass.simpleName})."
                } else {
                    "Internet unreachable (${t.javaClass.simpleName})."
                },
                remediation = "Check modem/ONT uplink and WAN status on the router."
            )
        }
    }

    private fun evaluateWifiLink(snapshot: LocalNetworkSnapshot): DiagnosticCheckResult {
        if (!snapshot.isWifiTransport) {
            return DiagnosticCheckResult(
                name = "Wi-Fi Signal & Link",
                passed = null,
                summary = "Device is not currently on a Wi-Fi transport."
            )
        }
        val rssi = snapshot.rssiDbm
        val speed = snapshot.linkSpeedMbps
        val freq = snapshot.frequencyMhz
        val band = when {
            freq == null -> "Unknown band"
            freq < 3000 -> "2.4 GHz"
            freq < 5900 -> "5 GHz"
            else -> "6 GHz"
        }
        val healthy = rssi == null || rssi >= -75
        return DiagnosticCheckResult(
            name = "Wi-Fi Signal & Link",
            passed = healthy,
            summary = buildString {
                append("Band: $band")
                rssi?.let { append(" • RSSI: $it dBm") }
                speed?.let { append(" • Link: $it Mbps") }
            },
            remediation = if (!healthy) "Signal is below -75 dBm; consider moving closer or adding a mesh node." else null
        )
    }
}
