package com.openmusic.innertube.network.dns

import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Primary resolver delegating to Android system DNS (getaddrinfo).
 */
class SystemDnsResolver : DnsResolver {
    override val name: String = "SystemDNS"

    /**
     * Resolves [hostname] using Android system DNS [Dns.SYSTEM].
     *
     * @param hostname The domain name to resolve.
     * @return List of resolved [InetAddress] instances.
     * @throws UnknownHostException If system resolution returns empty or fails.
     */
    @Throws(UnknownHostException::class)
    override fun resolve(hostname: String): List<InetAddress> {
        val addresses = Dns.SYSTEM.lookup(hostname)
        if (addresses.isEmpty()) {
            throw UnknownHostException("System DNS returned empty address list for $hostname")
        }
        return addresses
    }
}
