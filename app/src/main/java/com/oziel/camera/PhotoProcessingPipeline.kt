package com.oziel.camera

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

object PhotoProcessingPipeline {

    private const val TAG = "OzielPhotoPipeline"

    // AI needs more temporary memory than natural enhancement.
    private const val AI_REQUIRED_FREE_HEAP =
        24L * 1024L * 1024L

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

    private fun availableHeapBytes(): Long {
        val runtime = Runtime.getRuntime()
        val used = runtime.totalMemory() - runtime.freeMemory()
        return (runtime.maxMemory() - used).coerceAtLeast(0L)
    }

    fun process(
        context: Context,
        originalUri: Uri,
        onComplete: (ProcessingResult) -> Unit
    ): Boolean {
        if (!busy.compareAndSet(false, true)) return false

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
                            "Unable to register photo processing."
                        )
                    }

                    OzielCameraCore.logRuntimeSnapshot()

                    bitmap = PhotoBitmapDecoder.decode(app, originalUri)

                    if (bitmap == null) {
                        ProcessingResult(
                            null,
                            false,
                            "Original saved; insufficient memory for enhancement."
                        )
                    } else {
                        val aiAllowed =
                            availableHeapBytes() > AI_REQUIRED_FREE_HEAP &&
                            !OzielCameraCore.isSystemLowMemory()

                        var aiSucceeded = false

                        if (aiAllowed) {
                            Log.i(TAG, "Attempting AI enhancement")

                            aiSucceeded = AiZeroDceEnhancer.enhance(
                                app,
                                bitmap!!
                            )
                        } else {
                            Log.i(
                                TAG,
                                "AI skipped; trying natural enhancement instead"
                            )
                        }

                        // AI can partially modify its working bitmap before
                        // failing. Decode a fresh original before fallback.
                        if (aiAllowed && !aiSucceeded) {
                            bitmap?.takeUnless { it.isRecycled }?.recycle()
                            bitmap = null

                            bitmap = PhotoBitmapDecoder.decode(
                                app,
                                originalUri
                            )
                        }

                        val workingBitmap = bitmap

                        if (workingBitmap == null) {
                            ProcessingResult(
                                null,
                                false,
                                "Original saved; safe enhancement was unavailable."
                            )
                        } else {
                            val enhanced = if (aiSucceeded) {
                                true
                            } else {
                                Log.i(TAG, "Attempting natural enhancement")
                                NaturalPhotoEnhancer.enhance(workingBitmap)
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
                                    workingBitmap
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
                } catch (error: OutOfMemoryError) {
                    Log.e(TAG, "Memory exhausted during photo processing", error)

                    ProcessingResult(
                        null,
                        false,
                        "Original saved; insufficient memory for enhancement."
                    )
                } catch (error: Exception) {
                    Log.e(TAG, "Photo processing failed", error)

                    ProcessingResult(
                        null,
                        false,
                        "Original saved; enhancement failed safely."
                    )
                } finally {
                    try {
                        bitmap?.takeUnless { it.isRecycled }?.recycle()
                    } catch (error: Exception) {
                        Log.w(TAG, "Bitmap cleanup failed", error)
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
                        Log.e(TAG, "Completion callback failed", error)
                    }
                }
            }

            true
        } catch (error: Exception) {
            busy.set(false)
            Log.e(TAG, "Could not schedule photo processing", error)
            false
        }
    }

    fun isBusy(): Boolean = busy.get()
}
