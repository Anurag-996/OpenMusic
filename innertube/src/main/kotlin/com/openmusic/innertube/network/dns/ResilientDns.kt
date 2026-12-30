package com.openmusic.innertube.network.dns

import okhttp3.Dns
import timber.log.Timber
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

/**
 * Production-quality, resilient DNS implementation for OpenMusic.
 *
 * Sequence:
 * 1. Check thread-safe memory [DnsCache].
 * 2. Deduplicate concurrent requests (single-flight) to prevent DNS lookup storms.
 * 3. Try [SystemDnsResolver] (Android system getaddrinfo).
 * 4. Fallback to [UdpDnsResolver] (standard RFC 1035 UDP queries to 1.1.1.1, 8.8.8.8, 9.9.9.9).
 * 5. Fallback to [DohDnsResolver] (DNS-over-HTTPS queries via IP-only Cloudflare/Google endpoints).
 * 6. Cache successful results for reasonable TTL.
 *
 * Never hardcodes target IPs, never bypasses TLS validation, and preserves result ordering.
 */
class ResilientDns(
    private val resolvers: List<DnsResolver> = listOf(
        SystemDnsResolver(),
        UdpDnsResolver(),
        DohDnsResolver()
    ),
    val cache: DnsCache = DnsCache()
) : Dns {

    companion object {
        private const val TAG = "OM-DNS"
    }

    private val inFlight = ConcurrentHashMap<String, CompletableFuture<List<InetAddress>>>()

    /**
     * Resolves the IP addresses for [hostname] using cache, single-flight deduplication,
     * and cascading resolver fallback.
     *
     * @param hostname The domain name to resolve.
     * @return List of resolved [InetAddress] instances.
     * @throws UnknownHostException If all resolvers fail to resolve the hostname.
     */
    @Throws(UnknownHostException::class)
    override fun lookup(hostname: String): List<InetAddress> {
        // Fast path: Check cache
        val cached = cache.get(hostname)
        if (cached != null && cached.isNotEmpty()) {
            Timber.tag(TAG).d("DNS cache hit for %s (%d addresses)", hostname, cached.size)
            return cached
        }

        // Single-flight deduplication: ensure only one resolution in-flight per hostname
        var isOriginator = false
        val future = inFlight.computeIfAbsent(hostname) {
            isOriginator = true
            CompletableFuture<List<InetAddress>>()
        }

        if (!isOriginator) {
            Timber.tag(TAG).d("Coalescing concurrent DNS lookup for %s", hostname)
            return try {
                future.get()
            } catch (e: Exception) {
                val cause = e.cause
                if (cause is UnknownHostException) throw cause
                throw UnknownHostException("DNS lookup failed for $hostname: ${e.message}")
            }
        }

        // We are the originator thread: execute resolution chain
        try {
            val resolvedAddresses = performResolution(hostname)
            future.complete(resolvedAddresses)
            return resolvedAddresses
        } catch (e: Throwable) {
            future.completeExceptionally(e)
            if (e is UnknownHostException) throw e
            throw UnknownHostException("Unable to resolve host \"$hostname\": ${e.message}")
        } finally {
            inFlight.remove(hostname)
        }
    }

    @Throws(UnknownHostException::class)
    private fun performResolution(hostname: String): List<InetAddress> {
        val errors = mutableListOf<String>()

        for (resolver in resolvers) {
            try {
                val addresses = resolver.resolve(hostname)
                if (addresses.isNotEmpty()) {
                    Timber.tag(TAG).i(
                        "Resolved %s via %s: %d addresses (%s)",
                        hostname,
                        resolver.name,
                        addresses.size,
                        addresses.joinToString(", ") { it.hostAddress ?: "" }
                    )
                    cache.put(hostname, addresses)
                    return addresses
                }
            } catch (e: Exception) {
                val errorMsg = "${resolver.name}: ${e.message ?: e.javaClass.simpleName}"
                Timber.tag(TAG).w("Resolver %s failed for %s: %s", resolver.name, hostname, e.message)
                errors.add(errorMsg)
            }
        }

        Timber.tag(TAG).e("All DNS resolvers failed for %s. Failures: %s", hostname, errors.joinToString("; "))
        throw UnknownHostException("Unable to resolve host \"$hostname\": All resolvers failed (${errors.joinToString(", ")})")
    }

    /**
     * Invalidate cache for a specific hostname or entirely on network reconnect/transition.
     */
    fun invalidate(hostname: String? = null) {
        cache.invalidate(hostname)
    }
}
