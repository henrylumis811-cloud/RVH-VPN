package com.rvh.vpn.core

import org.junit.Assert.*
import org.junit.Test

class TunnelStateMachineTest {
    @Test fun cannotBecomeConnectedBeforeVerification() {
        val connecting = TunnelStateMachine.begin(TunnelStatus())
        assertFalse(connecting.isProtected)
        assertNull(TunnelStateMachine.verified(connecting, connecting.generation))
    }

    @Test fun verifiedCurrentGenerationCanConnect() {
        val connecting = TunnelStateMachine.begin(TunnelStatus())
        val verifying = TunnelStateMachine.verifying(connecting, connecting.generation)!!
        val connected = TunnelStateMachine.verified(verifying, verifying.generation)!!
        assertTrue(connected.isProtected)
    }

    @Test fun staleVerificationIsIgnored() {
        val first = TunnelStateMachine.begin(TunnelStatus())
        val second = TunnelStateMachine.begin(first)
        assertNull(TunnelStateMachine.verifying(second, first.generation))
        assertNull(TunnelStateMachine.verified(second, first.generation))
    }

    @Test fun disconnectInvalidatesOldCallbacks() {
        val connecting = TunnelStateMachine.begin(TunnelStatus())
        val disconnecting = TunnelStateMachine.disconnect(connecting)
        assertNull(TunnelStateMachine.failed(disconnecting, connecting.generation, "late failure"))
        assertFalse(disconnecting.isProtected)
    }
}
