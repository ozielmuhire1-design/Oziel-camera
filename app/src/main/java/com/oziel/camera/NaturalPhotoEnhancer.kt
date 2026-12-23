package com.oziel.camera

import android.graphics.Bitmap
import android.util.Log

/**
 * Conservative natural photo enhancement.
 *
 * Processes the bitmap in place to limit memory use.
 * The original camera JPEG remains untouched.
 */
object NaturalPhotoEnhancer {

    private const val TAG = "OzielNaturalEnhancer"
    private const val MAX_CHUNK_PIXELS = 262144

    fun enhance(bitmap: Bitmap): Boolean {
        if (
            bitmap.isRecycled ||
            !bitmap.isMutable ||
            bitmap.config != Bitmap.Config.ARGB_8888
        ) {
            Log.w(TAG, "Bitmap is not suitable for enhancement")
            return false
        }

        val width = bitmap.width
        val height = bitmap.height

        if (width <= 0 || height <= 0) return false

        val chunkRows = minOf(
            32,
            maxOf(1, MAX_CHUNK_PIXELS / width)
        )

        val chunkSize = width.toLong() * chunkRows.toLong()

        if (chunkSize <= 0L || chunkSize > Int.MAX_VALUE) {
            Log.w(TAG, "Unsafe processing dimensions")
            return false
        }

        val pixels = try {
            IntArray(chunkSize.toInt())
        } catch (error: OutOfMemoryError) {
            Log.e(TAG, "Not enough memory for pixel buffer", error)
            return false
        }

        return try {
            var top = 0

            while (top < height) {
                val rows = minOf(chunkRows, height - top)
                val count = width * rows

                bitmap.getPixels(
                    pixels,
                    0,
                    width,
                    0,
                    top,
                    width,
                    rows
                )

                for (i in 0 until count) {
                    pixels[i] = NaturalPhotoToneCurve.enhancePixel(
                        pixels[i]
                    )
                }

                bitmap.setPixels(
                    pixels,
                    0,
                    width,
                    0,
                    top,
                    width,
                    rows
                )

                top += rows
            }

            true

        } catch (error: OutOfMemoryError) {
            Log.e(TAG, "Memory exhausted during enhancement", error)
            false

        } catch (error: Exception) {
            Log.e(TAG, "Enhancement failed", error)
            false
        }
    }
}
