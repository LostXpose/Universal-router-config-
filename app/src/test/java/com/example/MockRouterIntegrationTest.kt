package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.core.common.OperationStatus
import com.example.core.database.AppPreferencesRepository
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.IdentificationConfidence
import com.example.core.domain.model.RouterCredentials
import com.example.core.domain.model.WifiUpdateRequest
import com.example.core.router.adapters.MikroTikAdapter
import com.example.core.router.adapters.OpenWrtAdapter
import com.example.core.router.api.HttpResponsePayload
import com.example.core.router.detection.RouterAdapterRegistry
import com.example.core.security.CredentialVaultRepository
import com.example.core.security.InMemoryTestCryptoManager
import com.example.core.testing.MockRouterTransport
import com.example.data.repository.RouterManagementRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MockRouterIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val openWrtRouter = DetectedRouter(
        id = "192.168.1.1_openwrt",
        brand = "OpenWrt",
        model = "OpenWrt 23.05",
        gatewayIp = "192.168.1.1",
        confidence = IdentificationConfidence.CONFIRMED,
        adapterId = "openwrt",
        supportsHttps = true
    )

    private val creds = RouterCredentials(
        routerId = openWrtRouter.id,
        gatewayIp = "192.168.1.1",
        username = "root",
        password = "admin-password"
    )

    @Test
    fun `openwrt authentication and verified wifi update succeed only after read-back matches`() = runTest {
        var currentSsid = "OldHomeWiFi"
        val transport = MockRouterTransport(
            postHandler = { url, body, _ ->
                when {
                    url.endsWith("/rpc/auth") -> Result.success(
                        HttpResponsePayload(200, """{"id":1,"result":"tok_123"}""")
                    )
                    url.contains("/rpc/uci") && body.contains("\"get_all\"") -> Result.success(
                        HttpResponsePayload(
                            200,
                            """{"id":2,"result":{"radio0":{"band":"2g","channel":"6","htmode":"HT20"}, "default_radio0":{".type":"wifi-iface","device":"radio0","ssid":"$currentSsid","encryption":"psk2"}}}"""
                        )
                    )
                    url.contains("/rpc/uci") && body.contains("\"set\"") -> {
                        if (body.contains("VerifiedMasterWiFi")) currentSsid = "VerifiedMasterWiFi"
                        Result.success(HttpResponsePayload(200, """{"id":3,"result":true}"""))
                    }
                    url.contains("/rpc/uci") && body.contains("\"commit\"") -> Result.success(
                        HttpResponsePayload(200, """{"id":4,"result":true}""")
                    )
                    else -> Result.success(HttpResponsePayload(404, ""))
                }
            }
        )

        val adapter = OpenWrtAdapter(transport)
        val auth = adapter.authenticate(creds)
        assertEquals(OperationStatus.SUCCESS, auth.status)

        val update = adapter.updateWifiSettings(
            openWrtRouter,
            creds,
            WifiUpdateRequest(bandLabel = "2.4 GHz", newSsid = "VerifiedMasterWiFi")
        )
        assertEquals(OperationStatus.SUCCESS, update.status)
        assertTrue(update.verifiedAfterWrite)
        assertEquals("VerifiedMasterWiFi", update.data?.bands?.first()?.ssid)
    }

    @Test
    fun `openwrt reports verification unavailable when router silently ignores write`() = runTest {
        val transport = MockRouterTransport(
            postHandler = { url, body, _ ->
                when {
                    url.endsWith("/rpc/auth") -> Result.success(HttpResponsePayload(200, """{"result":"tok_1"}"""))
                    url.contains("/rpc/uci") && body.contains("\"get_all\"") -> Result.success(
                        HttpResponsePayload(
                            200,
                            """{"result":{"default_radio0":{".type":"wifi-iface","device":"radio0","ssid":"StillOldSsid","encryption":"psk2"}}}"""
                        )
                    )
                    else -> Result.success(HttpResponsePayload(200, """{"result":true}"""))
                }
            }
        )
        val adapter = OpenWrtAdapter(transport)
        val outcome = adapter.updateWifiSettings(
            openWrtRouter,
            creds,
            WifiUpdateRequest(bandLabel = "2.4 GHz", newSsid = "RequestedNewSsid")
        )
        assertEquals(OperationStatus.VERIFICATION_UNAVAILABLE, outcome.status)
        assertFalse(outcome.verifiedAfterWrite)
    }

    @Test
    fun `authentication failure returns AUTHENTICATION_REQUIRED`() = runTest {
        val transport = MockRouterTransport(
            postHandler = { _, _, _ -> Result.success(HttpResponsePayload(401, "Unauthorized")) }
        )
        val adapter = OpenWrtAdapter(transport)
        val outcome = adapter.authenticate(creds)
        assertEquals(OperationStatus.AUTHENTICATION_REQUIRED, outcome.status)
    }

    @Test
    fun `unsupported mikrotik firmware returns UNSUPPORTED_FIRMWARE on 404`() = runTest {
        val transport = MockRouterTransport(
            getHandler = { _, _ -> Result.success(HttpResponsePayload(404, "Not Found")) }
        )
        val adapter = MikroTikAdapter(transport)
        val outcome = adapter.authenticate(creds)
        assertEquals(OperationStatus.UNSUPPORTED_FIRMWARE, outcome.status)
    }

    @Test
    fun `network timeout returns CONNECTION_TIMEOUT`() = runTest {
        val adapter = OpenWrtAdapter(MockRouterTransport.timeoutTransport())
        val outcome = adapter.authenticate(creds)
        assertEquals(OperationStatus.CONNECTION_TIMEOUT, outcome.status)
    }

    @Test
    fun `repository rejects configuration update without explicit user confirmation`() = runTest {
        val ds = PreferenceDataStoreFactory.create(
            scope = this,
            produceFile = { tempFolder.newFile("test_prefs.preferences_pb") }
        )
        val vault = CredentialVaultRepository(ds, InMemoryTestCryptoManager())
        val prefs = AppPreferencesRepository(ds)
        val repo = RouterManagementRepository(RouterAdapterRegistry(MockRouterTransport()), vault, prefs)

        val outcome = repo.updateWifiSettings(
            router = openWrtRouter,
            request = WifiUpdateRequest(bandLabel = "2.4 GHz", newSsid = "NewSsid"),
            userConfirmed = false
        )
        assertEquals(OperationStatus.REQUEST_FAILED, outcome.status)
        assertFalse(outcome.isSuccess)
    }
}
