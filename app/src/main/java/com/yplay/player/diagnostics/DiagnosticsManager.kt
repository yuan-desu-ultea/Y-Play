package com.yplay.player.diagnostics

import android.content.Context
import android.net.Uri
import android.os.Build
import com.yplay.player.BuildConfig
import com.yplay.player.data.DiagnosticEntry
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlayDataRepository
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class DiagnosticsManager private constructor(private val appContext: Context) {

    private val prefs = appContext.getSharedPreferences("yplay_prefs", Context.MODE_PRIVATE)
    private val crashFile = File(appContext.filesDir, "last_crash.json")
    private val handlerInstalled = AtomicBoolean(false)
    private val lastDedupMs = ConcurrentHashMap<String, Long>()
    private val traceRing = ArrayDeque<JSONObject>(MAX_TRACE_ENTRIES)

    @Volatile
    var lastCrashRecoveredBanner: DiagnosticEntry? = null
        private set

    fun getDeviceBugCode(): String {
        val existing = prefs.getString(KEY_BUG_CODE, null)?.trim()
        if (!existing.isNullOrBlank() && existing.startsWith("YP-")) return existing
        val generated = formatBugCodeFromUuid(UUID.randomUUID().toString())
        prefs.edit().putString(KEY_BUG_CODE, generated).apply()
        return generated
    }

    fun installUncaughtHandler() {
        if (!handlerInstalled.compareAndSet(false, true)) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeCrashSync(thread.name, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun ingestPendingCrashIfAny(): DiagnosticEntry? {
        if (!crashFile.exists()) return null
        val entry = runCatching {
            val raw = crashFile.readText()
            if (raw.isBlank()) return@runCatching null
            val obj = JSONObject(raw)
            DiagnosticEntry(
                id = obj.optString("id", "cr_${System.currentTimeMillis()}"),
                bugCode = obj.optString("bugCode", getDeviceBugCode()),
                category = "CRASH",
                featureArea = "App",
                summary = obj.optString("summary", "Uncaught crash"),
                detail = obj.optString("detail", ""),
                deviceJson = obj.optString("deviceJson", deviceInfoJson().toString()),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            )
        }.getOrNull()
        runCatching { crashFile.delete() }
        if (entry != null) {
            YPlayDataRepository.get(appContext).insertDiagnostic(entry)
            lastCrashRecoveredBanner = entry
        }
        return entry
    }

    fun dismissRecoveredCrashBanner() {
        lastCrashRecoveredBanner = null
    }

    fun recordFeatureFailure(area: String, summary: String, detail: String = "") {
        val cleanSummary = sanitizeText(summary).take(140).ifBlank { "$area error" }
        val dedupKey = "${area.lowercase()}|$cleanSummary"
        val now = System.currentTimeMillis()
        val prev = lastDedupMs[dedupKey] ?: 0L
        if (now - prev < 30_000L) return
        lastDedupMs[dedupKey] = now

        val entry = DiagnosticEntry(
            id = "ff_${now}_${Math.abs(dedupKey.hashCode())}",
            bugCode = getDeviceBugCode(),
            category = "FEATURE_FAIL",
            featureArea = area,
            summary = cleanSummary,
            detail = sanitizeText(detail).take(1200),
            deviceJson = deviceInfoJson().toString(),
            createdAt = now
        )
        YPlayDataRepository.get(appContext).insertDiagnostic(entry)
    }

    fun recordTrace(area: String, event: String, detail: String = "") {
        val cleanArea = sanitizeText(area).take(32).ifBlank { "App" }
        val cleanEvent = sanitizeText(event).take(64).ifBlank { "event" }
        val cleanDetail = sanitizeText(detail).take(320)
        val obj = JSONObject().apply {
            put("ts", System.currentTimeMillis())
            put("area", cleanArea)
            put("event", cleanEvent)
            if (cleanDetail.isNotEmpty()) put("detail", cleanDetail)
        }
        synchronized(traceRing) {
            while (traceRing.size >= MAX_TRACE_ENTRIES) {
                traceRing.removeFirst()
            }
            traceRing.addLast(obj)
        }
    }

    fun getRecentTracesSnapshot(): List<JSONObject> = synchronized(traceRing) { traceRing.toList() }

    fun sanitizedDeviceSummary(): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm" }
        return "Y Play v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • $abi • BugCode=${getDeviceBugCode()}"
    }

    fun buildInstagramDmMessage(
        queryType: String,
        userText: String,
        latestDiag: DiagnosticEntry?
    ): String = buildStructuredTemplate(
        header = "Hi YUAN XIENG, this is my query & bug special code [${getDeviceBugCode()}]",
        queryType = queryType,
        userText = userText,
        latestDiag = latestDiag
    )

    fun buildGitHubIssueUrl(
        queryType: String,
        userText: String,
        latestDiag: DiagnosticEntry?
    ): String {
        val code = getDeviceBugCode()
        val cleanTitle = "[${queryType}] ($code): ${userText.lineSequence().firstOrNull()?.take(56)?.ifBlank { "Y Play report" } ?: "Y Play report"}"
        val body = buildStructuredTemplate(
            header = "### Device Bug Code: `$code`",
            queryType = queryType,
            userText = userText,
            latestDiag = latestDiag
        )
        val encTitle = URLEncoder.encode(cleanTitle, "UTF-8")
        val encBody = URLEncoder.encode(body, "UTF-8")
        return "https://github.com/yuan-desu-ultea/Y-Play/issues/new?title=$encTitle&body=$encBody"
    }

    fun buildMailtoUri(
        queryType: String,
        userText: String,
        latestDiag: DiagnosticEntry?
    ): String {
        val code = getDeviceBugCode()
        val subject = "Y Play [$queryType] - Bug Code $code"
        val body = buildStructuredTemplate(
            header = "Y Play Support Template (Code: $code)",
            queryType = queryType,
            userText = userText,
            latestDiag = latestDiag
        )
        return Uri.Builder()
            .scheme("mailto")
            .opaquePart("")
            .build()
            .toString() + "?subject=${URLEncoder.encode(subject, "UTF-8")}&body=${URLEncoder.encode(body, "UTF-8")}"
    }

    fun exportDiagnosticsBundleFile(
        entries: List<DiagnosticEntry>,
        xitrue: XiTrueSummary?
    ): File {
        val exportsDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportsDir, "yplay_diag_${getDeviceBugCode()}.json")
        val root = JSONObject().apply {
            put("bugCode", getDeviceBugCode())
            put("device", deviceInfoJson())
            put("exportedAt", System.currentTimeMillis())
            if (xitrue != null) {
                put("xitrue", JSONObject().apply {
                    put("rank", xitrue.rank.displayName)
                    put("rankScore", xitrue.rankScore)
                    put("totalMinutes", xitrue.totalMinutes)
                    put("streakDays", xitrue.streakDays)
                    put("topSource", xitrue.topSource)
                })
            }
            val arr = JSONArray()
            for (e in entries.take(30)) {
                arr.put(JSONObject().apply {
                    put("id", e.id)
                    put("category", e.category)
                    put("area", e.featureArea)
                    put("summary", e.summary)
                    put("detail", e.detail)
                    put("createdAt", e.createdAt)
                })
            }
            put("diagnostics", arr)
            val traceArr = JSONArray()
            for (t in getRecentTracesSnapshot()) {
                traceArr.put(t)
            }
            put("traces", traceArr)
        }
        file.writeText(root.toString(2))
        return file
    }

    private fun buildStructuredTemplate(
        header: String,
        queryType: String,
        userText: String,
        latestDiag: DiagnosticEntry?
    ): String = buildString {
        appendLine(header)
        appendLine("Category: $queryType")
        appendLine("Device: ${sanitizedDeviceSummary()}")
        val note = userText.trim()
        if (note.isNotEmpty()) {
            appendLine()
            appendLine("Details:")
            appendLine(note)
        }
        if (latestDiag != null) {
            appendLine()
            appendLine("Auto-Captured Issue [${latestDiag.category} / ${latestDiag.featureArea}]:")
            appendLine(latestDiag.summary)
            if (latestDiag.detail.isNotBlank()) {
                appendLine(latestDiag.detail.take(450))
            }
        }
    }.trim()

    private fun writeCrashSync(threadName: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val cleanTrace = sanitizeText(sw.toString()).take(1400)
        val now = System.currentTimeMillis()
        val obj = JSONObject().apply {
            put("id", "cr_$now")
            put("bugCode", getDeviceBugCode())
            put("summary", "${throwable::class.java.simpleName}: ${sanitizeText(throwable.message.orEmpty()).take(110)}")
            put("detail", "Thread=$threadName\n$cleanTrace")
            put("deviceJson", deviceInfoJson().toString())
            put("createdAt", now)
        }
        crashFile.writeText(obj.toString())
    }

    private fun deviceInfoJson(): JSONObject = JSONObject().apply {
        put("versionName", BuildConfig.VERSION_NAME)
        put("versionCode", BuildConfig.VERSION_CODE)
        put("android", Build.VERSION.RELEASE)
        put("sdk", Build.VERSION.SDK_INT)
        put("abi", Build.SUPPORTED_ABIS.firstOrNull().orEmpty())
        put("model", Build.MODEL.orEmpty())
    }

    companion object {
        private const val KEY_BUG_CODE = "yplay_bug_seed_v1"

        @Volatile
        private var instance: DiagnosticsManager? = null

        fun get(context: Context): DiagnosticsManager {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: DiagnosticsManager(context.applicationContext).also { instance = it }
            }
        }

        internal fun formatBugCodeFromUuid(uuidText: String): String {
            val clean = uuidText.uppercase().replace(Regex("[^A-Z0-9]"), "")
            val a = clean.take(4).padEnd(4, 'Y')
            val b = clean.drop(4).take(4).padEnd(4, 'P')
            return "YP-$a-$b"
        }

        internal fun sanitizeText(raw: String): String {
            if (raw.isBlank()) return ""
            // Remove query strings from http(s) URLs and redact common cookie/token/bearer headers
            return raw
                .replace(Regex("""(https?://[^\s?#]+)\?[^\s#]*"""), "$1?[redacted]")
                .replace(Regex("""(?im)^(\s*(?:cookie|set-cookie|authorization|proxy-authorization|x-csrftoken|x-csrf-token|x-ig-app-id|x-ig-www-claim|x-auth-token)\s*[:=]\s*).*$"""), "$1[redacted]")
                .replace(Regex("""(?i)\b(authorization|proxy-authorization)\s*[:=]\s*(?:bearer\s+)?[^\s,;]+"""), "$1=[redacted]")
                .replace(Regex("""(?i)\bbearer\s+[^\s,;]+"""), "Bearer [redacted]")
                .replace(Regex("""(?i)(cookie|set-cookie|csrf|token|sig|secret|api[_-]?key|key)\s*[:=]\s*[^\s,;]+"""), "$1=[redacted]")
        }

        private const val MAX_TRACE_ENTRIES = 120
    }
}
