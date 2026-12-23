package com.oziel.camera

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Central photo-processing pipeline.
 *
 * Guarantees:
 * - Original JPEG is never modified.
 * - Only one processing operation runs at a time.
 * - AI failure falls back to a fresh decoded original.
 * - Enhanced output is saved separately.
 * - Bitmaps and processing state are cleaned up.
 * - UI callbacks are delivered on the main thread.
 */
object PhotoProcessingPipeline {

    private const val TAG = "OzielPhotoPipeline"

    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Oziel-Photo-Pipeline").apply {
            isDaemon = true
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val busy = AtomicBoolean(false)

    data class ProcessingResult(
        val enhancedUri: Uri?,
        val success: Boolean,
        val message: String
    )

    fun process(
        context: Context,
        originalUri: Uri,
        onComplete: (ProcessingResult) -> Unit
    ): Boolean {

        if (!busy.compareAndSet(false, true)) {
            return false
        }

        val app = context.applicationContext

        return try {
            executor.execute {

                var bitmap: Bitmap? = null
                var processingRegistered = false

                val result = try {
                    OzielCameraCore.initialize(app)

                    processingRegistered = OzielCameraCore.beginProcessing()
                    if (!processingRegistered) {
                        throw IllegalStateException(
                            "Unable to register photo processing operation."
                        )
                    }
                    OzielCameraCore.logRuntimeSnapshot()

                    if (!OzielCameraCore.canStartHeavyProcessing()) {
                        ProcessingResult(
                            null,
                            false,
                            "Original saved; enhancement skipped to protect device memory."
                        )
                    } else {

                        bitmap = PhotoBitmapDecoder.decode(
                            app,
                            originalUri
                        )

                        if (bitmap == null) {
                            ProcessingResult(
                                null,
                                false,
                                "Original saved; insufficient memory for enhancement."
                            )
                        } else {

                            val workingBitmap = bitmap
                                ?: throw IllegalStateException(
                                    "Photo decoding returned no bitmap."
                                )

                            val aiSucceeded = AiZeroDceEnhancer.enhance(
                                app,
                                workingBitmap
                            )

                            if (!aiSucceeded) {
                                // Never continue with a possibly partially
                                // modified AI bitmap.
                                workingBitmap.recycle()
                                bitmap = null

                                bitmap = PhotoBitmapDecoder.decode(
                                    app,
                                    originalUri
                                )
                            }

                            val safeBitmap = bitmap

                            if (safeBitmap == null) {
                                ProcessingResult(
                                    null,
                                    false,
                                    "Original saved; safe enhancement was unavailable."
                                )
                            } else {

                                val enhanced = if (aiSucceeded) {
                                    true
                                } else {
                                    NaturalPhotoEnhancer.enhance(
                                        safeBitmap
                                    )
                                }

                                if (!enhanced) {
                                    ProcessingResult(
                                        null,
                                        false,
                                        "Original saved; enhancement was skipped."
                                    )
                                } else {

                                    val enhancedUri = EnhancedPhotoSaver.save(
                                        app,
                                        originalUri,
                                        safeBitmap
                                    )

                                    if (enhancedUri == null) {
                                        ProcessingResult(
                                            null,
                                            false,
                                            "Original saved; enhanced copy could not be saved."
                                        )
                                    } else {
                                        ProcessingResult(
                                            enhancedUri,
                                            true,
                                            if (aiSucceeded) {
                                                "AI-enhanced copy saved. Original preserved."
                                            } else {
                                                "Natural-enhanced copy saved. Original preserved."
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                } catch (error: OutOfMemoryError) {
                    Log.e(
                        TAG,
                        "Memory exhausted during photo processing",
                        error
                    )

                    ProcessingResult(
                        null,
                        false,
                        "Original saved; insufficient memory for enhancement."
                    )

                } catch (error: Exception) {
                    Log.e(
                        TAG,
                        "Photo processing failed",
                        error
                    )

                    ProcessingResult(
                        null,
                        false,
                        "Original saved; enhancement failed safely."
                    )

                } finally {

                    try {
                        bitmap
                            ?.takeUnless { it.isRecycled }
                            ?.recycle()
                    } catch (error: Exception) {
                        Log.w(
                            TAG,
                            "Bitmap cleanup failed",
                            error
                        )
                    }

                    if (processingRegistered) {
                        OzielCameraCore.endProcessing()
                    }
                    busy.set(false)
                }

                mainHandler.post {
                    try {
                        onComplete(result)
                    } catch (error: Exception) {
                        Log.e(
                            TAG,
                            "Completion callback failed",
                            error
                        )
                    }
                }
            }

            true

        } catch (error: Exception) {
            busy.set(false)

            Log.e(
                TAG,
                "Could not schedule photo processing",
                error
            )

            false
        }
    }

    fun isBusy(): Boolean = busy.get()
}
