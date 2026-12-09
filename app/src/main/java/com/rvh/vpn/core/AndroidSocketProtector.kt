package com.rvh.vpn.core

import android.net.VpnService

/**
 * Protects Xray's own sockets from being captured by the VPN's default route.
 *
 * The official libXray DialerController.ProtectFd callback must delegate here.
 * A false result must be propagated to libXray; do not silently allow an
 * unprotected socket because that can create a routing loop.
 */
class AndroidSocketProtector(
    private val vpnService: VpnService
) {
    fun protect(fileDescriptor: Long): Boolean {
        // gomobile exposes the native descriptor as int64, while Android
        // VpnService.protect accepts a Java Int file descriptor.
        if (fileDescriptor < 0L || fileDescriptor > Int.MAX_VALUE.toLong()) return false
        return vpnService.protect(fileDescriptor.toInt())
    }
}
