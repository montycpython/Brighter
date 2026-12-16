package com.supernatural.bwriter.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import com.supernatural.bwriter.model.SectionEntity
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

/**
 * Submission copies carry their illustrations inside the book.
 * Drafting keeps the device pointer; only the copy that leaves
 * the device is embedded, in color, under the same ceilings the
 * web editor uses, so every reader sees the whole book.
 */
object IllustrationEmbedder {
    private const val MAX_CHARS = 82000
    private const val BOOK_CAP_CHARS = 700000
    private const val MAX_SIDE = 1400

    fun embedSections(context: Context, sections: List<SectionEntity>): List<SectionEntity> {
        var total = 0
        val embedded = sections.map { section ->
            val header = embedOne(context, section.headerIllustrationUri, section.title)
            val tail = embedOne(context, section.tailIllustrationUri, section.title)
            total += header.length + tail.length
            section.copy(headerIllustrationUri = header, tailIllustrationUri = tail)
        }
        if (total > BOOK_CAP_CHARS) {
            throw IllegalStateException(
                "Illustrations together are too large to submit. Remove one or choose a smaller image."
            )
        }
        return embedded
    }

    private fun embedOne(context: Context, uriString: String, chapterTitle: String): String {
        if (uriString.isBlank()) return uriString
        if (uriString.startsWith("drawable:")) return uriString
        if (IllustrationUris.isEmbedded(uriString)) return uriString
        val bitmap = readBitmap(context, uriString)
            ?: throw IllegalStateException(
                "The illustration in \"$chapterTitle\" could not be read on this device, so the book was not submitted. Choose the image again in that chapter."
            )
        try {
            val scaled = scaleDown(bitmap)
            try {
                for (quality in intArrayOf(82, 72, 62, 52, 42, 34)) {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    val dataUri = "data:image/jpeg;base64,$encoded"
                    if (dataUri.length <= MAX_CHARS) return dataUri
                }
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        } finally {
            bitmap.recycle()
        }
        throw IllegalStateException(
            "The illustration in \"$chapterTitle\" is too detailed to embed. Choose a simpler image in that chapter."
        )
    }

    private fun readBitmap(context: Context, uriString: String): Bitmap? {
        return try {
            val bytes: ByteArray? = when {
                uriString.startsWith("content://") || uriString.startsWith("file://") ->
                    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { it.readBytes() }
                else -> File(uriString).takeIf { it.exists() }?.readBytes()
            }
            if (bytes == null || bytes.isEmpty()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            rotateByExif(bytes, decoded)
        } catch (e: Exception) {
            null
        }
    }

    private fun rotateByExif(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        val orientation = try {
            ExifInterface(bytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= MAX_SIDE) return bitmap
        val ratio = MAX_SIDE.toFloat() / longest.toFloat()
        val width = max(1, (bitmap.width * ratio).toInt())
        val height = max(1, (bitmap.height * ratio).toInt())
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
}
