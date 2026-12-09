package com.rvh.vpn.core

enum class TunnelPhase {
    IDLE,
    WAITING_FOR_PERMISSION,
    CONNECTING,
    VERIFYING,
    CONNECTED,
    DISCONNECTING,
    FAILED
}

data class TunnelStatus(
    val phase: TunnelPhase = TunnelPhase.IDLE,
    val message: String = "Not connected",
    val generation: Long = 0L
) {
    val isProtected: Boolean
        get() = phase == TunnelPhase.CONNECTED
}

/**
 * Pure state transitions. Only a verified result may produce CONNECTED.
 * Generation numbers allow callers to discard stale asynchronous results.
 */
object TunnelStateMachine {
    fun begin(current: TunnelStatus): TunnelStatus =
        TunnelStatus(TunnelPhase.CONNECTING, "Starting secure connection", current.generation + 1)

    fun permissionRequired(current: TunnelStatus): TunnelStatus =
        current.copy(phase = TunnelPhase.WAITING_FOR_PERMISSION, message = "VPN permission required")

    fun verifying(current: TunnelStatus, generation: Long): TunnelStatus? =
        if (generation != current.generation || current.phase != TunnelPhase.CONNECTING) null
        else current.copy(phase = TunnelPhase.VERIFYING, message = "Verifying tunnel")

    fun verified(current: TunnelStatus, generation: Long): TunnelStatus? =
        if (generation != current.generation || current.phase != TunnelPhase.VERIFYING) null
        else current.copy(phase = TunnelPhase.CONNECTED, message = "Tunnel verified")

    fun failed(current: TunnelStatus, generation: Long, reason: String): TunnelStatus? =
        if (generation != current.generation) null
        else current.copy(phase = TunnelPhase.FAILED, message = reason)

    fun disconnect(current: TunnelStatus): TunnelStatus =
        current.copy(phase = TunnelPhase.DISCONNECTING, message = "Disconnecting", generation = current.generation + 1)

    fun stopped(current: TunnelStatus): TunnelStatus =
        current.copy(phase = TunnelPhase.IDLE, message = "Not connected")
}
