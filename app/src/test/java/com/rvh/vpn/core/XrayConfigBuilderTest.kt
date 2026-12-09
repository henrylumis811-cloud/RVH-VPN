package com.rvh.vpn.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class XrayConfigBuilderTest {
    private val profile = VpnProfile(
        userId = "123e4567-e89b-12d3-a456-426614174000"
    )

    @Test fun buildsVlessRealityOutbound() {
        val config = JSONObject(XrayConfigBuilder.build(profile))
        val outbound = config.getJSONArray("outbounds").getJSONObject(0)
        assertEquals("vless", outbound.getString("protocol"))
        assertEquals("rvh-proxy", outbound.getString("tag"))

        val server = outbound.getJSONObject("settings")
            .getJSONArray("vnext").getJSONObject(0)
        assertEquals(profile.serverAddress, server.getString("address"))
        assertEquals(443, server.getInt("port"))

        val user = server.getJSONArray("users").getJSONObject(0)
        assertEquals(profile.userId, user.getString("id"))
        assertEquals("xtls-rprx-vision", user.getString("flow"))

        val stream = outbound.getJSONObject("streamSettings")
        assertEquals("raw", stream.getString("network"))
        assertEquals("reality", stream.getString("security"))
        val reality = stream.getJSONObject("realitySettings")
        assertEquals(profile.serverName, reality.getString("serverName"))
        assertEquals(profile.publicKey, reality.getString("password"))
        assertFalse("Legacy publicKey field should not be emitted", reality.has("publicKey"))
        assertEquals(profile.shortId, reality.getString("shortId"))
    }


    @Test fun configIncludesAndroidTunInboundAndRoutesItsTrafficToProxy() {
        val config = JSONObject(XrayConfigBuilder.build(profile, 42))
        val inbound = config.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("rvh-tun", inbound.getString("tag"))
        assertEquals("tun", inbound.getString("protocol"))
        assertEquals(0, inbound.getInt("port"))
        assertEquals("rvh-tun", inbound.getJSONObject("settings").getString("name"))
        assertEquals(1500, inbound.getJSONObject("settings").getInt("mtu"))

        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val dnsRule = rules.getJSONObject(0)
        assertEquals("dns-out", dnsRule.getString("outboundTag"))
        assertEquals("53", dnsRule.getString("port"))
        assertEquals("rvh-tun", dnsRule.getJSONArray("inboundTag").getString(0))
        val proxyRule = rules.getJSONObject(1)
        assertEquals("rvh-proxy", proxyRule.getString("outboundTag"))
        assertEquals("rvh-tun", proxyRule.getJSONArray("inboundTag").getString(0))
        assertEquals("42", config.getJSONObject("env").getString("xray.tun.fd"))
        val outbound = config.getJSONArray("outbounds").getJSONObject(0)
        assertEquals("raw", outbound.getJSONObject("streamSettings").getString("network"))
    }

    @Test fun rejectsInvalidProfileBeforeBuildingConfig() {
        val invalid = profile.copy(userId = "not-a-uuid")
        assertThrows(IllegalArgumentException::class.java) {
            XrayConfigBuilder.build(invalid)
        }
    }

    @Test fun configIncludesDnsAndProxyRouting() {
        val config = JSONObject(XrayConfigBuilder.build(profile))
        val dnsServers = config.getJSONObject("dns").getJSONArray("servers")
        assertEquals("https://1.1.1.1/dns-query", dnsServers.getString(0))
        assertEquals("https://8.8.8.8/dns-query", dnsServers.getString(1))
        val dnsOutbound = config.getJSONArray("outbounds").getJSONObject(1)
        assertEquals("dns", dnsOutbound.getString("protocol"))
        assertEquals("dns-out", dnsOutbound.getString("tag"))
        assertTrue(config.getJSONObject("routing").getJSONArray("rules").length() >= 2)
    }
}
