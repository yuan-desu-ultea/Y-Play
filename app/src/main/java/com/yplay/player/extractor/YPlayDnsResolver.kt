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
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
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
 * UI-safe DNS provider descriptor. Endpoints for built-in presets are kept internal to
 * [YPlayDnsResolver] so preset UI layers show clean provider names only.
 */
data class DnsProviderInfo(
    val id: String,
    val displayName: String,
    val badge: String,
    val description: String
)

internal enum class DnsTransportKind(val label: String) {
    SYSTEM("System"),
    DOH("DoH"),
    DOT("DoT"),
    UDP53("UDP:53"),
    TCP53("TCP:53")
}

internal data class DnsEndpointConfig(
    val id: String,
    val dohUrls: List<String>,
    val dotHost: String?,
    val bootstrapIps: List<String>,
    val rawIpHost: String? = null,
    val filteringCapable: Boolean = false
)

data class DnsProbeResult(
    val ok: Boolean,
    val providerName: String,
    val latencyMs: Long,
    val statusText: String,
    val adShieldVerified: Boolean = false,
    val transportLabel: String = ""
)

object YPlayDnsCatalog {
    const val DEFAULT_MODE = "adguard"
    const val CUSTOM_MODE = "custom"
    const val CUSTOM_PLACEHOLDER = "dns.adguard.com"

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
            id = CUSTOM_MODE,
            displayName = "Custom",
            badge = "Private DNS / DoH",
            description = "Use your own Private DNS hostname, encrypted DoH URL, or resolver IP."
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
            dotHost = "dns.adguard-dns.com",
            bootstrapIps = listOf("94.140.14.14", "94.140.15.15"),
            filteringCapable = true
        ),
        "cloudflare" to DnsEndpointConfig(
            id = "cloudflare",
            dohUrls = listOf("https://cloudflare-dns.com/dns-query"),
            dotHost = "one.one.one.one",
            bootstrapIps = listOf("1.1.1.1", "1.0.0.1"),
            filteringCapable = false
        ),
        "quad9" to DnsEndpointConfig(
            id = "quad9",
            dohUrls = listOf("https://dns.quad9.net/dns-query"),
            dotHost = "dns.quad9.net",
            bootstrapIps = listOf("9.9.9.9", "149.112.112.112"),
            filteringCapable = true
        ),
        "google" to DnsEndpointConfig(
            id = "google",
            dohUrls = listOf("https://dns.google/dns-query"),
            dotHost = "dns.google",
            bootstrapIps = listOf("8.8.8.8", "8.8.4.4"),
            filteringCapable = false
        ),
        "nextdns" to DnsEndpointConfig(
            id = "nextdns",
            dohUrls = listOf("https://dns.nextdns.io/dns-query"),
            dotHost = "dns.nextdns.io",
            bootstrapIps = listOf("45.90.28.0", "45.90.30.0"),
            filteringCapable = true
        ),
        "system" to DnsEndpointConfig(
            id = "system",
            dohUrls = emptyList(),
            dotHost = null,
            bootstrapIps = emptyList(),
            filteringCapable = false
        )
    )

    private val KNOWN_BOOTSTRAP_HOSTS: Map<String, List<String>> = mapOf(
        "dns.adguard.com" to listOf("94.140.14.14", "94.140.15.15"),
        "dns.adguard-dns.com" to listOf("94.140.14.14", "94.140.15.15"),
        "family.adguard-dns.com" to listOf("94.140.14.15", "94.140.15.16"),
        "unfiltered.adguard-dns.com" to listOf("94.140.14.140", "94.140.14.141"),
        "one.one.one.one" to listOf("1.1.1.1", "1.0.0.1"),
        "cloudflare-dns.com" to listOf("1.1.1.1", "1.0.0.1"),
        "security.cloudflare-dns.com" to listOf("1.1.1.2", "1.0.0.2"),
        "family.cloudflare-dns.com" to listOf("1.1.1.3", "1.0.0.3"),
        "dns.quad9.net" to listOf("9.9.9.9", "149.112.112.112"),
        "dns.google" to listOf("8.8.8.8", "8.8.4.4"),
        "dns.nextdns.io" to listOf("45.90.28.0", "45.90.30.0"),
        "dns.mullvad.net" to listOf("194.242.2.2"),
        "adblock.dns.mullvad.net" to listOf("194.242.2.3")
    )

    fun normalizeId(raw: String?): String {
        val clean = raw?.trim()?.lowercase().orEmpty()
        return when {
            clean == CUSTOM_MODE -> CUSTOM_MODE
            clean == "adguard" || clean == "adguard_dns" || clean == "dns.adguard-dns.com" -> "adguard"
            clean == "cloudflare" -> "cloudflare"
            clean == "quad9" -> "quad9"
            clean == "google" || clean == "dns.google" -> "google"
            clean == "nextdns" -> "nextdns"
            clean == "system" -> "system"
            // Preserve legacy preset labels while still letting custom hosts live under CUSTOM_MODE
            clean.contains("adguard") && !clean.contains('.') -> "adguard"
            clean.contains("cloudflare") && !clean.contains('.') -> "cloudflare"
            clean.contains("quad9") && !clean.contains('.') -> "quad9"
            clean.contains("nextdns") && !clean.contains('.') -> "nextdns"
            clean == "1.1.1.1" -> "cloudflare"
            clean == "9.9.9.9" -> "quad9"
            clean == "8.8.8.8" -> "google"
            clean == "dns.adguard.com" -> "adguard"
            else -> DEFAULT_MODE
        }
    }

    /** Sanitizes user-entered Custom DNS text (`dns.adguard.com`, `tls://...`, `https://...`, or IP). */
    fun sanitizeCustomInput(raw: String?): String {
        return raw.orEmpty()
            .trim()
            .removeSurrounding("\"")
            .replace(Regex("""\s+"""), "")
            .take(180)
    }

    internal fun buildCustomConfig(rawInput: String): DnsEndpointConfig? {
        val cleaned = sanitizeCustomInput(rawInput)
        if (cleaned.isEmpty()) return null

        val lower = cleaned.lowercase()
        // 1. Explicit HTTPS DoH URL (e.g. https://dns.adguard-dns.com/dns-query or https://dns.nextdns.io/abc123)
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            val normalizedUrlInput = if (lower.startsWith("http://")) {
                "https://" + cleaned.substring(7)
            } else {
                cleaned
            }
            val uri = runCatching { URI(normalizedUrlInput) }.getOrNull() ?: return null
            val host = uri.host?.trim()?.trimEnd('.')?.lowercase().orEmpty()
            if (host.isEmpty()) return null
            val rawPath = uri.rawPath.orEmpty()
            val queryPart = uri.rawQuery?.let { "?$it" }.orEmpty()
            val finalDohUrl = if (rawPath.isEmpty() || rawPath == "/") {
                "https://${uri.authority}/dns-query$queryPart"
            } else {
                "https://${uri.authority}$rawPath$queryPart"
            }
            val bootstraps = bootstrapIpsForHost(host)
            return DnsEndpointConfig(
                id = CUSTOM_MODE,
                dohUrls = listOf(finalDohUrl),
                dotHost = host.takeIf { !isIpAddressLiteral(it) },
                bootstrapIps = bootstraps,
                rawIpHost = host.takeIf { isIpAddressLiteral(it) },
                filteringCapable = true
            )
        }

        // 2. Explicit DoT tls://host[:853]
        if (lower.startsWith("tls://") || lower.startsWith("dot://")) {
            val stripped = cleaned.substringAfter("://").substringBefore('/').substringBefore(':').trim().trimEnd('.')
            if (stripped.isEmpty()) return null
            val bootstraps = bootstrapIpsForHost(stripped.lowercase())
            return DnsEndpointConfig(
                id = CUSTOM_MODE,
                dohUrls = emptyList(),
                dotHost = stripped,
                bootstrapIps = bootstraps,
                rawIpHost = stripped.takeIf { isIpAddressLiteral(it) },
                filteringCapable = true
            )
        }

        // 3. Bare host/path (e.g. `dns.adguard.com` or `dns.nextdns.io/abc123`) or IP literal (`94.140.14.14`)
        val withoutPort = if (cleaned.count { it == ':' } == 1 && !cleaned.contains('/')) {
            val possibleHost = cleaned.substringBefore(':')
            val possiblePort = cleaned.substringAfter(':').toIntOrNull()
            if (possiblePort != null) possibleHost else cleaned
        } else {
            cleaned
        }
        val hostPart = withoutPort.substringBefore('/').trim().trimEnd('.').lowercase()
        if (hostPart.isEmpty()) return null
        val pathPart = withoutPort.substringAfter('/', "").trimStart('/')

        if (isIpAddressLiteral(hostPart)) {
            val knownDoh = if (hostPart == "1.1.1.1" || hostPart == "1.0.0.1") {
                listOf("https://cloudflare-dns.com/dns-query")
            } else if (hostPart == "8.8.8.8" || hostPart == "8.8.4.4") {
                listOf("https://dns.google/dns-query")
            } else if (hostPart == "94.140.14.14" || hostPart == "94.140.15.15") {
                listOf("https://dns.adguard-dns.com/dns-query")
            } else {
                emptyList()
            }
            return DnsEndpointConfig(
                id = CUSTOM_MODE,
                dohUrls = knownDoh,
                dotHost = null,
                bootstrapIps = listOf(hostPart),
                rawIpHost = hostPart,
                filteringCapable = true
            )
        }

        val dohCandidates = LinkedHashSet<String>()
        if (pathPart.isNotEmpty()) {
            dohCandidates += "https://$hostPart/$pathPart"
        } else {
            dohCandidates += "https://$hostPart/dns-query"
            if (hostPart == "dns.adguard.com") {
                dohCandidates += "https://dns.adguard-dns.com/dns-query"
            }
        }
        return DnsEndpointConfig(
            id = CUSTOM_MODE,
            dohUrls = dohCandidates.toList(),
            dotHost = hostPart,
            bootstrapIps = bootstrapIpsForHost(hostPart),
            rawIpHost = null,
            filteringCapable = true
        )
    }

    internal fun bootstrapIpsForHost(hostLower: String): List<String> {
        if (isIpAddressLiteral(hostLower)) return listOf(hostLower)
        KNOWN_BOOTSTRAP_HOSTS[hostLower]?.let { return it }
        if (hostLower.endsWith(".adguard-dns.com") || hostLower == "dns.adguard.com") {
            return listOf("94.140.14.14", "94.140.15.15")
        }
        if (hostLower.endsWith(".cloudflare-dns.com")) {
            return listOf("1.1.1.1", "1.0.0.1")
        }
        if (hostLower.endsWith(".nextdns.io")) {
            return listOf("45.90.28.0", "45.90.30.0")
        }
        return emptyList()
    }

    internal fun isIpAddressLiteral(host: String): Boolean {
        val low = host.trim().lowercase()
        if (low.contains(':')) return true
        val parts = low.split('.')
        return parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
    }

    fun infoFor(modeId: String?, customHost: String = ""): DnsProviderInfo {
        val norm = normalizeId(modeId)
        val base = providers.firstOrNull { it.id == norm } ?: providers.first()
        if (norm == CUSTOM_MODE) {
            val sanitized = sanitizeCustomInput(customHost)
            if (sanitized.isNotEmpty()) {
                return base.copy(
                    displayName = "Custom · $sanitized",
                    description = "Using custom resolver $sanitized over DoT / DoH."
                )
            }
        }
        return base
    }
}

internal data class DnsWireAnswer(
    val transactionId: Int,
    val rcode: Int,
    val truncated: Boolean,
    val nsCount: Int,
    val addresses: List<InetAddress>,
    val cnameTargets: List<String>,
    val sawSinkhole: Boolean,
    val minTtlSec: Int
)

/**
 * Pure RFC 1035 / RFC 8484 wire-format DNS query builder and response parser.
 */
internal object DnsWireCodec {
    const val TYPE_A = 1
    const val TYPE_CNAME = 5
    const val TYPE_AAAA = 28
    const val RCODE_NOERROR = 0
    const val RCODE_NXDOMAIN = 3
    const val RCODE_REFUSED = 5
    private const val CLASS_IN = 1

    fun buildQuery(hostname: String, qtype: Int, transactionId: Int = 0): ByteArray {
        val cleanHost = hostname.trim().trimEnd('.')
        require(cleanHost.isNotEmpty() && cleanHost.length <= 253) { "Invalid hostname" }

        val out = ByteArrayOutputStream(64)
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

        out.write((qtype ushr 8) and 0xFF)
        out.write(qtype and 0xFF)
        out.write((CLASS_IN ushr 8) and 0xFF)
        out.write(CLASS_IN and 0xFF)
        return out.toByteArray()
    }

    fun buildBase64UrlQuery(queryBytes: ByteArray): String =
        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(queryBytes)

    fun parseResponse(packet: ByteArray): DnsWireAnswer? {
        if (packet.size < 12) return null
        val txId = u16(packet, 0)
        val flags = u16(packet, 2)
        if ((flags and 0x8000) == 0) return null
        val truncated = (flags and 0x0200) != 0
        val rcode = flags and 0x0F
        val qdCount = u16(packet, 4)
        val anCount = u16(packet, 6)
        val nsCount = u16(packet, 8)

        var offset = 12
        repeat(qdCount) {
            offset = skipDomainName(packet, offset) ?: return null
            if (offset + 4 > packet.size) return null
            offset += 4
        }

        val addresses = ArrayList<InetAddress>(anCount.coerceAtMost(8))
        val cnames = ArrayList<String>(4)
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
                when {
                    type == TYPE_A && rdLength == 4 -> {
                        val addrBytes = packet.copyOfRange(offset, offset + 4)
                        val addr = runCatching { InetAddress.getByAddress(addrBytes) }.getOrNull()
                        if (addr != null) {
                            if (isSinkholeAddress(addr)) {
                                sawSinkhole = true
                            } else {
                                addresses += addr
                                minTtl = minOf(minTtl, ttl)
                            }
                        }
                    }

                    type == TYPE_AAAA && rdLength == 16 -> {
                        val addrBytes = packet.copyOfRange(offset, offset + 16)
                        val addr = runCatching { InetAddress.getByAddress(addrBytes) }.getOrNull()
                        if (addr != null) {
                            if (isSinkholeAddress(addr)) {
                                sawSinkhole = true
                            } else {
                                addresses += addr
                                minTtl = minOf(minTtl, ttl)
                            }
                        }
                    }

                    type == TYPE_CNAME && rdLength >= 1 -> {
                        val cname = readDomainName(packet, offset, offset + rdLength)
                        if (!cname.isNullOrBlank()) {
                            cnames += cname.lowercase()
                            if (cname.equals("sinkhole", ignoreCase = true) ||
                                cname.endsWith(".sinkhole") ||
                                cname == "localhost"
                            ) {
                                sawSinkhole = true
                            }
                        }
                    }
                }
            }
            offset += rdLength
        }

        return DnsWireAnswer(
            transactionId = txId,
            rcode = rcode,
            truncated = truncated,
            nsCount = nsCount,
            addresses = addresses,
            cnameTargets = cnames,
            sawSinkhole = sawSinkhole,
            minTtlSec = minTtl
        )
    }

    private fun isSinkholeAddress(addr: InetAddress): Boolean =
        addr.isAnyLocalAddress || addr.isLoopbackAddress

    private fun readDomainName(packet: ByteArray, start: Int, maxBound: Int): String? {
        val sb = StringBuilder(64)
        var idx = start
        var jumped = false
        var steps = 0
        val visited = HashSet<Int>(8)
        while (idx < packet.size && steps++ < 64) {
            if (!visited.add(idx)) return null
            val len = packet[idx].toInt() and 0xFF
            if (len == 0) break
            if ((len and 0xC0) == 0xC0) {
                if (idx + 1 >= packet.size) return null
                val ptr = ((len and 0x3F) shl 8) or (packet[idx + 1].toInt() and 0xFF)
                if (!jumped && idx + 2 > maxBound) return null
                idx = ptr
                jumped = true
                continue
            }
            val next = idx + 1 + len
            if (next > packet.size || (!jumped && next > maxBound)) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(packet, idx + 1, len, StandardCharsets.US_ASCII))
            idx = next
        }
        return sb.toString().ifBlank { null }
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
 * Process-wide OkHttp [Dns] supporting encrypted DoH (RFC 8484 POST + GET), DoT (TLS 853, standard
 * Android Private DNS protocol), raw UDP/TCP port-53 fallback for custom DNS IPs, user-defined custom
 * resolvers (e.g. `dns.adguard.com`), strict sinkhole enforcement without leaking blocked hosts back to
 * [Dns.SYSTEM], singleflight deduplication, and bounded TTL caching.
 */
class YPlayDnsResolver(
    initialMode: String = YPlayDnsCatalog.DEFAULT_MODE,
    initialCustomHost: String = ""
) : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val blocked: Boolean,
        val expiresAtMs: Long
    )

    private sealed interface QueryOutcome {
        data class Resolved(val answer: DnsWireAnswer, val transport: DnsTransportKind) : QueryOutcome
        data object TransportFailure : QueryOutcome
    }

    private val currentMode = AtomicReference(YPlayDnsCatalog.normalizeId(initialMode))
    private val currentCustomHost = AtomicReference(YPlayDnsCatalog.sanitizeCustomInput(initialCustomHost))
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val hostLocks = ConcurrentHashMap<String, Any>()
    private val preferredTransportByConfig = ConcurrentHashMap<String, DnsTransportKind>()
    private val txSeq = AtomicInteger(100)

    private val bootstrapDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val clean = hostname.trim().trimEnd('.').lowercase()
            val mappedPreset = YPlayDnsCatalog.endpoints.values.firstOrNull { ep ->
                ep.dotHost.equals(clean, ignoreCase = true) ||
                    ep.dohUrls.any { u -> runCatching { URI(u).host }.getOrNull().equals(clean, ignoreCase = true) }
            }?.bootstrapIps.orEmpty()
            val bootstraps = mappedPreset.ifEmpty { YPlayDnsCatalog.bootstrapIpsForHost(clean) }
            val mapped = bootstraps.mapNotNull { ip ->
                runCatching { InetAddress.getByName(ip) }.getOrNull()
            }
            return mapped.ifEmpty { Dns.SYSTEM.lookup(hostname) }
        }
    }

    private val dohHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(bootstrapDns)
        .connectionPool(ConnectionPool(2, 2, TimeUnit.MINUTES))
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun activeModeId(): String = currentMode.get()

    fun activeCustomHost(): String = currentCustomHost.get()

    fun activeInfo(): DnsProviderInfo = YPlayDnsCatalog.infoFor(currentMode.get(), currentCustomHost.get())

    fun isFilteringOrCustomActive(): Boolean {
        val mode = currentMode.get()
        if (mode == "system") return false
        if (mode == YPlayDnsCatalog.CUSTOM_MODE) {
            return YPlayDnsCatalog.buildCustomConfig(currentCustomHost.get()) != null
        }
        return true
    }

    /** Updates active DNS preset + optional custom host and returns true if resolution config changed. */
    fun setConfig(modeId: String, customHost: String = currentCustomHost.get()): Boolean {
        val normalizedMode = YPlayDnsCatalog.normalizeId(modeId)
        val cleanCustom = YPlayDnsCatalog.sanitizeCustomInput(customHost)
        val prevMode = currentMode.getAndSet(normalizedMode)
        val prevCustom = currentCustomHost.getAndSet(cleanCustom)
        if (prevMode != normalizedMode || prevCustom != cleanCustom) {
            cache.clear()
            preferredTransportByConfig.clear()
            return true
        }
        return false
    }

    fun setMode(modeId: String): Boolean = setConfig(modeId, currentCustomHost.get())

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim().trimEnd('.')
        if (cleanHost.isEmpty()) throw UnknownHostException("Empty host")
        if (isIpOrLocalHost(cleanHost)) {
            return Dns.SYSTEM.lookup(cleanHost)
        }

        val mode = currentMode.get()
        val custom = currentCustomHost.get()
        if (mode == "system") {
            return Dns.SYSTEM.lookup(cleanHost)
        }
        val endpoint = activeEndpointFor(mode, custom)
            ?: return Dns.SYSTEM.lookup(cleanHost)

        val cacheKey = "${configSignature(mode, custom)}|${cleanHost.lowercase()}"
        val now = System.currentTimeMillis()
        cache[cacheKey]?.takeIf { now < it.expiresAtMs }?.let { cached ->
            if (cached.blocked) {
                throw UnknownHostException("Blocked by ${activeInfo().displayName}: $cleanHost")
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
                    throw UnknownHostException("Blocked by ${activeInfo().displayName}: $cleanHost")
                }
                if (recheck.addresses.isNotEmpty()) return recheck.addresses
            }

            val resolved = resolveWithProvider(endpoint, configSignature(mode, custom), cleanHost)
            if (resolved != null) {
                if (resolved.blocked) {
                    putCache(
                        cacheKey,
                        CacheEntry(
                            addresses = emptyList(),
                            blocked = true,
                            expiresAtMs = System.currentTimeMillis() + NEGATIVE_TTL_MS
                        )
                    )
                    throw UnknownHostException("Blocked by ${activeInfo().displayName}: $cleanHost")
                }
                if (resolved.addresses.isNotEmpty()) {
                    val ttlMs = resolved.minTtlSec.coerceIn(MIN_TTL_SEC, MAX_TTL_SEC) * 1000L
                    putCache(
                        cacheKey,
                        CacheEntry(
                            addresses = resolved.addresses,
                            blocked = false,
                            expiresAtMs = System.currentTimeMillis() + ttlMs
                        )
                    )
                    return resolved.addresses
                }
            }
        }

        // Fall back to OS DNS ONLY on resolver transport outage, never on an explicit block answer.
        return Dns.SYSTEM.lookup(cleanHost)
    }

    /** Fast cached lookup check (returns true only when cached as explicitly blocked). */
    fun isHostKnownBlocked(hostname: String): Boolean {
        val mode = currentMode.get()
        if (mode == "system") return false
        val cacheKey = "${configSignature(mode, currentCustomHost.get())}|${hostname.trim().trimEnd('.').lowercase()}"
        val entry = cache[cacheKey] ?: return false
        return System.currentTimeMillis() < entry.expiresAtMs && entry.blocked
    }

    /**
     * Evaluates whether [hostname] is blocked by the active filtering/custom DNS policy, performing
     * a real cached/active lookup if not yet in cache. Used by WebView / local proxy filtering.
     */
    fun isHostBlockedByPolicy(hostname: String): Boolean {
        val clean = hostname.trim().trimEnd('.')
        if (clean.isEmpty() || isIpOrLocalHost(clean)) return false
        val mode = currentMode.get()
        if (mode == "system") return false
        val custom = currentCustomHost.get()
        val endpoint = activeEndpointFor(mode, custom) ?: return false
        if (!endpoint.filteringCapable && mode != YPlayDnsCatalog.CUSTOM_MODE) return false

        val sig = configSignature(mode, custom)
        val cacheKey = "$sig|${clean.lowercase()}"
        val now = System.currentTimeMillis()
        cache[cacheKey]?.takeIf { now < it.expiresAtMs }?.let { return it.blocked }

        return try {
            lookup(clean)
            false
        } catch (_: UnknownHostException) {
            isHostKnownBlocked(clean)
        } catch (_: Throwable) {
            false
        }
    }

    fun probeLatency(modeId: String, customHostOverride: String = currentCustomHost.get()): DnsProbeResult {
        val norm = YPlayDnsCatalog.normalizeId(modeId)
        val cleanCustom = YPlayDnsCatalog.sanitizeCustomInput(customHostOverride)
        val info = YPlayDnsCatalog.infoFor(norm, cleanCustom)
        val t0 = System.nanoTime()

        if (norm == "system") {
            return try {
                val addrs = Dns.SYSTEM.lookup("www.youtube.com")
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                if (addrs.isNotEmpty()) {
                    DnsProbeResult(true, info.displayName, ms, "${info.displayName} · System · ${ms} ms · Active", transportLabel = "System")
                } else {
                    DnsProbeResult(false, info.displayName, ms, "${info.displayName} · No response")
                }
            } catch (_: Throwable) {
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                DnsProbeResult(false, info.displayName, ms, "${info.displayName} · No response")
            }
        }

        val ep = activeEndpointFor(norm, cleanCustom)
        if (ep == null) {
            return DnsProbeResult(
                ok = false,
                providerName = info.displayName,
                latencyMs = 1L,
                statusText = if (norm == YPlayDnsCatalog.CUSTOM_MODE) {
                    "Enter a DNS hostname (e.g. ${YPlayDnsCatalog.CUSTOM_PLACEHOLDER})"
                } else {
                    "${info.displayName} · Unavailable"
                }
            )
        }

        return try {
            val outcome = queryRemoteSingle(ep, configSignature(norm, cleanCustom), "www.youtube.com", DnsWireCodec.TYPE_A)
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            if (outcome is QueryOutcome.Resolved && outcome.answer.addresses.isNotEmpty()) {
                val shieldOk = if (ep.filteringCapable) {
                    val shieldRes = resolveWithProvider(ep, configSignature(norm, cleanCustom), "ads.doubleclick.net")
                    shieldRes?.blocked == true
                } else {
                    false
                }
                val shieldTag = if (shieldOk) " · Ad Shield" else ""
                DnsProbeResult(
                    ok = true,
                    providerName = info.displayName,
                    latencyMs = ms,
                    statusText = "${info.displayName} · ${outcome.transport.label} · ${ms} ms$shieldTag · Active",
                    adShieldVerified = shieldOk,
                    transportLabel = outcome.transport.label
                )
            } else {
                DnsProbeResult(false, info.displayName, ms, "${info.displayName} · Unreachable (System fallback ready)")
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

    internal fun evaluateAnswers(
        v4: DnsWireAnswer?,
        v6: DnsWireAnswer?,
        filteringProvider: Boolean
    ): Pair<List<InetAddress>, Boolean>? {
        if (v4 == null && v6 == null) return null

        val combined = LinkedHashSet<InetAddress>()
        v4?.addresses?.filterIsInstance<Inet4Address>()?.forEach { combined += it }
        v4?.addresses?.forEach { combined += it }
        v6?.addresses?.forEach { combined += it }

        if (combined.isNotEmpty()) {
            return combined.toList() to false
        }

        val sinkholed = (v4?.sawSinkhole == true) || (v6?.sawSinkhole == true)
        val v4Rejected = v4?.rcode == DnsWireCodec.RCODE_NXDOMAIN || v4?.rcode == DnsWireCodec.RCODE_REFUSED
        val v6RejectedOrEmpty = v6 == null ||
            v6.rcode == DnsWireCodec.RCODE_NXDOMAIN ||
            v6.rcode == DnsWireCodec.RCODE_REFUSED ||
            (v6.rcode == DnsWireCodec.RCODE_NOERROR && v6.addresses.isEmpty())
        val v6Rejected = v6?.rcode == DnsWireCodec.RCODE_NXDOMAIN || v6?.rcode == DnsWireCodec.RCODE_REFUSED
        val v4Empty = v4 == null ||
            v4.rcode == DnsWireCodec.RCODE_NXDOMAIN ||
            v4.rcode == DnsWireCodec.RCODE_REFUSED ||
            (v4.rcode == DnsWireCodec.RCODE_NOERROR && v4.addresses.isEmpty())
        // Only treat NODATA+SOA as a block when BOTH v4 and v6 actually answered (never when one timed out as null).
        val soaNodataBlock = filteringProvider &&
            v4 != null && v6 != null &&
            v4.rcode == DnsWireCodec.RCODE_NOERROR && v4.nsCount > 0 && v4.addresses.isEmpty() &&
            v6.rcode == DnsWireCodec.RCODE_NOERROR && v6.nsCount > 0 && v6.addresses.isEmpty()

        if (sinkholed || (v4Rejected && v6RejectedOrEmpty) || (v6Rejected && v4Empty) || soaNodataBlock) {
            return emptyList<InetAddress>() to true
        }
        return null
    }

    private fun resolveWithProvider(
        ep: DnsEndpointConfig,
        sig: String,
        hostname: String
    ): ProviderResolution? {
        val v4Outcome = queryRemoteSingle(ep, sig, hostname, DnsWireCodec.TYPE_A)
        val v4 = (v4Outcome as? QueryOutcome.Resolved)?.answer
        if (v4?.sawSinkhole == true) {
            return ProviderResolution(emptyList(), blocked = true, minTtlSec = 20)
        }
        val v6Outcome = if (v4 != null && v4.addresses.isNotEmpty()) {
            null
        } else {
            queryRemoteSingle(ep, sig, hostname, DnsWireCodec.TYPE_AAAA)
        }
        val v6 = (v6Outcome as? QueryOutcome.Resolved)?.answer

        val evaluated = evaluateAnswers(v4, v6, ep.filteringCapable) ?: return null
        val ttl = listOfNotNull(v4?.minTtlSec, v6?.minTtlSec).minOrNull() ?: 120
        return ProviderResolution(
            addresses = evaluated.first,
            blocked = evaluated.second,
            minTtlSec = ttl
        )
    }

    private fun configSignature(mode: String, customHost: String): String =
        if (mode == YPlayDnsCatalog.CUSTOM_MODE) "custom|${customHost.lowercase()}" else mode

    private fun activeEndpointFor(mode: String, customHost: String): DnsEndpointConfig? {
        return if (mode == YPlayDnsCatalog.CUSTOM_MODE) {
            YPlayDnsCatalog.buildCustomConfig(customHost)
        } else {
            YPlayDnsCatalog.endpoints[mode]
        }
    }

    private fun queryRemoteSingle(
        ep: DnsEndpointConfig,
        sig: String,
        hostname: String,
        qtype: Int
    ): QueryOutcome {
        val dohQueryBytes = runCatching { DnsWireCodec.buildQuery(hostname, qtype, transactionId = 0) }.getOrNull()
            ?: return QueryOutcome.TransportFailure
        val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(4_500L)

        val pref = preferredTransportByConfig[sig]
        // Private DNS bare hostnames work cleanly over DoT (853); DoH-first remains faster for built-in CDNs.
        val order: List<DnsTransportKind> = when {
            pref == DnsTransportKind.DOT -> listOf(DnsTransportKind.DOT, DnsTransportKind.DOH, DnsTransportKind.UDP53, DnsTransportKind.TCP53)
            pref == DnsTransportKind.UDP53 -> listOf(DnsTransportKind.UDP53, DnsTransportKind.TCP53, DnsTransportKind.DOT, DnsTransportKind.DOH)
            ep.id == YPlayDnsCatalog.CUSTOM_MODE && !ep.dotHost.isNullOrBlank() && ep.dohUrls.size == 1 ->
                listOf(DnsTransportKind.DOT, DnsTransportKind.DOH)
            else -> listOf(DnsTransportKind.DOH, DnsTransportKind.DOT, DnsTransportKind.UDP53, DnsTransportKind.TCP53)
        }

        for (kind in order) {
            if (System.nanoTime() >= deadlineNs) break
            when (kind) {
                DnsTransportKind.DOH -> {
                    for (dohUrl in ep.dohUrls) {
                        if (System.nanoTime() >= deadlineNs) break
                        val ans = executeDohQuery(dohUrl, dohQueryBytes)
                        if (ans != null) {
                            preferredTransportByConfig.putIfAbsent(sig, DnsTransportKind.DOH)
                            return QueryOutcome.Resolved(ans, DnsTransportKind.DOH)
                        }
                    }
                }

                DnsTransportKind.DOT -> {
                    val dotHost = ep.dotHost
                    if (!dotHost.isNullOrBlank()) {
                        val dotAns = executeDotQuery(dotHost, ep.bootstrapIps, hostname, qtype)
                        if (dotAns != null) {
                            preferredTransportByConfig.putIfAbsent(sig, DnsTransportKind.DOT)
                            return QueryOutcome.Resolved(dotAns, DnsTransportKind.DOT)
                        }
                    }
                }

                DnsTransportKind.UDP53 -> {
                    val rawIp = ep.rawIpHost
                    if (!rawIp.isNullOrBlank()) {
                        val udpAns = executeUdp53Query(rawIp, hostname, qtype)
                        if (udpAns != null) {
                            if (udpAns.truncated) {
                                val tcpAns = executeTcp53Query(rawIp, hostname, qtype)
                                if (tcpAns != null) {
                                    preferredTransportByConfig.putIfAbsent(sig, DnsTransportKind.TCP53)
                                    return QueryOutcome.Resolved(tcpAns, DnsTransportKind.TCP53)
                                }
                            }
                            preferredTransportByConfig.putIfAbsent(sig, DnsTransportKind.UDP53)
                            return QueryOutcome.Resolved(udpAns, DnsTransportKind.UDP53)
                        }
                    }
                }

                DnsTransportKind.TCP53 -> {
                    val rawIp = ep.rawIpHost
                    if (!rawIp.isNullOrBlank()) {
                        val tcpAns = executeTcp53Query(rawIp, hostname, qtype)
                        if (tcpAns != null) {
                            preferredTransportByConfig.putIfAbsent(sig, DnsTransportKind.TCP53)
                            return QueryOutcome.Resolved(tcpAns, DnsTransportKind.TCP53)
                        }
                    }
                }

                DnsTransportKind.SYSTEM -> Unit
            }
        }
        return QueryOutcome.TransportFailure
    }

    private fun executeDohQuery(dohUrl: String, queryBytes: ByteArray): DnsWireAnswer? {
        val postReq = Request.Builder()
            .url(dohUrl)
            .post(queryBytes.toRequestBody(MEDIA_TYPE_DNS_MESSAGE))
            .header("Accept", "application/dns-message")
            .header("Content-Type", "application/dns-message")
            .build()
        val postAns = runCatching {
            dohHttpClient.newCall(postReq).execute().use { res ->
                if (!res.isSuccessful) {
                    if (res.code == 405 || res.code == 415 || res.code == 400) return@use null
                    return@use null
                }
                val raw = res.body?.bytes() ?: return@use null
                DnsWireCodec.parseResponse(raw)
            }
        }.onFailure {
            Log.d(TAG, "DoH POST fallback for ${dohUrl.substringAfter("://").substringBefore('/')}: ${it.javaClass.simpleName}")
        }.getOrNull()
        if (postAns != null) return postAns

        // RFC 8484 GET ?dns=... fallback for servers or redirects that prefer GET over POST
        val b64 = DnsWireCodec.buildBase64UrlQuery(queryBytes)
        val sep = if (dohUrl.contains('?')) '&' else '?'
        val getReq = Request.Builder()
            .url("$dohUrl${sep}dns=$b64")
            .get()
            .header("Accept", "application/dns-message")
            .build()
        return runCatching {
            dohHttpClient.newCall(getReq).execute().use { res ->
                if (!res.isSuccessful) return null
                val raw = res.body?.bytes() ?: return null
                DnsWireCodec.parseResponse(raw)
            }
        }.getOrNull()
    }

    private fun executeDotQuery(
        dotHost: String,
        bootstrapIps: List<String>,
        queryHost: String,
        qtype: Int
    ): DnsWireAnswer? {
        val txId = nextTxId()
        val wire = runCatching { DnsWireCodec.buildQuery(queryHost, qtype, transactionId = txId) }.getOrNull()
            ?: return null
        val candidateAddrs = ArrayList<InetAddress>(4)
        bootstrapIps.forEach { ip ->
            runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { candidateAddrs += it }
        }
        if (candidateAddrs.isEmpty()) {
            runCatching { Dns.SYSTEM.lookup(dotHost) }.getOrNull()?.let { candidateAddrs.addAll(it.take(2)) }
        }
        for (targetAddr in candidateAddrs) {
            val ans = runCatching {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val sock = factory.createSocket() as SSLSocket
                sock.use { tls ->
                    tls.soTimeout = 2500
                    val params = tls.sslParameters
                    params.serverNames = listOf(SNIHostName(dotHost))
                    tls.sslParameters = params
                    tls.connect(InetSocketAddress(targetAddr, 853), 2500)
                    tls.startHandshake()
                    if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(dotHost, tls.session)) {
                        return@runCatching null
                    }
                    sendTcpFramedDns(tls, wire, txId)
                }
            }.getOrNull()
            if (ans != null) return ans
        }
        return null
    }

    private fun executeUdp53Query(ipHost: String, queryHost: String, qtype: Int): DnsWireAnswer? {
        val txId = nextTxId()
        val wire = runCatching { DnsWireCodec.buildQuery(queryHost, qtype, transactionId = txId) }.getOrNull()
            ?: return null
        val targetAddr = runCatching { InetAddress.getByName(ipHost) }.getOrNull() ?: return null
        return runCatching {
            DatagramSocket().use { sock ->
                sock.soTimeout = 3000
                sock.connect(targetAddr, 53)
                sock.send(DatagramPacket(wire, wire.size, targetAddr, 53))
                val recvBuf = ByteArray(2048)
                val pkt = DatagramPacket(recvBuf, recvBuf.size)
                sock.receive(pkt)
                val parsed = DnsWireCodec.parseResponse(recvBuf.copyOfRange(0, pkt.length)) ?: return null
                if (parsed.transactionId != txId) return null
                parsed
            }
        }.getOrNull()
    }

    private fun executeTcp53Query(ipHost: String, queryHost: String, qtype: Int): DnsWireAnswer? {
        val txId = nextTxId()
        val wire = runCatching { DnsWireCodec.buildQuery(queryHost, qtype, transactionId = txId) }.getOrNull()
            ?: return null
        val targetAddr = runCatching { InetAddress.getByName(ipHost) }.getOrNull() ?: return null
        return runCatching {
            Socket().use { sock ->
                sock.soTimeout = 3500
                sock.connect(InetSocketAddress(targetAddr, 53), 3500)
                sendTcpFramedDns(sock, wire, txId)
            }
        }.getOrNull()
    }

    private fun sendTcpFramedDns(sock: Socket, wire: ByteArray, expectedTxId: Int): DnsWireAnswer? {
        val out = sock.getOutputStream()
        out.write((wire.size ushr 8) and 0xFF)
        out.write(wire.size and 0xFF)
        out.write(wire)
        out.flush()

        val input = sock.getInputStream()
        val lenHi = readFullyByte(input)
        val lenLo = readFullyByte(input)
        val respLen = (lenHi shl 8) or lenLo
        if (respLen < 12 || respLen > 8192) return null
        val respBytes = ByteArray(respLen)
        var read = 0
        while (read < respLen) {
            val n = input.read(respBytes, read, respLen - read)
            if (n < 0) throw EOFException("Truncated TCP DNS response")
            read += n
        }
        val parsed = DnsWireCodec.parseResponse(respBytes) ?: return null
        return if (parsed.transactionId == expectedTxId) parsed else null
    }

    private fun nextTxId(): Int {
        val next = txSeq.incrementAndGet() and 0xFFFF
        return if (next == 0) txSeq.incrementAndGet() and 0xFFFF else next
    }

    private fun readFullyByte(input: InputStream): Int {
        val b = input.read()
        if (b < 0) throw EOFException("EOF reading TCP DNS frame length")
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
        return YPlayDnsCatalog.isIpAddressLiteral(low)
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
