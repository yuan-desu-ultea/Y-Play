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
    fun normalizeMapsKnownAliasesAndFallsBackToAdguard() {
        assertEquals("adguard", YPlayDnsCatalog.normalizeId(null))
        assertEquals("adguard", YPlayDnsCatalog.normalizeId(""))
        assertEquals("adguard", YPlayDnsCatalog.normalizeId("dns.adguard.com"))
        assertEquals("adguard", YPlayDnsCatalog.normalizeId("unknown-provider"))
        assertEquals("cloudflare", YPlayDnsCatalog.normalizeId("1.1.1.1"))
        assertEquals("quad9", YPlayDnsCatalog.normalizeId("Quad9"))
        assertEquals("google", YPlayDnsCatalog.normalizeId("dns.google"))
        assertEquals("nextdns", YPlayDnsCatalog.normalizeId("NextDNS"))
        assertEquals("system", YPlayDnsCatalog.normalizeId("SYSTEM"))
    }

    @Test
    fun wireCodecBuildsValidQueryAndParsesIpv4AndIpv6Answers() {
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
        assertEquals(DnsWireCodec.RCODE_NOERROR, parsed4!!.rcode)
        assertFalse(parsed4.sawUnspecifiedSinkhole)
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
    fun wireCodecDetectsSinkholeNxdomainAndSurvivesMalformedPointers() {
        val blockedResp = buildSyntheticResponse(
            host = "ads.doubleclick.net",
            qtype = DnsWireCodec.TYPE_A,
            rcode = DnsWireCodec.RCODE_NOERROR,
            ttl = 30,
            rdata = byteArrayOf(0, 0, 0, 0)
        )
        val parsedBlocked = DnsWireCodec.parseResponse(blockedResp)
        assertNotNull(parsedBlocked)
        assertTrue(parsedBlocked!!.sawUnspecifiedSinkhole)
        assertTrue(parsedBlocked.addresses.isEmpty())

        // Truncated packet returns null cleanly
        assertNull(DnsWireCodec.parseResponse(byteArrayOf(0x00, 0x01, 0x81.toByte())))

        // Unterminated label run returns null cleanly without infinite loop
        val badPacket = ByteArray(24)
        badPacket[2] = 0x81.toByte()
        badPacket[5] = 0x01 // QDCOUNT = 1
        badPacket[12] = 10 // length 10 exceeds packet safely
        assertNull(DnsWireCodec.parseResponse(badPacket))
    }

    @Test
    fun resolverTracksActiveModeAndReturnsTrueOnlyOnChange() {
        val resolver = YPlayDnsResolver()
        assertEquals("adguard", resolver.activeModeId())
        assertEquals("AdGuard DNS", resolver.activeInfo().displayName)
        assertFalse(resolver.setMode("adguard"))
        assertTrue(resolver.setMode("cloudflare"))
        assertEquals("Cloudflare", resolver.activeInfo().displayName)
        assertFalse(resolver.setMode("cloudflare"))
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
        // Flip QR=1 (response), RD=1, RA=1, and RCODE; set ANCOUNT=1
        q[2] = 0x81.toByte()
        q[3] = (0x80 or (rcode and 0x0F)).toByte()
        q[7] = 0x01

        val out = ByteArrayOutputStream(q.size + 16 + rdata.size)
        out.write(q)
        // Compressed NAME pointer to offset 12 (0xC00C)
        out.write(0xC0)
        out.write(0x0C)
        // TYPE
        out.write((qtype ushr 8) and 0xFF)
        out.write(qtype and 0xFF)
        // CLASS IN
        out.write(0x00)
        out.write(0x01)
        // TTL (4 bytes)
        out.write((ttl ushr 24) and 0xFF)
        out.write((ttl ushr 16) and 0xFF)
        out.write((ttl ushr 8) and 0xFF)
        out.write(ttl and 0xFF)
        // RDLENGTH + RDATA
        out.write((rdata.size ushr 8) and 0xFF)
        out.write(rdata.size and 0xFF)
        out.write(rdata)
        return out.toByteArray()
    }
}
