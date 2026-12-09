package com.rvh.vpn.core

import java.net.HttpURLConnection
import java.net.URI

/**
 * End-to-end routing probe. These are ordinary, unprotected app sockets, so
 * Android's VPN default route must carry them. Two independent HTTPS endpoints
 * avoid treating a single provider outage or endpoint block as a dead tunnel.
 *
 * A successful probe confirms reachability through the active VPN route; it
 * does not measure throughput, prove the server's egress identity, or guarantee
 * long-term connection stability.
 */
object TunnelTrafficVerifier {
    private val endpoints = listOf(
        ProbeEndpoint(
            url = "https://www.cloudflare.com/cdn-cgi/trace",
            accepts = { code, body -> code == HttpURLConnection.HTTP_OK && body.lineSequence().any { it.startsWith("ip=") } }
        ),
        ProbeEndpoint(
            url = "https://www.google.com/generate_204",
            accepts = { code, _ -> code == 204 }
        )
    )

    fun verify(): String {
        val failures = mutableListOf<String>()
        for (endpoint in endpoints) {
            val result = runCatching { probe(endpoint) }
            if (result.isSuccess) return "Tunnel traffic verified"
            val cause = result.exceptionOrNull()
            failures += cause?.message?.take(100) ?: "Probe failed"
        }
        throw IllegalStateException(
            "VPN started, but traffic verification failed: ${failures.joinToString("; ")}"
        )
    }

    private fun probe(endpoint: ProbeEndpoint) {
        val connection = (URI.create(endpoint.url).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            requestMethod = "GET"
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Connection", "close")
        }
        try {
            val code = connection.responseCode
            val body = if (code in 200..299 && code != 204) {
                connection.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(4096)
                    val count = reader.read(buffer)
                    if (count > 0) String(buffer, 0, count) else ""
                }
            } else {
                ""
            }
            check(endpoint.accepts(code, body)) {
                "Probe ${URI.create(endpoint.url).host} returned HTTP $code"
            }
        } finally {
            connection.disconnect()
        }
    }

    private data class ProbeEndpoint(
        val url: String,
        val accepts: (Int, String) -> Boolean
    )
}
