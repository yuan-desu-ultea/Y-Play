package com.yplay.player.extractor

import com.yplay.player.media.MediaDownloadHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LocalDnsProxyAndDownloadTest {

    @Test
    fun localDnsProxyRejectsBlockedHostsAndTunnelsResolvedTraffic() {
        val originServer = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val originPort = originServer.localPort
        val originThread = Thread {
            runCatching {
                originServer.accept().use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                    val line = reader.readLine().orEmpty()
                    val reply = "ECHO:$line\n".toByteArray(StandardCharsets.US_ASCII)
                    sock.getOutputStream().write(reply)
                    sock.getOutputStream().flush()
                }
            }
        }.apply {
            isDaemon = true
            start()
        }

        val proxy = YPlayLocalDnsProxy(
            dnsLookup = { host ->
                when (host.lowercase()) {
                    "custom-video.test" -> listOf(InetAddress.getByName("127.0.0.1"))
                    else -> throw UnknownHostException("Blocked by Custom DNS: $host")
                }
            }
        )

        try {
            val proxyPort = proxy.acquirePort()
            assertTrue(proxyPort > 0)

            // 1. Blocked ad domain receives 403 Forbidden cleanly
            Socket().use { s ->
                s.soTimeout = 3000
                s.connect(InetSocketAddress("127.0.0.1", proxyPort), 3000)
                s.getOutputStream().write("CONNECT tracker.popads.net:443 HTTP/1.1\r\nHost: tracker.popads.net:443\r\n\r\n".toByteArray())
                s.getOutputStream().flush()
                val statusLine = BufferedReader(InputStreamReader(s.getInputStream())).readLine()
                assertTrue("Expected 403 for ad domain, got $statusLine", statusLine.orEmpty().contains("403"))
            }

            // 2. Host blocked by custom DNS also receives 403 Forbidden cleanly
            Socket().use { s ->
                s.soTimeout = 3000
                s.connect(InetSocketAddress("127.0.0.1", proxyPort), 3000)
                s.getOutputStream().write("CONNECT blocked-dns.example:443 HTTP/1.1\r\nHost: blocked-dns.example:443\r\n\r\n".toByteArray())
                s.getOutputStream().flush()
                val statusLine = BufferedReader(InputStreamReader(s.getInputStream())).readLine()
                assertTrue("Expected 403 for DNS-blocked host, got $statusLine", statusLine.orEmpty().contains("403"))
            }

            // 3. Allowed host resolved via custom dnsLookup tunnels traffic transparently
            Socket().use { s ->
                s.soTimeout = 3000
                s.connect(InetSocketAddress("127.0.0.1", proxyPort), 3000)
                val out = s.getOutputStream()
                out.write("CONNECT custom-video.test:$originPort HTTP/1.1\r\nHost: custom-video.test:$originPort\r\n\r\n".toByteArray())
                out.flush()
                val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                val connectLine = reader.readLine()
                assertTrue("Expected 200 Connection Established, got $connectLine", connectLine.orEmpty().contains("200"))
                reader.readLine() // blank header terminator

                out.write("PING_TUNNEL\n".toByteArray(StandardCharsets.US_ASCII))
                out.flush()
                val echoed = reader.readLine()
                assertEquals("ECHO:PING_TUNNEL", echoed)
            }
        } finally {
            proxy.stop()
            runCatching { originServer.close() }
            runCatching { originThread.join(500) }
        }
    }

    @Test
    fun chunkRangePlannerAndContentRangeParserHandleLargeFilesCleanly() {
        assertEquals(52_428_800L, MediaDownloadHelpers.parseContentRangeTotal("bytes 0-8388607/52428800"))
        assertNull(MediaDownloadHelpers.parseContentRangeTotal("bytes */*"))
        assertNull(MediaDownloadHelpers.parseContentRangeTotal(null))

        val c0 = MediaDownloadHelpers.planNextRangeChunk(0L, 20_000_000L, chunkSizeBytes = 8_388_608L)
        assertEquals(0L..8_388_607L, c0)

        val c1 = MediaDownloadHelpers.planNextRangeChunk(8_388_608L, 20_000_000L, chunkSizeBytes = 8_388_608L)
        assertEquals(8_388_608L..16_777_215L, c1)

        val c2 = MediaDownloadHelpers.planNextRangeChunk(16_777_216L, 20_000_000L, chunkSizeBytes = 8_388_608L)
        assertEquals(16_777_216L..19_999_999L, c2)

        assertNull(MediaDownloadHelpers.planNextRangeChunk(20_000_000L, 20_000_000L, chunkSizeBytes = 8_388_608L))
    }

    @Test
    fun hlsMasterAndMediaParsersSelectBestVideoPairedAudioAndEncryptionFlag() {
        val masterText = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aac",NAME="English",DEFAULT=YES,URI="audio/eng.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=854x480,AUDIO="aac"
            video/480p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,AUDIO="aac"
            video/1080p.m3u8
        """.trimIndent()

        assertTrue(MediaDownloadHelpers.isHlsMasterPlaylist(masterText))
        val master = MediaDownloadHelpers.parseHlsMaster(masterText, "https://cdn.example.com/hls/master.m3u8")
        assertEquals("https://cdn.example.com/hls/video/1080p.m3u8", master.videoPlaylistUrl)
        assertEquals("https://cdn.example.com/hls/audio/eng.m3u8", master.audioPlaylistUrl)

        val mediaText = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:6.0,
            seg_000.m4s
            #EXTINF:6.0,
            seg_001.m4s
            #EXT-X-ENDLIST
        """.trimIndent()
        val mediaPlan = MediaDownloadHelpers.parseHlsMediaSegments(mediaText, "https://cdn.example.com/hls/video/1080p.m3u8")
        assertFalse(mediaPlan.isEncrypted)
        assertEquals("https://cdn.example.com/hls/video/init.mp4", mediaPlan.initSegmentUrl)
        assertEquals(
            listOf(
                "https://cdn.example.com/hls/video/seg_000.m4s",
                "https://cdn.example.com/hls/video/seg_001.m4s"
            ),
            mediaPlan.segmentUrls
        )

        val encryptedText = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://keys.example.com/k.bin"
            #EXTINF:6.0,
            enc_000.ts
        """.trimIndent()
        val encPlan = MediaDownloadHelpers.parseHlsMediaSegments(encryptedText, "https://cdn.example.com/hls/enc.m3u8")
        assertTrue(encPlan.isEncrypted)
    }

    @Test
    fun localDnsProxyHandlesMoreThanFourConcurrentConnectTunnelsWithoutStalling() {
        val originServer = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val originPort = originServer.localPort
        val acceptedCount = AtomicInteger(0)
        val totalClients = 8
        val allEnteredBarrier = CountDownLatch(totalClients)
        val releaseOrigin = CountDownLatch(1)

        val acceptThread = Thread {
            val workerSockets = mutableListOf<Socket>()
            while (acceptedCount.get() < totalClients && !originServer.isClosed) {
                val sock = runCatching { originServer.accept() }.getOrNull() ?: break
                workerSockets += sock
                acceptedCount.incrementAndGet()
                Thread {
                    runCatching {
                        val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                        val line = reader.readLine().orEmpty()
                        allEnteredBarrier.countDown()
                        releaseOrigin.await(4, TimeUnit.SECONDS)
                        sock.getOutputStream().write("OK:$line\n".toByteArray(StandardCharsets.US_ASCII))
                        sock.getOutputStream().flush()
                        sock.close()
                    }
                }.apply { isDaemon = true; start() }
            }
        }.apply { isDaemon = true; start() }

        val proxy = YPlayLocalDnsProxy(
            dnsLookup = { _ -> listOf(InetAddress.getByName("127.0.0.1")) }
        )
        val clientPool = Executors.newFixedThreadPool(totalClients)
        try {
            val proxyPort = proxy.acquirePort()
            val results = Array(totalClients) { "" }
            val done = CountDownLatch(totalClients)
            for (idx in 0 until totalClients) {
                clientPool.execute {
                    try {
                        Socket().use { s ->
                            s.soTimeout = 5000
                            s.connect(InetSocketAddress("127.0.0.1", proxyPort), 3000)
                            val out = s.getOutputStream()
                            out.write("CONNECT stream$idx.test:$originPort HTTP/1.1\r\nHost: stream$idx.test:$originPort\r\n\r\n".toByteArray())
                            out.flush()
                            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                            val status = reader.readLine().orEmpty()
                            reader.readLine()
                            out.write("REQ_$idx\n".toByteArray(StandardCharsets.US_ASCII))
                            out.flush()
                            results[idx] = "$status|${reader.readLine().orEmpty()}"
                        }
                    } finally {
                        done.countDown()
                    }
                }
            }
            assertTrue("All $totalClients concurrent CONNECT tunnels should reach origin simultaneously", allEnteredBarrier.await(4, TimeUnit.SECONDS))
            releaseOrigin.countDown()
            assertTrue("All $totalClients concurrent clients must finish", done.await(5, TimeUnit.SECONDS))
            for (idx in 0 until totalClients) {
                assertTrue("Client $idx failed: ${results[idx]}", results[idx].contains("200") && results[idx].contains("OK:REQ_$idx"))
            }
        } finally {
            releaseOrigin.countDown()
            clientPool.shutdownNow()
            proxy.stop()
            runCatching { originServer.close() }
            runCatching { acceptThread.join(500) }
        }
    }
}
