package com.rvh.vpn.core

/**
 * Serializes native Xray, Android TUN, and DNS lifecycle operations.
 * TUN and DNS resources remain allocated until native shutdown is confirmed.
 */
class XrayTunnelCoordinator(
    private val runtime: LibXrayRuntime,
    private val tunProvider: TunProvider,
    private val protectSocket: (Long) -> Boolean,
    private val dnsServer: String = "1.1.1.1:53"
) {
    private val lock = Any()
    private var activeTun: TunHandle? = null
    private var dnsInstalled = false
    private var running = false

    fun start(profile: VpnProfile) = synchronized(lock) {
        check(!running && activeTun == null) {
            "RVH VPN is already running or awaiting native cleanup."
        }
        val validation = profile.validate()
        require(validation.isValid) {
            validation.errors.firstOrNull() ?: "Invalid VPN profile."
        }

        var tun: TunHandle? = null
        var nativeStartAttempted = false
        try {
            runtime.registerDialerController(protectSocket)
            // Set before the call: DNS may be partially installed before a throw.
            dnsInstalled = true
            runtime.setDns(protectSocket, dnsServer)

            tun = tunProvider.establish()
            val config = XrayConfigBuilder.build(profile, tun.fileDescriptor)
            nativeStartAttempted = true
            val start = LibXrayResponseParser.parse(
                runtime.invoke(LibXrayApi.runRequest(config))
            )
            check(start.success) {
                start.error.ifBlank { "Xray rejected the start request." }
            }

            val state = LibXrayResponseParser.parse(
                runtime.invoke(LibXrayApi.stateRequest())
            )
            check(state.success && state.running == true) {
                state.error.ifBlank { "Xray did not confirm that it is running." }
            }

            activeTun = tun
            running = true
        } catch (error: Exception) {
            if (nativeStartAttempted) {
                val stopped = try {
                    stopNativeAndConfirm()
                } catch (cleanupError: Exception) {
                    error.addSuppressed(cleanupError)
                    false
                }
                if (!stopped) {
                    // Native state is uncertain: keep resources for a safe retry.
                    activeTun = tun
                    running = true
                    throw error
                }
            }
            activeTun = tun
            cleanupResources(error)
            running = false
            throw error
        }
    }

    fun stop() = synchronized(lock) {
        if (!running && activeTun == null && !dnsInstalled) return@synchronized
        check(stopNativeAndConfirm()) {
            "Xray shutdown could not be confirmed; TUN and DNS resources remain allocated for a safe retry."
        }
        running = false
        cleanupResources(null)?.let { throw it }
    }

    /** Require an explicit native running=false before releasing the TUN. */
    private fun stopNativeAndConfirm(): Boolean {
        var failure: Exception? = null
        try {
            val response = LibXrayResponseParser.parse(
                runtime.invoke(LibXrayApi.stopRequest())
            )
            if (!response.success) {
                failure = IllegalStateException(
                    response.error.ifBlank { "Xray did not accept the stop request." }
                )
            }
        } catch (error: Exception) {
            failure = error
        }

        val state = try {
            LibXrayResponseParser.parse(runtime.invoke(LibXrayApi.stateRequest()))
        } catch (error: Exception) {
            failure = mergeFailure(failure, error)
            null
        }
        if (state?.success == true && state.running == false) return true

        val stateFailure = when {
            state == null -> null
            !state.success -> IllegalStateException(
                state.error.ifBlank { "Could not read native Xray state." }
            )
            state.running == true -> IllegalStateException("Xray still reports that it is running.")
            else -> IllegalStateException("Native Xray state is unavailable.")
        }
        if (stateFailure != null) failure = mergeFailure(failure, stateFailure)
        failure?.let { throw it }
        return false
    }

    /** Attempt both cleanups; only clear ownership after successful release. */
    private fun cleanupResources(initial: Exception?): Exception? {
        var failure = initial
        if (dnsInstalled) {
            try {
                runtime.resetDns()
                dnsInstalled = false
            } catch (error: Exception) {
                failure = mergeFailure(failure, error)
            }
        }
        val tun = activeTun
        if (tun != null) {
            try {
                tun.close()
                activeTun = null
            } catch (error: Exception) {
                failure = mergeFailure(failure, error)
            }
        }
        return failure
    }

    private fun mergeFailure(current: Exception?, next: Exception): Exception {
        if (current == null) return next
        current.addSuppressed(next)
        return current
    }

    fun isRunning(): Boolean = synchronized(lock) { running }

    /** True while any native, TUN, or DNS resource still needs ownership/cleanup. */
    fun hasPendingResources(): Boolean = synchronized(lock) {
        running || activeTun != null || dnsInstalled
    }
}

interface TunProvider {
    fun establish(): TunHandle
}

interface TunHandle : AutoCloseable {
    val fileDescriptor: Int
}
