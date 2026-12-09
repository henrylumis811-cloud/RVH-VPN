package com.rvh.vpn.core

/**
 * Adapter implemented by the bundled libXray Android AAR.
 *
 * Implementations must delegate to the official Android wrapper:
 * RegisterDialerController, SetDNS, Invoke, and ResetDNS.
 * This interface intentionally keeps the project buildable before the AAR
 * is supplied; it is not itself an Xray engine.
 */
interface LibXrayRuntime {
    fun registerDialerController(protectFd: (Long) -> Boolean)
    fun setDns(protectFd: (Long) -> Boolean, server: String)
    fun invoke(requestJson: String): String
    fun resetDns()
}

data class NativeInvokeResult(
    val success: Boolean,
    val error: String = "",
    val running: Boolean? = null
)

object LibXrayResponseParser {
    fun parse(response: String): NativeInvokeResult {
        val json = org.json.JSONObject(response)
        val success = json.optBoolean("success", false)
        val error = json.optString("error", "")
        val data = json.optJSONObject("data")
        val running = if (data?.has("running") == true) data.optBoolean("running") else null
        return NativeInvokeResult(success, error, running)
    }
}
