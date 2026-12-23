package com.oziel.camera

import android.content.Context
import android.os.Build
import android.os.Debug
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Central runtime coordinator for Oziel Camera.
 *
 * Responsibilities:
 * - Track camera lifecycle state.
 * - Prevent duplicate camera initialization.
 * - Track active photo processing operations.
 * - Provide conservative memory pressure information.
 * - Coordinate safe AI interpreter cleanup.
 *
 * This class does not own CameraX objects. MainActivity remains
 * responsible for binding and unbinding the actual camera.
 */
object OzielCameraCore {

    private const val TAG = "OzielCameraCore"

    enum class CameraState {
        STOPPED,
        STARTING,
        RUNNING,
        STOPPING,
        ERROR
    }

    private val stateLock = Any()

    @Volatile
    private var cameraState = CameraState.STOPPED

    private val cameraStartInProgress = AtomicBoolean(false)

    private val processingCount = AtomicInteger(0)

    @Volatile
    private var applicationContext: Context? = null

    data class RuntimeSnapshot(
        val cameraState: CameraState,
        val processingOperations: Int,
        val availableHeapBytes: Long,
        val maximumHeapBytes: Long,
        val lowMemory: Boolean,
        val androidVersion: Int
    )

    fun initialize(context: Context) {
        applicationContext = context.applicationContext
        Log.i(TAG, "Oziel Camera Core initialized")
    }

    fun beginCameraStart(): Boolean {
        if (!cameraStartInProgress.compareAndSet(false, true)) {
            Log.w(TAG, "Camera initialization already in progress")
            return false
        }

        synchronized(stateLock) {
            if (cameraState == CameraState.RUNNING) {
                cameraStartInProgress.set(false)
                return false
            }

            cameraState = CameraState.STARTING
        }

        return true
    }

    fun cameraStarted() {
        synchronized(stateLock) {
            cameraState = CameraState.RUNNING
        }

        cameraStartInProgress.set(false)
        Log.i(TAG, "Camera running")
    }

    fun cameraStartFailed(reason: String? = null) {
        synchronized(stateLock) {
            cameraState = CameraState.ERROR
        }

        cameraStartInProgress.set(false)

        Log.e(TAG, reason ?: "Camera initialization failed")
    }

    fun beginCameraStop() {
        synchronized(stateLock) {
            if (cameraState == CameraState.STOPPED) return
            cameraState = CameraState.STOPPING
        }

        cameraStartInProgress.set(false)
    }

    fun cameraStopped() {
        synchronized(stateLock) {
            cameraState = CameraState.STOPPED
        }

        cameraStartInProgress.set(false)
        Log.i(TAG, "Camera stopped")
    }

    fun beginProcessing(): Boolean {
        synchronized(stateLock) {
            val current = processingCount.incrementAndGet()

            if (current <= 0) {
                processingCount.set(0)
                return false
            }

            Log.d(TAG, "Processing operations: $current")
            return true
        }
    }

    fun endProcessing() {
        synchronized(stateLock) {
            val current = processingCount.get()

            if (current <= 0) {
                processingCount.set(0)
                return
            }

            processingCount.set(current - 1)
            Log.d(TAG, "Processing operations: ${current - 1}")
        }
    }

    fun isProcessing(): Boolean {
        return processingCount.get() > 0
    }

    fun canStartHeavyProcessing(): Boolean {
        val runtime = Runtime.getRuntime()

        val available = runtime.maxMemory() -
            (runtime.totalMemory() - runtime.freeMemory())

        val requiredReserve = 32L * 1024L * 1024L

        return available > requiredReserve &&
            !isSystemLowMemory()
    }

    fun isSystemLowMemory(): Boolean {
        return try {
            val context = applicationContext ?: return false

            val manager = context.getSystemService(
                Context.ACTIVITY_SERVICE
            ) as? android.app.ActivityManager ?: return false

            val memoryInfo = android.app.ActivityManager.MemoryInfo()
            manager.getMemoryInfo(memoryInfo)

            memoryInfo.lowMemory
        } catch (error: Exception) {
            Log.w(TAG, "Unable to inspect system memory", error)
            false
        }
    }

    fun runtimeSnapshot(): RuntimeSnapshot {
        val runtime = Runtime.getRuntime()

        val maximum = runtime.maxMemory()
        val used = runtime.totalMemory() - runtime.freeMemory()
        val available = (maximum - used).coerceAtLeast(0L)

        return RuntimeSnapshot(
            cameraState = cameraState,
            processingOperations = processingCount.get(),
            availableHeapBytes = available,
            maximumHeapBytes = maximum,
            lowMemory = isSystemLowMemory(),
            androidVersion = Build.VERSION.SDK_INT
        )
    }

    /**
     * Release cached AI resources only when no photo operation is active.
     */
    fun releaseAiResources(): Boolean {
        synchronized(stateLock) {
            if (processingCount.get() > 0) {
                Log.i(TAG, "AI resources retained while processing is active")
                return false
            }

            return try {
                AiZeroDceEnhancer.close()
                Log.i(TAG, "AI resources released")
                true
            } catch (error: Exception) {
                Log.e(TAG, "AI cleanup failed", error)
                false
            }
        }
    }

    fun logRuntimeSnapshot() {
        val snapshot = runtimeSnapshot()

        Log.i(
            TAG,
            "Runtime: camera=${snapshot.cameraState}, " +
                "processing=${snapshot.processingOperations}, " +
                "heapAvailable=${snapshot.availableHeapBytes / 1048576}MB, " +
                "heapMaximum=${snapshot.maximumHeapBytes / 1048576}MB, " +
                "lowMemory=${snapshot.lowMemory}, " +
                "sdk=${snapshot.androidVersion}"
        )
    }
}
