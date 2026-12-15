package com.yplay.player.xitrue

/**
 * Pure verdict evaluator for imported / scanned XiTrue cards.
 * Checks payload version compatibility, clock tampering guard, burn vault membership,
 * and silent expiration timestamps. Unit-tested on JVM without Android UI.
 */
sealed interface XiTrueOpenVerdict {
    data class Valid(val payload: XiTrueCardPayload) : XiTrueOpenVerdict
    data class Refused(val message: String) : XiTrueOpenVerdict
}

object XiTrueCardEvaluator {

    fun evaluate(
        rawTokenOrHtml: String,
        codec: PayloadCodec = PlainPlaceholderCodec,
        nowEpochMs: Long,
        clockGuardValid: Boolean,
        isBurned: (String) -> Boolean
    ): XiTrueOpenVerdict {
        val extracted = XiTrueCardHtmlGenerator.extractTokenOrDeepLink(rawTokenOrHtml) ?: rawTokenOrHtml
        return when (val decoded = codec.decode(extracted)) {
            is PayloadDecodeResult.UnsupportedNewerVersion -> {
                XiTrueOpenVerdict.Refused("Update Y Play to view this card (v${decoded.foundVersion})")
            }
            is PayloadDecodeResult.Malformed -> {
                XiTrueOpenVerdict.Refused("This card is invalid or damaged")
            }
            is PayloadDecodeResult.Ok -> {
                val p = decoded.payload
                if (!clockGuardValid) {
                    return XiTrueOpenVerdict.Refused("This card has expired")
                }
                if (isBurned(p.cardId)) {
                    return XiTrueOpenVerdict.Refused("This card has expired")
                }
                if (p.expiresAtEpochMs > 0L && nowEpochMs > p.expiresAtEpochMs) {
                    return XiTrueOpenVerdict.Refused("This card has expired")
                }
                if (p.issuedAtEpochMs > nowEpochMs + 10L * 60L * 1000L) {
                    return XiTrueOpenVerdict.Refused("This card has expired")
                }
                XiTrueOpenVerdict.Valid(p)
            }
        }
    }
}
