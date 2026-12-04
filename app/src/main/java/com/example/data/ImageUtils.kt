package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

object ImageUtils {
    private const val MAX_DIMENSION = 640
    private const val MAX_BYTES = 210_000
    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

    suspend fun encodeUriToBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val origWidth = boundsOptions.outWidth
            val origHeight = boundsOptions.outHeight
            if (origWidth <= 0 || origHeight <= 0) return@withContext null

            var sampleSize = 1
            while ((origWidth / sampleSize) > MAX_DIMENSION * 2 || (origHeight / sampleSize) > MAX_DIMENSION * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            val scaled = scaleDownIfNeeded(decoded, MAX_DIMENSION)
            if (scaled !== decoded) decoded.recycle()

            val output = ByteArrayOutputStream()
            var quality = 75
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
            while (output.size() > MAX_BYTES && quality > 35) {
                output.reset()
                quality -= 15
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
            }
            scaled.recycle()

            val base64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            DATA_URI_PREFIX + base64
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Image(imageData: String): ImageBitmap? {
        if (imageData.isBlank()) return null
        return try {
            val pureBase64 = if (imageData.startsWith("data:")) {
                imageData.substringAfter(",", "")
            } else {
                imageData
            }
            if (pureBase64.isBlank()) return null
            val bytes = Base64.decode(pureBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val newWidth = (width * ratio).toInt().coerceAtLeast(1)
        val newHeight = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }
}
