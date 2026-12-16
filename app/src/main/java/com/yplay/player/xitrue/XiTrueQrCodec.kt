package com.yplay.player.xitrue

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Pure offline QR encoder/decoder backed by ZXing core (inline SVG for standalone HTML cards,
 * crisp Bitmap for share sheets, and Bitmap/YUV decoding for camera or screenshot imports).
 */
object XiTrueQrCodec {

    fun encodeMatrix(
        text: String,
        sizePx: Int = 240,
        errorCorrection: ErrorCorrectionLevel = ErrorCorrectionLevel.M,
        marginModules: Int = 2
    ): BitMatrix? {
        if (text.isBlank()) return null
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to errorCorrection,
            EncodeHintType.MARGIN to marginModules.coerceIn(0, 8),
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        return runCatching {
            QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        }.getOrNull()
    }

    fun buildInlineSvg(text: String, moduleHex: String = "#F6F7FB", bgHex: String = "transparent"): String {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 0,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = runCatching {
            QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull() ?: return ""

        val w = matrix.width
        val h = matrix.height
        val pad = 2
        val sb = StringBuilder()
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (matrix.get(x, y)) {
                    sb.append('M').append(x + pad).append(',').append(y + pad)
                        .append("h1v1h-1z")
                }
            }
        }
        val bgRect = if (bgHex != "transparent") {
            """<rect width="${w + pad * 2}" height="${h + pad * 2}" rx="3" fill="$bgHex"/>"""
        } else {
            ""
        }
        return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w + pad * 2} ${h + pad * 2}" shape-rendering="crispEdges" role="img" aria-label="XiTrue QR">$bgRect<path d="$sb" fill="$moduleHex"/></svg>"""
    }

    fun buildQrBitmap(
        text: String,
        sizePx: Int = 520,
        fgColor: Int = Color.WHITE,
        bgColor: Int = Color.parseColor("#0A0A0C"),
        errorCorrection: ErrorCorrectionLevel = ErrorCorrectionLevel.M,
        marginModules: Int = 2
    ): Bitmap? {
        val matrix = encodeMatrix(text, sizePx, errorCorrection, marginModules) ?: return null
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) fgColor else bgColor
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** High-contrast dark #0F172A QR on white tile (ECLevel Q, 4-module quiet zone) for public PNG share cards. */
    fun buildPublicShareQrBitmap(
        url: String,
        sizePx: Int = 320
    ): Bitmap? = buildQrBitmap(
        text = url,
        sizePx = sizePx,
        fgColor = Color.parseColor("#0F172A"),
        bgColor = Color.WHITE,
        errorCorrection = ErrorCorrectionLevel.Q,
        marginModules = 4
    )

    fun decodeBitmap(bitmap: Bitmap): String? {
        val scaled = if (bitmap.width > 1200 || bitmap.height > 1200) {
            val scale = 1200f / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        return try {
            val w = scaled.width
            val h = scaled.height
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val bmp = BinaryBitmap(HybridBinarizer(source))
            val hints = mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true
            )
            runCatching { QRCodeReader().decode(bmp, hints).text }.getOrNull()
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    fun decodeYuvPlane(
        yBytes: ByteArray,
        width: Int,
        height: Int
    ): String? {
        if (width <= 0 || height <= 0 || yBytes.size < width * height) return null
        val cw = (width * 0.72f).toInt().coerceAtLeast(64)
        val ch = (height * 0.72f).toInt().coerceAtLeast(64)
        val left = ((width - cw) / 2).coerceAtLeast(0)
        val top = ((height - ch) / 2).coerceAtLeast(0)
        val source = PlanarYUVLuminanceSource(
            yBytes,
            width,
            height,
            left,
            top,
            cw,
            ch,
            false
        )
        val bmp = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))
        return runCatching { QRCodeReader().decode(bmp, hints).text }.getOrNull()
    }
}
