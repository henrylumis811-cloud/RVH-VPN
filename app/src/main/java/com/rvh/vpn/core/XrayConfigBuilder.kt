package com.rvh.vpn.core

import org.json.JSONArray
import org.json.JSONObject

object XrayConfigBuilder {
    fun build(profile: VpnProfile, tunFileDescriptor: Int? = null): String {
        val validation = profile.validate()
        require(validation.isValid) {
            validation.errors.firstOrNull() ?: "Invalid VPN profile."
        }

        val outbound = JSONObject()
            .put("tag", "rvh-proxy")
            .put("protocol", "vless")
            .put(
                "settings",
                JSONObject().put(
                    "vnext",
                    JSONArray().put(
                        JSONObject()
                            .put("address", profile.serverAddress)
                            .put("port", profile.port.toInt())
                            .put(
                                "users",
                                JSONArray().put(
                                    JSONObject()
                                        .put("id", profile.userId)
                                        .put("encryption", "none")
                                        .put("flow", "xtls-rprx-vision")
                                )
                            )
                    )
                )
            )
            .put(
                "streamSettings",
                JSONObject()
                    .put("network", "raw")
                    .put("security", "reality")
                    .put(
                        "realitySettings",
                        JSONObject()
                            .put("serverName", profile.serverName)
                            .put("fingerprint", "chrome")
                            .put("password", profile.publicKey)
                            .put("shortId", profile.shortId)
                            .put("spiderX", "/")
                    )
            )

        val direct = JSONObject()
            .put("tag", "direct")
            .put("protocol", "freedom")
            .put("settings", JSONObject())

        // DNS packets from Android's VpnService DNS server must be handed to
        // Xray's DNS outbound. Sending raw port-53 packets straight through
        // VLESS bypasses Xray's built-in resolver and can leave Android unable
        // to resolve hostnames even while the native core reports running.
        val dns = JSONObject()
            .put("tag", "dns-out")
            .put("protocol", "dns")
            .put("settings", JSONObject())

        val blocked = JSONObject()
            .put("tag", "block")
            .put("protocol", "blackhole")
            .put("settings", JSONObject().put("response", JSONObject().put("type", "none")))

        val config = JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put(
                "dns",
                JSONObject().put(
                    "servers",
                    JSONArray()
                        // Non-local DoH requests follow Xray routing and therefore
                        // use the VLESS proxy rather than the phone's direct uplink.
                        .put("https://1.1.1.1/dns-query")
                        .put("https://8.8.8.8/dns-query")
                )
            )
            .put(
                "inbounds",
                JSONArray().put(
                    JSONObject()
                        .put("tag", "rvh-tun")
                        .put("port", 0)
                        .put("protocol", "tun")
                        .put("settings", JSONObject().put("name", "rvh-tun").put("mtu", 1500))
                )
            )
            .put(
                "outbounds",
                JSONArray().put(outbound).put(dns).put(direct).put(blocked)
            )
            .put(
                "routing",
                JSONObject()
                    .put("domainStrategy", "AsIs")
                    .put(
                        "rules",
                        JSONArray()
                            // Must precede the general TUN rule so DNS is
                            // intercepted by Xray's built-in DNS module.
                            .put(
                                JSONObject()
                                    .put("type", "field")
                                    .put("inboundTag", JSONArray().put("rvh-tun"))
                                    .put("network", "tcp,udp")
                                    .put("port", "53")
                                    .put("outboundTag", "dns-out")
                            )
                            .put(
                                JSONObject()
                                    .put("type", "field")
                                    .put("inboundTag", JSONArray().put("rvh-tun"))
                                    .put("outboundTag", "rvh-proxy")
                                    .put("network", "tcp,udp")
                            )
                    )
            )

        if (tunFileDescriptor != null) {
            require(tunFileDescriptor >= 0) { "TUN file descriptor must be non-negative." }
            config.put(
                "env",
                JSONObject().put("xray.tun.fd", tunFileDescriptor.toString())
            )
        }
        return config.toString(2)
    }
}
