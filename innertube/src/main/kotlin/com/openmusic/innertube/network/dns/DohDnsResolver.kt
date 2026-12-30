package com.openmusic.innertube.network.dns

import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Fallback DNS resolver using DNS-over-HTTPS (DoH) via Cloudflare (1.1.1.1) and Google (8.8.8.8).
 *
 * Connects directly to public IP addresses over TLS (port 443), requiring no prior DNS resolution
 * while preserving full system TLS certificate validation.
 */
class DohDnsResolver : DnsResolver {

    companion object {
        private const val TAG = "OM-DNS"
        private const val TYPE_A = 1
        private const val TYPE_AAAA = 28
    }

    override val name: String = "DoHDNS"

    // Dedicated, lightweight OkHttp client for DoH with IP-only destinations
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val json = Json { ignoreUnknownKeys = true }

    // Endpoints using literal IP addresses
    private val dohEndpoints = listOf(
        "https://1.1.1.1/dns-query",
        "https://8.8.8.8/resolve",
        "https://1.0.0.1/dns-query",
        "https://8.8.4.4/resolve"
    )

    /**
     * Resolves [hostname] via DNS-over-HTTPS querying Cloudflare and Google DoH JSON endpoints.
     *
     * @param hostname The domain name to resolve.
     * @return List of resolved [InetAddress] instances.
     * @throws UnknownHostException If all DoH endpoints fail.
     */
    @Throws(UnknownHostException::class)
    override fun resolve(hostname: String): List<InetAddress> {
        val results = mutableListOf<InetAddress>()
        var lastException: Exception? = null

        for (endpoint in dohEndpoints) {
            try {
                // Query A records (IPv4)
                val aRecords = queryDoH(endpoint, hostname, TYPE_A)
                results.addAll(aRecords)

                // Query AAAA records (IPv6)
                try {
                    val aaaaRecords = queryDoH(endpoint, hostname, TYPE_AAAA)
                    results.addAll(aaaaRecords)
                } catch (e: Exception) {
                    Timber.tag(TAG).d("DoH AAAA lookup failed for %s on %s: %s", hostname, endpoint, e.message)
                }

                if (results.isNotEmpty()) {
                    Timber.tag(TAG).d("DoHDNS resolved %s via %s: %d addresses", hostname, endpoint, results.size)
                    return results.distinct()
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "DoHDNS endpoint %s failed for %s", endpoint, hostname)
                lastException = e
            }
        }

        throw UnknownHostException("DoHDNS could not resolve $hostname on any DoH endpoints: ${lastException?.message}")
    }

    private fun queryDoH(endpoint: String, hostname: String, type: Int): List<InetAddress> {
        val typeStr = if (type == TYPE_AAAA) "AAAA" else "A"
        val url = "$endpoint?name=$hostname&type=$typeStr"

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .header("User-Agent", "OpenMusic-Dns/1.0")
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: return emptyList()
                parseDohJson(body, hostname, type)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).d("DoH query failed for %s on %s: %s", hostname, endpoint, e.message)
            emptyList()
        }
    }

    private fun parseDohJson(jsonStr: String, hostname: String, expectedType: Int): List<InetAddress> {
        val list = mutableListOf<InetAddress>()
        try {
            val root = json.parseToJsonElement(jsonStr).jsonObject
            val status = root["Status"]?.jsonPrimitive?.intOrNull ?: -1
            if (status != 0) return emptyList()

            val answers = root["Answer"]?.jsonArray ?: return emptyList()
            for (element in answers) {
                val answerObj = element.jsonObject
                val type = answerObj["type"]?.jsonPrimitive?.intOrNull ?: continue
                val data = answerObj["data"]?.jsonPrimitive?.contentOrNull ?: continue

                if (type == expectedType) {
                    try {
                        val rawIp = InetAddress.getByName(data).address
                        list.add(InetAddress.getByAddress(hostname, rawIp))
                    } catch (_: Exception) {}
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Error parsing DoH JSON for %s", hostname)
        }
        return list
    }
}
