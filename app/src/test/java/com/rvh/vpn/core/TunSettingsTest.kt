package com.rvh.vpn.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunSettingsTest {
    @Test
    fun ipv6IsDisabledByDefaultUntilItIsVerifiedEndToEnd() {
        assertFalse(TunSettings().enableIpv6)
    }

    @Test
    fun ipv6CanBeExplicitlyEnabledForFutureDualStackTesting() {
        assertTrue(TunSettings(enableIpv6 = true).enableIpv6)
    }
}
