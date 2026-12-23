package com.oziel.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves an enhanced JPEG as a separate image.
 *
 * Must be called from a background thread.
 * Never modifies or deletes the original photo.
 */
object EnhancedPhotoSaver {

    private val exifTags = arrayOf(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_WHITE_BALANCE
    )

    /**
     * Returns the new MediaStore URI, or null if saving fails.
     * The caller retains ownership of bitmap.
     */
    fun save(
        context: Context,
        originalUri: Uri,
        bitmap: Bitmap
    ): Uri? {
        if (bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0
        ) {
            return null
        }

        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        val timestamp = SimpleDateFormat(
            "yyyyMMdd_HHmmss_SSS",
            Locale.US
        ).format(Date())

        val tempFile = File(
            appContext.cacheDir,
            "oziel_enhanced_$timestamp.jpg"
        )

        var insertedUri: Uri? = null

        try {
            // Encode into a temporary file first.
            FileOutputStream(tempFile).use { output ->
                if (!bitmap.compress(
                        Bitmap.CompressFormat.JPEG,
                        95,
                        output
                    )
                ) {
                    return null
                }
                output.flush()
            }

            if (!tempFile.exists() || tempFile.length() == 0L) {
                return null
            }

            // Copy selected metadata from the untouched original.
            try {
                resolver.openInputStream(originalUri)?.use { input ->
                    val sourceExif = ExifInterface(input)
                    val outputExif = ExifInterface(tempFile.absolutePath)

                    for (tag in exifTags) {
                        val value = sourceExif.getAttribute(tag)
                        if (value != null) {
                            outputExif.setAttribute(tag, value)
                        }
                    }

                    outputExif.saveAttributes()
                }
            } catch (_: Exception) {
                // Do not lose the enhanced image if metadata copying fails.
                // The image will still be saved, but some EXIF data may be absent.
            }

            val values = ContentValues().apply {
                put(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    "Oziel_${timestamp}_ENHANCED.jpg"
                )
                put(
                    MediaStore.Images.Media.MIME_TYPE,
                    "image/jpeg"
                )

                if (Build.VERSION.SDK_INT >= 29) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "Pictures/Oziel Camera"
                    )
                    put(
                        MediaStore.Images.Media.IS_PENDING,
                        1
                    )
                }
            }

            insertedUri = resolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: return null

            resolver.openOutputStream(insertedUri!!, "w")?.use { output ->
                tempFile.inputStream().use { input ->
                    input.copyTo(output)
                }
                output.flush()
            } ?: throw IllegalStateException(
                "Unable to open enhanced photo destination."
            )

            if (Build.VERSION.SDK_INT >= 29) {
                val publishValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                val published = resolver.update(
                    insertedUri ?: throw IllegalStateException("Missing output URI."),
                    publishValues,
                    null,
                    null
                )

                if (published <= 0) {
                    throw IllegalStateException("Enhanced photo could not be published.")
                }
            }

            return insertedUri

        } catch (error: OutOfMemoryError) {
            insertedUri?.let {
                try {
                    resolver.delete(it, null, null)
                } catch (_: Exception) {
                }
            }
            return null

        } catch (_: Exception) {
            insertedUri?.let {
                try {
                    resolver.delete(it, null, null)
                } catch (_: Exception) {
                }
            }
            return null
        } finally {
            try {
                tempFile.delete()
            } catch (_: Exception) {
            }
        }
    }
}
