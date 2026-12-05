package com.example

import com.example.core.common.SecureLogger
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.IdentificationConfidence
import com.example.core.domain.model.RouterCapability
import com.example.core.network.OuiDatabase
import com.example.core.network.RouterClassifier
import com.example.core.network.RouterFingerprintSignals
import com.example.core.router.detection.RouterAdapterRegistry
import com.example.core.security.InMemoryTestCryptoManager
import com.example.core.testing.MockRouterTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OuiAndClassifierTest {

    @Test
    fun `oui lookup normalizes mac formats and identifies vendors`() {
        assertEquals("TP-Link", OuiDatabase.lookupVendor("14-cc-20-aa-bb-cc"))
        assertEquals("ASUS", OuiDatabase.lookupVendor("04:92:26:11:22:33"))
        assertEquals("MikroTik", OuiDatabase.lookupVendor("DC:2C:6E:00:11:22"))
        assertEquals("Ubiquiti UniFi", OuiDatabase.lookupVendor("F0:9F:C2:AA:BB:CC"))
        assertTrue(OuiDatabase.lookupVendor("02:11:22:33:44:55")!!.contains("Randomized"))
        assertNull(OuiDatabase.lookupVendor("invalid-mac"))
    }

    @Test
    fun `classifier marks confirmed only when model-specific UPnP evidence exists`() {
        val signals = RouterFingerprintSignals(
            gatewayIp = "192.168.1.1",
            gatewayMac = "04:92:26:AA:BB:CC",
            upnpManufacturer = "ASUSTeK Computer Inc.",
            upnpModelName = "RT-AX86U",
            supportsHttps = true
        )
        val detected = RouterClassifier.classify(signals)
        assertEquals(IdentificationConfidence.CONFIRMED, detected.confidence)
        assertEquals("ASUS", detected.brand)
        assertEquals("RT-AX86U", detected.model)
        assertEquals("asus", detected.adapterId)
    }

    @Test
    fun `classifier never promotes probable brand to confirmed model`() {
        val signals = RouterFingerprintSignals(
            gatewayIp = "192.168.0.1",
            gatewayMac = "14:CC:20:01:02:03",
            serverBanner = "TP-Link HTTP Server"
        )
        val detected = RouterClassifier.classify(signals)
        assertEquals(IdentificationConfidence.PROBABLE, detected.confidence)
        assertEquals("TP-Link", detected.brand)
        assertNull(detected.model)
        assertEquals("tplink", detected.adapterId)
    }

    @Test
    fun `classifier returns unknown when insufficient evidence`() {
        val detected = RouterClassifier.classify(
            RouterFingerprintSignals(gatewayIp = "192.168.88.1", gatewayMac = null)
        )
        assertEquals(IdentificationConfidence.UNKNOWN, detected.confidence)
        assertNull(detected.brand)
        assertNull(detected.model)
        assertEquals("generic", detected.adapterId)
    }

    @Test
    fun `registry covers all 22 adapters and generic stays strictly read-only`() {
        val registry = RouterAdapterRegistry(MockRouterTransport())
        assertEquals(22, registry.adapters.size)

        val generic = registry.selectAdapter(
            DetectedRouter(
                id = "192.168.1.1_generic",
                brand = null,
                model = null,
                gatewayIp = "192.168.1.1",
                confidence = IdentificationConfidence.UNKNOWN,
                adapterId = "generic"
            )
        )
        assertEquals("generic", generic.descriptor.adapterId)
        assertTrue(generic.descriptor.supportedWriteOperations.isEmpty())
        assertFalse(generic.supportsCapability(RouterCapability.WRITE_WIFI))
    }

    @Test
    fun `secure logger redacts passwords tokens and basic auth`() {
        val raw = "login password=superSecret123 token:abcXYZ99 Authorization: Basic dXNlcjpwYXNz"
        val sanitized = SecureLogger.sanitize(raw)
        assertFalse(sanitized.contains("superSecret123"))
        assertFalse(sanitized.contains("abcXYZ99"))
        assertFalse(sanitized.contains("dXNlcjpwYXNz"))
        assertTrue(sanitized.contains("[REDACTED]"))
    }

    @Test
    fun `aes gcm crypto manager encrypts and decrypts cleanly`() {
        val crypto = InMemoryTestCryptoManager()
        val secret = "RouterPass!@#2026"
        val encrypted = crypto.encrypt(secret)
        assertNotEquals(secret, encrypted)
        assertFalse(encrypted.contains(secret))
        assertEquals(secret, crypto.decrypt(encrypted))
    }
}
