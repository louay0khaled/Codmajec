package com.louay.storepos.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Product images live as plain files under filesDir/products/ — Room stores only the path.
 * The camera is the system camera app (TakePicture contract), so no CameraX dependency is needed.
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

    /** Moves a finished camera capture into products/ and returns its absolute path. */
    fun adoptCameraCapture(captureFile: File): String? {
        if (!captureFile.exists() || captureFile.length() == 0L) return null
        val dest = File(productsDir, "img_${System.currentTimeMillis()}.jpg")
        captureFile.copyTo(dest, overwrite = true)
        captureFile.delete()
        return dest.absolutePath
    }

    /** Copies an image picked from the gallery into products/ and returns its absolute path. */
    fun importFromGallery(uri: Uri): String? {
        val dest = File(productsDir, "img_${System.currentTimeMillis()}.jpg")
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { stream -> FileOutputStream(dest).use { out -> stream.copyTo(out) } }
        return if (dest.length() > 0) dest.absolutePath else null
    }

    fun deleteImage(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    private fun authority(): String = "${context.packageName}.fileprovider"

    companion object {
        /** Memory-safe decode with down-sampling, for Compose display and thumbnails. */
        fun decodeSampled(path: String, maxSizePx: Int = 512): Bitmap? {
            val file = File(path)
            if (!file.exists()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            val largest = maxOf(bounds.outWidth, bounds.outHeight)
            while (largest / sample > maxSizePx * 2) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeFile(path, opts)
        }
    }
}
