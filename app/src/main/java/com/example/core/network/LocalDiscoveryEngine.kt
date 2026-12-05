package com.example.core.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.core.common.DispatcherProvider
import com.example.core.common.SecureLogger
import com.example.core.domain.model.ConnectionType
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.DeviceSource
import com.example.core.domain.model.LocalNetworkSnapshot
import com.example.core.domain.model.RouterDevice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class LocalDiscoveryResult(
    val snapshot: LocalNetworkSnapshot,
    val detectedRouter: DetectedRouter?,
    val localDevices: List<RouterDevice>,
    val mdnsServices: List<String>,
    val ssdpLocations: List<String>,
    val arpAccessible: Boolean,
    val limitationNotes: List<String>,
    val completedAtMs: Long = System.currentTimeMillis()
)

class LocalDiscoveryEngine(
    private val context: Context,
    private val networkMonitor: NetworkMonitor,
    private val httpClient: OkHttpClient,
    private val dispatchers: DispatcherProvider
) {
    private val scanMutex = Mutex()

    suspend fun discover(timeoutSeconds: Int = 6): LocalDiscoveryResult = scanMutex.withLock {
        withContext(dispatchers.io) {
            val snapshot = networkMonitor.captureSnapshot()
            val limitations = mutableListOf<String>()
            snapshot.restrictionsNote?.let { limitations += it }

            if (!snapshot.isConnected || snapshot.gatewayIp.isNullOrBlank()) {
                return@withContext LocalDiscoveryResult(
                    snapshot = snapshot,
                    detectedRouter = null,
                    localDevices = emptyList(),
                    mdnsServices = emptyList(),
                    ssdpLocations = emptyList(),
                    arpAccessible = false,
                    limitationNotes = limitations + "No active local gateway found to probe."
                )
            }

            val gatewayIp = snapshot.gatewayIp
            val timeoutMs = (timeoutSeconds.coerceIn(2, 15)) * 1000L

            val result = withTimeoutOrNull(timeoutMs) {
                val httpProbe = probeGatewayHttp(gatewayIp)
                val ssdpLocations = discoverSsdpLocations(timeoutMs = 1800)
                val upnpInfo = fetchUpnpRootDevice(ssdpLocations.firstOrNull { it.contains(gatewayIp) } ?: ssdpLocations.firstOrNull())
                val mdnsServices = discoverMdnsServices(timeoutMs = 1500)
                val (arpDevices, arpAccessible) = readArpNeighbors(gatewayIp)

                if (!arpAccessible) {
                    limitations += "Android 10+ restricts direct /proc/net/arp neighbor table access; local neighbor counts require router-reported client APIs."
                }

                val signals = RouterFingerprintSignals(
                    gatewayIp = gatewayIp,
                    gatewayMac = snapshot.gatewayMac,
                    serverBanner = httpProbe.serverBanner,
                    wwwAuthenticateHeader = httpProbe.wwwAuthHeader,
                    htmlTitle = httpProbe.htmlTitle,
                    upnpFriendlyName = upnpInfo?.friendlyName,
                    upnpManufacturer = upnpInfo?.manufacturer,
                    upnpModelName = upnpInfo?.modelName,
                    upnpModelNumber = upnpInfo?.modelNumber,
                    upnpModelDescription = upnpInfo?.modelDescription,
                    mdnsServiceNames = mdnsServices,
                    supportsHttps = httpProbe.supportsHttps,
                    preferredManagementUrl = httpProbe.preferredManagementUrl
                )

                val router = RouterClassifier.classify(signals)
                val combinedDevices = buildLocalDeviceList(snapshot, arpDevices, router)

                LocalDiscoveryResult(
                    snapshot = snapshot,
                    detectedRouter = router,
                    localDevices = combinedDevices,
                    mdnsServices = mdnsServices,
                    ssdpLocations = ssdpLocations,
                    arpAccessible = arpAccessible,
                    limitationNotes = limitations
                )
            }

            result ?: LocalDiscoveryResult(
                snapshot = snapshot,
                detectedRouter = RouterClassifier.classify(
                    RouterFingerprintSignals(
                        gatewayIp = gatewayIp,
                        gatewayMac = snapshot.gatewayMac
                    )
                ),
                localDevices = emptyList(),
                mdnsServices = emptyList(),
                ssdpLocations = emptyList(),
                arpAccessible = false,
                limitationNotes = limitations + "Discovery reached configured ${timeoutSeconds}s timeout; partial gateway data returned."
            )
        }
    }

    private data class GatewayHttpProbe(
        val serverBanner: String? = null,
        val wwwAuthHeader: String? = null,
        val htmlTitle: String? = null,
        val supportsHttps: Boolean = false,
        val preferredManagementUrl: String? = null
    )

    private fun probeGatewayHttp(gatewayIp: String): GatewayHttpProbe {
        var supportsHttps = false
        var serverHeader: String? = null
        var wwwAuth: String? = null
        var title: String? = null
        var preferredUrl: String? = null

        val httpsOpen = isTcpPortOpen(gatewayIp, 443, 1200)
        if (httpsOpen) {
            preferredUrl = "https://$gatewayIp"
            runCatching {
                val request = Request.Builder()
                    .url("https://$gatewayIp/")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    supportsHttps = true
                    serverHeader = resp.header("Server")
                    wwwAuth = resp.header("WWW-Authenticate")
                    val body = resp.body?.string()?.take(4096)
                    title = extractHtmlTitle(body)
                }
            }.onFailure {
                SecureLogger.d("LocalDiscovery", "HTTPS probe failed TLS verification or timed out on $gatewayIp: ${it.javaClass.simpleName}")
            }
        }

        // Probe local LAN HTTP port 80 / 8080 (read-only banner peek, no credentials sent)
        if (serverHeader == null && com.example.core.router.portal.AdminPanelUrlValidator.isLocalRouterHost(gatewayIp)) {
            val httpPorts = listOf(80, 8080)
            for (port in httpPorts) {
                if (isTcpPortOpen(gatewayIp, port, 1000)) {
                    val peek = peekLocalHttpBanner(gatewayIp, port)
                    if (preferredUrl == null || !supportsHttps) {
                        preferredUrl = if (port == 80) "http://$gatewayIp" else "http://$gatewayIp:$port"
                    }
                    if (peek != null) {
                        serverHeader = peek.serverBanner ?: serverHeader
                        wwwAuth = peek.wwwAuthHeader ?: wwwAuth
                        title = peek.htmlTitle ?: title
                    }
                    break
                }
            }
            if (preferredUrl == null && isTcpPortOpen(gatewayIp, 8443, 900)) {
                preferredUrl = "https://$gatewayIp:8443"
                supportsHttps = true
            }
        }

        return GatewayHttpProbe(
            serverBanner = serverHeader,
            wwwAuthHeader = wwwAuth,
            htmlTitle = title,
            supportsHttps = supportsHttps,
            preferredManagementUrl = preferredUrl ?: "http://$gatewayIp"
        )
    }

    private fun peekLocalHttpBanner(host: String, port: Int): GatewayHttpProbe? {
        return runCatching {
            Socket().use { socket ->
                socket.soTimeout = 1200
                socket.connect(InetSocketAddress(host, port), 1000)
                val out = socket.getOutputStream()
                val req = "GET / HTTP/1.0\r\nHost: $host\r\nConnection: close\r\n\r\n"
                out.write(req.toByteArray(Charsets.US_ASCII))
                out.flush()
                val buffer = ByteArray(4096)
                val readCount = socket.getInputStream().read(buffer)
                if (readCount <= 0) return null
                val raw = String(buffer, 0, readCount, Charsets.UTF_8)
                val headerBlock = raw.substringBefore("\r\n\r\n")
                val server = headerBlock.lines()
                    .firstOrNull { it.startsWith("Server:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim()
                val wwwAuth = headerBlock.lines()
                    .firstOrNull { it.startsWith("WWW-Authenticate:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim()
                val title = extractHtmlTitle(raw)
                GatewayHttpProbe(
                    serverBanner = server,
                    wwwAuthHeader = wwwAuth,
                    htmlTitle = title,
                    supportsHttps = false
                )
            }
        }.getOrNull()
    }

    private fun isTcpPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun extractHtmlTitle(html: String?): String? {
        if (html.isNullOrBlank()) return null
        val match = Regex("(?is)<title>(.*?)</title>").find(html) ?: return null
        return match.groupValues.getOrNull(1)?.trim()?.take(80)?.takeIf { it.isNotBlank() }
    }

    private fun discoverSsdpLocations(timeoutMs: Int): List<String> {
        val locations = linkedSetOf<String>()
        return try {
            val payload = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 1\r\n" +
                    "ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII)

            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val group = InetAddress.getByName("239.255.255.250")
                socket.send(DatagramPacket(payload, payload.size, group, 1900))
                val buffer = ByteArray(2048)
                val deadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < deadline && locations.size < 5) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    runCatching {
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val locLine = text.lines().firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                        val loc = locLine?.substringAfter(":")?.trim()
                        if (!loc.isNullOrBlank() && loc.startsWith("https://", ignoreCase = true)) {
                            locations += loc
                        }
                    }.onFailure {
                        break
                    }
                }
            }
            locations.toList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private data class UpnpDeviceMeta(
        val friendlyName: String?,
        val manufacturer: String?,
        val modelName: String?,
        val modelNumber: String?,
        val modelDescription: String?
    )

    private fun fetchUpnpRootDevice(locationUrl: String?): UpnpDeviceMeta? {
        if (locationUrl.isNullOrBlank() || !locationUrl.startsWith("https://", ignoreCase = true)) return null
        return runCatching {
            val req = Request.Builder().url(locationUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val xml = resp.body?.string()?.take(16384) ?: return null
                UpnpDeviceMeta(
                    friendlyName = extractXmlTag(xml, "friendlyName"),
                    manufacturer = extractXmlTag(xml, "manufacturer"),
                    modelName = extractXmlTag(xml, "modelName"),
                    modelNumber = extractXmlTag(xml, "modelNumber"),
                    modelDescription = extractXmlTag(xml, "modelDescription")
                )
            }
        }.getOrNull()
    }

    private fun extractXmlTag(xml: String, tag: String): String? {
        val regex = Regex("(?is)<$tag>(.*?)</$tag>")
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private suspend fun discoverMdnsServices(timeoutMs: Long): List<String> {
        val nsdManager = runCatching {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return emptyList()

        val found = linkedSetOf<String>()
        val done = CompletableDeferred<Unit>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String?) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                val name = service.serviceName?.trim()
                if (!name.isNullOrBlank()) {
                    synchronized(found) { found += name }
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String?) {
                done.complete(Unit)
            }
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                done.complete(Unit)
            }
            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
                done.complete(Unit)
            }
        }

        return try {
            nsdManager.discoverServices("_http._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
            withTimeoutOrNull(timeoutMs) { done.await() }
            runCatching { nsdManager.stopServiceDiscovery(listener) }
            synchronized(found) { found.toList() }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun readArpNeighbors(gatewayIp: String): Pair<List<RouterDevice>, Boolean> {
        return try {
            val file = java.io.File("/proc/net/arp")
            if (!file.exists() || !file.canRead()) {
                return emptyList<RouterDevice>() to false
            }
            val devices = mutableListOf<RouterDevice>()
            file.useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4) {
                        val ip = cols[0]
                        val mac = OuiDatabase.normalizeMac(cols[3])
                        if (mac != null && mac != "00:00:00:00:00:00") {
                            devices += RouterDevice(
                                id = "arp_${ip}_$mac",
                                name = if (ip == gatewayIp) "Default Gateway" else null,
                                ipAddress = ip,
                                macAddress = mac,
                                manufacturer = OuiDatabase.lookupVendor(mac),
                                connectionType = ConnectionType.UNKNOWN,
                                isOnline = true,
                                source = DeviceSource.LOCAL_DISCOVERY
                            )
                        }
                    }
                }
            }
            devices to true
        } catch (_: Throwable) {
            emptyList<RouterDevice>() to false
        }
    }

    private fun buildLocalDeviceList(
        snapshot: LocalNetworkSnapshot,
        arpDevices: List<RouterDevice>,
        router: DetectedRouter
    ): List<RouterDevice> {
        val result = linkedMapOf<String, RouterDevice>()
        snapshot.localIpv4?.let { localIp ->
            result[localIp] = RouterDevice(
                id = "self_$localIp",
                name = "This Android Device",
                ipAddress = localIp,
                macAddress = null,
                manufacturer = android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
                connectionType = inferConnectionType(snapshot.frequencyMhz),
                isOnline = true,
                source = DeviceSource.LOCAL_DISCOVERY,
                signalStrengthDbm = snapshot.rssiDbm
            )
        }
        snapshot.gatewayIp?.let { gw ->
            result[gw] = RouterDevice(
                id = "gw_$gw",
                name = listOfNotNull(router.brand, router.model).joinToString(" ").ifBlank { "Default Gateway" },
                ipAddress = gw,
                macAddress = router.macAddress,
                manufacturer = router.manufacturerFromOui ?: router.brand,
                connectionType = ConnectionType.ETHERNET,
                isOnline = true,
                source = DeviceSource.LOCAL_DISCOVERY
            )
        }
        for (dev in arpDevices) {
            val key = dev.ipAddress ?: dev.id
            if (!result.containsKey(key)) {
                result[key] = dev
            }
        }
        return result.values.toList()
    }

    private fun inferConnectionType(freqMhz: Int?): ConnectionType = when {
        freqMhz == null -> ConnectionType.UNKNOWN
        freqMhz in 2400..2500 -> ConnectionType.WIFI_2_4_GHZ
        freqMhz in 4900..5900 -> ConnectionType.WIFI_5_GHZ
        freqMhz > 5925 -> ConnectionType.WIFI_6_GHZ
        else -> ConnectionType.UNKNOWN
    }
}
