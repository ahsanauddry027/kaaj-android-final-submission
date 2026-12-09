package app.kaaj.android.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** A document ready to upload: a PDF, or a photo already turned upright and made small enough. */
class PickedFile(val name: String, val mimeType: String, val bytes: ByteArray)

/**
 * Reads the licence or NID the user picked (camera, gallery or PDF) and checks it the way the backend
 * will: PDF, JPG or PNG, at most [MAX_MB] MB. Photos are turned upright (phones save them sideways with
 * an EXIF note) and re-encoded as JPEG until they fit, so a 6 MB camera photo still uploads.
 */
object DocumentFiles {

    const val MAX_MB = 3
    private const val MAX_BYTES = MAX_MB * 1024 * 1024
    /** The long side of a photo after shrinking: still sharp enough to read a licence. */
    private const val MAX_SIDE = 2400

    sealed interface Result {
        data class Ok(val file: PickedFile) : Result
        data object WrongType : Result
        data object TooLarge : Result
        data object Unreadable : Result
    }

    suspend fun read(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val name = displayName(context, uri) ?: "document"
            val mimeType = resolver.getType(uri) ?: guessType(name)
            when {
                mimeType == "application/pdf" -> {
                    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext Result.Unreadable
                    if (bytes.size > MAX_BYTES) Result.TooLarge else Result.Ok(PickedFile(name, mimeType, bytes))
                }
                mimeType.startsWith("image/") -> photo(context, uri, name)
                else -> Result.WrongType
            }
        } catch (e: Exception) {
            Result.Unreadable
        }
    }

    suspend fun readProfilePhoto(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        try {
            photo(context, uri, "profile.jpg", maxSide = 768, maxBytes = 2 * 1024 * 1024)
        } catch (_: java.io.IOException) {
            Result.Unreadable
        } catch (_: SecurityException) {
            Result.Unreadable
        } catch (_: IllegalArgumentException) {
            Result.Unreadable
        }
    }

    private fun photo(context: Context, uri: Uri, name: String, maxSide: Int = MAX_SIDE, maxBytes: Int = MAX_BYTES): Result {
        val resolver = context.contentResolver
        // First read only the size, then decode at a reduced scale so a 50-megapixel photo doesn't run out of memory.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return Result.WrongType

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return Result.Unreadable

        val rotation = resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        var bitmap = scaleDown(rotate(decoded, rotation), maxSide)
        // Re-encoding also drops the photo's hidden data, such as where it was taken.
        var quality = 90
        while (true) {
            val bytes = ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.toByteArray()
            }
            if (bytes.size <= maxBytes) {
                return Result.Ok(PickedFile(name.substringBeforeLast('.') + ".jpg", "image/jpeg", bytes))
            }
            if (quality > 50) {
                quality -= 15
            } else if (maxOf(bitmap.width, bitmap.height) > 800) {
                bitmap = scaleDown(bitmap, maxOf(bitmap.width, bitmap.height) * 3 / 4)
            } else {
                return Result.TooLarge
            }
        }
    }

    private fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val scale = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1), true)
    }

    private fun displayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment

    private fun guessType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        else -> "application/octet-stream"
    }

    /** An empty file in the app's cache for the camera to write into, shared through the FileProvider. */
    fun newCameraFile(context: Context): Uri {
        val folder = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(folder, "photo-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, authority(context), file)
    }

    /** Saves [bytes] in the cache and returns a link another app may open ("Open in another app"). */
    fun shareableCopy(context: Context, name: String, bytes: ByteArray): Uri {
        val folder = File(context.cacheDir, "documents").apply { mkdirs() }
        val file = File(folder, name.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { writeBytes(bytes) }
        return FileProvider.getUriForFile(context, authority(context), file)
    }

    /** Matches the provider in AndroidManifest.xml: "${applicationId}.files". */
    private fun authority(context: Context) = context.packageName + ".files"
}
