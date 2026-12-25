package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

data class PreparedMedia(
    val bytes: ByteArray,
    val localPath: String,
    val mimeType: String,
    val fileName: String,
    val sizeBytes: Long,
)

class MediaHelper(private val context: Context) {
    companion object {
        const val MAX_TRANSFER_BYTES = 1_500_000L // 1.5 MB chunked limit over free WSS relay
        private const val MAX_IMAGE_DIM = 1080
    }

    private val mediaDir: File by lazy {
        File(context.filesDir, "media").apply { mkdirs() }
    }

    suspend fun prepareImage(uri: Uri, messageId: String): Result<PreparedMedia> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val raw = input.readBytes()
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, boundsOpts)
                val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                var sampleSize = 1
                while (maxSide / sampleSize > MAX_IMAGE_DIM * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts)
                    ?: error("Unable to decode image")
                val scaled = scaleBitmapIfNeeded(decoded, MAX_IMAGE_DIM)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
                if (scaled !== decoded) scaled.recycle()
                decoded.recycle()
                out.toByteArray()
            } ?: error("Cannot read image URI")

            val fileName = "spam_${messageId.take(8)}.jpg"
            val localFile = saveBytesToFile(bytes, messageId, "jpg")
            PreparedMedia(
                bytes = bytes,
                localPath = localFile.absolutePath,
                mimeType = "image/jpeg",
                fileName = fileName,
                sizeBytes = bytes.size.toLong(),
            )
        }
    }

    suspend fun prepareFileOrVideo(
        uri: Uri,
        messageId: String,
        fallbackMime: String,
    ): Result<PreparedMedia> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri) ?: fallbackMime
            val originalName = queryDisplayName(uri)
                ?: ("spam_${messageId.take(8)}." + (MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"))
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Cannot read file URI")
            if (bytes.size > MAX_TRANSFER_BYTES) {
                error("File exceeds 1.5 MB relay limit (${bytes.size / 1024} KB)")
            }
            val ext = originalName.substringAfterLast('.', MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin")
            val localFile = saveBytesToFile(bytes, messageId, ext)
            PreparedMedia(
                bytes = bytes,
                localPath = localFile.absolutePath,
                mimeType = mime,
                fileName = originalName,
                sizeBytes = bytes.size.toLong(),
            )
        }
    }

    suspend fun saveIncomingBytes(
        bytes: ByteArray,
        messageId: String,
        mimeType: String?,
        fileName: String?,
    ): String = withContext(Dispatchers.IO) {
        val ext = fileName?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: "bin"
        val target = saveBytesToFile(bytes, messageId, ext)
        target.absolutePath
    }

    fun saveBytesToFile(bytes: ByteArray, messageId: String, ext: String): File {
        val safeExt = ext.filter { it.isLetterOrDigit() }.ifBlank { "bin" }
        val file = File(mediaDir, "$messageId.$safeExt")
        file.writeBytes(bytes)
        return file
    }

    fun newVoiceOutputFile(messageId: String): File {
        return File(mediaDir, "$messageId.m4a")
    }

    fun deleteLocalMedia(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    fun openMediaWithSystem(localPath: String, mimeType: String?) {
        val file = File(localPath)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    suspend fun saveToDeviceDownloads(localPath: String, fileName: String, mimeType: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = File(localPath)
                require(source.exists()) { "Media file missing" }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val collection = when {
                        mimeType.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        mimeType.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val destUri = resolver.insert(collection, values) ?: error("MediaStore insert failed")
                    resolver.openOutputStream(destUri)?.use { out ->
                        source.inputStream().use { it.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(destUri, values, null, null)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    dir.mkdirs()
                    source.copyTo(File(dir, fileName), overwrite = true)
                }
                Unit
            }
        }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }
}
