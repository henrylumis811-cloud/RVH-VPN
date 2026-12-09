package com.rvh.vpn.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LibXrayApiTest {
    @Test fun runRequestUsesApiV3AndInlineJson() {
        val config = """{"log":{"loglevel":"warning"}}"""
        val request = JSONObject(LibXrayApi.runRequest(config))
        assertEquals(3, request.getInt("apiVersion"))
        assertEquals("runXray", request.getString("method"))
        assertEquals(config, request.getJSONObject("payload").getString("xrayJson"))
    }

    @Test fun stopAndStateMethodsUseApiV3() {
        assertEquals("stopXray", JSONObject(LibXrayApi.stopRequest()).getString("method"))
        assertEquals("getXrayState", JSONObject(LibXrayApi.stateRequest()).getString("method"))
        assertEquals(3, JSONObject(LibXrayApi.stateRequest()).getInt("apiVersion"))
    }

    @Test fun tunDefaultsAreIpv4FirstAndValid() {
        val settings = TunSettings()
        assertFalse(settings.enableIpv6)
        assertEquals(1500, settings.mtu)
        assertEquals(30, settings.ipv4Prefix)
        assertEquals(126, settings.ipv6Prefix)
    }

    @Test fun rejectsUnsafeMtu() {
        assertThrows(IllegalArgumentException::class.java) {
            TunSettings(mtu = 9001)
        }
    }
}
