package com.yplay.player.extractor

import android.util.Log
import com.yplay.player.extract.BackendPopupAdBlocker
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight bounded localhost (`127.0.0.1:0`) HTTP & CONNECT proxy enforcing [YPlayDnsResolver]
 * and [BackendPopupAdBlocker] for sockets outside OkHttp (Chromium WebView via `ProxyController`
 * and embedded `yt-dlp` via `--proxy`).
 *
 * HTTPS payloads are relayed end-to-end as raw TLS streams so Chromium keeps native TLS
 * fingerprints, HTTP/2, cookies, POST bodies, and redirects intact while all hostname lookups and
 * ad/popup socket connections go strictly through Y Play's DNS resolver.
 */
class YPlayLocalDnsProxy internal constructor(
    private val dnsLookup: (String) -> List<InetAddress>,
    private val blockHostCheck: (String) -> Boolean = { host -> BackendPopupAdBlocker.isBlockedHost(host) }
) {
    private val lock = Any()
    private val activeLeases = AtomicInteger(0)
    private val workerSeq = AtomicInteger(1)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptThread: Thread? = null

    @Volatile
    var port: Int = -1
        private set

    // Scale immediately past 2 concurrent HTTPS CONNECT tunnels instead of stalling in a queue.
    private val workerPool = ThreadPoolExecutor(
        16,
        48,
        30L,
        TimeUnit.SECONDS,
        SynchronousQueue(),
        { runnable ->
            Thread(runnable, "YPlay-DnsProxyWorker-${workerSeq.getAndIncrement()}").apply {
                isDaemon = true
            }
        },
        { runnable, _ ->
            // Fail fast and close rejected sockets rather than leaking them silently.
            if (runnable is CloseableSocketTask) {
                runCatching { runnable.socket.close() }
            }
        }
    ).apply { allowCoreThreadTimeOut(true) }

    private class CloseableSocketTask(
        val socket: Socket,
        private val block: () -> Unit
    ) : Runnable {
        override fun run() = block()
    }

    fun acquirePort(): Int {
        synchronized(lock) {
            activeLeases.incrementAndGet()
            val cur = serverSocket
            if (cur != null && !cur.isClosed && port > 0) return port
            return startLocked()
        }
    }

    fun releaseLease() {
        val left = activeLeases.decrementAndGet()
        if (left <= 0) {
            activeLeases.set(0)
        }
    }

    fun ensureRunningPort(): Int {
        synchronized(lock) {
            val cur = serverSocket
            if (cur != null && !cur.isClosed && port > 0) return port
            return startLocked()
        }
    }

    fun proxyUrl(): String? {
        val p = ensureRunningPort()
        return if (p > 0) "http://127.0.0.1:$p" else null
    }

    fun stop() {
        synchronized(lock) {
            activeLeases.set(0)
            port = -1
            runCatching { serverSocket?.close() }
            serverSocket = null
            acceptThread = null
        }
    }

    private fun startLocked(): Int {
        val ss = ServerSocket(0, 50, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
        serverSocket = ss
        val boundPort = ss.localPort
        port = boundPort
        val t = Thread({
            while (!ss.isClosed) {
                val client = try {
                    ss.accept()
                } catch (_: Throwable) {
                    break
                }
                try {
                    workerPool.execute(CloseableSocketTask(client) { handleClient(client) })
                } catch (_: Throwable) {
                    runCatching { client.close() }
                }
            }
        }, "YPlay-LocalDnsProxy").apply {
            isDaemon = true
            start()
        }
        acceptThread = t
        return boundPort
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = 30_000
            client.tcpNoDelay = true
            val input = BufferedInputStream(client.getInputStream(), 8192)
            val output = client.getOutputStream()

            val headerBlock = readHeaderLines(input)
            if (headerBlock.isEmpty()) {
                client.close()
                return
            }
            val requestLine = headerBlock[0]
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                sendError(output, 400, "Bad Request")
                client.close()
                return
            }
            val method = parts[0].uppercase()
            val target = parts[1]

            if (method == "CONNECT") {
                handleConnectTunnel(client, input, output, target)
            } else {
                handlePlainHttpForward(client, input, output, requestLine, headerBlock)
            }
        } catch (_: Throwable) {
            runCatching { client.close() }
        }
    }

    private fun handleConnectTunnel(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        authority: String
    ) {
        val (host, targetPort) = parseHostPort(authority, defaultPort = 443) ?: run {
            sendError(clientOut, 400, "Invalid CONNECT authority")
            client.close()
            return
        }

        val upstream = openFilteredUpstream(client, clientOut, host, targetPort) ?: return

        try {
            clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
            clientOut.flush()
            client.soTimeout = 60_000
            upstream.soTimeout = 60_000
            relayBidirectional(client, clientIn, clientOut, upstream)
        } finally {
            runCatching { upstream.close() }
            runCatching { client.close() }
        }
    }

    private fun handlePlainHttpForward(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        requestLine: String,
        headers: List<String>
    ) {
        val parts = requestLine.split(' ')
        if (parts.size < 3) {
            sendError(clientOut, 400, "Bad Request")
            client.close()
            return
        }
        val method = parts[0]
        val rawUrl = parts[1]
        val httpVer = parts[2]
        val uri = runCatching { URI(rawUrl) }.getOrNull()
        val host = uri?.host?.trim()?.trimEnd('.')?.ifBlank { null } ?: extractHeaderHost(headers) ?: run {
            sendError(clientOut, 400, "Missing Host")
            client.close()
            return
        }
        val targetPort = uri?.port?.takeIf { it > 0 } ?: 80

        val upstream = openFilteredUpstream(client, clientOut, host, targetPort) ?: return

        try {
            val pathPart = buildString {
                val p = uri?.rawPath?.ifEmpty { "/" } ?: rawUrl.ifEmpty { "/" }
                append(p)
                val q = uri?.rawQuery
                if (!q.isNullOrEmpty()) {
                    append('?').append(q)
                }
            }
            val outHdrs = StringBuilder(256)
            outHdrs.append("$method $pathPart $httpVer\r\n")
            for (i in 1 until headers.size) {
                val line = headers[i]
                val low = line.lowercase()
                if (low.startsWith("proxy-connection:") ||
                    low.startsWith("proxy-authorization:") ||
                    low.startsWith("connection:")
                ) continue
                outHdrs.append(line).append("\r\n")
            }
            outHdrs.append("Connection: close\r\n")
            outHdrs.append("\r\n")

            val upOut = upstream.getOutputStream()
            upOut.write(outHdrs.toString().toByteArray(StandardCharsets.ISO_8859_1))
            upOut.flush()
            client.soTimeout = 45_000
            upstream.soTimeout = 45_000
            relayBidirectional(client, clientIn, clientOut, upstream)
        } finally {
            runCatching { upstream.close() }
            runCatching { client.close() }
        }
    }

    private sealed interface UpstreamConnect {
        data class Ready(val socket: Socket) : UpstreamConnect
        data object DnsBlocked : UpstreamConnect
        data object Failed : UpstreamConnect
    }

    private fun openFilteredUpstream(
        client: Socket,
        clientOut: OutputStream,
        host: String,
        targetPort: Int
    ): Socket? {
        if (blockHostCheck(host)) {
            sendError(clientOut, 403, "Blocked by Y Play Shield")
            runCatching { client.close() }
            return null
        }
        return when (val outcome = connectViaCustomDns(host, targetPort)) {
            is UpstreamConnect.Ready -> outcome.socket
            is UpstreamConnect.DnsBlocked -> {
                sendError(clientOut, 403, "Blocked by Y Play DNS Shield")
                runCatching { client.close() }
                null
            }
            is UpstreamConnect.Failed -> {
                sendError(clientOut, 502, "DNS or Origin Connect Failed")
                runCatching { client.close() }
                null
            }
        }
    }

    private fun connectViaCustomDns(host: String, targetPort: Int): UpstreamConnect {
        val addrs = try {
            dnsLookup(host)
        } catch (t: Throwable) {
            Log.d(TAG, "Proxy DNS lookup blocked/failed for $host: ${t.message}")
            return if (t.message.orEmpty().contains("Blocked by", ignoreCase = true)) {
                UpstreamConnect.DnsBlocked
            } else {
                UpstreamConnect.Failed
            }
        }
        // Prefer IPv4 first and keep connect timeout short to avoid multi-IP IPv6 stalls.
        val ordered = addrs.sortedBy { if (it is Inet4Address) 0 else 1 }
        for (addr in ordered) {
            val s = Socket()
            try {
                s.tcpNoDelay = true
                s.connect(InetSocketAddress(addr, targetPort), 2_500)
                return UpstreamConnect.Ready(s)
            } catch (_: Throwable) {
                runCatching { s.close() }
            }
        }
        return UpstreamConnect.Failed
    }

    private fun relayBidirectional(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        upstream: Socket
    ) {
        val upIn = upstream.getInputStream()
        val upOut = upstream.getOutputStream()
        val pumpFuture = pumpExecutor.submit {
            copyStream(clientIn, upOut)
            runCatching { upstream.shutdownOutput() }
        }
        try {
            copyStream(upIn, clientOut)
        } finally {
            // Close both sockets immediately on EOF instead of blocking up to 5s in pumpFuture.get().
            runCatching { upstream.close() }
            runCatching { client.close() }
            runCatching { pumpFuture.cancel(true) }
        }
    }

    private fun copyStream(src: InputStream, dst: OutputStream) {
        val buf = ByteArray(16 * 1024)
        try {
            while (true) {
                val n = src.read(buf)
                if (n <= 0) break
                dst.write(buf, 0, n)
                dst.flush()
            }
        } catch (_: Throwable) {
            // Stream closed cleanly or socket timed out
        }
    }

    private fun readHeaderLines(input: InputStream): List<String> {
        val lines = ArrayList<String>(16)
        while (lines.size < 64) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            lines += line
        }
        return lines
    }

    private fun readAsciiLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        while (baos.size() < 8192) {
            val b = input.read()
            if (b < 0) return if (baos.size() == 0) null else baos.toString("ISO-8859-1")
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString("ISO-8859-1")
    }

    private fun extractHeaderHost(headers: List<String>): String? {
        for (i in 1 until headers.size) {
            val line = headers[i]
            if (line.startsWith("Host:", ignoreCase = true)) {
                return line.substringAfter(':').trim().substringBefore(':').trimEnd('.').ifBlank { null }
            }
        }
        return null
    }

    private fun parseHostPort(authority: String, defaultPort: Int): Pair<String, Int>? {
        val clean = authority.trim()
        if (clean.isEmpty()) return null
        return if (clean.startsWith("[")) {
            val end = clean.indexOf(']')
            if (end <= 1) return null
            val host = clean.substring(1, end)
            val portPart = clean.substring(end + 1).removePrefix(":")
            val port = portPart.toIntOrNull() ?: defaultPort
            host to port
        } else {
            val idx = clean.lastIndexOf(':')
            if (idx > 0) {
                val host = clean.substring(0, idx).trim()
                val port = clean.substring(idx + 1).toIntOrNull() ?: defaultPort
                if (host.isEmpty()) null else host to port
            } else {
                clean to defaultPort
            }
        }
    }

    private fun sendError(out: OutputStream, code: Int, reason: String) {
        runCatching {
            val msg = "HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(msg.toByteArray(StandardCharsets.US_ASCII))
            out.flush()
        }
    }

    companion object {
        private const val TAG = "YPlayDnsProxy"
        private val pumpExecutor = Executors.newCachedThreadPool { r ->
            Thread(r, "YPlay-ProxyPump").apply { isDaemon = true }
        }

        val shared: YPlayLocalDnsProxy by lazy {
            YPlayLocalDnsProxy(
                dnsLookup = { host -> SharedHttpClient.instance.dnsResolver.lookup(host) },
                blockHostCheck = { host -> BackendPopupAdBlocker.isBlockedHost(host) }
            )
        }
    }
}
