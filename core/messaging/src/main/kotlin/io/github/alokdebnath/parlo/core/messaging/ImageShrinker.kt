package io.github.alokdebnath.parlo.core.messaging

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Makes a photo small enough for an MMS: no larger than the carrier's width and height, turned the
 * way the camera meant, then JPEG at the best quality that fits [maxBytes]. Follows QUIK's approach
 * of fitting the carrier's own limits rather than a fixed size.
 */
// The platform ExifInterface lint warns about had its bugs fixed before API 29, Parlo's minimum.
@SuppressLint("ExifInterface")
internal object ImageShrinker {
    private const val START_QUALITY = 90
    private const val MIN_QUALITY = 40
    private const val QUALITY_STEP = 10
    private const val SCALE_STEP = 0.75f

    fun shrink(resolver: ContentResolver, uri: Uri, maxWidth: Int, maxHeight: Int, maxBytes: Int): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // Decode no bigger than needed: the largest power of two that still covers the limits.
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth || bounds.outHeight / (sample * 2) >= maxHeight) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        var bitmap = upright(resolver, uri, decoded)
        val fit = minOf(maxWidth.toFloat() / bitmap.width, maxHeight.toFloat() / bitmap.height, 1f)
        if (fit < 1f) bitmap = scaled(bitmap, fit)
        while (true) {
            var quality = START_QUALITY
            while (quality >= MIN_QUALITY) {
                val bytes = ByteArrayOutputStream().also {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)
                }.toByteArray()
                if (bytes.size <= maxBytes) return bytes
                quality -= QUALITY_STEP
            }
            if (max(bitmap.width, bitmap.height) < MIN_SIDE) return null
            bitmap = scaled(bitmap, SCALE_STEP)
        }
    }

    private const val MIN_SIDE = 160

    private fun scaled(bitmap: Bitmap, factor: Float): Bitmap = Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * factor).toInt().coerceAtLeast(1),
        (bitmap.height * factor).toInt().coerceAtLeast(1),
        true,
    )

    private fun upright(resolver: ContentResolver, uri: Uri, bitmap: Bitmap): Bitmap {
        val degrees = runCatching {
            val orientation = resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
