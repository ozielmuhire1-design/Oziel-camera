package com.oziel.camera

import android.content.Context
import android.os.Build
import android.util.Log

/**
 * Lightweight pre-release checks.
 * Does not start CameraX or execute AI inference.
 */
object OzielReleaseGuard {

    private const val TAG = "OzielReleaseGuard"
    private const val MODEL_PATH = "models/zerodce_512.tflite"
    private const val MIN_MODEL_BYTES = 100_000L
    private const val MIN_TEMP_SPACE = 20L * 1024L * 1024L

    enum class CheckStatus {
        PASS,
        WARNING,
        FAIL
    }

    data class Check(
        val name: String,
        val status: CheckStatus,
        val detail: String
    )

    data class Report(
        val checks: List<Check>,
        val readyForFinalReview: Boolean
    ) {
        val failureCount: Int
            get() = checks.count { it.status == CheckStatus.FAIL }

        val warningCount: Int
            get() = checks.count { it.status == CheckStatus.WARNING }
    }

    fun inspect(context: Context): Report {
        val app = context.applicationContext

        val checks = listOf(
            inspectModel(app),
            inspectMemory(),
            inspectProcessing(),
            inspectAndroidVersion(),
            inspectStorage(app)
        )

        val report = Report(
            checks = checks,
            readyForFinalReview = checks.none {
                it.status == CheckStatus.FAIL
            }
        )

        checks.forEach {
            Log.i(TAG, "${it.status}: ${it.name}: ${it.detail}")
        }

        Log.i(
            TAG,
            "Review ready=${report.readyForFinalReview}, " +
                "failures=${report.failureCount}, " +
                "warnings=${report.warningCount}"
        )

        return report
    }

    private fun inspectModel(context: Context): Check {
        return try {
            val size = context.assets.open(MODEL_PATH).use { input ->
                val buffer = ByteArray(8192)
                var total = 0L

                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                }

                total
            }

            if (size >= MIN_MODEL_BYTES) {
                Check(
                    "AI model asset",
                    CheckStatus.PASS,
                    "Model is present ($size bytes)."
                )
            } else {
                Check(
                    "AI model asset",
                    CheckStatus.FAIL,
                    "Model is too small ($size bytes)."
                )
            }
        } catch (error: Exception) {
            Check(
                "AI model asset",
                CheckStatus.FAIL,
                error.message ?: "Model could not be opened."
            )
        }
    }

    private fun inspectMemory(): Check {
        val runtime = Runtime.getRuntime()
        val used = runtime.totalMemory() - runtime.freeMemory()
        val available = (runtime.maxMemory() - used).coerceAtLeast(0L)

        return if (available >= 32L * 1024L * 1024L) {
            Check(
                "Runtime memory",
                CheckStatus.PASS,
                "Available Java heap is at least 32 MB."
            )
        } else {
            Check(
                "Runtime memory",
                CheckStatus.WARNING,
                "Low heap; AI enhancement may be skipped."
            )
        }
    }

    private fun inspectProcessing(): Check {
        return if (PhotoProcessingPipeline.isBusy()) {
            Check(
                "Photo processing",
                CheckStatus.WARNING,
                "A photo is currently being processed."
            )
        } else {
            Check(
                "Photo processing",
                CheckStatus.PASS,
                "Processing pipeline is idle."
            )
        }
    }

    private fun inspectAndroidVersion(): Check {
        return if (Build.VERSION.SDK_INT >= 23) {
            Check(
                "Android compatibility",
                CheckStatus.PASS,
                "Configured minimum Android API is supported."
            )
        } else {
            Check(
                "Android compatibility",
                CheckStatus.FAIL,
                "Android version is below minimum API 23."
            )
        }
    }

    private fun inspectStorage(context: Context): Check {
        return try {
            val usable = context.cacheDir.usableSpace

            if (usable >= MIN_TEMP_SPACE) {
                Check(
                    "Temporary storage",
                    CheckStatus.PASS,
                    "Temporary storage is available."
                )
            } else {
                Check(
                    "Temporary storage",
                    CheckStatus.WARNING,
                    "Low temporary storage."
                )
            }
        } catch (error: Exception) {
            Check(
                "Temporary storage",
                CheckStatus.WARNING,
                error.message ?: "Storage could not be inspected."
            )
        }
    }
}
