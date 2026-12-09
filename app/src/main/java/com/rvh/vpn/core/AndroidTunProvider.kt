package com.rvh.vpn.core

import android.net.VpnService
import android.os.ParcelFileDescriptor

class AndroidTunProvider(
    private val service: VpnService,
    private val settings: TunSettings = TunSettings()
) : TunProvider {
    override fun establish(): TunHandle {
        val pfd = TunInterfaceController(service, settings).establish()
        return AndroidTunHandle(pfd)
    }
}

class AndroidTunHandle(
    private val descriptor: ParcelFileDescriptor
) : TunHandle {
    override val fileDescriptor: Int
        get() = descriptor.fd

    override fun close() {
        descriptor.close()
    }
}
