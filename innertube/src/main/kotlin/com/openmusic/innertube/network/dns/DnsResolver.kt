package com.openmusic.innertube.network.dns

import java.net.InetAddress

/**
 * Interface representing a DNS resolver strategy.
 */
interface DnsResolver {
    /** Human-readable identifier of this resolver strategy. */
    val name: String

    /**
     * Resolves the IP addresses for the given [hostname].
     *
     * @param hostname Target domain name.
     * @return List of resolved [InetAddress] instances.
     * @throws Exception If resolution fails.
     */
    @Throws(Exception::class)
    fun resolve(hostname: String): List<InetAddress>
}
