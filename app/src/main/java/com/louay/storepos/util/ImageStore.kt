package com.louay.storepos.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Product images live as plain files under filesDir/products/ — Room stores only the path.
 * The camera is the system camera app (TakePicture contract), so no CameraX dependency is needed.
 *
 * v1.1 smoothness: every image is downscaled AT SAVE TIME to a max dimension of 1024px and
 * re-encoded as JPEG q85, so files stay small, decoding is cheap, and backups stay light.
 * Display decoding goes through a small in-memory LruCache so lists never re-decode while scrolling.
 */
class ImageStore(private val context: Context) {

    private val productsDir: File
        get() = File(context.filesDir, "products").apply { mkdirs() }

    private val cameraDir: File
        get() = File(context.filesDir, "camera").apply { mkdirs() }

    /** Creates an empty file (plus its FileProvider Uri) for the system camera to write into. */
    fun newCameraTarget(): Pair<File, Uri> {
        val file = File(cameraDir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, authority(), file)
        return file to uri
    }

    /** Downscales a finished camera capture into products/ and returns its absolute path. */
    fun adoptCameraCapture(captureFile: File): String? {
        if (!captureFile.exists() || captureFile.length() == 0L) return null
        val dest = File(productsDir, "img_${System.currentTimeMillis()}.jpg")
        val ok = downscaleInto(captureFile, dest)
        captureFile.delete()
        return if (ok) dest.absolutePath else null
    }

    /** Imports a gallery image into products/, downscaled, and returns its absolute path. */
    fun importFromGallery(uri: Uri): String? {
        val dest = File(productsDir, "img_${System.currentTimeMillis()}.jpg")
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null
        val ok = writeScaled(bitmap, dest)
        if (!bitmap.isRecycled) bitmap.recycle()
        return if (ok) dest.absolutePath else null
    }

    fun deleteImage(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
        evictFromCache(path)
    }

    private fun authority(): String = "${context.packageName}.fileprovider"

    /** Decodes [source] (sampled first), scales to MAX_DIMENSION and writes JPEG q85 to [dest]. */
    private fun downscaleInto(source: File, dest: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // Not a decodable image — keep the original bytes rather than losing the photo.
            return runCatching {
                source.copyTo(dest, overwrite = true)
                dest.length() > 0
            }.getOrDefault(false)
        }
        var sample = 1
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        while (largest / sample > MAX_DIMENSION * 2) sample *= 2
        val bitmap = BitmapFactory.decodeFile(
            source.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return false
        val ok = writeScaled(bitmap, dest)
        if (!bitmap.isRecycled) bitmap.recycle()
        return ok
    }

    private fun writeScaled(bitmap: Bitmap, dest: File): Boolean {
        val largest = maxOf(bitmap.width, bitmap.height)
        val scaled = if (largest > MAX_DIMENSION) {
            val ratio = MAX_DIMENSION.toFloat() / largest
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val ok = runCatching {
            FileOutputStream(dest).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            dest.length() > 0
        }.getOrDefault(false)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        return ok
    }

    companion object {
        private const val MAX_DIMENSION = 1024
        private const val JPEG_QUALITY = 85

        /**
         * ~32MB bitmap cache keyed by path + requested size + file mtime,
         * so lists never re-decode the same image while scrolling.
         */
        private val bitmapCache = object : LruCache<String, Bitmap>(32 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
        }

        private fun cacheKey(path: String, maxSizePx: Int): String =
            "$path|$maxSizePx|${File(path).lastModified()}"

        private fun evictFromCache(path: String) {
            val prefix = "$path|"
            bitmapCache.snapshot().keys.filter { it.startsWith(prefix) }
                .forEach { bitmapCache.remove(it) }
        }

        /** Cache-only lookup (no decoding) — lets composables render instantly on rebind. */
        fun cachedBitmap(path: String, maxSizePx: Int = 512): Bitmap? {
            if (!File(path).exists()) return null
            return bitmapCache.get(cacheKey(path, maxSizePx))
        }

        /** Memory-safe decode with down-sampling, served from the LruCache when possible. */
        fun decodeSampled(path: String, maxSizePx: Int = 512): Bitmap? {
            val file = File(path)
            if (!file.exists()) return null
            val key = cacheKey(path, maxSizePx)
            bitmapCache.get(key)?.let { return it }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            val largest = maxOf(bounds.outWidth, bounds.outHeight)
            while (largest / sample > maxSizePx * 2) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = BitmapFactory.decodeFile(path, opts) ?: return null
            bitmapCache.put(key, bitmap)
            return bitmap
        }
    }
}
