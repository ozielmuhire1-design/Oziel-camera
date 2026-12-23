package com.oziel.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * Zero-DCE CPU enhancement.
 *
 * The source JPEG is never modified. The supplied bitmap is only a
 * temporary working copy and must be discarded if enhancement fails.
 */
object AiZeroDceEnhancer {
    private const val TAG = "OzielZeroDCE"
    private const val MODEL_FILE = "models/zerodce_512.tflite"
    private const val MODEL_SIZE = 512
    private const val CHANNELS = 3
    private const val BLEND = 0.82f
    private const val MAX_CHUNK_PIXELS = 32768
    private const val MAX_GAIN = 1.85f
    private const val MIN_GAIN = 0.70f

    // Conservative guard for this device. Revisit only after real-device tests.
    private const val MAX_AI_PIXELS = 4_000_000L
    private const val MAX_AI_BITMAP_BYTES = 16L * 1024L * 1024L

    @Volatile
    private var cachedInterpreter: Interpreter? = null

    @Synchronized
    private fun getInterpreter(context: Context): Interpreter {
        cachedInterpreter?.let { return it }

        val modelBytes = context.applicationContext.assets
            .open(MODEL_FILE)
            .use { it.readBytes() }

        val modelBuffer = ByteBuffer
            .allocateDirect(modelBytes.size)
            .order(ByteOrder.nativeOrder())

        modelBuffer.put(modelBytes)
        modelBuffer.rewind()

        val options = Interpreter.Options().setNumThreads(2)
        val interpreter = Interpreter(modelBuffer, options)

        val expectedShape = intArrayOf(
            1, MODEL_SIZE, MODEL_SIZE, CHANNELS
        )

        try {
            val inputTensor = interpreter.getInputTensor(0)
            val outputTensor = interpreter.getOutputTensor(0)

            require(
                inputTensor.shape().contentEquals(expectedShape)
            ) { "Unexpected AI input tensor shape" }

            require(
                outputTensor.shape().contentEquals(expectedShape)
            ) { "Unexpected AI output tensor shape" }

            require(
                inputTensor.dataType() == DataType.FLOAT32
            ) { "AI input tensor must use FLOAT32" }

            require(
                outputTensor.dataType() == DataType.FLOAT32
            ) { "AI output tensor must use FLOAT32" }

        } catch (error: Exception) {
            interpreter.close()
            throw error
        }

        cachedInterpreter = interpreter
        return interpreter
    }

    @Synchronized
    fun close() {
        try {
            cachedInterpreter?.close()
        } catch (error: Exception) {
            Log.w(TAG, "Interpreter close failed", error)
        } finally {
            cachedInterpreter = null
        }
    }

    @Synchronized
    fun enhance(context: Context, bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || !bitmap.isMutable) return false
        if (bitmap.width <= 0 || bitmap.height <= 0) return false

        val imagePixels = bitmap.width.toLong() * bitmap.height.toLong()
        val estimatedBytes = imagePixels * 4L

        if (
            imagePixels > MAX_AI_PIXELS ||
            estimatedBytes > MAX_AI_BITMAP_BYTES
        ) {
            Log.i(TAG, "AI skipped: image exceeds current safe memory limit")
            return false
        }

        var smallBitmap: Bitmap? = null

        return try {
            val interpreter = getInterpreter(context)

            smallBitmap = Bitmap.createScaledBitmap(
                bitmap,
                MODEL_SIZE,
                MODEL_SIZE,
                true
            )

            val modelPixels = MODEL_SIZE * MODEL_SIZE
            val floatCount = modelPixels * CHANNELS

            val input = ByteBuffer.allocateDirect(floatCount * 4)
                .order(ByteOrder.nativeOrder())

            val output = ByteBuffer.allocateDirect(floatCount * 4)
                .order(ByteOrder.nativeOrder())

            val sourcePixels = IntArray(modelPixels)

            smallBitmap.getPixels(
                sourcePixels,
                0,
                MODEL_SIZE,
                0,
                0,
                MODEL_SIZE,
                MODEL_SIZE
            )

            for (pixel in sourcePixels) {
                input.putFloat(Color.red(pixel) / 255f)
                input.putFloat(Color.green(pixel) / 255f)
                input.putFloat(Color.blue(pixel) / 255f)
            }

            input.rewind()
            interpreter.run(input, output)
            output.rewind()

            val gains = FloatArray(floatCount)

            for (index in 0 until modelPixels) {
                val source = sourcePixels[index]

                val red = max(Color.red(source) / 255f, 0.04f)
                val green = max(Color.green(source) / 255f, 0.04f)
                val blue = max(Color.blue(source) / 255f, 0.04f)

                val outRed = output.float
                val outGreen = output.float
                val outBlue = output.float

                require(
                    outRed.isFinite() &&
                    outGreen.isFinite() &&
                    outBlue.isFinite()
                ) { "AI returned invalid output values" }

                gains[index * 3] =
                    (outRed.coerceIn(0f, 1f) / red)
                        .coerceIn(MIN_GAIN, MAX_GAIN)

                gains[index * 3 + 1] =
                    (outGreen.coerceIn(0f, 1f) / green)
                        .coerceIn(MIN_GAIN, MAX_GAIN)

                gains[index * 3 + 2] =
                    (outBlue.coerceIn(0f, 1f) / blue)
                        .coerceIn(MIN_GAIN, MAX_GAIN)
            }

            applyGainMap(bitmap, gains)
            true
        } catch (error: OutOfMemoryError) {
            Log.w(TAG, "Insufficient memory for AI enhancement", error)
            false
        } catch (error: Exception) {
            Log.e(TAG, "AI enhancement failed", error)
            false
        } finally {
            smallBitmap?.takeUnless { it.isRecycled }?.recycle()
        }
    }

    private fun applyGainMap(
        bitmap: Bitmap,
        gains: FloatArray
    ) {
        val width = bitmap.width
        val height = bitmap.height

        // Allocate working arrays before the first bitmap modification.
        val rowsPerChunk = max(
            1,
            MAX_CHUNK_PIXELS / width
        ).coerceAtMost(height)

        val sourceChunk = IntArray(width * rowsPerChunk)
        val targetChunk = IntArray(width * rowsPerChunk)
        val x0 = IntArray(width)
        val x1 = IntArray(width)
        val wx = FloatArray(width)

        for (x in 0 until width) {
            val position = (
                (x + 0.5f) * MODEL_SIZE / width - 0.5f
            ).coerceIn(0f, (MODEL_SIZE - 1).toFloat())

            x0[x] = position.toInt()
            x1[x] = min(x0[x] + 1, MODEL_SIZE - 1)
            wx[x] = position - x0[x]
        }

        var top = 0

        while (top < height) {
            val rows = min(rowsPerChunk, height - top)

            bitmap.getPixels(
                sourceChunk,
                0,
                width,
                0,
                top,
                width,
                rows
            )

            for (localY in 0 until rows) {
                val y = top + localY

                val position = (
                    (y + 0.5f) * MODEL_SIZE / height - 0.5f
                ).coerceIn(0f, (MODEL_SIZE - 1).toFloat())

                val y0 = position.toInt()
                val y1 = min(y0 + 1, MODEL_SIZE - 1)
                val wy = position - y0

                for (x in 0 until width) {
                    val index = localY * width + x
                    val source = sourceChunk[index]
                    val horizontal = wx[x]
                    val gx0 = x0[x]
                    val gx1 = x1[x]

                    val base00 = (y0 * MODEL_SIZE + gx0) * 3
                    val base01 = (y0 * MODEL_SIZE + gx1) * 3
                    val base10 = (y1 * MODEL_SIZE + gx0) * 3
                    val base11 = (y1 * MODEL_SIZE + gx1) * 3

                    val redGain = sampleGain(
                        gains, base00, base01, base10, base11,
                        0, horizontal, wy
                    )

                    val greenGain = sampleGain(
                        gains, base00, base01, base10, base11,
                        1, horizontal, wy
                    )

                    val blueGain = sampleGain(
                        gains, base00, base01, base10, base11,
                        2, horizontal, wy
                    )

                    val finalRed = (
                        1f + (redGain - 1f) * BLEND
                    ).coerceIn(MIN_GAIN, MAX_GAIN)

                    val finalGreen = (
                        1f + (greenGain - 1f) * BLEND
                    ).coerceIn(MIN_GAIN, MAX_GAIN)

                    val finalBlue = (
                        1f + (blueGain - 1f) * BLEND
                    ).coerceIn(MIN_GAIN, MAX_GAIN)

                    targetChunk[index] = Color.argb(
                        Color.alpha(source),
                        (Color.red(source) * finalRed).toInt().coerceIn(0, 255),
                        (Color.green(source) * finalGreen).toInt().coerceIn(0, 255),
                        (Color.blue(source) * finalBlue).toInt().coerceIn(0, 255)
                    )
                }
            }

            bitmap.setPixels(
                targetChunk,
                0,
                width,
                0,
                top,
                width,
                rows
            )

            top += rows
        }
    }

    private fun sampleGain(
        gains: FloatArray,
        base00: Int,
        base01: Int,
        base10: Int,
        base11: Int,
        channel: Int,
        horizontal: Float,
        vertical: Float
    ): Float {
        val upper =
            gains[base00 + channel] * (1f - horizontal) +
            gains[base01 + channel] * horizontal

        val lower =
            gains[base10 + channel] * (1f - horizontal) +
            gains[base11 + channel] * horizontal

        return upper * (1f - vertical) + lower * vertical
    }
}
