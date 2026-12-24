package com.yplay.player.twins

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Pure Android avatar decoder + circular-crop flattener + WebP compressor.
 * - Caps decoded dimensions at 2048px to avoid OOM on high-MP photos.
 * - Applies EXIF auto-orientation so camera photos always open upright.
 * - Flattens onto a 256x256 ARGB_8888 bitmap and encodes WebP (75-80%, ~15-30 KB, EXIF stripped).
 */
object AvatarCropEngine {
    const val OUTPUT_SIZE_PX = 256
    private const val MAX_DECODE_DIM = 2048
    private const val TARGET_MAX_BYTES = 32 * 1024

    fun computeMinCoverScale(srcWidth: Int, srcHeight: Int, cropSizePx: Float, rotationDeg: Float): Float {
        if (srcWidth <= 0 || srcHeight <= 0 || cropSizePx <= 0f) return 1f
        val baseFit = max(cropSizePx / srcWidth.toFloat(), cropSizePx / srcHeight.toFloat())
        val rad = Math.toRadians(abs(rotationDeg % 90f).toDouble())
        val rotFactor = (cos(rad) + sin(rad)).toFloat().coerceAtLeast(1f)
        return baseFit * rotFactor
    }

    fun decodeWithExifOrientation(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > MAX_DECODE_DIM || bounds.outHeight / sample > MAX_DECODE_DIM) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val exifMatrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> preScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    preScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(270f)
                    preScale(-1f, 1f)
                }
                else -> Unit
            }
        }
        if (exifMatrix.isIdentity) return raw
        val rotated = runCatching {
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, exifMatrix, true)
        }.getOrNull() ?: return raw
        if (rotated !== raw) raw.recycle()
        return rotated
    }

    /**
     * Renders the visible circular crop frame into a flattened 256x256 WebP byte array.
     * Coordinates `(panXPx, panYPx)` are measured relative to the viewport circle of diameter [cropDiameterPx].
     */
    fun flattenToWebpBytes(
        source: Bitmap,
        cropDiameterPx: Float,
        panXPx: Float,
        panYPx: Float,
        zoom: Float,
        rotationDeg: Float
    ): ByteArray {
        val out = Bitmap.createBitmap(OUTPUT_SIZE_PX, OUTPUT_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val ratio = OUTPUT_SIZE_PX.toFloat() / cropDiameterPx.coerceAtLeast(1f)
        val coverScale = computeMinCoverScale(source.width, source.height, cropDiameterPx, rotationDeg)
        val totalScale = coverScale * zoom.coerceIn(1f, 4.5f) * ratio

        val matrix = Matrix().apply {
            postTranslate(-source.width / 2f, -source.height / 2f)
            postRotate(rotationDeg)
            postScale(totalScale, totalScale)
            postTranslate(OUTPUT_SIZE_PX / 2f + panXPx * ratio, OUTPUT_SIZE_PX / 2f + panYPx * ratio)
        }
        canvas.drawBitmap(source, matrix, paint)

        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        var quality = 80
        var bytes: ByteArray
        do {
            val stream = ByteArrayOutputStream()
            out.compress(format, quality, stream)
            bytes = stream.toByteArray()
            quality -= 6
        } while (bytes.size > TARGET_MAX_BYTES && quality >= 60)

        out.recycle()
        return bytes
    }

    /** Convenience helper for unit/fallback center-square crop. */
    fun centerSquareRect(width: Int, height: Int): Rect {
        val side = minOf(width, height)
        val left = (width - side) / 2
        val top = (height - side) / 2
        return Rect(left, top, left + side, top + side)
    }
}
