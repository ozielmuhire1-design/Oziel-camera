package com.oziel.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log

object PhotoBitmapDecoder {

    private const val TAG = "OzielPhotoDecoder"
    private const val MAX_PIXELS = 20_000_000L
    private const val MAX_BITMAP_BYTES = 64L * 1024L * 1024L
    private const val MEMORY_RESERVE = 24L * 1024L * 1024L
    private const val EXTRA_OVERHEAD = 8L * 1024L * 1024L

    fun decode(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver

        return try {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return null

            val width = bounds.outWidth
            val height = bounds.outHeight

            if (width <= 0 || height <= 0) {
                Log.w(TAG, "Invalid image dimensions")
                return null
            }

            val pixels = width.toLong() * height.toLong()

            if (pixels > MAX_PIXELS) {
                Log.w(TAG, "Image exceeds safe pixel limit: $pixels")
                return null
            }

            val requiredBytes = pixels * 4L + EXTRA_OVERHEAD

            val runtime = Runtime.getRuntime()
            val usedHeap = runtime.totalMemory() - runtime.freeMemory()
            val availableHeap = runtime.maxMemory() - usedHeap
            val safeBudget = minOf(
                MAX_BITMAP_BYTES,
                availableHeap - MEMORY_RESERVE
            )

            if (safeBudget <= 0L || requiredBytes > safeBudget) {
                Log.w(
                    TAG,
                    "Not enough safe memory. Required=$requiredBytes, budget=$safeBudget"
                )
                return null
            }

            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = false
                inSampleSize = 1
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }

            val bitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return null

            if (bitmap.isRecycled ||
                !bitmap.isMutable ||
                bitmap.config != Bitmap.Config.ARGB_8888
            ) {
                if (!bitmap.isRecycled) bitmap.recycle()
                return null
            }

            bitmap
        } catch (error: OutOfMemoryError) {
            Log.e(TAG, "Memory exhausted while decoding photo", error)
            null
        } catch (error: Exception) {
            Log.e(TAG, "Could not decode photo", error)
            null
        }
    }
}
