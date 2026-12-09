package com.rvh.vpn.core

import org.json.JSONObject

/**
 * Typed construction of the documented libXray Invoke API v3 messages.
 * This is a protocol boundary only; it does not load a native library.
 */
object LibXrayApi {
    const val API_VERSION = 3

    fun runRequest(xrayJson: String): String = request(
        method = "runXray",
        payload = JSONObject().put("xrayJson", xrayJson)
    )

    fun stopRequest(): String = request("stopXray", JSONObject())

    fun stateRequest(): String = request("getXrayState", JSONObject())

    private fun request(method: String, payload: JSONObject): String =
        JSONObject()
            .put("apiVersion", API_VERSION)
            .put("method", method)
            .put("payload", payload)
            .toString()
}
