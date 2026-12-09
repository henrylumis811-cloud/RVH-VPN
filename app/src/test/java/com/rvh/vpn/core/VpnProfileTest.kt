package com.rvh.vpn.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnProfileTest {
    private val valid = VpnProfile(userId = "acc51c2a-e5c7-414c-88ec-6e42b0c2d73f")

    @Test fun acceptsValidProfile() {
        assertTrue(valid.validate().isValid)
    }

    @Test fun rejectsInvalidPort() {
        assertFalse(valid.copy(port = "70000").validate().isValid)
    }

    @Test fun rejectsMissingUuid() {
        assertFalse(valid.copy(userId = "").validate().isValid)
    }

    @Test fun rejectsOversizedShortId() {
        assertFalse(valid.copy(shortId = "0123456789abcdef00").validate().isValid)
    }

    @Test fun rejectsMalformedPublicKey() {
        assertFalse(valid.copy(publicKey = "not-a-key").validate().isValid)
    }

    @Test fun rejectsBase64UrlKeyWithWrongDecodedLength() {
        assertFalse(valid.copy(publicKey = "B".repeat(43)).validate().isValid)
    }

    @Test fun rejectsNonCanonicalUuid() {
        assertFalse(valid.copy(userId = "1-1-1-1-1").validate().isValid)
    }

    @Test fun rejectsMalformedServerAddress() {
        assertFalse(valid.copy(serverAddress = "https://example.com/path").validate().isValid)
        assertFalse(valid.copy(serverAddress = "999.999.999.999").validate().isValid)
    }

    @Test fun acceptsHostnameServerAddress() {
        assertTrue(valid.copy(serverAddress = "vpn.example.com").validate().isValid)
    }
}
