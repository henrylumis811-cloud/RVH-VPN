package com.rvh.vpn.core

import java.util.UUID
import java.util.Base64

data class VpnProfile(
    val serverAddress: String = "160.202.65.147",
    val port: String = "443",
    val userId: String = "",
    val serverName: String = "www.microsoft.com",
    val publicKey: String = "gon3MKzfEYUTkZcRRcPDYg2ntfFPlgBoOnfvLYqcOR0",
    val shortId: String = "43de0a5c8735c357"
) {
    fun validate(): ProfileValidation {
        val errors = mutableListOf<String>()
        if (!isValidServerAddress(serverAddress)) {
            errors += "Enter a valid server hostname or IPv4 address."
        }
        val portNumber = port.toIntOrNull()
        if (portNumber == null || portNumber !in 1..65535) errors += "Port must be between 1 and 65535."
        val canonicalUuid = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        if (!canonicalUuid.matches(userId) || runCatching { UUID.fromString(userId) }.isFailure) {
            errors += "Enter a valid client UUID."
        }
        if (!serverName.matches(Regex("(?=.{1,253}$)([A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)(\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*"))) {
            errors += "Enter a valid server name (SNI)."
        }
        if (!isValidRealityPublicKey(publicKey)) {
            errors += "REALITY public key must be a valid 32-byte base64url key."
        }
        if (!shortId.matches(Regex("(?:[0-9a-fA-F]{2}){0,8}"))) errors += "Short ID must contain up to 16 hexadecimal characters."
        return ProfileValidation(errors.isEmpty(), errors)
    }

    private fun isValidServerAddress(value: String): Boolean {
        if (value.isBlank() || value.length > 253 || value.any { it.isWhitespace() }) return false
        val ipv4 = value.split('.')
        if (ipv4.size == 4 && ipv4.all { part ->
                part.isNotEmpty() && part.length <= 3 && part.all(Char::isDigit)
            }) {
            return ipv4.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }
        }
        val hostname = Regex("(?=.{1,253}$)([A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)(\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*")
        return hostname.matches(value)
    }

    private fun isValidRealityPublicKey(value: String): Boolean {
        if (!value.matches(Regex("[A-Za-z0-9_-]{43}"))) return false
        return runCatching {
            val decoded = Base64.getUrlDecoder().decode(value)
            decoded.size == 32 && Base64.getUrlEncoder().withoutPadding().encodeToString(decoded) == value
        }.getOrDefault(false)
    }
}

data class ProfileValidation(val isValid: Boolean, val errors: List<String>)
