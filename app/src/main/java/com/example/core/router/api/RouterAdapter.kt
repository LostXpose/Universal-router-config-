package com.example.core.router.api

import com.example.core.common.OperationStatus
import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.AdvancedRouterConfig
import com.example.core.domain.model.AdvancedUpdateRequest
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.MeshTopology
import com.example.core.domain.model.RouterCapability
import com.example.core.domain.model.RouterCredentials
import com.example.core.domain.model.RouterDevice
import com.example.core.domain.model.RouterOperationOutcome
import com.example.core.domain.model.WifiSettingsState
import com.example.core.domain.model.WifiUpdateRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException

data class HttpResponsePayload(
    val statusCode: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap()
)

interface RouterHttpTransport {
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): Result<HttpResponsePayload>

    suspend fun postJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap()
    ): Result<HttpResponsePayload>

    suspend fun patchJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap()
    ): Result<HttpResponsePayload>
}

class OkHttpRouterTransport(
    private val okHttpClient: OkHttpClient
) : RouterHttpTransport {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun get(
        url: String,
        headers: Map<String, String>
    ): Result<HttpResponsePayload> = executeRequest(
        Request.Builder().url(url).get().apply {
            headers.forEach { (k, v) -> addHeader(k, v) }
        }.build()
    )

    override suspend fun postJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String>
    ): Result<HttpResponsePayload> = executeRequest(
        Request.Builder().url(url).post(jsonBody.toRequestBody(jsonMediaType)).apply {
            headers.forEach { (k, v) -> addHeader(k, v) }
        }.build()
    )

    override suspend fun patchJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String>
    ): Result<HttpResponsePayload> = executeRequest(
        Request.Builder().url(url).patch(jsonBody.toRequestBody(jsonMediaType)).apply {
            headers.forEach { (k, v) -> addHeader(k, v) }
        }.build()
    )

    private fun executeRequest(request: Request): Result<HttpResponsePayload> {
        return try {
            okHttpClient.newCall(request).execute().use { resp ->
                val headerMap = resp.headers.names().associateWith { name ->
                    resp.header(name).orEmpty()
                }
                Result.success(
                    HttpResponsePayload(
                        statusCode = resp.code,
                        body = resp.body?.string().orEmpty(),
                        headers = headerMap
                    )
                )
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}

interface RouterAdapter {
    val descriptor: AdapterDescriptor

    fun supportsRouter(router: DetectedRouter): Boolean {
        val idMatch = router.adapterId.equals(descriptor.adapterId, ignoreCase = true)
        val brandMatch = router.brand?.let { b ->
            descriptor.supportedManufacturers.any { m -> b.contains(m, ignoreCase = true) }
        } ?: false
        return idMatch || brandMatch
    }

    fun supportsCapability(capability: RouterCapability): Boolean {
        return capability in descriptor.supportedReadOperations ||
            capability in descriptor.supportedWriteOperations
    }

    suspend fun authenticate(credentials: RouterCredentials): RouterOperationOutcome<String>

    suspend fun readWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<WifiSettingsState>

    suspend fun updateWifiSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: WifiUpdateRequest
    ): RouterOperationOutcome<WifiSettingsState>

    suspend fun readAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<AdvancedRouterConfig>

    suspend fun updateAdvancedSettings(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        request: AdvancedUpdateRequest
    ): RouterOperationOutcome<AdvancedRouterConfig>

    suspend fun readConnectedDevices(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<List<RouterDevice>>

    suspend fun setDeviceBlocked(
        router: DetectedRouter,
        credentials: RouterCredentials?,
        macAddress: String,
        blocked: Boolean
    ): RouterOperationOutcome<Unit>

    suspend fun readMeshTopology(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<MeshTopology>

    suspend fun rebootRouter(
        router: DetectedRouter,
        credentials: RouterCredentials?
    ): RouterOperationOutcome<Unit>
}

fun Throwable.toOperationStatus(): OperationStatus = when (this) {
    is SocketTimeoutException -> OperationStatus.CONNECTION_TIMEOUT
    is IOException -> OperationStatus.REQUEST_FAILED
    else -> OperationStatus.REQUEST_FAILED
}
