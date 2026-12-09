package com.rvh.vpn.core

import android.net.VpnService
import android.os.ParcelFileDescriptor

/**
 * Creates the Android TUN interface and returns its descriptor to libXray.
 * The coordinator establishes it immediately before starting the native core,
 * then rolls it back if libXray does not confirm a running instance.
 */
class TunInterfaceController(
    private val service: VpnService,
    private val settings: TunSettings = TunSettings()
) {
    fun establish(): ParcelFileDescriptor {
        val builder = service.Builder()
            .setSession("RVH VPN")
            .setMtu(settings.mtu)
            .addAddress(settings.ipv4Address, settings.ipv4Prefix)
            .addDnsServer(settings.ipv4Dns)
            .addRoute("0.0.0.0", 0)

        if (settings.enableIpv6) {
            builder
                .addAddress(settings.ipv6Address, settings.ipv6Prefix)
                .addDnsServer(settings.ipv6Dns)
                .addRoute("::", 0)
        }

        return builder.establish()
            ?: throw IllegalStateException("Android could not establish the VPN interface.")
    }
}

data class TunSettings(
    val mtu: Int = 1500,
    val ipv4Address: String = "10.77.0.1",
    val ipv4Prefix: Int = 30,
    val ipv4Dns: String = "1.1.1.1",
    // IPv6 is opt-in until the native engine has verified IPv6 forwarding.
    // The working reference client used IPv4 default routing and blocked IPv6.
    val enableIpv6: Boolean = false,
    val ipv6Address: String = "fd77:77::1",
    val ipv6Prefix: Int = 126,
    val ipv6Dns: String = "2606:4700:4700::1111"
) {
    init {
        require(mtu in 1280..9000) { "TUN MTU must be between 1280 and 9000." }
        require(ipv4Prefix in 1..32) { "Invalid IPv4 prefix." }
        require(ipv6Prefix in 1..128) { "Invalid IPv6 prefix." }
    }
}
