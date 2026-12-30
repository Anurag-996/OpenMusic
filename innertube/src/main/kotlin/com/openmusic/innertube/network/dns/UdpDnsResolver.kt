package com.openmusic.innertube.network.dns

import timber.log.Timber
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.util.Random

/**
 * Fallback DNS resolver using standard RFC 1035 UDP queries directly to public DNS resolvers
 * (Cloudflare 1.1.1.1, Google 8.8.8.8, Quad9 9.9.9.9).
 *
 * This bypasses the broken system getaddrinfo daemon without hardcoding any YouTube or target IPs.
 */
class UdpDnsResolver(
    private val dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8", "9.9.9.9", "1.0.0.1"),
    private val timeoutMs: Int = 2500
) : DnsResolver {

    companion object {
        private const val TAG = "OM-DNS"
        private const val TYPE_A = 1
        private const val TYPE_AAAA = 28
        private const val CLASS_IN = 1
        private const val DNS_PORT = 53
    }

    override val name: String = "UdpDNS"
    private val random = Random()

    /**
     * Resolves [hostname] by sending RFC 1035 UDP query packets directly to public DNS IP addresses.
     *
     * @param hostname The domain name to resolve.
     * @return List of resolved [InetAddress] instances.
     * @throws UnknownHostException If all UDP DNS servers fail or time out.
     */
    @Throws(UnknownHostException::class)
    override fun resolve(hostname: String): List<InetAddress> {
        val results = mutableListOf<InetAddress>()
        var lastException: Exception? = null

        for (serverIp in dnsServers) {
            try {
                val serverAddr = InetAddress.getByName(serverIp)

                // Query IPv4 (A record)
                val aRecords = queryDns(serverAddr, hostname, TYPE_A)
                results.addAll(aRecords)

                // Query IPv6 (AAAA record)
                try {
                    val aaaaRecords = queryDns(serverAddr, hostname, TYPE_AAAA)
                    results.addAll(aaaaRecords)
                } catch (e: Exception) {
                    // Non-fatal if IPv6 fails or is not configured
                    Timber.tag(TAG).d("AAAA lookup failed for %s on %s: %s", hostname, serverIp, e.message)
                }

                if (results.isNotEmpty()) {
                    Timber.tag(TAG).d("UdpDNS resolved %s via %s: %d addresses", hostname, serverIp, results.size)
                    return results.distinct()
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "UdpDNS server %s failed for %s", serverIp, hostname)
                lastException = e
            }
        }

        throw UnknownHostException("UdpDNS could not resolve $hostname on any public DNS servers: ${lastException?.message}")
    }

    private fun queryDns(serverAddr: InetAddress, hostname: String, recordType: Int): List<InetAddress> {
        val queryId = random.nextInt(0xFFFF).toShort()
        val queryData = buildQueryPacket(queryId, hostname, recordType)

        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            val sendPacket = DatagramPacket(queryData, queryData.size, serverAddr, DNS_PORT)
            socket.send(sendPacket)

            val receiveBuffer = ByteArray(1024)
            val receivePacket = DatagramPacket(receiveBuffer, receiveBuffer.size)
            socket.receive(receivePacket)

            return try {
                parseResponsePacket(receivePacket.data, receivePacket.length, queryId, hostname)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "UdpDNS malformed response packet from %s for %s", serverAddr, hostname)
                emptyList()
            }
        }
    }

    private fun buildQueryPacket(id: Short, hostname: String, recordType: Int): ByteArray {
        val buffer = ByteBuffer.allocate(512)
        // 1. Transaction ID
        buffer.putShort(id)
        // 2. Flags: 0x0100 (Standard query with Recursion Desired)
        buffer.putShort(0x0100.toShort())
        // 3. QDCOUNT: 1 question
        buffer.putShort(1.toShort())
        // 4. ANCOUNT, NSCOUNT, ARCOUNT: 0
        buffer.putShort(0.toShort())
        buffer.putShort(0.toShort())
        buffer.putShort(0.toShort())

        // 5. QNAME: series of length-prefixed labels
        val labels = hostname.trimEnd('.').split('.').filter { it.isNotEmpty() }
        if (labels.isEmpty()) {
            throw IllegalArgumentException("Invalid hostname: $hostname")
        }
        for (label in labels) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            if (bytes.size > 63) {
                throw IllegalArgumentException("DNS label exceeds 63 bytes: $label")
            }
            buffer.put(bytes.size.toByte())
            buffer.put(bytes)
        }
        buffer.put(0.toByte()) // Null terminator

        // 6. QTYPE & QCLASS
        buffer.putShort(recordType.toShort())
        buffer.putShort(CLASS_IN.toShort())

        val result = ByteArray(buffer.position())
        System.arraycopy(buffer.array(), 0, result, 0, result.size)
        return result
    }

    private fun parseResponsePacket(
        data: ByteArray,
        length: Int,
        expectedId: Short,
        hostname: String
    ): List<InetAddress> {
        if (length < 12) return emptyList()
        val buffer = ByteBuffer.wrap(data, 0, length)

        val id = buffer.short
        if (id != expectedId) {
            Timber.tag(TAG).w("UdpDNS ID mismatch: expected %d, got %d", expectedId, id)
            return emptyList()
        }

        val flags = buffer.short.toInt() and 0xFFFF
        val rcode = flags and 0x000F
        if (rcode != 0) {
            Timber.tag(TAG).d("UdpDNS response RCODE error: %d for %s", rcode, hostname)
            return emptyList()
        }

        val qdCount = buffer.short.toInt() and 0xFFFF
        val anCount = buffer.short.toInt() and 0xFFFF
        buffer.short // nsCount
        buffer.short // arCount

        // Skip Question section
        for (i in 0 until qdCount) {
            skipDomainName(buffer)
            buffer.short // QTYPE
            buffer.short // QCLASS
        }

        val addresses = mutableListOf<InetAddress>()

        // Parse Answer section
        for (i in 0 until anCount) {
            if (buffer.remaining() < 10) break
            skipDomainName(buffer)
            val type = buffer.short.toInt() and 0xFFFF
            buffer.short // class
            buffer.int   // ttl
            val rdLength = buffer.short.toInt() and 0xFFFF

            if (buffer.remaining() < rdLength) break

            when (type) {
                TYPE_A -> {
                    if (rdLength == 4) {
                        val ipBytes = ByteArray(4)
                        buffer.get(ipBytes)
                        try {
                            addresses.add(InetAddress.getByAddress(hostname, ipBytes))
                        } catch (_: Exception) {}
                    } else {
                        buffer.position(buffer.position() + rdLength)
                    }
                }
                TYPE_AAAA -> {
                    if (rdLength == 16) {
                        val ipBytes = ByteArray(16)
                        buffer.get(ipBytes)
                        try {
                            addresses.add(InetAddress.getByAddress(hostname, ipBytes))
                        } catch (_: Exception) {}
                    } else {
                        buffer.position(buffer.position() + rdLength)
                    }
                }
                else -> {
                    // Skip CNAME or other records
                    buffer.position(buffer.position() + rdLength)
                }
            }
        }

        return addresses
    }

    private fun skipDomainName(buffer: ByteBuffer) {
        while (buffer.hasRemaining()) {
            val len = buffer.get().toInt() and 0xFF
            if (len == 0) {
                break
            } else if ((len and 0xC0) == 0xC0) {
                // Pointer: 2 bytes total (the first was already read, read the offset byte)
                if (buffer.hasRemaining()) {
                    buffer.get()
                }
                break
            } else {
                val skip = len.coerceAtMost(buffer.remaining())
                buffer.position(buffer.position() + skip)
            }
        }
    }
}
