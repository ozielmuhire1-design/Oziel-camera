package com.oziel.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log

object PhotoBitmapDecoder {

    private const val TAG = "OzielPhotoDecoder"

    // Keep the working bitmap small enough for low-memory devices.
    private const val MAX_BITMAP_BYTES = 12L * 1024L * 1024L
    private const val MEMORY_RESERVE = 12L * 1024L * 1024L
    private const val EXTRA_OVERHEAD = 4L * 1024L * 1024L
    private const val MAX_SOURCE_PIXELS = 100_000_000L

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

            val sourcePixels = width.toLong() * height.toLong()

            if (sourcePixels > MAX_SOURCE_PIXELS) {
                Log.w(TAG, "Source image exceeds safe dimensions")
                return null
            }

            val runtime = Runtime.getRuntime()
            val usedHeap = runtime.totalMemory() - runtime.freeMemory()
            val availableHeap = runtime.maxMemory() - usedHeap

            val safeBudget = minOf(
                MAX_BITMAP_BYTES,
                availableHeap - MEMORY_RESERVE - EXTRA_OVERHEAD
            )

            if (safeBudget < 4L * 1024L * 1024L) {
                Log.w(
                    TAG,
                    "Insufficient safe memory: available=${availableHeap / 1048576}MB"
                )
                return null
            }

            // Increase sampling until the decoded bitmap fits the budget.
            var sampleSize = 1

            while (true) {
                val sampledWidth =
                    (width.toLong() + sampleSize - 1) / sampleSize

                val sampledHeight =
                    (height.toLong() + sampleSize - 1) / sampleSize

                val estimatedBytes =
                    sampledWidth * sampledHeight * 4L

                if (estimatedBytes <= safeBudget) break

                if (sampleSize >= 64) {
                    Log.w(TAG, "Unable to find a safe image size")
                    return null
                }

                sampleSize *= 2
            }

            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = false
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }

            val bitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return null

            if (
                bitmap.isRecycled ||
                !bitmap.isMutable ||
                bitmap.config != Bitmap.Config.ARGB_8888
            ) {
                if (!bitmap.isRecycled) bitmap.recycle()
                return null
            }

            val actualBytes = bitmap.allocationByteCount.toLong()

            if (actualBytes > MAX_BITMAP_BYTES ||
                actualBytes > safeBudget
            ) {
                bitmap.recycle()
                Log.w(TAG, "Decoded bitmap exceeds safe memory budget")
                return null
            }

            Log.i(
                TAG,
                "Decoded ${bitmap.width}x${bitmap.height}, " +
                    "sample=$sampleSize, memory=${actualBytes / 1048576}MB"
            )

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
