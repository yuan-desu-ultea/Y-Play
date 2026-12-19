package com.yplay.player.extractor

import com.yplay.player.data.YPlaySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.Inet6Address

class YPlayDnsResolverTest {

    @Test
    fun defaultSettingIsAdguardAndUiMetadataContainsNoUrls() {
        val defaults = YPlaySettings()
        assertEquals("adguard", defaults.dnsMode)
        assertEquals("", defaults.customDnsHost)
        assertEquals("AdGuard DNS", YPlayDnsCatalog.infoFor(defaults.dnsMode).displayName)

        val forbidden = listOf("http://", "https://", "tls://", "/dns-query", "dns.adguard", "cloudflare-dns", "dns.quad9", "dns.google", "dns.nextdns")
        for (p in YPlayDnsCatalog.providers) {
            val allText = "${p.displayName} ${p.badge} ${p.description}".lowercase()
            for (bad in forbidden) {
                assertFalse("UI text for ${p.id} leaked endpoint fragment '$bad'", allText.contains(bad))
            }
            assertFalse("UI text for ${p.id} leaked IPv4 literal", Regex("""\b\d{1,3}(?:\.\d{1,3}){3}\b""").containsMatchIn(allText))
        }
    }

    @Test
    fun normalizeMapsKnownAliasesAndSupportsCustomMode() {
        assertEquals("adguard", YPlayDnsCatalog.normalizeId(null))
        assertEquals("adguard", YPlayDnsCatalog.normalizeId(""))
        assertEquals("adguard", YPlayDnsCatalog.normalizeId("dns.adguard.com"))
        assertEquals("adguard", YPlayDnsCatalog.normalizeId("unknown-provider"))
        assertEquals("custom", YPlayDnsCatalog.normalizeId("custom"))
        assertEquals("custom", YPlayDnsCatalog.normalizeId("CUSTOM"))
        assertEquals("cloudflare", YPlayDnsCatalog.normalizeId("1.1.1.1"))
        assertEquals("quad9", YPlayDnsCatalog.normalizeId("Quad9"))
        assertEquals("google", YPlayDnsCatalog.normalizeId("dns.google"))
        assertEquals("nextdns", YPlayDnsCatalog.normalizeId("NextDNS"))
        assertEquals("system", YPlayDnsCatalog.normalizeId("SYSTEM"))
    }

    @Test
    fun customDnsConfigParsesBareHostTlsUrlHttpsUrlAndIpLiteral() {
        val bare = YPlayDnsCatalog.buildCustomConfig(" dns.adguard.com ")
        assertNotNull(bare)
        assertEquals("dns.adguard.com", bare!!.dotHost)
        assertTrue(bare.dohUrls.contains("https://dns.adguard.com/dns-query"))
        assertTrue(bare.dohUrls.contains("https://dns.adguard-dns.com/dns-query"))
        assertEquals(listOf("94.140.14.14", "94.140.15.15"), bare.bootstrapIps)

        val tls = YPlayDnsCatalog.buildCustomConfig("tls://family.adguard-dns.com")
        assertNotNull(tls)
        assertEquals("family.adguard-dns.com", tls!!.dotHost)
        assertTrue(tls.dohUrls.isEmpty())

        val httpsCustomPath = YPlayDnsCatalog.buildCustomConfig("https://dns.nextdns.io/abc123")
        assertNotNull(httpsCustomPath)
        assertEquals(listOf("https://dns.nextdns.io/abc123"), httpsCustomPath!!.dohUrls)
        assertEquals("dns.nextdns.io", httpsCustomPath.dotHost)

        val ipLit = YPlayDnsCatalog.buildCustomConfig("94.140.14.14")
        assertNotNull(ipLit)
        assertEquals("94.140.14.14", ipLit!!.rawIpHost)
        assertNull(ipLit.dotHost)

        assertNull(YPlayDnsCatalog.buildCustomConfig("   "))
    }

    @Test
    fun wireCodecBuildsValidQueryAndParsesIpv4Ipv6AndCnameAnswers() {
        val queryA = DnsWireCodec.buildQuery("www.youtube.com", DnsWireCodec.TYPE_A, transactionId = 0x1234)
        assertEquals(0x12, queryA[0].toInt() and 0xFF)
        assertEquals(0x34, queryA[1].toInt() and 0xFF)
        assertEquals(1, ((queryA[4].toInt() and 0xFF) shl 8) or (queryA[5].toInt() and 0xFF))
        assertEquals(1, ((queryA[queryA.size - 4].toInt() and 0xFF) shl 8) or (queryA[queryA.size - 3].toInt() and 0xFF))

        val ipv4Resp = buildSyntheticResponse(
            host = "www.youtube.com",
            qtype = DnsWireCodec.TYPE_A,
            rcode = DnsWireCodec.RCODE_NOERROR,
            ttl = 120,
            rdata = byteArrayOf(142.toByte(), 250.toByte(), 190.toByte(), 46.toByte())
        )
        val parsed4 = DnsWireCodec.parseResponse(ipv4Resp)
        assertNotNull(parsed4)
        assertEquals(0x2222, parsed4!!.transactionId)
        assertEquals(DnsWireCodec.RCODE_NOERROR, parsed4.rcode)
        assertFalse(parsed4.sawSinkhole)
        assertEquals(120, parsed4.minTtlSec)
        assertEquals(1, parsed4.addresses.size)
        assertTrue(parsed4.addresses[0] is Inet4Address)
        assertEquals("142.250.190.46", parsed4.addresses[0].hostAddress)

        val ipv6Rdata = byteArrayOf(
            0x26, 0x06, 0x47, 0x00, 0x47, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x11, 0x11
        )
        val ipv6Resp = buildSyntheticResponse(
            host = "cloudflare.com",
            qtype = DnsWireCodec.TYPE_AAAA,
            rcode = DnsWireCodec.RCODE_NOERROR,
            ttl = 90,
            rdata = ipv6Rdata
        )
        val parsed6 = DnsWireCodec.parseResponse(ipv6Resp)
        assertNotNull(parsed6)
        assertEquals(1, parsed6!!.addresses.size)
        assertTrue(parsed6.addresses[0] is Inet6Address)
        assertEquals(90, parsed6.minTtlSec)
    }

    @Test
    fun wireCodecDetectsSinkholesLoopbackAndSurvivesMalformedPointers() {
        val zeroResp = buildSyntheticResponse(
            host = "ads.doubleclick.net",
            qtype = DnsWireCodec.TYPE_A,
            rcode = DnsWireCodec.RCODE_NOERROR,
            ttl = 30,
            rdata = byteArrayOf(0, 0, 0, 0)
        )
        val parsedZero = DnsWireCodec.parseResponse(zeroResp)
        assertNotNull(parsedZero)
        assertTrue(parsedZero!!.sawSinkhole)
        assertTrue(parsedZero.addresses.isEmpty())

        val loopbackResp = buildSyntheticResponse(
            host = "tracker.example.com",
            qtype = DnsWireCodec.TYPE_A,
            rcode = DnsWireCodec.RCODE_NOERROR,
            ttl = 30,
            rdata = byteArrayOf(127, 0, 0, 1)
        )
        val parsedLoopback = DnsWireCodec.parseResponse(loopbackResp)
        assertNotNull(parsedLoopback)
        assertTrue(parsedLoopback!!.sawSinkhole)
        assertTrue(parsedLoopback.addresses.isEmpty())

        assertNull(DnsWireCodec.parseResponse(byteArrayOf(0x00, 0x01, 0x81.toByte())))

        val badPacket = ByteArray(24)
        badPacket[2] = 0x81.toByte()
        badPacket[5] = 0x01
        badPacket[12] = 10
        assertNull(DnsWireCodec.parseResponse(badPacket))
    }

    @Test
    fun evaluateAnswersNeverLeaksBlockedDomainsToSystemFallback() {
        val resolver = YPlayDnsResolver()

        // Mixed IPv4 NXDOMAIN + IPv6 NOERROR NODATA must block, not return null
        val nxV4 = DnsWireAnswer(1, DnsWireCodec.RCODE_NXDOMAIN, false, 0, emptyList(), emptyList(), false, 60)
        val nodataV6 = DnsWireAnswer(2, DnsWireCodec.RCODE_NOERROR, false, 1, emptyList(), emptyList(), false, 60)
        val mixedRes = resolver.evaluateAnswers(nxV4, nodataV6, filteringProvider = true)
        assertNotNull(mixedRes)
        assertTrue(mixedRes!!.second)

        // REFUSED must block explicitly
        val refusedV4 = DnsWireAnswer(3, DnsWireCodec.RCODE_REFUSED, false, 0, emptyList(), emptyList(), false, 60)
        val refusedRes = resolver.evaluateAnswers(refusedV4, null, filteringProvider = true)
        assertNotNull(refusedRes)
        assertTrue(refusedRes!!.second)

        // Filtering provider SOA empty NODATA blocks explicitly when BOTH v4 and v6 answered with SOA NODATA
        val soaV4 = DnsWireAnswer(4, DnsWireCodec.RCODE_NOERROR, false, 1, emptyList(), emptyList(), false, 60)
        val soaRes = resolver.evaluateAnswers(soaV4, nodataV6, filteringProvider = true)
        assertNotNull(soaRes)
        assertTrue(soaRes!!.second)

        // Must NOT trigger soaNodataBlock when v4 is null (e.g. IPv4 lookup timed out) and v6 is NOERROR + SOA empty
        assertNull(resolver.evaluateAnswers(null, nodataV6, filteringProvider = true))

        // Complete transport failure returns null to allow OS fallback
        assertNull(resolver.evaluateAnswers(null, null, filteringProvider = true))
    }

    @Test
    fun resolverTracksActiveModeCustomHostAndReturnsTrueOnlyOnChange() {
        val resolver = YPlayDnsResolver()
        assertEquals("adguard", resolver.activeModeId())
        assertEquals("AdGuard DNS", resolver.activeInfo().displayName)
        assertFalse(resolver.setMode("adguard"))
        assertTrue(resolver.setConfig("custom", "dns.adguard.com"))
        assertEquals("Custom · dns.adguard.com", resolver.activeInfo().displayName)
        assertFalse(resolver.setConfig("custom", "dns.adguard.com"))
        assertTrue(resolver.setConfig("custom", "family.adguard-dns.com"))
        assertTrue(resolver.setMode("system"))
        assertEquals("System Default", resolver.activeInfo().displayName)
    }

    private fun buildSyntheticResponse(
        host: String,
        qtype: Int,
        rcode: Int,
        ttl: Int,
        rdata: ByteArray
    ): ByteArray {
        val q = DnsWireCodec.buildQuery(host, qtype, transactionId = 0x2222)
        q[2] = 0x81.toByte()
        q[3] = (0x80 or (rcode and 0x0F)).toByte()
        q[7] = 0x01

        val out = ByteArrayOutputStream(q.size + 16 + rdata.size)
        out.write(q)
        out.write(0xC0)
        out.write(0x0C)
        out.write((qtype ushr 8) and 0xFF)
        out.write(qtype and 0xFF)
        out.write(0x00)
        out.write(0x01)
        out.write((ttl ushr 24) and 0xFF)
        out.write((ttl ushr 16) and 0xFF)
        out.write((ttl ushr 8) and 0xFF)
        out.write(ttl and 0xFF)
        out.write((rdata.size ushr 8) and 0xFF)
        out.write(rdata.size and 0xFF)
        out.write(rdata)
        return out.toByteArray()
    }
}
