package com.yplay.player.server

import java.net.URI

object HlsManifestRewriter {

    private val URI_ATTR_REGEX = Regex("""URI="([^"]+)"""")

    fun looksLikeManifest(contentType: String?, requestUrl: String, bodyPrefix: String): Boolean {
        val ct = contentType.orEmpty().lowercase()
        if (ct.contains("mpegurl") || ct.contains("x-mpegurl")) {
            return true
        }
        val cleanUrl = requestUrl.substringBefore('?').lowercase()
        if (cleanUrl.endsWith(".m3u8") || cleanUrl.endsWith(".m3u")) {
            return true
        }
        return bodyPrefix.trimStart().startsWith("#EXTM3U")
    }

    fun rewrite(
        manifestText: String,
        baseUrl: String,
        registerChildUrl: (resolvedUrl: String) -> String
    ): String {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull()
        val lines = manifestText.split(Regex("""\r?\n"""))
        val out = ArrayList<String>(lines.size)

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                out.add(rawLine)
                continue
            }
            if (trimmed.startsWith("#")) {
                val rewrittenTag = URI_ATTR_REGEX.replace(rawLine) { match ->
                    val rawRef = match.groupValues[1]
                    val resolved = resolveUrl(baseUri, baseUrl, rawRef)
                    val proxied = registerChildUrl(resolved)
                    """URI="$proxied""""
                }
                out.add(rewrittenTag)
            } else {
                val resolved = resolveUrl(baseUri, baseUrl, trimmed)
                out.add(registerChildUrl(resolved))
            }
        }

        return out.joinToString("\n")
    }

    fun resolveUrl(baseUri: URI?, fallbackBase: String, ref: String): String {
        val cleanRef = ref.trim()
        if (cleanRef.startsWith("http://", ignoreCase = true) ||
            cleanRef.startsWith("https://", ignoreCase = true)
        ) {
            return cleanRef
        }
        if (baseUri != null) {
            runCatching {
                return baseUri.resolve(cleanRef).toString()
            }
        }
        return fallbackBase.substringBeforeLast('/') + "/" + cleanRef.trimStart('/')
    }
}
