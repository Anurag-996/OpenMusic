package com.openmusic.innertube.network.dns

import timber.log.Timber
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe memory cache for DNS lookup results with TTL and invalidation support.
 */
class DnsCache(
    private val defaultTtlMs: Long = 10 * 60 * 1000L // 10 minutes
) {
    companion object {
        private const val TAG = "OM-DNS"
    }

    data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    ) {
        fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs >= expiresAtMs
    }

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    /**
     * Retrieves cached IP addresses for [hostname] if present and not expired.
     *
     * @param hostname The queried domain name.
     * @param nowMs Current time in milliseconds for expiry calculation.
     * @return List of cached [InetAddress] instances or `null` if expired/missing.
     */
    fun get(hostname: String, nowMs: Long = System.currentTimeMillis()): List<InetAddress>? {
        val entry = cache[hostname] ?: return null
        if (entry.isExpired(nowMs)) {
            cache.remove(hostname)
            Timber.tag(TAG).d("DNS cache expired for %s", hostname)
            return null
        }
        return entry.addresses
    }

    /**
     * Stores resolved IP addresses for [hostname] with a specified time-to-live.
     *
     * @param hostname The resolved domain name.
     * @param addresses The resolved IP addresses.
     * @param ttlMs Time-to-live in milliseconds.
     * @param nowMs Insertion timestamp.
     */
    fun put(hostname: String, addresses: List<InetAddress>, ttlMs: Long = defaultTtlMs, nowMs: Long = System.currentTimeMillis()) {
        if (addresses.isEmpty()) return
        val expiresAt = nowMs + ttlMs
        cache[hostname] = CacheEntry(addresses, expiresAt)
        Timber.tag(TAG).d("DNS cached %s -> %d addresses (TTL %d ms)", hostname, addresses.size, ttlMs)
    }

    /**
     * Evicts cached records for [hostname], or clears the entire cache if [hostname] is `null`.
     *
     * @param hostname Specific domain to invalidate, or `null` to flush all entries.
     */
    fun invalidate(hostname: String? = null) {
        if (hostname != null) {
            cache.remove(hostname)
            Timber.tag(TAG).d("Invalidated DNS cache for %s", hostname)
        } else {
            cache.clear()
            Timber.tag(TAG).i("Cleared all DNS cache")
        }
    }

    /**
     * Removes expired records from the cache.
     *
     * @param nowMs Current timestamp.
     */
    fun pruneExpired(nowMs: Long = System.currentTimeMillis()) {
        val iterator = cache.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next().value
            if (entry.isExpired(nowMs)) {
                iterator.remove()
            }
        }
    }

    /**
     * Current number of entries in the DNS cache.
     */
    val size: Int
        get() = cache.size
}
