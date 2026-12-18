package com.bacamanga.data.remote.mangadex

import android.util.Log
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

private const val DNS_TAG = "BacaMangaDns"

/**
 * Custom DNS resolver optimized for physical Android devices (especially Indonesian ISPs):
 * 1. For MangaDex domains (*.mangadex.org, *.mangadex.network), queries IP-literal DoH
 *    endpoints (Google 8.8.8.8 & Cloudflare 1.1.1.1) concurrently FIRST to bypass
 *    ISP DNS poisoning / Internet Positif blackholes without waiting 20s per connect timeout.
 * 2. Falls back to system DNS (with private/bogon filtering & IPv4 prioritization) whenever
 *    DoH is disabled or unreachable.
 * 3. Supports [reportConnectionFailure] from OkHttp EventListener to immediately evict
 *    stale/unreachable IPs and switch resolution strategy on the next retry.
 */
class MangaDexDns(
    private val systemDns: Dns = Dns.SYSTEM,
    private val enableDohFallback: Boolean = true,
    private val preferDohForMangaDex: Boolean = true,
    private val logger: (String) -> Unit = { msg ->
        runCatching { Log.d(DNS_TAG, msg) }
    }
) : Dns {

    private data class CachedDnsEntry(
        val addresses: List<InetAddress>,
        val fromDoh: Boolean,
        val resolvedAtMs: Long = System.currentTimeMillis()
    ) {
        fun isFresh(): Boolean = System.currentTimeMillis() - resolvedAtMs < DNS_CACHE_TTL_MS
    }

    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()
    private val forceSystemForHost = ConcurrentHashMap.newKeySet<String>()
    private val lastDohFailureAtMs = AtomicLong(0L)

    private val dohExecutor = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "BacaManga-DoH").apply { isDaemon = true }
    }

    // Lightweight bootstrap OkHttpClient using direct IP endpoints (no recursive DNS lookup)
    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .callTimeout(3500, TimeUnit.MILLISECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim().lowercase()

        dnsCache[cleanHost]?.takeIf { it.isFresh() }?.let {
            return it.addresses
        }

        val isMangaDexHost = cleanHost.endsWith("mangadex.org") ||
            cleanHost.endsWith("mangadex.network")

        val inDohCooldown = (System.currentTimeMillis() - lastDohFailureAtMs.get()) < DOH_COOLDOWN_MS

        // 1. DoH-first for MangaDex hosts bypasses Indonesian ISP DNS poisoning immediately
        if (enableDohFallback &&
            preferDohForMangaDex &&
            isMangaDexHost &&
            !forceSystemForHost.contains(cleanHost) &&
            !inDohCooldown
        ) {
            val dohResolved = resolveViaDohConcurrent(cleanHost)
            if (dohResolved.isNotEmpty()) {
                val ordered = prioritizeIpv4(dohResolved)
                dnsCache[cleanHost] = CachedDnsEntry(ordered, fromDoh = true)
                logger("Resolved $cleanHost via DoH -> ${ordered.map { it.hostAddress }}")
                return ordered
            } else {
                lastDohFailureAtMs.set(System.currentTimeMillis())
            }
        }

        // 2. System DNS (filtering private/bogon/loopback IPs and prioritizing IPv4 over IPv6)
        val systemAddresses = runCatching { systemDns.lookup(cleanHost) }.getOrNull()
        val usableSystem = systemAddresses
            ?.filter { isUsablePublicAddress(it) }
            .orEmpty()

        if (usableSystem.isNotEmpty()) {
            val ordered = prioritizeIpv4(usableSystem)
            dnsCache[cleanHost] = CachedDnsEntry(ordered, fromDoh = false)
            return ordered
        }

        // 3. Last-resort DoH fallback if system DNS failed or returned poisoned/local IPs
        if (enableDohFallback) {
            val dohResolved = resolveViaDohConcurrent(cleanHost)
            if (dohResolved.isNotEmpty()) {
                val ordered = prioritizeIpv4(dohResolved)
                dnsCache[cleanHost] = CachedDnsEntry(ordered, fromDoh = true)
                logger("Resolved $cleanHost via DoH fallback -> ${ordered.map { it.hostAddress }}")
                return ordered
            }
        }

        throw UnknownHostException("Gagal meresolusi DNS untuk host: $hostname")
    }

    fun reportConnectionFailure(hostname: String) {
        val cleanHost = hostname.trim().lowercase()
        val previous = dnsCache.remove(cleanHost)
        if (previous != null) {
            if (!previous.fromDoh) {
                forceSystemForHost.remove(cleanHost)
                lastDohFailureAtMs.set(0L)
            } else if (enableDohFallback) {
                // If a DoH IP failed to connect, allow system DNS next if needed
                forceSystemForHost.add(cleanHost)
            }
            logger("Evicted cached DNS for $cleanHost after connect failure (wasDoh=${previous.fromDoh})")
        }
    }

    internal fun prioritizeIpv4(addresses: List<InetAddress>): List<InetAddress> {
        val ipv4 = addresses.filterIsInstance<Inet4Address>()
        val ipv6 = addresses.filterIsInstance<Inet6Address>()
        val others = addresses.filter { it !is Inet4Address && it !is Inet6Address }
        return ipv4 + others + ipv6
    }

    internal fun isUsablePublicAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isSiteLocalAddress ||
            addr.isLinkLocalAddress ||
            addr.isMulticastAddress
        ) {
            return false
        }
        val bytes = addr.address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // Filter 0.0.0.0/8, 127.0.0.0/8, 100.64.0.0/10 (CGNAT), 169.254.0.0/16, 192.0.2.0/24
            if (b0 == 0 || b0 == 127) return false
            if (b0 == 100 && (b1 and 0xC0) == 64) return false
        }
        return true
    }

    private fun resolveViaDohConcurrent(hostname: String): List<InetAddress> {
        val endpoints = listOf(
            "https://8.8.8.8/resolve?name=$hostname&type=A",
            "https://1.1.1.1/dns-query?name=$hostname&type=A"
        )
        val completionService = ExecutorCompletionService<List<InetAddress>>(dohExecutor)
        val futures = endpoints.map { url ->
            completionService.submit { fetchSingleDoh(url, hostname) }
        }

        val deadlineMs = System.currentTimeMillis() + 3_500L
        repeat(futures.size) {
            val remaining = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(1L)
            val completed = runCatching {
                completionService.poll(remaining, TimeUnit.MILLISECONDS)
            }.getOrNull()
            val result = runCatching { completed?.get() }.getOrNull()
            if (!result.isNullOrEmpty()) {
                futures.forEach { it.cancel(true) }
                return result
            }
        }
        futures.forEach { it.cancel(true) }

        // Secondary IP-literal fallback if both primary endpoints failed
        return fetchSingleDoh("https://1.0.0.1/dns-query?name=$hostname&type=A", hostname)
    }

    private fun fetchSingleDoh(url: String, hostname: String): List<InetAddress> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .build()
            dohClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val json = JSONObject(body)
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                val ips = mutableListOf<InetAddress>()
                for (i in 0 until answers.length()) {
                    val obj = answers.optJSONObject(i) ?: continue
                    if (obj.optInt("type") == 1) { // IPv4 A record
                        val ip = obj.optString("data").trim()
                        if (ip.isNotBlank()) {
                            runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { addr ->
                                if (isUsablePublicAddress(addr)) {
                                    ips.add(addr)
                                }
                            }
                        }
                    }
                }
                ips
            }
        } catch (e: Exception) {
            logger("DoH lookup failed at $url for $hostname: ${e.message}")
            emptyList()
        }
    }

    companion object {
        private const val DNS_CACHE_TTL_MS = 10 * 60 * 1000L
        private const val DOH_COOLDOWN_MS = 30 * 1000L
    }
}
