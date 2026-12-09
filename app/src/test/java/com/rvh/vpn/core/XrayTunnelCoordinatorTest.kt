package com.rvh.vpn.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class XrayTunnelCoordinatorTest {
    private class FakeTun(override val fileDescriptor: Int = 27) : TunHandle {
        var closed = false
        var failClose = false
        override fun close() {
            if (failClose) throw IllegalStateException("TUN close failed")
            closed = true
        }
    }

    private class FakeRuntime : LibXrayRuntime {
        val calls = mutableListOf<String>()
        var running = false
        var failStart = false
        var failStop = false
        var failResetDns = false
        var failSetDns = false
        var failState = false
        override fun registerDialerController(protectFd: (Long) -> Boolean) { calls += "register" }
        override fun setDns(protectFd: (Long) -> Boolean, server: String) {
            calls += "dns:$server"
            if (failSetDns) throw IllegalStateException("DNS setup failed")
        }
        override fun invoke(requestJson: String): String {
            val method = JSONObject(requestJson).getString("method")
            calls += method
            return when (method) {
                "runXray" -> {
                    if (failStart) """{"success":false,"error":"start failed","data":null}"""
                    else {
                        running = true
                        """{"success":true,"error":"","data":{}}"""
                    }
                }
                "getXrayState" -> if (failState) {
                    """{"success":false,"error":"state unavailable","data":null}"""
                } else {
                    """{"success":true,"error":"","data":{"running":$running}}"""
                }
                "stopXray" -> {
                    if (!failStop) running = false
                    if (failStop) """{"success":false,"error":"stop failed","data":null}"""
                    else """{"success":true,"error":"","data":{}}"""
                }
                else -> """{"success":false,"error":"unknown","data":null}"""
            }
        }
        override fun resetDns() {
            calls += "resetDns"
            if (failResetDns) throw IllegalStateException("DNS reset failed")
        }
    }

    private val profile = VpnProfile(userId = "123e4567-e89b-12d3-a456-426614174000")

    @Test fun startRequiresNativeRunningConfirmation() {
        val runtime = FakeRuntime()
        val tun = FakeTun()
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = tun
        }, { true })

        coordinator.start(profile)
        assertTrue(coordinator.isRunning())
        assertFalse(tun.closed)
        assertEquals(
            listOf("register", "dns:1.1.1.1:53", "runXray", "getXrayState"),
            runtime.calls
        )
        coordinator.stop()
        assertFalse(coordinator.isRunning())
        assertTrue(tun.closed)
        assertEquals("resetDns", runtime.calls.last())
        assertEquals("getXrayState", runtime.calls[runtime.calls.lastIndex - 1])
    }

    @Test fun failedStartRollsBackDnsAndTun() {
        val runtime = FakeRuntime().apply { failStart = true }
        val tun = FakeTun()
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = tun
        }, { true })

        assertThrows(IllegalStateException::class.java) { coordinator.start(profile) }
        assertFalse(coordinator.isRunning())
        assertTrue(tun.closed)
        assertTrue(runtime.calls.contains("resetDns"))
    }

    @Test fun unconfirmedNativeStopKeepsTunAndDnsForRetry() {
        val runtime = FakeRuntime().apply { failStop = true }
        val tun = FakeTun()
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = tun
        }, { true })
        coordinator.start(profile)

        assertThrows(IllegalStateException::class.java) { coordinator.stop() }
        assertFalse(tun.closed)
        assertTrue(coordinator.isRunning())
        assertFalse(runtime.calls.contains("resetDns"))

        runtime.failStop = false
        coordinator.stop()
        assertTrue(tun.closed)
        assertFalse(coordinator.isRunning())
        assertEquals(1, runtime.calls.count { it == "resetDns" })
    }

    @Test fun dnsResetFailureIsReportedAfterTunIsClosed() {
        val runtime = FakeRuntime().apply { failResetDns = true }
        val tun = FakeTun()
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = tun
        }, { true })
        coordinator.start(profile)

        val error = assertThrows(IllegalStateException::class.java) { coordinator.stop() }
        assertEquals("DNS reset failed", error.message)
        assertTrue(tun.closed)
        assertFalse(coordinator.isRunning())
        assertTrue(coordinator.hasPendingResources())
        // DNS cleanup remains pending and can be retried independently.
        runtime.failResetDns = false
        coordinator.stop()
        assertFalse(coordinator.hasPendingResources())
        assertEquals(2, runtime.calls.count { it == "resetDns" })
    }


    @Test fun uncertainStartupStateRetainsTunUntilStopCanBeConfirmed() {
        val runtime = FakeRuntime().apply { failState = true }
        val tun = FakeTun()
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = tun
        }, { true })

        assertThrows(IllegalStateException::class.java) { coordinator.start(profile) }
        assertFalse(tun.closed)
        assertTrue(coordinator.hasPendingResources())

        runtime.failState = false
        coordinator.stop()
        assertTrue(tun.closed)
        assertFalse(coordinator.hasPendingResources())
    }

    @Test fun partialDnsSetupFailureStillAttemptsReset() {
        val runtime = FakeRuntime().apply { failSetDns = true }
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = FakeTun()
        }, { true })

        assertThrows(IllegalStateException::class.java) { coordinator.start(profile) }
        assertTrue(runtime.calls.contains("resetDns"))
        assertFalse(coordinator.isRunning())
    }

    @Test fun unavailableNativeStateNeverReleasesTun() {
        val runtime = FakeRuntime()
        val tun = FakeTun()
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = tun
        }, { true })
        coordinator.start(profile)

        runtime.failState = true
        assertThrows(IllegalStateException::class.java) { coordinator.stop() }
        assertFalse(tun.closed)
        assertTrue(coordinator.isRunning())
        assertFalse(runtime.calls.contains("resetDns"))

        runtime.failState = false
        coordinator.stop()
        assertTrue(tun.closed)
    }

    @Test fun tunCloseFailureRetainsHandleForRetry() {
        val runtime = FakeRuntime()
        val tun = FakeTun().apply { failClose = true }
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = tun
        }, { true })
        coordinator.start(profile)

        val error = assertThrows(IllegalStateException::class.java) { coordinator.stop() }
        assertEquals("TUN close failed", error.message)
        assertFalse(tun.closed)
        assertTrue(coordinator.hasPendingResources())

        tun.failClose = false
        coordinator.stop()
        assertTrue(tun.closed)
        assertFalse(coordinator.hasPendingResources())
    }

    @Test fun duplicateStartIsRejected() {
        val runtime = FakeRuntime()
        val coordinator = XrayTunnelCoordinator(runtime, object : TunProvider {
            override fun establish() = FakeTun()
        }, { true })
        coordinator.start(profile)
        assertThrows(IllegalStateException::class.java) { coordinator.start(profile) }
        coordinator.stop()
    }
}
