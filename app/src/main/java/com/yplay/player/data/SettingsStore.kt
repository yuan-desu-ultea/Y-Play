package com.yplay.player.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.yplay.player.extractor.YPlayDnsCatalog
import com.yplay.player.update.AppUpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class YPlaySettings(
    // Appearance & Motion
    val themeMode: String = "dark", // "dark" | "light" | "mono" | "system"
    val accentHex: String = DEFAULT_ACCENT_HEX,
    val uiScalePreset: String = "default", // "v_small" | "small" | "default" | "large"
    val motionMode: String = "smooth", // "smooth" | "snappy" | "off"
    val perfMode: String = "auto", // "auto" | "balanced" | "lite"
    val lowRamBuffer: Boolean = true,
    val hapticFeedback: Boolean = true,

    // Streaming & Quality
    val defaultQuality: String = "auto", // "auto" | "2160" | "1440" | "1080" | "720" | "480" | "360" | "240" | "144" | "audio"
    val prefer60fps: Boolean = true,
    val preferredCodec: String = "auto", // "auto" | "vp9" | "av1" | "h264"
    val dataSaverMax480p: Boolean = false,
    val audioOnlyOnMobileData: Boolean = false,
    val startBufferMs: Int = 1250,
    val maxBufferSec: Int = 60,
    val serverMode: String = "native", // "native" | "piped" | "invidious" | "cobalt" | "ytdlp_only"
    val customServerUrl: String = "",

    // Playback & 10-Band Preamp Audio EQ
    val defaultSpeed: Float = 1.0f,
    val autoResume: Boolean = true,
    val autoNext: Boolean = true,
    val backgroundPlay: Boolean = true,
    val aspectMode: String = "fit", // "fit" | "fill" | "stretch"
    val orientationMode: String = "auto", // "auto" | "landscape" | "portrait"
    val eqEnabled: Boolean = true,
    val eqPreset: String = "flat", // "flat" | "bass" | "vocal" | "treble" | "rock" | "pop" | "classical" | "podcast" | "custom"
    val eqPreampDb: Float = 0f,
    val eqAutoHeadroom: Boolean = true,
    val eqBandsDb: List<Int> = List(10) { 0 },
    val eqCustomPreampDb: Float = 0f,
    val eqCustomBandsDb: List<Int> = List(10) { 0 },

    // Subtitles
    val subtitlesEnabled: Boolean = false,
    val captionDelayMs: Long = 0L,
    val captionSizeSp: Int = 16,
    val captionBgAlpha: Float = 0.55f,
    val captionsLanguage: String = "auto",

    // Gestures, Safe Margins & HUD
    val edgeGestures: Boolean = true,
    val brightnessSwipe: Boolean = true,
    val volumeSwipe: Boolean = true,
    val swipeSeek: Boolean = true,
    val doubleTapSkipSec: Int = 10,
    val safeGestureMarginDp: Int = 20, // 0, 12, 20, 32
    val gestureStripWidthDp: Int = 92, // 72, 92, 116
    val showGestureOverlay: Boolean = false,
    val hudShowProgress: Boolean = true,
    val hudShowTime: Boolean = true,
    val hudShowQuality: Boolean = true,
    val hudShowCc: Boolean = true,
    val hudAlphaPct: Int = 72,
    val hudHideDelayMs: Long = 3000L,

    // Speed & Cache
    val preResolveCount: Int = 2,
    val preResolveWifiOnly: Boolean = false,
    val warmPlayerEnabled: Boolean = true,
    val cacheLimitMb: Int = 512,

    // Downloads
    val downloadSaveTarget: String = "movies", // "movies" | "music" | "downloads" | "custom"
    val customDownloadTreeUri: String = "",
    val customDownloadLabel: String = "",
    val downloadFormat: String = "mp4", // "original" | "mp4" | "mp3" | "opus" | "m4a"
    val downloadAudioBitrateKbps: Int = 192,
    val simultaneousDownloads: Int = 2,
    val downloadWifiOnly: Boolean = true,
    val embedCoverArt: Boolean = true,
    val resumeInterruptedDownloads: Boolean = true,
    val downloadSpeedUnit: String = "MB/s", // "MB/s" | "Mbps"

    // Sources & Extractors
    val enableYouTube: Boolean = true,
    val enableX: Boolean = true,
    val enableTikTok: Boolean = true,
    val enablePinterest: Boolean = true,
    val enableReddit: Boolean = true,
    val enableInstagram: Boolean = true,
    val webViewSnifferEnabled: Boolean = true,
    val lastExtractorSyncMs: Long = 0L,

    // Region
    val useDeviceRegion: Boolean = true,
    val youtubeRegion: String = "IN",
    val contentLanguage: String = "en",

    // Privacy & Private DNS
    val incognitoMode: Boolean = false,
    val pauseWatchHistory: Boolean = false,
    val allowOptionalSiteCookies: Boolean = false,
    val dnsMode: String = YPlayDnsCatalog.DEFAULT_MODE,
    val customDnsHost: String = "",

    // Notifications
    val notifPlaybackControls: Boolean = true,
    val notifDownloads: Boolean = true,
    val notifUpdates: Boolean = true,
    val notifLockScreen: Boolean = true,
    val notifWatchPartyLive: Boolean = true,

    // XiTrue & Live Audio Mode
    val xitrueCollectionEnabled: Boolean = true,
    val xitrueDisplayName: String = "AUNIX User",
    val profileHandle: String = "",
    val profileAvatarPath: String = "",
    val selectedXtSkin: String = "rank_auto",
    val selectedHudSkin: String = "carmine_glass",
    val audioCrossfadeSec: Int = 0, // 0, 2, 4, 6
    val audioBeatHaptics: Boolean = true,
    val audioLiveFft: Boolean = true,

    // Developer
    val showHudTimings: Boolean = false
) {
    fun accentComposeColor(): Color {
        val raw = accentHex.trim().removePrefix("#")
        val parsed = runCatching {
            when (raw.length) {
                6 -> 0xFF000000L or raw.toLong(16)
                8 -> raw.toLong(16)
                else -> 0xFFC61826L
            }
        }.getOrDefault(0xFFC61826L)
        return Color(parsed)
    }

    fun isSiteEnabled(siteKey: String): Boolean = when (siteKey.lowercase()) {
        "youtube" -> enableYouTube
        "x", "twitter" -> enableX
        "tiktok" -> enableTikTok
        "pinterest" -> enablePinterest
        "reddit" -> enableReddit
        "instagram" -> enableInstagram
        else -> true
    }

    fun enabledSitesCount(): Int =
        listOf(enableYouTube, enableX, enableTikTok, enablePinterest, enableReddit, enableInstagram).count { it }

    fun effectiveCountryCode(): String {
        return if (useDeviceRegion) {
            java.util.Locale.getDefault().country.trim().uppercase().ifBlank {
                youtubeRegion.trim().uppercase().ifBlank { "US" }
            }
        } else {
            youtubeRegion.trim().uppercase().ifBlank { "US" }
        }
    }

    companion object {
        const val DEFAULT_ACCENT_HEX = "#E50924"

        val EQ_PRESET_BANDS: Map<String, List<Int>> = mapOf(
            "flat" to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            "bass" to listOf(6, 5, 4, 2, 0, 0, 0, 1, 2, 2),
            "vocal" to listOf(-3, -2, 0, 2, 4, 5, 5, 3, 1, 0),
            "treble" to listOf(0, 0, 0, 0, 1, 2, 4, 6, 7, 6),
            "rock" to listOf(5, 4, 2, 0, -1, 0, 2, 4, 5, 4),
            "pop" to listOf(2, 3, 2, 0, -1, 1, 3, 4, 3, 2),
            "classical" to listOf(3, 2, 1, 0, 0, 0, 2, 3, 4, 4),
            "podcast" to listOf(-4, -3, 0, 3, 4, 4, 3, 1, -1, -2)
        )

        fun toSixStemNormalized(bandsDb: List<Int>): List<Float> {
            fun norm(db: Int) = ((db.coerceIn(-12, 12) + 12) / 24f).coerceIn(0f, 1f)
            if (bandsDb.size <= 6) {
                return List(6) { idx -> norm(bandsDb.getOrElse(idx) { 0 }) }
            }
            return listOf(
                norm(bandsDb.getOrElse(0) { 0 }),
                norm(((bandsDb.getOrElse(1) { 0 } + bandsDb.getOrElse(2) { 0 }) / 2)),
                norm(bandsDb.getOrElse(4) { 0 }),
                norm(bandsDb.getOrElse(6) { 0 }),
                norm(bandsDb.getOrElse(7) { 0 }),
                norm(((bandsDb.getOrElse(8) { 0 } + bandsDb.getOrElse(9) { 0 }) / 2))
            )
        }

        fun migrateOrClampEqBands(raw: List<Int>): List<Int> {
            return when {
                raw.size == 10 -> raw.map { it.coerceIn(-12, 12) }
                raw.size == 6 -> listOf(
                    raw[0], raw[0], raw[1], raw[2], raw[2],
                    raw[3], raw[3], raw[4], raw[5], raw[5]
                ).map { it.coerceIn(-12, 12) }
                else -> List(10) { idx -> raw.getOrElse(idx) { 0 }.coerceIn(-12, 12) }
            }
        }

        fun normalizeUiScalePreset(raw: String?): String = when (raw?.trim()?.lowercase()) {
            "v_small", "vsmall", "xs" -> "v_small"
            "small", "s" -> "small"
            "large", "l" -> "large"
            else -> "default"
        }
    }
}

class SettingsStore private constructor(private val appContext: Context) {

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadInitial())
    val settings: StateFlow<YPlaySettings> = _settings.asStateFlow()

    val current: YPlaySettings
        get() = _settings.value

    private fun loadInitial(): YPlaySettings {
        val rawJson = prefs.getString(KEY_SETTINGS_JSON, null)
        val parsed = if (!rawJson.isNullOrBlank()) {
            parseJson(rawJson)
        } else {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            YPlaySettings(lowRamBuffer = am?.isLowRamDevice ?: false)
        }
        val treeUri = prefs.getString(KEY_DL_TREE_URI, null)?.trim().orEmpty()
        val treeLabel = prefs.getString(KEY_DL_TREE_LABEL, null)?.trim().orEmpty()
        return if (treeUri.isNotBlank() && parsed.customDownloadTreeUri != treeUri) {
            parsed.copy(
                downloadSaveTarget = "custom",
                customDownloadTreeUri = treeUri,
                customDownloadLabel = treeLabel
            )
        } else {
            parsed
        }
    }

    @Synchronized
    fun update(transform: (YPlaySettings) -> YPlaySettings): YPlaySettings {
        val next = normalize(transform(_settings.value))
        persist(next)
        _settings.value = next
        return next
    }

    @Synchronized
    fun setCustomDownloadFolder(treeUri: String, label: String) {
        update {
            it.copy(
                downloadSaveTarget = "custom",
                customDownloadTreeUri = treeUri,
                customDownloadLabel = label
            )
        }
    }

    @Synchronized
    fun resetAll(): YPlaySettings {
        val defaults = YPlaySettings()
        persist(defaults)
        _settings.value = defaults
        return defaults
    }

    fun exportJson(): String = toJson(_settings.value).toString()

    @Synchronized
    fun importJson(jsonText: String): Boolean {
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return false
        val imported = parseObject(obj)
        persist(imported)
        _settings.value = imported
        return true
    }

    private fun persist(s: YPlaySettings) {
        prefs.edit()
            .putString(KEY_SETTINGS_JSON, toJson(s).toString())
            .putString(KEY_DL_TREE_URI, s.customDownloadTreeUri)
            .putString(KEY_DL_TREE_LABEL, s.customDownloadLabel)
            .apply()
    }

    private fun normalize(s: YPlaySettings): YPlaySettings {
        val fixedBands = YPlaySettings.migrateOrClampEqBands(s.eqBandsDb)
        val fixedCustomBands = YPlaySettings.migrateOrClampEqBands(s.eqCustomBandsDb)
        return s.copy(
            uiScalePreset = YPlaySettings.normalizeUiScalePreset(s.uiScalePreset),
            defaultSpeed = s.defaultSpeed.coerceIn(0.25f, 4.0f),
            startBufferMs = s.startBufferMs.coerceIn(100, 5000),
            maxBufferSec = s.maxBufferSec.coerceIn(10, 120),
            eqPreampDb = s.eqPreampDb.coerceIn(-12f, 12f),
            eqBandsDb = fixedBands,
            eqCustomPreampDb = s.eqCustomPreampDb.coerceIn(-12f, 12f),
            eqCustomBandsDb = fixedCustomBands,
            captionDelayMs = s.captionDelayMs.coerceIn(-10_000L, 10_000L),
            captionSizeSp = s.captionSizeSp.coerceIn(11, 28),
            captionBgAlpha = s.captionBgAlpha.coerceIn(0f, 1f),
            doubleTapSkipSec = s.doubleTapSkipSec.coerceIn(5, 60),
            safeGestureMarginDp = s.safeGestureMarginDp.coerceIn(0, 48),
            gestureStripWidthDp = s.gestureStripWidthDp.coerceIn(56, 150),
            hudAlphaPct = s.hudAlphaPct.coerceIn(20, 100),
            hudHideDelayMs = if (s.hudHideDelayMs <= 0L) 0L else s.hudHideDelayMs.coerceIn(1000L, 12_000L),
            preResolveCount = s.preResolveCount.coerceIn(0, 5),
            cacheLimitMb = s.cacheLimitMb.coerceIn(128, 8192),
            dnsMode = YPlayDnsCatalog.normalizeId(s.dnsMode),
            customDnsHost = YPlayDnsCatalog.sanitizeCustomInput(s.customDnsHost),
            simultaneousDownloads = s.simultaneousDownloads.coerceIn(1, 3),
            audioCrossfadeSec = s.audioCrossfadeSec.coerceIn(0, 8),
            xitrueDisplayName = s.xitrueDisplayName.trim().take(28).ifBlank { "Y Play User" },
            profileHandle = s.profileHandle.trim().take(24),
            profileAvatarPath = s.profileAvatarPath.trim()
        )
    }

    private fun parseJson(raw: String): YPlaySettings {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return YPlaySettings()
        return parseObject(obj)
    }

    private fun parseObject(o: JSONObject): YPlaySettings {
        val d = YPlaySettings()
        val bandsArr = o.optJSONArray("eqBandsDb")
        val rawBands = if (bandsArr != null && (bandsArr.length() == 10 || bandsArr.length() == 6)) {
            List(bandsArr.length()) { i -> bandsArr.optInt(i, 0).coerceIn(-12, 12) }
        } else {
            d.eqBandsDb
        }
        val customArr = o.optJSONArray("eqCustomBandsDb")
        val rawCustom = if (customArr != null && customArr.length() == 10) {
            List(10) { i -> customArr.optInt(i, 0).coerceIn(-12, 12) }
        } else {
            d.eqCustomBandsDb
        }
        return normalize(
            YPlaySettings(
                themeMode = o.optString("themeMode", d.themeMode).ifBlank { d.themeMode },
                accentHex = o.optString("accentHex", d.accentHex).ifBlank { d.accentHex },
                uiScalePreset = o.optString("uiScalePreset", d.uiScalePreset).ifBlank { d.uiScalePreset },
                motionMode = o.optString("motionMode", d.motionMode).ifBlank { d.motionMode },
                perfMode = o.optString("perfMode", d.perfMode).ifBlank { d.perfMode },
                lowRamBuffer = o.optBoolean("lowRamBuffer", d.lowRamBuffer),
                hapticFeedback = o.optBoolean("hapticFeedback", d.hapticFeedback),
                defaultQuality = o.optString("defaultQuality", d.defaultQuality).ifBlank { d.defaultQuality },
                prefer60fps = o.optBoolean("prefer60fps", d.prefer60fps),
                preferredCodec = o.optString("preferredCodec", d.preferredCodec).ifBlank { d.preferredCodec },
                dataSaverMax480p = o.optBoolean("dataSaverMax480p", d.dataSaverMax480p),
                audioOnlyOnMobileData = o.optBoolean("audioOnlyOnMobileData", d.audioOnlyOnMobileData),
                startBufferMs = o.optInt("startBufferMs", d.startBufferMs),
                maxBufferSec = o.optInt("maxBufferSec", d.maxBufferSec),
                serverMode = o.optString("serverMode", d.serverMode).ifBlank { d.serverMode },
                customServerUrl = o.optString("customServerUrl", d.customServerUrl),
                defaultSpeed = o.optDouble("defaultSpeed", d.defaultSpeed.toDouble()).toFloat(),
                autoResume = o.optBoolean("autoResume", d.autoResume),
                autoNext = o.optBoolean("autoNext", d.autoNext),
                backgroundPlay = o.optBoolean("backgroundPlay", d.backgroundPlay),
                aspectMode = o.optString("aspectMode", d.aspectMode).ifBlank { d.aspectMode },
                orientationMode = o.optString("orientationMode", d.orientationMode).ifBlank { d.orientationMode },
                eqEnabled = o.optBoolean("eqEnabled", d.eqEnabled),
                eqPreset = o.optString("eqPreset", d.eqPreset).ifBlank { d.eqPreset },
                eqPreampDb = o.optDouble("eqPreampDb", d.eqPreampDb.toDouble()).toFloat(),
                eqAutoHeadroom = o.optBoolean("eqAutoHeadroom", d.eqAutoHeadroom),
                eqBandsDb = YPlaySettings.migrateOrClampEqBands(rawBands),
                eqCustomPreampDb = o.optDouble("eqCustomPreampDb", d.eqCustomPreampDb.toDouble()).toFloat(),
                eqCustomBandsDb = rawCustom,
                subtitlesEnabled = o.optBoolean("subtitlesEnabled", d.subtitlesEnabled),
                captionDelayMs = o.optLong("captionDelayMs", d.captionDelayMs),
                captionSizeSp = o.optInt("captionSizeSp", d.captionSizeSp),
                captionBgAlpha = o.optDouble("captionBgAlpha", d.captionBgAlpha.toDouble()).toFloat(),
                captionsLanguage = o.optString("captionsLanguage", d.captionsLanguage).ifBlank { d.captionsLanguage },
                edgeGestures = o.optBoolean("edgeGestures", d.edgeGestures),
                brightnessSwipe = o.optBoolean("brightnessSwipe", d.brightnessSwipe),
                volumeSwipe = o.optBoolean("volumeSwipe", d.volumeSwipe),
                swipeSeek = o.optBoolean("swipeSeek", d.swipeSeek),
                doubleTapSkipSec = o.optInt("doubleTapSkipSec", d.doubleTapSkipSec),
                safeGestureMarginDp = o.optInt("safeGestureMarginDp", d.safeGestureMarginDp),
                gestureStripWidthDp = o.optInt("gestureStripWidthDp", d.gestureStripWidthDp),
                showGestureOverlay = o.optBoolean("showGestureOverlay", d.showGestureOverlay),
                hudShowProgress = o.optBoolean("hudShowProgress", d.hudShowProgress),
                hudShowTime = o.optBoolean("hudShowTime", d.hudShowTime),
                hudShowQuality = o.optBoolean("hudShowQuality", d.hudShowQuality),
                hudShowCc = o.optBoolean("hudShowCc", d.hudShowCc),
                hudAlphaPct = o.optInt("hudAlphaPct", d.hudAlphaPct),
                hudHideDelayMs = o.optLong("hudHideDelayMs", d.hudHideDelayMs),
                preResolveCount = o.optInt("preResolveCount", d.preResolveCount),
                preResolveWifiOnly = o.optBoolean("preResolveWifiOnly", d.preResolveWifiOnly),
                warmPlayerEnabled = o.optBoolean("warmPlayerEnabled", d.warmPlayerEnabled),
                cacheLimitMb = o.optInt("cacheLimitMb", d.cacheLimitMb),
                downloadSaveTarget = o.optString("downloadSaveTarget", d.downloadSaveTarget).ifBlank { d.downloadSaveTarget },
                customDownloadTreeUri = o.optString("customDownloadTreeUri", d.customDownloadTreeUri),
                customDownloadLabel = o.optString("customDownloadLabel", d.customDownloadLabel),
                downloadFormat = o.optString("downloadFormat", d.downloadFormat).ifBlank { d.downloadFormat },
                downloadAudioBitrateKbps = o.optInt("downloadAudioBitrateKbps", d.downloadAudioBitrateKbps),
                simultaneousDownloads = o.optInt("simultaneousDownloads", d.simultaneousDownloads),
                downloadWifiOnly = o.optBoolean("downloadWifiOnly", d.downloadWifiOnly),
                embedCoverArt = o.optBoolean("embedCoverArt", d.embedCoverArt),
                resumeInterruptedDownloads = o.optBoolean("resumeInterruptedDownloads", d.resumeInterruptedDownloads),
                downloadSpeedUnit = if (o.optString("downloadSpeedUnit", d.downloadSpeedUnit).equals("Mbps", true)) "Mbps" else "MB/s",
                enableYouTube = o.optBoolean("enableYouTube", d.enableYouTube),
                enableX = o.optBoolean("enableX", d.enableX),
                enableTikTok = o.optBoolean("enableTikTok", d.enableTikTok),
                enablePinterest = o.optBoolean("enablePinterest", d.enablePinterest),
                enableReddit = o.optBoolean("enableReddit", d.enableReddit),
                enableInstagram = o.optBoolean("enableInstagram", d.enableInstagram),
                webViewSnifferEnabled = o.optBoolean("webViewSnifferEnabled", d.webViewSnifferEnabled),
                lastExtractorSyncMs = o.optLong("lastExtractorSyncMs", d.lastExtractorSyncMs),
                useDeviceRegion = o.optBoolean("useDeviceRegion", d.useDeviceRegion),
                youtubeRegion = o.optString("youtubeRegion", d.youtubeRegion).ifBlank { d.youtubeRegion },
                contentLanguage = o.optString("contentLanguage", d.contentLanguage).ifBlank { d.contentLanguage },
                incognitoMode = o.optBoolean("incognitoMode", d.incognitoMode),
                pauseWatchHistory = o.optBoolean("pauseWatchHistory", d.pauseWatchHistory),
                allowOptionalSiteCookies = o.optBoolean("allowOptionalSiteCookies", d.allowOptionalSiteCookies),
                dnsMode = YPlayDnsCatalog.normalizeId(o.optString("dnsMode", d.dnsMode)),
                customDnsHost = YPlayDnsCatalog.sanitizeCustomInput(o.optString("customDnsHost", d.customDnsHost)),
                notifPlaybackControls = o.optBoolean("notifPlaybackControls", d.notifPlaybackControls),
                notifDownloads = o.optBoolean("notifDownloads", d.notifDownloads),
                notifUpdates = o.optBoolean("notifUpdates", d.notifUpdates),
                notifLockScreen = o.optBoolean("notifLockScreen", d.notifLockScreen),
                notifWatchPartyLive = o.optBoolean("notifWatchPartyLive", d.notifWatchPartyLive),
                xitrueCollectionEnabled = o.optBoolean("xitrueCollectionEnabled", d.xitrueCollectionEnabled),
                xitrueDisplayName = o.optString("xitrueDisplayName", d.xitrueDisplayName).ifBlank { d.xitrueDisplayName },
                profileHandle = o.optString("profileHandle", d.profileHandle),
                profileAvatarPath = o.optString("profileAvatarPath", d.profileAvatarPath),
                selectedXtSkin = migrateXtSkinId(o.optString("selectedXtSkin", d.selectedXtSkin)),
                selectedHudSkin = o.optString("selectedHudSkin", d.selectedHudSkin).ifBlank { d.selectedHudSkin },
                audioCrossfadeSec = o.optInt("audioCrossfadeSec", d.audioCrossfadeSec),
                audioBeatHaptics = o.optBoolean("audioBeatHaptics", d.audioBeatHaptics),
                audioLiveFft = o.optBoolean("audioLiveFft", d.audioLiveFft),
                showHudTimings = o.optBoolean("showHudTimings", d.showHudTimings)
            )
        )
    }

    private fun toJson(s: YPlaySettings): JSONObject = JSONObject().apply {
        put("themeMode", s.themeMode)
        put("accentHex", s.accentHex)
        put("uiScalePreset", s.uiScalePreset)
        put("motionMode", s.motionMode)
        put("perfMode", s.perfMode)
        put("lowRamBuffer", s.lowRamBuffer)
        put("hapticFeedback", s.hapticFeedback)
        put("defaultQuality", s.defaultQuality)
        put("prefer60fps", s.prefer60fps)
        put("preferredCodec", s.preferredCodec)
        put("dataSaverMax480p", s.dataSaverMax480p)
        put("audioOnlyOnMobileData", s.audioOnlyOnMobileData)
        put("startBufferMs", s.startBufferMs)
        put("maxBufferSec", s.maxBufferSec)
        put("serverMode", s.serverMode)
        put("customServerUrl", s.customServerUrl)
        put("defaultSpeed", s.defaultSpeed.toDouble())
        put("autoResume", s.autoResume)
        put("autoNext", s.autoNext)
        put("backgroundPlay", s.backgroundPlay)
        put("aspectMode", s.aspectMode)
        put("orientationMode", s.orientationMode)
        put("eqEnabled", s.eqEnabled)
        put("eqPreset", s.eqPreset)
        put("eqPreampDb", s.eqPreampDb.toDouble())
        put("eqAutoHeadroom", s.eqAutoHeadroom)
        put("eqBandsDb", JSONArray(s.eqBandsDb))
        put("eqCustomPreampDb", s.eqCustomPreampDb.toDouble())
        put("eqCustomBandsDb", JSONArray(s.eqCustomBandsDb))
        put("subtitlesEnabled", s.subtitlesEnabled)
        put("captionDelayMs", s.captionDelayMs)
        put("captionSizeSp", s.captionSizeSp)
        put("captionBgAlpha", s.captionBgAlpha.toDouble())
        put("captionsLanguage", s.captionsLanguage)
        put("edgeGestures", s.edgeGestures)
        put("brightnessSwipe", s.brightnessSwipe)
        put("volumeSwipe", s.volumeSwipe)
        put("swipeSeek", s.swipeSeek)
        put("doubleTapSkipSec", s.doubleTapSkipSec)
        put("safeGestureMarginDp", s.safeGestureMarginDp)
        put("gestureStripWidthDp", s.gestureStripWidthDp)
        put("showGestureOverlay", s.showGestureOverlay)
        put("hudShowProgress", s.hudShowProgress)
        put("hudShowTime", s.hudShowTime)
        put("hudShowQuality", s.hudShowQuality)
        put("hudShowCc", s.hudShowCc)
        put("hudAlphaPct", s.hudAlphaPct)
        put("hudHideDelayMs", s.hudHideDelayMs)
        put("preResolveCount", s.preResolveCount)
        put("preResolveWifiOnly", s.preResolveWifiOnly)
        put("warmPlayerEnabled", s.warmPlayerEnabled)
        put("cacheLimitMb", s.cacheLimitMb)
        put("downloadSaveTarget", s.downloadSaveTarget)
        put("customDownloadTreeUri", s.customDownloadTreeUri)
        put("customDownloadLabel", s.customDownloadLabel)
        put("downloadFormat", s.downloadFormat)
        put("downloadAudioBitrateKbps", s.downloadAudioBitrateKbps)
        put("simultaneousDownloads", s.simultaneousDownloads)
        put("downloadWifiOnly", s.downloadWifiOnly)
        put("embedCoverArt", s.embedCoverArt)
        put("resumeInterruptedDownloads", s.resumeInterruptedDownloads)
        put("downloadSpeedUnit", s.downloadSpeedUnit)
        put("enableYouTube", s.enableYouTube)
        put("enableX", s.enableX)
        put("enableTikTok", s.enableTikTok)
        put("enablePinterest", s.enablePinterest)
        put("enableReddit", s.enableReddit)
        put("enableInstagram", s.enableInstagram)
        put("webViewSnifferEnabled", s.webViewSnifferEnabled)
        put("lastExtractorSyncMs", s.lastExtractorSyncMs)
        put("useDeviceRegion", s.useDeviceRegion)
        put("youtubeRegion", s.youtubeRegion)
        put("contentLanguage", s.contentLanguage)
        put("incognitoMode", s.incognitoMode)
        put("pauseWatchHistory", s.pauseWatchHistory)
        put("allowOptionalSiteCookies", s.allowOptionalSiteCookies)
        put("dnsMode", YPlayDnsCatalog.normalizeId(s.dnsMode))
        put("customDnsHost", YPlayDnsCatalog.sanitizeCustomInput(s.customDnsHost))
        put("notifPlaybackControls", s.notifPlaybackControls)
        put("notifDownloads", s.notifDownloads)
        put("notifUpdates", s.notifUpdates)
        put("notifLockScreen", s.notifLockScreen)
        put("notifWatchPartyLive", s.notifWatchPartyLive)
        put("xitrueCollectionEnabled", s.xitrueCollectionEnabled)
        put("xitrueDisplayName", s.xitrueDisplayName)
        put("profileHandle", s.profileHandle)
        put("profileAvatarPath", s.profileAvatarPath)
        put("selectedXtSkin", s.selectedXtSkin)
        put("selectedHudSkin", s.selectedHudSkin)
        put("audioCrossfadeSec", s.audioCrossfadeSec)
        put("audioBeatHaptics", s.audioBeatHaptics)
        put("audioLiveFft", s.audioLiveFft)
        put("showHudTimings", s.showHudTimings)
    }

    private fun migrateXtSkinId(raw: String): String {
        val clean = raw.trim().lowercase()
        return when (clean) {
            "", "rank_auto", "obsidian_holo" -> "rank_auto"
            "carmine_foil", "silver" -> "silver"
            "noir_line", "platinum" -> "platinum"
            "crimson_mesh", "gold" -> "gold"
            "emerald" -> "emerald"
            "royal_sigil", "diamond" -> "diamond"
            "ruby_core", "ruby" -> "ruby"
            "purple_ruby", "crimson" -> "crimson"
            "wood" -> "wood"
            else -> "rank_auto"
        }
    }

    fun isBetaOptIn(): Boolean = AppUpdateManager.get(appContext).isBetaOptIn()

    fun setBetaOptIn(enabled: Boolean) {
        AppUpdateManager.get(appContext).setBetaOptIn(enabled)
    }

    fun isOnboardingDone(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

    fun markOnboardingDone() {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
    }

    companion object {
        private const val PREFS_NAME = "yplay_prefs"
        private const val KEY_SETTINGS_JSON = "yplay_amoled_v3"
        private const val KEY_DL_TREE_URI = "dl_tree_uri"
        private const val KEY_DL_TREE_LABEL = "dl_tree_label"
        private const val KEY_ONBOARDING_DONE = "onboarding_done_v175"

        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: SettingsStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
