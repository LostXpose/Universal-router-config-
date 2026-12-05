package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.core.common.OperationStatus
import com.example.core.database.AppPreferencesRepository
import com.example.core.domain.model.RouterCredentials
import com.example.core.router.detection.RouterAdapterRegistry
import com.example.core.router.portal.AdminPanelUrlValidator
import com.example.core.router.portal.PortalUrlValidationResult
import com.example.core.router.portal.RouterPortalDirectory
import com.example.core.security.CredentialVaultRepository
import com.example.core.security.InMemoryTestCryptoManager
import com.example.core.testing.MockRouterTransport
import com.example.data.repository.RouterManagementRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RouterAdminPortalTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `url validator accepts RFC1918 gateways and vendor admin domains`() {
        val lan = AdminPanelUrlValidator.validate("192.168.0.1:8080")
        assertTrue(lan is PortalUrlValidationResult.ValidLocalRouterUrl)
        assertEquals("http://192.168.0.1:8080", (lan as PortalUrlValidationResult.ValidLocalRouterUrl).normalizedUrl)

        val tplink = AdminPanelUrlValidator.validate("tplinkwifi.net")
        assertTrue(tplink is PortalUrlValidationResult.ValidLocalRouterUrl)

        val asusHttps = AdminPanelUrlValidator.validate("https://router.asus.com:8443")
        assertTrue(asusHttps is PortalUrlValidationResult.ValidLocalRouterUrl)
        assertTrue((asusHttps as PortalUrlValidationResult.ValidLocalRouterUrl).isHttps)

        val subnet10 = AdminPanelUrlValidator.validate("10.0.0.1")
        assertTrue(subnet10 is PortalUrlValidationResult.ValidLocalRouterUrl)
    }

    @Test
    fun `url validator blocks external public hosts`() {
        val publicDomain = AdminPanelUrlValidator.validate("https://example.com/login")
        assertTrue(publicDomain is PortalUrlValidationResult.BlockedExternalHost)

        val publicIp = AdminPanelUrlValidator.validate("http://8.8.8.8")
        assertTrue(publicIp is PortalUrlValidationResult.BlockedExternalHost)
    }

    @Test
    fun `portal directory prioritizes detected gateway and matching brand`() {
        val list = RouterPortalDirectory.presetsFor(adapterId = "tenda", gatewayIp = "192.168.0.1")
        assertTrue(list.size >= 21)
        assertTrue(list[0].brand.contains("192.168.0.1"))
        assertEquals("tenda", list[1].adapterId)
    }

    @Test
    fun `savePortalCredentialsForWeb stores encrypted credentials for any router brand`() = runTest {
        val ds = PreferenceDataStoreFactory.create(
            scope = this,
            produceFile = { tempFolder.newFile("portal_vault.preferences_pb") }
        )
        val vault = CredentialVaultRepository(ds, InMemoryTestCryptoManager())
        val prefs = AppPreferencesRepository(ds)
        val repo = RouterManagementRepository(RouterAdapterRegistry(MockRouterTransport()), vault, prefs)

        val creds = RouterCredentials(
            routerId = "192.168.0.1_tplink",
            gatewayIp = "192.168.0.1",
            username = "admin",
            password = "MyTpLinkPassword99",
            useHttps = false,
            port = 80
        )
        val outcome = repo.savePortalCredentialsForWeb(creds)
        assertEquals(OperationStatus.SUCCESS, outcome.status)

        val restored = repo.getActiveVaultCredentials()
        assertNotNull(restored)
        assertEquals("admin", restored?.username)
        assertEquals("MyTpLinkPassword99", restored?.password)
    }
}
