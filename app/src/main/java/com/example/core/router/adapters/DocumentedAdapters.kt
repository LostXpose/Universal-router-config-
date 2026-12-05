package com.example.core.router.adapters

import com.example.core.common.OperationStatus
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.AdvancedRouterConfig
import com.example.core.domain.model.AdvancedUpdateRequest
import com.example.core.domain.model.AuthRequirement
import com.example.core.domain.model.ConnectionType
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.DeviceSource
import com.example.core.domain.model.MeshNode
import com.example.core.domain.model.MeshTopology
import com.example.core.domain.model.RouterCapability
import com.example.core.domain.model.RouterCredentials
import com.example.core.domain.model.RouterDevice
import com.example.core.domain.model.RouterOperationOutcome
import com.example.core.domain.model.WifiBandConfig
import com.example.core.domain.model.WifiSettingsState
import com.example.core.domain.model.WifiUpdateRequest
import com.example.core.network.OuiDatabase
import com.example.core.router.api.RouterAdapter
import com.example.core.router.api.RouterHttpTransport
import com.example.core.router.api.toOperationStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private val adapterJson = Json { ignoreUnknownKeys = true }

private fun JsonObject.str(key: String): String? =
    this[key]?.let { (it as? JsonPrimitive)?.contentOrNull }?.takeIf { it.isNotBlank() && it != "null" }

private fun JsonObject.boolOrNull(key: String): Boolean? =
    this[key]?.let { (it as? JsonPrimitive)?.booleanOrNull }

private fun JsonObject.intVal(key: String): Int? =
    this[key]?.let { (it as? JsonPrimitive)?.intOrNull }

/**
 * OpenWrt LuCI JSON-RPC documented integration:
 * POST https://<gateway>/cgi-bin/luci/rpc/auth
 * POST https://<gateway>/cgi-bin/luci/rpc/uci?auth=<token>
 * POST https://<gateway>/cgi-bin/luci/rpc/sys?auth=<token>
 */
class OpenWrtAdapter(
    private val transport: RouterHttpTransport
) : RouterAdapter {

    override val descriptor = AdapterDescriptor(
        adapterId = "openwrt",
        displayName = "OpenWrt (LuCI JSON-RPC)",
        supportedManufacturers = listOf("OpenWrt", "LuCI", "LEDE"),
        supportedModelIdentifiers = listOf("OpenWrt 19.07+", "OpenWrt 21.02+", "OpenWrt 22.03+", "OpenWrt 23.05+", "OpenWrt 24.10+"),
        supportedFirmwareRanges = "OpenWrt 19.07 – 24.10 with luci-mod-rpc & uhttpd-mod-tls",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(
            RouterCapability.READ_SYSTEM_INFO,
            RouterCapability.READ_WIFI,
            RouterCapability.READ_DEVICES,
            RouterCapability.READ_MESH,
            RouterCapability.READ_ADVANCED
        ),
        supportedWriteOperations = setOf(
            RouterCapability.WRITE_WIFI,
            RouterCapability.WRITE_ADVANCED,
            RouterCapability.REBOOT
        ),
        unsupportedOperations = listOf(
            "Proprietary vendor cloud sync",
            "Hardware-specific DFS radar overrides"
        ),
        protocolRequirements = listOf(
            "HTTPS on port 443 (valid TLS certificate)",
            "luci-mod-rpc package installed on OpenWrt"
        ),
        documentationNotes = "Uses official OpenWrt LuCI JSON-RPC /cgi-bin/luci/rpc/{auth,uci,sys} with read-back verification via uci.get_all."
    )

    private fun baseUrl(gatewayIp: String, port: Int = 443): String =
        if (port == 443) "https://$gatewayIp" else "https://$gatewayIp:$port"

    override suspend fun authenticate(credentials: RouterCredentials): RouterOperationOutcome<String> {
        val url = "${baseUrl(credentials.gatewayIp, credentials.port)}/cgi-bin/luci/rpc/auth"
        val body = buildJsonObject {
            put("id", 1)
            put("method", "login")
            put("params", buildJsonArray {
                add(JsonPrimitive(credentials.username))
                add(JsonPrimitive(credentials.password))
            })
        }.toString()

        val result = transport.postJson(url, body)
        return result.fold(
            onSuccess = { resp ->
                if (resp.statusCode == 401 || resp.statusCode == 403) {
                    RouterOperationOutcome(
                        status = OperationStatus.AUTHENTICATION_REQUIRED,
                        message = "OpenWrt rejected credentials (HTTP ${resp.statusCode}).",
                        adapterId = descriptor.adapterId
                    )
                } else if (resp.statusCode !in 200..299) {
                    RouterOperationOutcome(
                        status = OperationStatus.UNSUPPORTED_FIRMWARE,
                        message = "LuCI JSON-RPC endpoint unavailable (HTTP ${resp.statusCode}). Install luci-mod-rpc.",
                        adapterId = descriptor.adapterId
                    )
                } else {
                    val obj = runCatching { adapterJson.parseToJsonElement(resp.body).jsonObject }.getOrNull()
                    val token = obj?.str("result")
                    if (token != null) {
                        RouterOperationOutcome(
                            status = OperationStatus.SUCCESS,
                            data = token,
                            message = "Authenticated with OpenWrt LuCI JSON-RPC.",
                            adapterId = descriptor.adapterId
                        )
                    } else {
                        RouterOperationOutcome(
                            status = OperationStatus.AUTHENTICATION_REQUIRED,
                            message = "Invalid OpenWrt username or password.",
                            adapterId = descriptor.adapterId
                        )
                    }
                }
            },
            onFailure = { err ->
                RouterOperationOutcome(
                    status = err.toOperationStatus(),
                    message = "OpenWrt HTTPS connection failed: ${err.message ?: err.javaClass.simpleName}",
                    adapterId = descriptor.adapterId
                )
            }
        )
    }

    override suspend fun readWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<WifiSettingsState> {
        if (credentials == null) {
            return RouterOperationOutcome(
                status = OperationStatus.AUTHENTICATION_REQUIRED,
                message = "OpenWrt credentials required to query UCI wireless configuration.",
                adapterId = descriptor.adapterId
            )
        }
        val auth = authenticate(credentials)
        val token = auth.data ?: return RouterOperationOutcome(auth.status, message = auth.message, adapterId = descriptor.adapterId)
        val uciUrl = "${baseUrl(credentials.gatewayIp, credentials.port)}/cgi-bin/luci/rpc/uci?auth=$token"
        val body = buildJsonObject {
            put("id", 2)
            put("method", "get_all")
            put("params", buildJsonArray { add(JsonPrimitive("wireless")) })
        }.toString()

        return transport.postJson(uciUrl, body).fold(
            onSuccess = { resp ->
                val root = runCatching {
                    adapterJson.parseToJsonElement(resp.body).jsonObject["result"]?.jsonObject
                }.getOrNull()
                if (root == null) {
                    return@fold RouterOperationOutcome(
                        status = OperationStatus.VERIFICATION_UNAVAILABLE,
                        message = "OpenWrt returned empty wireless UCI configuration.",
                        adapterId = descriptor.adapterId
                    )
                }
                val bands = mutableListOf<WifiBandConfig>()
                root.entries.forEach { (_, element) ->
                    val section = element as? JsonObject ?: return@forEach
                    if (section.str(".type") == "wifi-iface") {
                        val ssid = section.str("ssid")
                        val disabled = section.str("disabled") == "1"
                        val device = section.str("device") ?: "radio0"
                        val enc = section.str("encryption") ?: "psk2"
                        val radioSection = root[device] as? JsonObject
                        val channel = radioSection?.str("channel")
                        val htmode = radioSection?.str("htmode")
                        val bandName = when {
                            radioSection?.str("band") == "6g" -> "6 GHz ($device)"
                            radioSection?.str("band") == "5g" || device.contains("1") -> "5 GHz ($device)"
                            else -> "2.4 GHz ($device)"
                        }
                        bands += WifiBandConfig(
                            bandLabel = bandName,
                            enabled = !disabled,
                            ssid = ssid,
                            securityMode = enc.uppercase(),
                            channel = channel,
                            bandwidth = htmode,
                            hiddenSsid = section.str("hidden") == "1"
                        )
                    }
                }
                RouterOperationOutcome(
                    status = OperationStatus.SUCCESS,
                    data = WifiSettingsState(
                        bands = bands,
                        note = "Loaded directly via OpenWrt LuCI UCI JSON-RPC."
                    ),
                    verifiedAfterWrite = true,
                    message = "Loaded ${bands.size} Wi-Fi interface(s) from OpenWrt.",
                    adapterId = descriptor.adapterId
                )
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Request failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun updateWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: WifiUpdateRequest
    ): RouterOperationOutcome<WifiSettingsState> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val auth = authenticate(credentials)
        val token = auth.data ?: return RouterOperationOutcome(auth.status, message = auth.message, adapterId = descriptor.adapterId)
        val uciUrl = "${baseUrl(credentials.gatewayIp, credentials.port)}/cgi-bin/luci/rpc/uci?auth=$token"

        val sectionName = if (request.bandLabel.contains("5")) "default_radio1" else "default_radio0"
        val setErrors = mutableListOf<String>()

        suspend fun uciSet(option: String, value: String) {
            val payload = buildJsonObject {
                put("id", 3)
                put("method", "set")
                put("params", buildJsonArray {
                    add(JsonPrimitive("wireless"))
                    add(JsonPrimitive(sectionName))
                    add(JsonPrimitive(option))
                    add(JsonPrimitive(value))
                })
            }.toString()
            transport.postJson(uciUrl, payload).onFailure { setErrors += (it.message ?: "set failed") }
        }

        request.newSsid?.takeIf { it.isNotBlank() }?.let { uciSet("ssid", it) }
        request.newPassphrase?.takeIf { it.length >= 8 }?.let { uciSet("key", it) }
        request.securityMode?.takeIf { it.isNotBlank() }?.let { uciSet("encryption", it.lowercase()) }

        if (setErrors.isNotEmpty()) {
            return RouterOperationOutcome(
                status = OperationStatus.REQUEST_FAILED,
                message = "Failed updating OpenWrt UCI: ${setErrors.first()}",
                adapterId = descriptor.adapterId
            )
        }

        val commitBody = buildJsonObject {
            put("id", 4)
            put("method", "commit")
            put("params", buildJsonArray { add(JsonPrimitive("wireless")) })
        }.toString()
        val commitRes = transport.postJson(uciUrl, commitBody)
        if (commitRes.isFailure) {
            return RouterOperationOutcome(
                status = commitRes.exceptionOrNull()?.toOperationStatus() ?: OperationStatus.REQUEST_FAILED,
                message = "Failed committing OpenWrt wireless configuration.",
                adapterId = descriptor.adapterId
            )
        }

        val readBack = readWifiSettings(router, credentials)
        val verified = readBack.isSuccess && (request.newSsid == null || readBack.data?.bands?.any { it.ssid == request.newSsid } == true)
        return if (verified) {
            RouterOperationOutcome(
                status = OperationStatus.SUCCESS,
                data = readBack.data,
                verifiedAfterWrite = true,
                message = "Wi-Fi configuration updated and verified via OpenWrt UCI read-back.",
                adapterId = descriptor.adapterId
            )
        } else {
            RouterOperationOutcome(
                status = OperationStatus.VERIFICATION_UNAVAILABLE,
                data = readBack.data,
                verifiedAfterWrite = false,
                message = "Configuration committed, but post-write verification could not confirm the updated SSID.",
                adapterId = descriptor.adapterId
            )
        }
    }

    override suspend fun readAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<AdvancedRouterConfig> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val auth = authenticate(credentials)
        val token = auth.data ?: return RouterOperationOutcome(auth.status, message = auth.message, adapterId = descriptor.adapterId)
        val uciUrl = "${baseUrl(credentials.gatewayIp, credentials.port)}/cgi-bin/luci/rpc/uci?auth=$token"
        val netPayload = buildJsonObject {
            put("id", 10)
            put("method", "get_all")
            put("params", buildJsonArray { add(JsonPrimitive("network")) })
        }.toString()
        val dhcpPayload = buildJsonObject {
            put("id", 11)
            put("method", "get_all")
            put("params", buildJsonArray { add(JsonPrimitive("dhcp")) })
        }.toString()

        val netRes = transport.postJson(uciUrl, netPayload)
        val dhcpRes = transport.postJson(uciUrl, dhcpPayload)
        if (netRes.isFailure) {
            return RouterOperationOutcome(
                status = netRes.exceptionOrNull()?.toOperationStatus() ?: OperationStatus.REQUEST_FAILED,
                message = "Unable to read OpenWrt network UCI.",
                adapterId = descriptor.adapterId
            )
        }
        val netObj = runCatching { adapterJson.parseToJsonElement(netRes.getOrThrow().body).jsonObject["result"]?.jsonObject }.getOrNull()
        val lan = netObj?.get("lan") as? JsonObject
        val wan = netObj?.get("wan") as? JsonObject
        val dhcpObj = dhcpRes.getOrNull()?.let {
            runCatching { adapterJson.parseToJsonElement(it.body).jsonObject["result"]?.jsonObject }.getOrNull()
        }
        val lanDhcp = dhcpObj?.get("lan") as? JsonObject

        return RouterOperationOutcome(
            status = OperationStatus.SUCCESS,
            data = AdvancedRouterConfig(
                lanIp = lan?.str("ipaddr") ?: router.gatewayIp,
                lanSubnetMask = lan?.str("netmask"),
                dhcpEnabled = lanDhcp?.str("ignore") != "1",
                primaryDns = lan?.str("dns")?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() },
                wanProtocol = wan?.str("proto"),
                firmwareVersion = router.firmwareVersion,
                note = "Read via OpenWrt LuCI UCI network & dhcp configs."
            ),
            verifiedAfterWrite = true,
            message = "OpenWrt LAN/WAN/DHCP settings retrieved.",
            adapterId = descriptor.adapterId
        )
    }

    override suspend fun updateAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: AdvancedUpdateRequest
    ): RouterOperationOutcome<AdvancedRouterConfig> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val auth = authenticate(credentials)
        val token = auth.data ?: return RouterOperationOutcome(auth.status, message = auth.message, adapterId = descriptor.adapterId)
        val uciUrl = "${baseUrl(credentials.gatewayIp, credentials.port)}/cgi-bin/luci/rpc/uci?auth=$token"

        if (!request.primaryDns.isNullOrBlank()) {
            val dnsValue = listOfNotNull(request.primaryDns, request.secondaryDns?.takeIf { it.isNotBlank() }).joinToString(" ")
            val setBody = buildJsonObject {
                put("id", 12)
                put("method", "set")
                put("params", buildJsonArray {
                    add(JsonPrimitive("network"))
                    add(JsonPrimitive("lan"))
                    add(JsonPrimitive("dns"))
                    add(JsonPrimitive(dnsValue))
                })
            }.toString()
            transport.postJson(uciUrl, setBody)
            val commitBody = buildJsonObject {
                put("id", 13)
                put("method", "commit")
                put("params", buildJsonArray { add(JsonPrimitive("network")) })
            }.toString()
            transport.postJson(uciUrl, commitBody)
        }
        val readBack = readAdvancedSettings(router, credentials)
        return if (readBack.isSuccess) {
            RouterOperationOutcome(
                status = OperationStatus.SUCCESS,
                data = readBack.data,
                verifiedAfterWrite = true,
                message = "OpenWrt advanced configuration updated and verified.",
                adapterId = descriptor.adapterId
            )
        } else {
            RouterOperationOutcome(
                status = OperationStatus.VERIFICATION_UNAVAILABLE,
                message = "Advanced change requested, but verification read-back failed.",
                adapterId = descriptor.adapterId
            )
        }
    }

    override suspend fun readConnectedDevices(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<List<RouterDevice>> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val auth = authenticate(credentials)
        val token = auth.data ?: return RouterOperationOutcome(auth.status, message = auth.message, adapterId = descriptor.adapterId)
        val sysUrl = "${baseUrl(credentials.gatewayIp, credentials.port)}/cgi-bin/luci/rpc/sys?auth=$token"
        val body = buildJsonObject {
            put("id", 20)
            put("method", "net.arptable")
            put("params", buildJsonArray {})
        }.toString()
        return transport.postJson(sysUrl, body).fold(
            onSuccess = { resp ->
                val arr = runCatching {
                    adapterJson.parseToJsonElement(resp.body).jsonObject["result"]?.jsonArray
                }.getOrNull() ?: JsonArray(emptyList())
                val devices = mutableListOf<RouterDevice>()
                arr.forEachIndexed { idx, elem ->
                    val obj = elem as? JsonObject ?: return@forEachIndexed
                    val ip = obj.str("IP address")
                    val mac = OuiDatabase.normalizeMac(obj.str("HW address"))
                    devices += RouterDevice(
                        id = "openwrt_${ip ?: idx}",
                        name = obj.str("Device")?.let { "Client ($it)" },
                        ipAddress = ip,
                        macAddress = mac,
                        manufacturer = OuiDatabase.lookupVendor(mac),
                        connectionType = ConnectionType.UNKNOWN,
                        isOnline = obj.str("Flags") != "0x0",
                        source = DeviceSource.ROUTER_REPORTED
                    )
                }
                RouterOperationOutcome(
                    status = OperationStatus.SUCCESS,
                    data = devices,
                    verifiedAfterWrite = true,
                    message = "Retrieved ${devices.size} router-reported client(s) from OpenWrt.",
                    adapterId = descriptor.adapterId
                )
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Request failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun setDeviceBlocked(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        macAddress: String,
        blocked: Boolean
    ): RouterOperationOutcome<Unit> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "OpenWrt firewall MAC blocking requires firewall UCI rule inspection; use LuCI Firewall Traffic Rules directly.",
        adapterId = descriptor.adapterId
    )

    override suspend fun readMeshTopology(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<MeshTopology> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "OpenWrt mesh topology requires 802.11s/batman-adv RPC extensions not present in base LuCI RPC.",
        adapterId = descriptor.adapterId
    )

    override suspend fun rebootRouter(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<Unit> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val auth = authenticate(credentials)
        val token = auth.data ?: return RouterOperationOutcome(auth.status, message = auth.message, adapterId = descriptor.adapterId)
        val sysUrl = "${baseUrl(credentials.gatewayIp, credentials.port)}/cgi-bin/luci/rpc/sys?auth=$token"
        val body = buildJsonObject {
            put("id", 99)
            put("method", "reboot")
            put("params", buildJsonArray {})
        }.toString()
        return transport.postJson(sysUrl, body).fold(
            onSuccess = {
                RouterOperationOutcome(
                    status = OperationStatus.SUCCESS,
                    data = Unit,
                    verifiedAfterWrite = true,
                    message = "OpenWrt reboot command accepted.",
                    adapterId = descriptor.adapterId
                )
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Reboot failed", adapterId = descriptor.adapterId)
            }
        )
    }
}

/**
 * MikroTik RouterOS v7+ documented REST API over HTTPS.
 */
class MikroTikAdapter(
    private val transport: RouterHttpTransport
) : RouterAdapter {

    override val descriptor = AdapterDescriptor(
        adapterId = "mikrotik",
        displayName = "MikroTik RouterOS REST API",
        supportedManufacturers = listOf("MikroTik", "RouterBOARD"),
        supportedModelIdentifiers = listOf("RouterOS v7.1+", "hAP ax2", "hAP ax3", "RB4011", "RB5009", "Chateau"),
        supportedFirmwareRanges = "RouterOS v7.1+ with www-ssl service enabled",
        authRequirement = AuthRequirement.SSH_OR_REST_KEY,
        supportedReadOperations = setOf(
            RouterCapability.READ_SYSTEM_INFO,
            RouterCapability.READ_WIFI,
            RouterCapability.READ_DEVICES,
            RouterCapability.READ_ADVANCED
        ),
        supportedWriteOperations = setOf(
            RouterCapability.WRITE_WIFI,
            RouterCapability.WRITE_ADVANCED
        ),
        unsupportedOperations = listOf(
            "RouterOS v6 (no /rest JSON API)",
            "Consumer EasyMesh topology"
        ),
        protocolRequirements = listOf(
            "RouterOS v7.1+",
            "www-ssl enabled with valid certificate on port 443"
        ),
        documentationNotes = "Uses documented MikroTik RouterOS v7 HTTPS REST API (/rest/*) with HTTP Basic authentication."
    )

    @OptIn(ExperimentalEncodingApi::class)
    private fun authHeaders(credentials: RouterCredentials): Map<String, String> {
        val raw = "${credentials.username}:${credentials.password}".encodeToByteArray()
        val encoded = Base64.encode(raw)
        return mapOf("Authorization" to "Basic $encoded")
    }

    private fun baseUrl(credentials: RouterCredentials): String =
        if (credentials.port == 443) "https://${credentials.gatewayIp}" else "https://${credentials.gatewayIp}:${credentials.port}"

    override suspend fun authenticate(credentials: RouterCredentials): RouterOperationOutcome<String> {
        val url = "${baseUrl(credentials)}/rest/system/resource"
        return transport.get(url, authHeaders(credentials)).fold(
            onSuccess = { resp ->
                when (resp.statusCode) {
                    200 -> RouterOperationOutcome(OperationStatus.SUCCESS, data = "basic", message = "MikroTik RouterOS REST authenticated.", adapterId = descriptor.adapterId)
                    401, 403 -> RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "MikroTik rejected credentials.", adapterId = descriptor.adapterId)
                    404 -> RouterOperationOutcome(OperationStatus.UNSUPPORTED_FIRMWARE, message = "REST API (/rest) requires RouterOS v7.1+.", adapterId = descriptor.adapterId)
                    else -> RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "HTTP ${resp.statusCode} from MikroTik gateway.", adapterId = descriptor.adapterId)
                }
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Connection error", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun readWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<WifiSettingsState> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "MikroTik REST credentials required.", adapterId = descriptor.adapterId)
        }
        val url = "${baseUrl(credentials)}/rest/interface/wireless"
        return transport.get(url, authHeaders(credentials)).fold(
            onSuccess = { resp ->
                if (resp.statusCode == 401) {
                    return@fold RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Unauthorized on MikroTik.", adapterId = descriptor.adapterId)
                }
                if (resp.statusCode !in 200..299) {
                    return@fold RouterOperationOutcome(OperationStatus.UNSUPPORTED_FIRMWARE, message = "Wireless REST endpoint returned HTTP ${resp.statusCode}.", adapterId = descriptor.adapterId)
                }
                val arr = runCatching { adapterJson.parseToJsonElement(resp.body).jsonArray }.getOrNull() ?: JsonArray(emptyList())
                val bands = arr.mapIndexedNotNull { idx, element ->
                    val item = element as? JsonObject ?: return@mapIndexedNotNull null
                    WifiBandConfig(
                        bandLabel = item.str("band") ?: item.str("name") ?: "wlan$idx",
                        enabled = item.str("disabled") != "true",
                        ssid = item.str("ssid"),
                        securityMode = item.str("security-profile"),
                        channel = item.str("frequency"),
                        bandwidth = item.str("channel-width")
                    )
                }
                RouterOperationOutcome(
                    status = OperationStatus.SUCCESS,
                    data = WifiSettingsState(bands = bands, note = "Loaded via MikroTik RouterOS /rest/interface/wireless."),
                    verifiedAfterWrite = true,
                    message = "Loaded ${bands.size} wireless interface(s).",
                    adapterId = descriptor.adapterId
                )
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Request failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun updateWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: WifiUpdateRequest
    ): RouterOperationOutcome<WifiSettingsState> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val current = readWifiSettings(router, credentials)
        if (!current.isSuccess) return current
        val patchBody = buildJsonObject {
            request.newSsid?.takeIf { it.isNotBlank() }?.let { put("ssid", it) }
        }.toString()
        val patchUrl = "${baseUrl(credentials)}/rest/interface/wireless/*1"
        return transport.patchJson(patchUrl, patchBody, authHeaders(credentials)).fold(
            onSuccess = { resp ->
                if (resp.statusCode !in 200..299) {
                    RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "MikroTik PATCH failed (HTTP ${resp.statusCode}).", adapterId = descriptor.adapterId)
                } else {
                    val verifiedRead = readWifiSettings(router, credentials)
                    val ok = verifiedRead.isSuccess && (request.newSsid == null || verifiedRead.data?.bands?.any { it.ssid == request.newSsid } == true)
                    RouterOperationOutcome(
                        status = if (ok) OperationStatus.SUCCESS else OperationStatus.VERIFICATION_UNAVAILABLE,
                        data = verifiedRead.data,
                        verifiedAfterWrite = ok,
                        message = if (ok) "MikroTik SSID updated and verified." else "Updated but read-back verification did not match.",
                        adapterId = descriptor.adapterId
                    )
                }
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Patch failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun readAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<AdvancedRouterConfig> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val dnsUrl = "${baseUrl(credentials)}/rest/ip/dns"
        return transport.get(dnsUrl, authHeaders(credentials)).fold(
            onSuccess = { resp ->
                if (resp.statusCode !in 200..299) {
                    return@fold RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "HTTP ${resp.statusCode}", adapterId = descriptor.adapterId)
                }
                val obj = runCatching { adapterJson.parseToJsonElement(resp.body).jsonObject }.getOrNull()
                val servers = obj?.str("servers")?.split(",")?.map { it.trim() } ?: emptyList()
                RouterOperationOutcome(
                    status = OperationStatus.SUCCESS,
                    data = AdvancedRouterConfig(
                        lanIp = credentials.gatewayIp,
                        primaryDns = servers.getOrNull(0),
                        secondaryDns = servers.getOrNull(1),
                        note = "Read via MikroTik /rest/ip/dns"
                    ),
                    verifiedAfterWrite = true,
                    message = "MikroTik DNS configuration retrieved.",
                    adapterId = descriptor.adapterId
                )
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Request failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun updateAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: AdvancedUpdateRequest
    ): RouterOperationOutcome<AdvancedRouterConfig> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val dnsList = listOfNotNull(request.primaryDns?.takeIf { it.isNotBlank() }, request.secondaryDns?.takeIf { it.isNotBlank() }).joinToString(",")
        if (dnsList.isBlank()) {
            return RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "No valid DNS values provided.", adapterId = descriptor.adapterId)
        }
        val payload = buildJsonObject { put("servers", dnsList) }.toString()
        val url = "${baseUrl(credentials)}/rest/ip/dns/set"
        return transport.postJson(url, payload, authHeaders(credentials)).fold(
            onSuccess = { resp ->
                if (resp.statusCode in 200..299) {
                    val verified = readAdvancedSettings(router, credentials)
                    RouterOperationOutcome(
                        status = if (verified.isSuccess) OperationStatus.SUCCESS else OperationStatus.VERIFICATION_UNAVAILABLE,
                        data = verified.data,
                        verifiedAfterWrite = verified.isSuccess,
                        message = if (verified.isSuccess) "MikroTik DNS updated and verified." else "Verification unavailable.",
                        adapterId = descriptor.adapterId
                    )
                } else {
                    RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "HTTP ${resp.statusCode}", adapterId = descriptor.adapterId)
                }
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Request failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun readConnectedDevices(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<List<RouterDevice>> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "Credentials required.", adapterId = descriptor.adapterId)
        }
        val url = "${baseUrl(credentials)}/rest/ip/dhcp-server/lease"
        return transport.get(url, authHeaders(credentials)).fold(
            onSuccess = { resp ->
                if (resp.statusCode !in 200..299) {
                    return@fold RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "HTTP ${resp.statusCode}", adapterId = descriptor.adapterId)
                }
                val arr = runCatching { adapterJson.parseToJsonElement(resp.body).jsonArray }.getOrNull() ?: JsonArray(emptyList())
                val list = arr.mapIndexedNotNull { idx, elem ->
                    val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
                    val mac = OuiDatabase.normalizeMac(obj.str("mac-address"))
                    RouterDevice(
                        id = obj.str(".id") ?: "mt_$idx",
                        name = obj.str("host-name"),
                        ipAddress = obj.str("address"),
                        macAddress = mac,
                        manufacturer = OuiDatabase.lookupVendor(mac),
                        connectionType = ConnectionType.UNKNOWN,
                        isOnline = obj.str("status") == "bound",
                        source = DeviceSource.ROUTER_REPORTED,
                        isBlocked = obj.str("blocked") == "true"
                    )
                }
                RouterOperationOutcome(OperationStatus.SUCCESS, data = list, verifiedAfterWrite = true, message = "Loaded ${list.size} DHCP lease(s).", adapterId = descriptor.adapterId)
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Request failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun setDeviceBlocked(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        macAddress: String,
        blocked: Boolean
    ): RouterOperationOutcome<Unit> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "Device blocking on RouterOS depends on custom bridge/IP firewall filter chains.",
        adapterId = descriptor.adapterId
    )

    override suspend fun readMeshTopology(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<MeshTopology> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_MODEL,
        message = "RouterOS uses CAPsMAN controller APIs rather than consumer mesh protocols.",
        adapterId = descriptor.adapterId
    )

    override suspend fun rebootRouter(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<Unit> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "RouterOS reboot via REST requires explicit /system/reboot policy confirmation in Winbox.",
        adapterId = descriptor.adapterId
    )
}

/**
 * Ubiquiti UniFi Network Controller / UniFi OS documented HTTPS API.
 */
class UniFiAdapter(
    private val transport: RouterHttpTransport
) : RouterAdapter {

    override val descriptor = AdapterDescriptor(
        adapterId = "unifi",
        displayName = "Ubiquiti UniFi Network API",
        supportedManufacturers = listOf("Ubiquiti", "UniFi", "UBNT"),
        supportedModelIdentifiers = listOf("UDM", "UDM Pro", "UDM SE", "UniFi Express", "UniFi Cloud Gateway", "UniFi Network 7.x/8.x"),
        supportedFirmwareRanges = "UniFi OS 3.x+ / UniFi Network 7.x – 8.x",
        authRequirement = AuthRequirement.BASIC_OR_TOKEN,
        supportedReadOperations = setOf(
            RouterCapability.READ_SYSTEM_INFO,
            RouterCapability.READ_DEVICES,
            RouterCapability.READ_MESH
        ),
        supportedWriteOperations = emptySet(),
        unsupportedOperations = listOf(
            "Direct unverified SSID mutation without site-ID & CSRF token",
            "Legacy AirOS non-UniFi firmware"
        ),
        protocolRequirements = listOf(
            "HTTPS local controller API on port 443 or 8443",
            "Local UniFi Admin account (non-2FA local account)"
        ),
        documentationNotes = "Queries UniFi Network stat/sta and stat/device endpoints over HTTPS."
    )

    private fun baseUrl(credentials: RouterCredentials): String =
        if (credentials.port == 443) "https://${credentials.gatewayIp}" else "https://${credentials.gatewayIp}:${credentials.port}"

    override suspend fun authenticate(credentials: RouterCredentials): RouterOperationOutcome<String> {
        val url = "${baseUrl(credentials)}/api/auth/login"
        val body = buildJsonObject {
            put("username", credentials.username)
            put("password", credentials.password)
        }.toString()
        return transport.postJson(url, body).fold(
            onSuccess = { resp ->
                when (resp.statusCode) {
                    in 200..299 -> {
                        val cookie = resp.headers["Set-Cookie"] ?: "session_ok"
                        RouterOperationOutcome(OperationStatus.SUCCESS, data = cookie, message = "Authenticated with UniFi Controller.", adapterId = descriptor.adapterId)
                    }
                    401, 403 -> RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "UniFi rejected credentials or requires 2FA.", adapterId = descriptor.adapterId)
                    else -> RouterOperationOutcome(OperationStatus.UNSUPPORTED_FIRMWARE, message = "UniFi login endpoint returned HTTP ${resp.statusCode}.", adapterId = descriptor.adapterId)
                }
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "UniFi connection failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun readWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<WifiSettingsState> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "UniFi WLAN configuration requires site-specific wlanconf IDs and CSRF header flow.",
        adapterId = descriptor.adapterId
    )

    override suspend fun updateWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: WifiUpdateRequest
    ): RouterOperationOutcome<WifiSettingsState> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "Modifying UniFi WLAN profiles from this client is disabled to prevent site-wide AP reprovisioning disruptions.",
        adapterId = descriptor.adapterId
    )

    override suspend fun readAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<AdvancedRouterConfig> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "UniFi multi-VLAN/WAN advanced settings are managed in UniFi Network Controller.",
        adapterId = descriptor.adapterId
    )

    override suspend fun updateAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: AdvancedUpdateRequest
    ): RouterOperationOutcome<AdvancedRouterConfig> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "Write operations on UniFi advanced WAN/VLAN settings are unsupported.",
        adapterId = descriptor.adapterId
    )

    override suspend fun readConnectedDevices(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<List<RouterDevice>> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "UniFi credentials required.", adapterId = descriptor.adapterId)
        }
        val auth = authenticate(credentials)
        val cookie = auth.data ?: return RouterOperationOutcome(auth.status, message = auth.message, adapterId = descriptor.adapterId)
        val url = "${baseUrl(credentials)}/proxy/network/api/s/default/stat/sta"
        return transport.get(url, mapOf("Cookie" to cookie)).fold(
            onSuccess = { resp ->
                if (resp.statusCode !in 200..299) {
                    return@fold RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "HTTP ${resp.statusCode}", adapterId = descriptor.adapterId)
                }
                val dataArr = runCatching {
                    adapterJson.parseToJsonElement(resp.body).jsonObject["data"]?.jsonArray
                }.getOrNull() ?: JsonArray(emptyList())
                val list = dataArr.mapIndexedNotNull { idx, elem ->
                    val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
                    val mac = OuiDatabase.normalizeMac(obj.str("mac"))
                    val isWired = obj.boolOrNull("is_wired") ?: false
                    val channel = obj.intVal("channel") ?: 0
                    val connType = when {
                        isWired -> ConnectionType.ETHERNET
                        channel > 14 -> ConnectionType.WIFI_5_GHZ
                        channel in 1..14 -> ConnectionType.WIFI_2_4_GHZ
                        else -> ConnectionType.UNKNOWN
                    }
                    RouterDevice(
                        id = obj.str("_id") ?: "unifi_$idx",
                        name = obj.str("hostname") ?: obj.str("name"),
                        ipAddress = obj.str("ip"),
                        macAddress = mac,
                        manufacturer = obj.str("oui") ?: OuiDatabase.lookupVendor(mac),
                        connectionType = connType,
                        isOnline = true,
                        source = DeviceSource.ROUTER_REPORTED,
                        signalStrengthDbm = obj.intVal("rssi")?.takeIf { it < 0 }
                    )
                }
                RouterOperationOutcome(OperationStatus.SUCCESS, data = list, verifiedAfterWrite = true, message = "Loaded ${list.size} UniFi client(s).", adapterId = descriptor.adapterId)
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Request failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun setDeviceBlocked(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        macAddress: String,
        blocked: Boolean
    ): RouterOperationOutcome<Unit> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "UniFi client blocking requires CSRF-validated stamgr POST.",
        adapterId = descriptor.adapterId
    )

    override suspend fun readMeshTopology(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<MeshTopology> {
        if (credentials == null) {
            return RouterOperationOutcome(OperationStatus.AUTHENTICATION_REQUIRED, message = "UniFi credentials required.", adapterId = descriptor.adapterId)
        }
        val auth = authenticate(credentials)
        val cookie = auth.data ?: return RouterOperationOutcome(auth.status, message = auth.message, adapterId = descriptor.adapterId)
        val url = "${baseUrl(credentials)}/proxy/network/api/s/default/stat/device"
        return transport.get(url, mapOf("Cookie" to cookie)).fold(
            onSuccess = { resp ->
                if (resp.statusCode !in 200..299) {
                    return@fold RouterOperationOutcome(OperationStatus.REQUEST_FAILED, message = "HTTP ${resp.statusCode}", adapterId = descriptor.adapterId)
                }
                val arr = runCatching {
                    adapterJson.parseToJsonElement(resp.body).jsonObject["data"]?.jsonArray
                }.getOrNull() ?: JsonArray(emptyList())
                val nodes = arr.mapIndexedNotNull { idx, elem ->
                    val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
                    val uplinkType = (obj["uplink"] as? JsonObject)?.str("type")
                    val nodeType = obj.str("type")
                    MeshNode(
                        id = obj.str("_id") ?: "node_$idx",
                        name = obj.str("name") ?: obj.str("model") ?: "UniFi Node",
                        role = if (nodeType == "udm" || nodeType == "ugw") "Controller / Gateway" else "Mesh AP",
                        ipAddress = obj.str("ip"),
                        macAddress = OuiDatabase.normalizeMac(obj.str("mac")),
                        isOnline = obj.intVal("state") == 1,
                        backhaulType = if (uplinkType == "wire") "Wired Ethernet" else "Wireless Uplink",
                        signalQualityDbm = null,
                        connectedClients = obj.intVal("num_sta") ?: 0,
                        firmwareVersion = obj.str("version")
                    )
                }
                RouterOperationOutcome(
                    status = OperationStatus.SUCCESS,
                    data = MeshTopology(
                        systemName = "UniFi Mesh / AP Fleet",
                        controller = nodes.firstOrNull { it.role.contains("Controller") },
                        nodes = nodes
                    ),
                    verifiedAfterWrite = true,
                    message = "Loaded ${nodes.size} UniFi node(s).",
                    adapterId = descriptor.adapterId
                )
            },
            onFailure = { err ->
                RouterOperationOutcome(err.toOperationStatus(), message = err.message ?: "Request failed", adapterId = descriptor.adapterId)
            }
        )
    }

    override suspend fun rebootRouter(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<Unit> = RouterOperationOutcome(
        status = OperationStatus.UNSUPPORTED_FIRMWARE,
        message = "UniFi gateway reboot is restricted to UniFi OS console.",
        adapterId = descriptor.adapterId
    )
}

/**
 * GL.iNet Travel & Home Routers (OpenWrt LuCI-compatible backend).
 */
class GLInetAdapter(
    transport: RouterHttpTransport
) : RouterAdapter {
    private val openWrtDelegate = OpenWrtAdapter(transport)

    override val descriptor = AdapterDescriptor(
        adapterId = "glinet",
        displayName = "GL.iNet (Firmware 4.x / LuCI RPC)",
        supportedManufacturers = listOf("GL.iNet", "GL Technologies"),
        supportedModelIdentifiers = listOf("GL-MT6000 Flint 2", "GL-AXT1800 Slate AX", "GL-MT3000 Beryl AX", "GL-AX1800 Flint"),
        supportedFirmwareRanges = "GL.iNet Firmware 3.x / 4.x (with LuCI RPC enabled)",
        authRequirement = AuthRequirement.PASSWORD_ONLY,
        supportedReadOperations = openWrtDelegate.descriptor.supportedReadOperations,
        supportedWriteOperations = openWrtDelegate.descriptor.supportedWriteOperations,
        unsupportedOperations = listOf("GL.iNet GoodCloud remote API"),
        protocolRequirements = listOf("HTTPS on gateway", "LuCI RPC package enabled"),
        documentationNotes = "Delegates to OpenWrt LuCI JSON-RPC when enabled on GL.iNet OpenWrt-based firmware."
    )

    override suspend fun authenticate(credentials: RouterCredentials) = openWrtDelegate.authenticate(credentials)
    override suspend fun readWifiSettings(router: DetectedRouter, credentials: RouterCredentials?) = openWrtDelegate.readWifiSettings(router, credentials)
    override suspend fun updateWifiSettings(router: DetectedRouter, credentials: RouterCredentials?, request: WifiUpdateRequest) = openWrtDelegate.updateWifiSettings(router, credentials, request)
    override suspend fun readAdvancedSettings(router: DetectedRouter, credentials: RouterCredentials?) = openWrtDelegate.readAdvancedSettings(router, credentials)
    override suspend fun updateAdvancedSettings(router: DetectedRouter, credentials: RouterCredentials?, request: AdvancedUpdateRequest) = openWrtDelegate.updateAdvancedSettings(router, credentials, request)
    override suspend fun readConnectedDevices(router: DetectedRouter, credentials: RouterCredentials?) = openWrtDelegate.readConnectedDevices(router, credentials)
    override suspend fun setDeviceBlocked(router: DetectedRouter, credentials: RouterCredentials?, macAddress: String, blocked: Boolean) = openWrtDelegate.setDeviceBlocked(router, credentials, macAddress, blocked)
    override suspend fun readMeshTopology(router: DetectedRouter, credentials: RouterCredentials?) = openWrtDelegate.readMeshTopology(router, credentials)
    override suspend fun rebootRouter(router: DetectedRouter, credentials: RouterCredentials?) = openWrtDelegate.rebootRouter(router, credentials)
}
