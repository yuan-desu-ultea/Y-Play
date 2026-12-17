package com.yplay.player.extractor

import android.util.Log
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * UI-safe DNS provider descriptor. Endpoints are kept internal to [YPlayDnsResolver] so UI layers
 * display human-readable provider names only.
 */
data class DnsProviderInfo(
    val id: String,
    val displayName: String,
    val badge: String,
    val description: String
)

internal data class DnsEndpointConfig(
    val id: String,
    val dohUrls: List<String>,
    val dotHost: String?,
    val bootstrapIps: List<String>
)

data class DnsProbeResult(
    val ok: Boolean,
    val providerName: String,
    val latencyMs: Long,
    val statusText: String
)

object YPlayDnsCatalog {
    const val DEFAULT_MODE = "adguard"

    val providers: List<DnsProviderInfo> = listOf(
        DnsProviderInfo(
            id = "adguard",
            displayName = "AdGuard DNS",
            badge = "Default · Ad Shield",
            description = "Blocks known ad and tracker domains across streams, feeds, and downloads."
        ),
        DnsProviderInfo(
            id = "cloudflare",
            displayName = "Cloudflare",
            badge = "Privacy",
            description = "Fast privacy-oriented encrypted DNS lookup."
        ),
        DnsProviderInfo(
            id = "quad9",
            displayName = "Quad9",
            badge = "Security",
            description = "Encrypted DNS with malicious host filtering."
        ),
        DnsProviderInfo(
            id = "google",
            displayName = "Google",
            badge = "Public DNS",
            description = "Low-latency public encrypted DNS lookup."
        ),
        DnsProviderInfo(
            id = "nextdns",
            displayName = "NextDNS",
            badge = "Cloud DNS",
            description = "Anycast encrypted DNS resolver."
        ),
        DnsProviderInfo(
            id = "system",
            displayName = "System Default",
            badge = "Device DNS",
            description = "Uses your device Wi-Fi or mobile carrier DNS setting."
        )
    )

    internal val endpoints: Map<String, DnsEndpointConfig> = mapOf(
        "adguard" to DnsEndpointConfig(
            id = "adguard",
            dohUrls = listOf(
                "https://dns.adguard-dns.com/dns-query",
                "https://dns.adguard.com/dns-query"
            ),
            dotHost = "dns.adguard.com",
            bootstrapIps = listOf("94.140.14.14", "94.140.15.15")
        ),
        "cloudflare" to DnsEndpointConfig(
            id = "cloudflare",
            dohUrls = listOf("https://cloudflare-dns.com/dns-query"),
            dotHost = "one.one.one.one",
            bootstrapIps = listOf("1.1.1.1", "1.0.0.1")
        ),
        "quad9" to DnsEndpointConfig(
            id = "quad9",
            dohUrls = listOf("https://dns.quad9.net/dns-query"),
            dotHost = "dns.quad9.net",
            bootstrapIps = listOf("9.9.9.9", "149.112.112.112")
        ),
        "google" to DnsEndpointConfig(
            id = "google",
            dohUrls = listOf("https://dns.google/dns-query"),
            dotHost = "dns.google",
            bootstrapIps = listOf("8.8.8.8", "8.8.4.4")
        ),
        "nextdns" to DnsEndpointConfig(
            id = "nextdns",
            dohUrls = listOf("https://dns.nextdns.io/dns-query"),
            dotHost = "dns.nextdns.io",
            bootstrapIps = listOf("45.90.28.0", "45.90.30.0")
        ),
        "system" to DnsEndpointConfig(
            id = "system",
            dohUrls = emptyList(),
            dotHost = null,
            bootstrapIps = emptyList()
        )
    )

    fun normalizeId(raw: String?): String {
        val clean = raw?.trim()?.lowercase().orEmpty()
        return when {
            clean == "adguard" || clean.contains("adguard") -> "adguard"
            clean == "cloudflare" || clean.contains("cloudflare") || clean == "1.1.1.1" -> "cloudflare"
            clean == "quad9" || clean.contains("quad9") || clean == "9.9.9.9" -> "quad9"
            clean == "google" || clean == "dns.google" || clean == "8.8.8.8" -> "google"
            clean == "nextdns" || clean.contains("nextdns") -> "nextdns"
            clean == "system" -> "system"
            else -> DEFAULT_MODE
        }
    }

    fun infoFor(modeId: String?): DnsProviderInfo {
        val norm = normalizeId(modeId)
        return providers.firstOrNull { it.id == norm } ?: providers.first()
    }
}

internal data class DnsWireAnswer(
    val rcode: Int,
    val addresses: List<InetAddress>,
    val sawUnspecifiedSinkhole: Boolean,
    val minTtlSec: Int
)

/**
 * Pure RFC 1035 / RFC 8484 wire-format DNS query builder and response parser.
 */
internal object DnsWireCodec {
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val RCODE_NOERROR = 0
    const val RCODE_NXDOMAIN = 3
    private const val CLASS_IN = 1

    fun buildQuery(hostname: String, qtype: Int, transactionId: Int = 0): ByteArray {
        val cleanHost = hostname.trim().trimEnd('.')
        require(cleanHost.isNotEmpty() && cleanHost.length <= 253) { "Invalid hostname" }

        val out = ByteArrayOutputStream(64)
        // Header (12 bytes): ID, Flags(0x0100 RD=1), QDCOUNT=1, AN/NS/AR=0
        out.write((transactionId ushr 8) and 0xFF)
        out.write(transactionId and 0xFF)
        out.write(0x01)
        out.write(0x00)
        out.write(0x00)
        out.write(0x01)
        out.write(0x00)
        out.write(0x00)
        out.write(0x00)
        out.write(0x00)
        out.write(0x00)
        out.write(0x00)

        for (label in cleanHost.split('.')) {
            val bytes = label.toByteArray(StandardCharsets.US_ASCII)
            require(bytes.isNotEmpty() && bytes.size <= 63) { "Invalid DNS label" }
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00)

        // QTYPE + QCLASS=IN
        out.write((qtype ushr 8) and 0xFF)
        out.write(qtype and 0xFF)
        out.write((CLASS_IN ushr 8) and 0xFF)
        out.write(CLASS_IN and 0xFF)
        return out.toByteArray()
    }

    fun parseResponse(packet: ByteArray): DnsWireAnswer? {
        if (packet.size < 12) return null
        val flags = u16(packet, 2)
        // Ensure QR=1 (response)
        if ((flags and 0x8000) == 0) return null
        val rcode = flags and 0x0F
        val qdCount = u16(packet, 4)
        val anCount = u16(packet, 6)

        var offset = 12
        repeat(qdCount) {
            offset = skipDomainName(packet, offset) ?: return null
            if (offset + 4 > packet.size) return null
            offset += 4 // QTYPE + QCLASS
        }

        val addresses = ArrayList<InetAddress>(anCount.coerceAtMost(8))
        var sawSinkhole = false
        var minTtl = 300

        repeat(anCount) {
            offset = skipDomainName(packet, offset) ?: return null
            if (offset + 10 > packet.size) return null
            val type = u16(packet, offset)
            val clazz = u16(packet, offset + 2)
            val ttl = u32(packet, offset + 4).coerceIn(30L, 3600L).toInt()
            val rdLength = u16(packet, offset + 8)
            offset += 10
            if (offset + rdLength > packet.size) return null

            if (clazz == CLASS_IN) {
                if (type == TYPE_A && rdLength == 4) {
                    val addrBytes = packet.copyOfRange(offset, offset + 4)
                    val addr = runCatching { InetAddress.getByAddress(addrBytes) }.getOrNull()
                    if (addr != null) {
                        if (addr.isAnyLocalAddress) {
                            sawSinkhole = true
                        } else {
                            addresses += addr
                            minTtl = minOf(minTtl, ttl)
                        }
                    }
                } else if (type == TYPE_AAAA && rdLength == 16) {
                    val addrBytes = packet.copyOfRange(offset, offset + 16)
                    val addr = runCatching { InetAddress.getByAddress(addrBytes) }.getOrNull()
                    if (addr != null) {
                        if (addr.isAnyLocalAddress) {
                            sawSinkhole = true
                        } else {
                            addresses += addr
                            minTtl = minOf(minTtl, ttl)
                        }
                    }
                }
            }
            offset += rdLength
        }

        return DnsWireAnswer(
            rcode = rcode,
            addresses = addresses,
            sawUnspecifiedSinkhole = sawSinkhole,
            minTtlSec = minTtl
        )
    }

    private fun skipDomainName(packet: ByteArray, start: Int): Int? {
        var idx = start
        var steps = 0
        while (idx < packet.size && steps++ < 128) {
            val len = packet[idx].toInt() and 0xFF
            if (len == 0) return idx + 1
            if ((len and 0xC0) == 0xC0) {
                return if (idx + 2 <= packet.size) idx + 2 else null
            }
            idx += 1 + len
        }
        return null
    }

    private fun u16(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

    private fun u32(buf: ByteArray, off: Int): Long =
        ((buf[off].toLong() and 0xFF) shl 24) or
            ((buf[off + 1].toLong() and 0xFF) shl 16) or
            ((buf[off + 2].toLong() and 0xFF) shl 8) or
            (buf[off + 3].toLong() and 0xFF)
}

/**
 * Process-wide OkHttp [Dns] supporting encrypted DoH (RFC 8484) + DoT (port 853) fallback,
 * hardcoded bootstrap IPs so resolving DoH endpoints resists ISP DNS blocks, bounded TTL caching,
 * singleflight deduplication, and fail-open fallback to [Dns.SYSTEM] on resolver network outages
 * (while honoring explicit ad-blocker sinkhole / NXDOMAIN answers).
 */
class YPlayDnsResolver(
    initialMode: String = YPlayDnsCatalog.DEFAULT_MODE
) : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val blocked: Boolean,
        val expiresAtMs: Long
    )

    private sealed interface QueryOutcome {
        data class Resolved(val answer: DnsWireAnswer) : QueryOutcome
        data object TransportFailure : QueryOutcome
    }

    private val currentMode = AtomicReference(YPlayDnsCatalog.normalizeId(initialMode))
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val hostLocks = ConcurrentHashMap<String, Any>()
    private val dotTxSeq = AtomicInteger(100)

    private val bootstrapDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val clean = hostname.trim().lowercase()
            val matched = YPlayDnsCatalog.endpoints.values.firstOrNull { ep ->
                ep.dotHost.equals(clean, ignoreCase = true) ||
                    ep.dohUrls.any { u -> runCatching { java.net.URI(u).host }.getOrNull().equals(clean, ignoreCase = true) }
            }
            val mapped = matched?.bootstrapIps?.mapNotNull { ip ->
                runCatching { InetAddress.getByName(ip) }.getOrNull()
            }.orEmpty()
            return mapped.ifEmpty { Dns.SYSTEM.lookup(hostname) }
        }
    }

    private val dohHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(bootstrapDns)
        .connectionPool(ConnectionPool(2, 2, TimeUnit.MINUTES))
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()

    fun activeModeId(): String = currentMode.get()

    fun activeInfo(): DnsProviderInfo = YPlayDnsCatalog.infoFor(currentMode.get())

    /** Updates active DNS preset and returns true if the mode actually changed. */
    fun setMode(modeId: String): Boolean {
        val normalized = YPlayDnsCatalog.normalizeId(modeId)
        val prev = currentMode.getAndSet(normalized)
        if (prev != normalized) {
            cache.clear()
            return true
        }
        return false
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim().trimEnd('.')
        if (cleanHost.isEmpty()) throw UnknownHostException("Empty host")
        if (isIpOrLocalHost(cleanHost)) {
            return Dns.SYSTEM.lookup(cleanHost)
        }

        val mode = currentMode.get()
        if (mode == "system") {
            return Dns.SYSTEM.lookup(cleanHost)
        }

        val cacheKey = "$mode|${cleanHost.lowercase()}"
        val now = System.currentTimeMillis()
        cache[cacheKey]?.takeIf { now < it.expiresAtMs }?.let { cached ->
            if (cached.blocked) {
                throw UnknownHostException("Blocked by ${YPlayDnsCatalog.infoFor(mode).displayName}: $cleanHost")
            }
            if (cached.addresses.isNotEmpty()) return cached.addresses
        }

        if (hostLocks.size >= MAX_CACHE_ENTRIES * 2) {
            hostLocks.clear()
        }
        val lock = hostLocks.computeIfAbsent(cacheKey) { Any() }
        synchronized(lock) {
            val recheck = cache[cacheKey]?.takeIf { System.currentTimeMillis() < it.expiresAtMs }
            if (recheck != null) {
                if (recheck.blocked) {
                    throw UnknownHostException("Blocked by ${YPlayDnsCatalog.infoFor(mode).displayName}: $cleanHost")
                }
                if (recheck.addresses.isNotEmpty()) return recheck.addresses
            }

            val resolved = resolveWithProvider(mode, cleanHost)
            if (resolved != null) {
                if (resolved.blocked) {
                    putCache(cacheKey, CacheEntry(emptyList(), blocked = true, expiresAtMs = System.currentTimeMillis() + NEGATIVE_TTL_MS))
                    throw UnknownHostException("Blocked by ${YPlayDnsCatalog.infoFor(mode).displayName}: $cleanHost")
                }
                if (resolved.addresses.isNotEmpty()) {
                    val ttlMs = resolved.minTtlSec.coerceIn(MIN_TTL_SEC, MAX_TTL_SEC) * 1000L
                    putCache(cacheKey, CacheEntry(resolved.addresses, blocked = false, expiresAtMs = System.currentTimeMillis() + ttlMs))
                    return resolved.addresses
                }
            }
        }

        // Safe fallback to OS DNS if encrypted DNS endpoints are blocked or offline on current Wi-Fi
        return Dns.SYSTEM.lookup(cleanHost)
    }

    /**
     * Fast cached check used by WebView network sniffer subresources to drop known ad/tracker hosts
     * when a filtering DNS mode is active without blocking video CDNs or stalling page loads.
     */
    fun isHostKnownBlocked(hostname: String): Boolean {
        val mode = currentMode.get()
        if (mode == "system") return false
        val cacheKey = "$mode|${hostname.trim().lowercase()}"
        val entry = cache[cacheKey] ?: return false
        return System.currentTimeMillis() < entry.expiresAtMs && entry.blocked
    }

    fun probeLatency(modeId: String): DnsProbeResult {
        val norm = YPlayDnsCatalog.normalizeId(modeId)
        val info = YPlayDnsCatalog.infoFor(norm)
        val t0 = System.nanoTime()
        return try {
            val probeHost = "www.youtube.com"
            if (norm == "system") {
                val addrs = Dns.SYSTEM.lookup(probeHost)
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                if (addrs.isNotEmpty()) {
                    DnsProbeResult(true, info.displayName, ms, "${info.displayName} · ${ms} ms · Active")
                } else {
                    DnsProbeResult(false, info.displayName, ms, "${info.displayName} · No response")
                }
            } else {
                val outcome = queryRemoteSingle(norm, probeHost, DnsWireCodec.TYPE_A)
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                when {
                    outcome is QueryOutcome.Resolved && outcome.answer.addresses.isNotEmpty() ->
                        DnsProbeResult(true, info.displayName, ms, "${info.displayName} · ${ms} ms · Active")
                    else ->
                        DnsProbeResult(false, info.displayName, ms, "${info.displayName} · Unreachable (System fallback ready)")
                }
            }
        } catch (_: Throwable) {
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            DnsProbeResult(false, info.displayName, ms, "${info.displayName} · Unreachable (System fallback ready)")
        }
    }

    private data class ProviderResolution(
        val addresses: List<InetAddress>,
        val blocked: Boolean,
        val minTtlSec: Int
    )

    private fun resolveWithProvider(mode: String, hostname: String): ProviderResolution? {
        val v4Outcome = queryRemoteSingle(mode, hostname, DnsWireCodec.TYPE_A)
        val v4 = (v4Outcome as? QueryOutcome.Resolved)?.answer
        if (v4?.sawUnspecifiedSinkhole == true) {
            return ProviderResolution(emptyList(), blocked = true, minTtlSec = 20)
        }
        val v6Outcome = if (v4 != null && v4.addresses.isNotEmpty()) {
            // Fast path: IPv4 resolved cleanly; skip redundant AAAA round-trip
            null
        } else {
            queryRemoteSingle(mode, hostname, DnsWireCodec.TYPE_AAAA)
        }

        val v6 = (v6Outcome as? QueryOutcome.Resolved)?.answer
        if (v4 == null && v6 == null) return null // Both failed at transport layer -> allow System fallback

        val combined = LinkedHashSet<InetAddress>()
        v4?.addresses?.filterIsInstance<Inet4Address>()?.forEach { combined += it }
        v4?.addresses?.forEach { combined += it }
        v6?.addresses?.forEach { combined += it }

        if (combined.isNotEmpty()) {
            val ttl = listOfNotNull(v4?.minTtlSec, v6?.minTtlSec).minOrNull() ?: 120
            return ProviderResolution(combined.toList(), blocked = false, minTtlSec = ttl)
        }

        val sinkholed = (v4?.sawUnspecifiedSinkhole == true) || (v6?.sawUnspecifiedSinkhole == true)
        val nxdomain = (v4?.rcode == DnsWireCodec.RCODE_NXDOMAIN) && (v6 == null || v6.rcode == DnsWireCodec.RCODE_NXDOMAIN)
        if (sinkholed || nxdomain) {
            return ProviderResolution(emptyList(), blocked = true, minTtlSec = 20)
        }
        return null
    }

    private fun queryRemoteSingle(mode: String, hostname: String, qtype: Int): QueryOutcome {
        val ep = YPlayDnsCatalog.endpoints[mode] ?: return QueryOutcome.TransportFailure
        val queryBytes = runCatching { DnsWireCodec.buildQuery(hostname, qtype, transactionId = 0) }.getOrNull()
            ?: return QueryOutcome.TransportFailure

        for (dohUrl in ep.dohUrls) {
            val ans = executeDohQuery(dohUrl, queryBytes)
            if (ans != null) return QueryOutcome.Resolved(ans)
        }

        val dotHost = ep.dotHost
        if (!dotHost.isNullOrBlank()) {
            val dotAns = executeDotQuery(dotHost, ep.bootstrapIps, hostname, qtype)
            if (dotAns != null) return QueryOutcome.Resolved(dotAns)
        }
        return QueryOutcome.TransportFailure
    }

    private fun executeDohQuery(dohUrl: String, queryBytes: ByteArray): DnsWireAnswer? {
        val body = queryBytes.toRequestBody(MEDIA_TYPE_DNS_MESSAGE)
        val req = Request.Builder()
            .url(dohUrl)
            .post(body)
            .header("Accept", "application/dns-message")
            .header("Content-Type", "application/dns-message")
            .build()
        return runCatching {
            dohHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val raw = res.body?.bytes() ?: return null
                DnsWireCodec.parseResponse(raw)
            }
        }.onFailure {
            Log.d(TAG, "DoH query fallback triggered for ${dohUrl.substringAfter("://").substringBefore('/')}: ${it.javaClass.simpleName}")
        }.getOrNull()
    }

    private fun executeDotQuery(
        dotHost: String,
        bootstrapIps: List<String>,
        queryHost: String,
        qtype: Int
    ): DnsWireAnswer? {
        val txId = dotTxSeq.incrementAndGet() and 0xFFFF
        val wire = runCatching { DnsWireCodec.buildQuery(queryHost, qtype, transactionId = txId) }.getOrNull()
            ?: return null
        val targetAddr = bootstrapIps.firstNotNullOfOrNull { ip ->
            runCatching { InetAddress.getByName(ip) }.getOrNull()
        } ?: runCatching { Dns.SYSTEM.lookup(dotHost).firstOrNull() }.getOrNull() ?: return null

        return runCatching {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val sock = factory.createSocket() as SSLSocket
            sock.use { tls ->
                tls.soTimeout = 3500
                val params = tls.sslParameters
                params.serverNames = listOf(SNIHostName(dotHost))
                tls.sslParameters = params
                tls.connect(InetSocketAddress(targetAddr, 853), 3500)
                tls.startHandshake()
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(dotHost, tls.session)) {
                    return null
                }

                val out = tls.outputStream
                out.write((wire.size ushr 8) and 0xFF)
                out.write(wire.size and 0xFF)
                out.write(wire)
                out.flush()

                val input = tls.inputStream
                val lenHi = readFullyByte(input)
                val lenLo = readFullyByte(input)
                val respLen = (lenHi shl 8) or lenLo
                if (respLen < 12 || respLen > 8192) return null
                val respBytes = ByteArray(respLen)
                var read = 0
                while (read < respLen) {
                    val n = input.read(respBytes, read, respLen - read)
                    if (n < 0) throw EOFException("Truncated DoT response")
                    read += n
                }
                DnsWireCodec.parseResponse(respBytes)
            }
        }.getOrNull()
    }

    private fun readFullyByte(input: InputStream): Int {
        val b = input.read()
        if (b < 0) throw EOFException("EOF reading DoT frame length")
        return b
    }

    private fun putCache(key: String, entry: CacheEntry) {
        if (cache.size >= MAX_CACHE_ENTRIES) {
            val now = System.currentTimeMillis()
            for ((k, v) in cache) {
                if (now >= v.expiresAtMs || cache.size >= MAX_CACHE_ENTRIES) {
                    cache.remove(k)
                    if (cache.size < MAX_CACHE_ENTRIES - 32) break
                }
            }
        }
        cache[key] = entry
    }

    private fun isIpOrLocalHost(host: String): Boolean {
        val low = host.lowercase()
        if (low == "localhost" || !low.contains('.') || low.endsWith(".local") || low.endsWith(".internal") || low.endsWith(".lan")) {
            return true
        }
        if (low.contains(':')) return true // IPv6 literal
        val parts = low.split('.')
        return parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
    }

    companion object {
        private const val TAG = "YPlayDns"
        private val MEDIA_TYPE_DNS_MESSAGE = "application/dns-message".toMediaType()
        private const val MIN_TTL_SEC = 45
        private const val MAX_TTL_SEC = 600
        private const val NEGATIVE_TTL_MS = 20_000L
        private const val MAX_CACHE_ENTRIES = 256
    }
}
