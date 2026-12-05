package com.example.core.testing

import com.example.core.router.api.HttpResponsePayload
import com.example.core.router.api.RouterHttpTransport
import java.net.SocketTimeoutException

/**
 * Deterministic mock router HTTP transport strictly for unit & integration tests.
 * Never wired into production DI or presented as live router data.
 */
class MockRouterTransport(
    private val getHandler: (url: String, headers: Map<String, String>) -> Result<HttpResponsePayload> = { _, _ ->
        Result.failure(UnsupportedOperationException("No GET handler"))
    },
    private val postHandler: (url: String, body: String, headers: Map<String, String>) -> Result<HttpResponsePayload> = { _, _, _ ->
        Result.failure(UnsupportedOperationException("No POST handler"))
    },
    private val patchHandler: (url: String, body: String, headers: Map<String, String>) -> Result<HttpResponsePayload> = { _, _, _ ->
        Result.failure(UnsupportedOperationException("No PATCH handler"))
    }
) : RouterHttpTransport {
    override suspend fun get(url: String, headers: Map<String, String>): Result<HttpResponsePayload> =
        getHandler(url, headers)

    override suspend fun postJson(url: String, jsonBody: String, headers: Map<String, String>): Result<HttpResponsePayload> =
        postHandler(url, jsonBody, headers)

    override suspend fun patchJson(url: String, jsonBody: String, headers: Map<String, String>): Result<HttpResponsePayload> =
        patchHandler(url, jsonBody, headers)

    companion object {
        fun timeoutTransport(): MockRouterTransport = MockRouterTransport(
            getHandler = { _, _ -> Result.failure(SocketTimeoutException("Simulated gateway timeout")) },
            postHandler = { _, _, _ -> Result.failure(SocketTimeoutException("Simulated gateway timeout")) },
            patchHandler = { _, _, _ -> Result.failure(SocketTimeoutException("Simulated gateway timeout")) }
        )
    }
}
