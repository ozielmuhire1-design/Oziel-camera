package com.oziel.camera

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private lateinit var flashButton: Button
    private lateinit var exposureText: TextView
    private lateinit var focusOverlay: FocusOverlay
    private lateinit var timerButton: Button
    private lateinit var galleryButton: Button

    private lateinit var preferences: CameraPreferences
    private val captureTimer = CaptureTimer()
    private var timerSeconds = 0
    private var latestPhotoUri: android.net.Uri? = null

    private lateinit var permissionLauncher:
        ActivityResultLauncher<Array<String>>

    private lateinit var scaleDetector: ScaleGestureDetector

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null

    private var lensFacing = CameraSelector.LENS_FACING_BACK

    private val flashModes = intArrayOf(
        ImageCapture.FLASH_MODE_OFF,
        ImageCapture.FLASH_MODE_AUTO,
        ImageCapture.FLASH_MODE_ON
    )

    private var flashIndex = 0
    private var exposureIndex = 0
    private var isCapturing = false
    private var multiTouchGesture = false
    private var gridEnabled = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        OzielCameraCore.initialize(applicationContext)

        permissionLauncher =
            registerForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->

                val granted = results.values.all { it }

                if (granted) {
                    startCamera()
                } else {
                    statusText.text = "CAMERA PERMISSION REQUIRED"
                    showMessage("Camera permission is required.")
                }
            }

        scaleDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    zoomBy(detector.scaleFactor)
                    return true
                }
            }
        )

        preferences = CameraPreferences(this)
        lensFacing = preferences.lensFacing
        flashIndex = preferences.flashMode
        timerSeconds = preferences.timerSeconds
        gridEnabled = preferences.gridEnabled

        createInterface()
        focusOverlay.gridEnabled = gridEnabled
        checkPermissions()
    }

    private fun createInterface() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(12, 14, 19))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        val title = TextView(this).apply {
            text = "OZIEL CAMERA"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, dp(7), 0, dp(2))
        }

        statusText = TextView(this).apply {
            text = "PREPARING CAMERA..."
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(4), 0, dp(8))
        }

        previewView = PreviewView(this).apply {
            implementationMode =
                PreviewView.ImplementationMode.COMPATIBLE

            scaleType = PreviewView.ScaleType.FILL_CENTER
            setBackgroundColor(Color.BLACK)
        }

        focusOverlay = FocusOverlay(this)

        val previewContainer = FrameLayout(this).apply {
            addView(
                previewView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )

            addView(
                focusOverlay,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        previewView.setOnTouchListener { _, event ->

            scaleDetector.onTouchEvent(event)

            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> {
                    multiTouchGesture = true
                }

                MotionEvent.ACTION_UP -> {
                    if (!multiTouchGesture &&
                        !scaleDetector.isInProgress
                    ) {
                        focusAt(event.x, event.y)
                    }
                    multiTouchGesture = false
                }

                MotionEvent.ACTION_CANCEL -> {
                    multiTouchGesture = false
                }
            }

            true
        }

        val captureButton = Button(this).apply {
            text = "TAKE PHOTO"
            textSize = 15f
            setOnClickListener {
                takePhoto()
            }
        }

        val switchButton = Button(this).apply {
            text = "SWITCH"
            setOnClickListener {
                switchCamera()
            }
        }

        flashButton = Button(this).apply {
            text = "FLASH OFF"
            setOnClickListener {
                changeFlashMode()
            }
        }

        timerButton = Button(this).apply {
            text = timerLabel()
            setOnClickListener { changeTimer() }
        }

        galleryButton = Button(this).apply {
            text = "GALLERY"
            setOnClickListener { openGallery() }
        }

        val extraControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        extraControls.addView(
            timerButton,
            LinearLayout.LayoutParams(0, dp(44), 1f)
        )
        extraControls.addView(
            galleryButton,
            LinearLayout.LayoutParams(0, dp(44), 1f)
        )

        val mainControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        mainControls.addView(
            switchButton,
            LinearLayout.LayoutParams(0, dp(54), 1f)
        )

        mainControls.addView(
            captureButton,
            LinearLayout.LayoutParams(0, dp(54), 1.5f)
        )

        mainControls.addView(
            flashButton,
            LinearLayout.LayoutParams(0, dp(54), 1f)
        )

        val zoomMinus = Button(this).apply {
            text = "−"
            textSize = 22f
            setOnClickListener {
                zoomBy(0.8f)
            }
        }

        val zoomPlus = Button(this).apply {
            text = "+"
            textSize = 22f
            setOnClickListener {
                zoomBy(1.25f)
            }
        }

        exposureText = TextView(this).apply {
            text = "EXPOSURE 0"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }

        val exposureMinus = Button(this).apply {
            text = "EV −"
            setOnClickListener {
                changeExposure(-1)
            }
        }

        val exposurePlus = Button(this).apply {
            text = "EV +"
            setOnClickListener {
                changeExposure(1)
            }
        }

        val gridButton = Button(this).apply {
            text = if (gridEnabled) "GRID ON" else "GRID OFF"
            setOnClickListener {
                gridEnabled = !gridEnabled
                preferences.gridEnabled = gridEnabled
                focusOverlay.gridEnabled = gridEnabled
                focusOverlay.invalidate()
                text = if (gridEnabled) "GRID ON" else "GRID OFF"
            }
        }

        val zoomControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        zoomControls.addView(
            zoomMinus,
            LinearLayout.LayoutParams(0, dp(45), 1f)
        )

        zoomControls.addView(
            zoomPlus,
            LinearLayout.LayoutParams(0, dp(45), 1f)
        )

        zoomControls.addView(
            gridButton,
            LinearLayout.LayoutParams(0, dp(45), 1.2f)
        )

        val exposureControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        exposureControls.addView(
            exposureMinus,
            LinearLayout.LayoutParams(0, dp(43), 1f)
        )

        exposureControls.addView(
            exposureText,
            LinearLayout.LayoutParams(0, dp(43), 1.5f)
        )

        exposureControls.addView(
            exposurePlus,
            LinearLayout.LayoutParams(0, dp(43), 1f)
        )

        root.addView(title)

        root.addView(statusText)

        root.addView(
            previewContainer,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        root.addView(zoomControls)
        root.addView(exposureControls)
        root.addView(extraControls)
        root.addView(mainControls)

        setContentView(root)
    }

    private fun checkPermissions() {

        val required = mutableListOf(
            Manifest.permission.CAMERA
        )

        if (Build.VERSION.SDK_INT <= 28) {
            required.add(
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }

        val missing = required.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            startCamera()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun startCamera() {
        if (!OzielCameraCore.beginCameraStart()) return

        statusText.text = "STARTING CAMERA..."

        try {
            val future = ProcessCameraProvider.getInstance(this)

            future.addListener({
                try {
                    cameraProvider = future.get()

                    // Do not bind CameraX after this Activity is destroyed.
                    if (isFinishing || isDestroyed) {
                        try {
                            cameraProvider?.unbindAll()
                        } catch (error: Exception) {
                            android.util.Log.w(
                                "OzielCamera",
                                "Late camera cleanup failed.",
                                error
                            )
                        } finally {
                            cameraProvider = null
                            OzielCameraCore.cameraStopped()
                        }
                        return@addListener
                    }

                    if (!bindCamera()) {
                        OzielCameraCore.cameraStartFailed(
                            "Camera binding did not complete."
                        )
                    }
                } catch (e: Exception) {
                    if (isFinishing || isDestroyed) {
                        OzielCameraCore.cameraStopped()
                    } else {
                        OzielCameraCore.cameraStartFailed(e.message)
                        statusText.text = "CAMERA INITIALIZATION FAILED"
                        showMessage(e.message ?: "Camera initialization error")
                    }
                }
            }, mainExecutor)
        } catch (e: Exception) {
            OzielCameraCore.cameraStartFailed(e.message)
            statusText.text = "CAMERA INITIALIZATION FAILED"
            showMessage(e.message ?: "Camera initialization error")
        }
    }

    private fun bindCamera(): Boolean {

        val provider = cameraProvider ?: return false

        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        try {
            if (!provider.hasCamera(selector)) {
                OzielCameraCore.cameraStartFailed(
                    "Selected camera is unavailable."
                )
                showMessage("Selected camera is unavailable.")
                return false
            }

            provider.unbindAll()

            camera = null
            imageCapture = null

            val targetRotation =
                previewView.display?.rotation ?: Surface.ROTATION_0

            val preview = Preview.Builder()
                .setTargetRotation(targetRotation)
                .build()

            preview.setSurfaceProvider(previewView.surfaceProvider)

            val captureUseCase = ImageCapture.Builder()
                .setTargetRotation(targetRotation)
                .setCaptureMode(
                    ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                )
                .setJpegQuality(95)
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .build()

            val boundCamera = provider.bindToLifecycle(
                this,
                selector,
                preview,
                captureUseCase
            )

            camera = boundCamera
            imageCapture = captureUseCase

            captureUseCase.flashMode =
                if (boundCamera.cameraInfo.hasFlashUnit()) {
                    flashModes[flashIndex]
                } else {
                    ImageCapture.FLASH_MODE_OFF
                }

            exposureIndex = boundCamera.cameraInfo
                .exposureState.exposureCompensationIndex

            updateFlashButton()
            updateExposureText()

            statusText.text =
                if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                    "REAR CAMERA • READY"
                } else {
                    "FRONT CAMERA • READY"
                }

            OzielCameraCore.cameraStarted()
            return true

        } catch (e: Exception) {
            OzielCameraCore.cameraStartFailed(e.message)
            camera = null
            imageCapture = null

            statusText.text = "CAMERA UNAVAILABLE"
            updateFlashButton()

            showMessage(
                e.message ?: "Unable to start selected camera."
            )

            return false
        }
    }

    private fun focusAt(x: Float, y: Float) {

        val activeCamera = camera ?: return

        if (previewView.width <= 0 || previewView.height <= 0) {
            return
        }

        val point = previewView.meteringPointFactory
            .createPoint(x, y)

        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or
                FocusMeteringAction.FLAG_AE or
                FocusMeteringAction.FLAG_AWB
        )
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()

        focusOverlay.showFocus(x, y)

        val focusFuture = activeCamera.cameraControl
            .startFocusAndMetering(action)

        focusFuture.addListener({

            try {
                val result = focusFuture.get()

                if (camera === activeCamera &&
                    !isFinishing && !isDestroyed
                ) {
                    statusText.text =
                        if (result.isFocusSuccessful) {
                            "FOCUS LOCKED"
                        } else {
                            "FOCUS NOT CONFIRMED"
                        }
                }
            } catch (e: Exception) {
                if (camera === activeCamera &&
                    !isFinishing && !isDestroyed
                ) {
                    statusText.text = "FOCUS UNAVAILABLE"
                }
            }

        }, mainExecutor)
    }

    private fun zoomBy(factor: Float) {

        val activeCamera = camera ?: return

        val zoomState = activeCamera.cameraInfo.zoomState.value
            ?: return

        val current = zoomState.zoomRatio

        val target = (current * factor).coerceIn(
            zoomState.minZoomRatio,
            zoomState.maxZoomRatio
        )

        val zoomFuture =
            activeCamera.cameraControl.setZoomRatio(target)

        zoomFuture.addListener({
            try {
                zoomFuture.get()
            } catch (e: Exception) {
                if (camera === activeCamera &&
                    !isFinishing && !isDestroyed
                ) {
                    showMessage(
                        "Unable to change zoom. Please try again."
                    )
                }
            }
        }, mainExecutor)
    }

    private fun changeExposure(direction: Int) {

        val activeCamera = camera ?: return

        val state = activeCamera.cameraInfo.exposureState

        if (!state.isExposureCompensationSupported) {
            showMessage("Exposure control is unavailable.")
            return
        }

        val range = state.exposureCompensationRange

        val requestedIndex = (
            state.exposureCompensationIndex + direction
        ).coerceIn(range.lower, range.upper)

        if (requestedIndex == state.exposureCompensationIndex) {
            exposureIndex = state.exposureCompensationIndex
            updateExposureText()
            return
        }

        val exposureFuture = activeCamera.cameraControl
            .setExposureCompensationIndex(requestedIndex)

        exposureFuture.addListener({
            try {
                exposureFuture.get()

                if (camera === activeCamera &&
                    !isFinishing && !isDestroyed
                ) {
                    exposureIndex = activeCamera.cameraInfo
                        .exposureState.exposureCompensationIndex
                    updateExposureText()
                }
            } catch (e: Exception) {
                if (camera === activeCamera &&
                    !isFinishing && !isDestroyed
                ) {
                    exposureIndex = activeCamera.cameraInfo
                        .exposureState.exposureCompensationIndex
                    updateExposureText()
                    showMessage(
                        "Unable to change exposure. Please try again."
                    )
                }
            }
        }, mainExecutor)
    }

    private fun updateExposureText() {

        val activeCamera = camera

        if (activeCamera == null) {
            exposureText.text = "EXPOSURE 0"
            return
        }

        val state = activeCamera.cameraInfo.exposureState

        if (!state.isExposureCompensationSupported) {
            exposureText.text = "EXPOSURE N/A"
            return
        }

        val step = state.exposureCompensationStep

        val ev = exposureIndex * step.numerator.toFloat() /
            step.denominator.toFloat()

        exposureText.text = String.format(
            Locale.US,
            "EXPOSURE %+.1f",
            ev
        )
    }

    private fun changeFlashMode() {

        val activeCamera = camera
        val capture = imageCapture

        if (activeCamera == null || capture == null) {
            showMessage("Camera is not ready.")
            return
        }

        if (!activeCamera.cameraInfo.hasFlashUnit()) {
            showMessage("Flash is unavailable on this camera.")
            return
        }

        val nextFlashIndex = (flashIndex + 1) % flashModes.size

        try {
            capture.flashMode = flashModes[nextFlashIndex]
            flashIndex = nextFlashIndex
            preferences.flashMode = flashIndex
            updateFlashButton()
        } catch (e: Exception) {
            showMessage(
                "Unable to change flash mode on this camera."
            )
        }
    }

    private fun updateFlashButton() {

        if (camera?.cameraInfo?.hasFlashUnit() != true) {
            flashButton.text = "FLASH N/A"
            flashButton.isEnabled = false
            return
        }

        flashButton.isEnabled = true

        val mode = flashModes[flashIndex]

        flashButton.text = when (mode) {
            ImageCapture.FLASH_MODE_AUTO -> "FLASH AUTO"
            ImageCapture.FLASH_MODE_ON -> "FLASH ON"
            else -> "FLASH OFF"
        }
    }

    private fun takePhoto() {
        if (isCapturing || captureTimer.isRunning) return

        if (timerSeconds == 0) {
            capturePhoto()
            return
        }

        timerButton.isEnabled = false
        statusText.text = "GET READY..."

        captureTimer.start(
            timerSeconds,
            onTick = { remaining ->
                statusText.text = "PHOTO IN $remaining..."
            },
            onCompleted = {
                timerButton.isEnabled = true
                if (!isFinishing && !isDestroyed) {
                    capturePhoto()
                }
            }
        )
    }

    private fun capturePhoto() {

        val capture = imageCapture ?: run {
            showMessage("Camera is not ready.")
            return
        }

        if (isCapturing) return

        isCapturing = true
        statusText.text = "CAPTURING PHOTO..."

        try {
            capture.targetRotation =
                previewView.display?.rotation ?: Surface.ROTATION_0
            val timestamp = SimpleDateFormat(
                "yyyyMMdd_HHmmss_SSS",
                Locale.US
            ).format(Date())

            val values = ContentValues().apply {
                put(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    "Oziel_$timestamp.jpg"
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
                }
            }

            val options = ImageCapture.OutputFileOptions.Builder(
                contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ).build()

            capture.takePicture(
                options,
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {

                    override fun onImageSaved(
                        result: ImageCapture.OutputFileResults
                    ) {
                        isCapturing = false
                        val savedUri = result.savedUri
                        latestPhotoUri = savedUri
                        statusText.text = "PHOTO SAVED • READY"
                        showMessage("Original photo saved in Pictures/Oziel Camera")

                        if (savedUri == null) {
                            statusText.text = "PHOTO SAVED • ENHANCEMENT SKIPPED"
                            return
                        }

                        statusText.text = "PHOTO SAVED • ENHANCING"

                        val started = PhotoProcessingPipeline.process(
                            this@MainActivity,
                            savedUri
                        ) { processingResult ->
                            if (!isFinishing && !isDestroyed) {
                                statusText.text =
                                    if (processingResult.success) {
                                        "PHOTO SAVED • ENHANCED"
                                    } else {
                                        "ORIGINAL SAVED • ENHANCEMENT SKIPPED"
                                    }
                                showMessage(processingResult.message)
                            }
                        }

                        if (!started) {
                            statusText.text = "ORIGINAL SAVED • ENHANCEMENT BUSY"
                            showMessage("Original saved. Enhancement is busy.")
                        }
                    }

                    override fun onError(
                        exception: ImageCaptureException
                    ) {
                        isCapturing = false
                        statusText.text = "CAPTURE FAILED"
                        showMessage(
                            exception.message ?: "Photo capture error"
                        )
                    }
                }
            )

        } catch (exception: Exception) {
            isCapturing = false
            statusText.text = "CAPTURE FAILED"
            showMessage(
                exception.message ?: "Unable to capture or save photo."
            )
        }
    }

    private fun switchCamera() {

        if (captureTimer.isRunning) {
            captureTimer.cancel()
            timerButton.isEnabled = true
            statusText.text = "TIMER CANCELLED"
        }

        if (isCapturing) {
            showMessage("Please wait for the photo to finish saving.")
            return
        }

        val provider = cameraProvider ?: run {
            showMessage("Camera is not ready.")
            return
        }

        val previousFacing = lensFacing

        val newFacing =
            if (previousFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }

        val newSelector = CameraSelector.Builder()
            .requireLensFacing(newFacing)
            .build()

        try {
            if (!provider.hasCamera(newSelector)) {
                showMessage("The other camera is unavailable.")
                return
            }

            lensFacing = newFacing

            if (bindCamera()) {
                preferences.lensFacing = newFacing
                return
            }

            // The new camera failed. Restore the previous camera.
            lensFacing = previousFacing

            if (bindCamera()) {
                showMessage("Unable to switch. Previous camera restored.")
            } else {
                statusText.text = "CAMERA RECOVERY FAILED"
                showMessage(
                    "Camera could not restart. Please close and reopen the app."
                )
            }

        } catch (e: Exception) {
            lensFacing = previousFacing

            val recovered = bindCamera()

            if (recovered) {
                showMessage(
                    e.message ?: "Switch failed. Previous camera restored."
                )
            } else {
                statusText.text = "CAMERA RECOVERY FAILED"
                showMessage("Unable to restore the previous camera.")
            }
        }
    }

    private fun timerLabel(): String {
        return when (timerSeconds) {
            3 -> "TIMER 3s"
            5 -> "TIMER 5s"
            10 -> "TIMER 10s"
            else -> "TIMER OFF"
        }
    }

    private fun changeTimer() {
        if (captureTimer.isRunning || isCapturing) return

        timerSeconds = when (timerSeconds) {
            0 -> 3
            3 -> 5
            5 -> 10
            else -> 0
        }

        preferences.timerSeconds = timerSeconds
        timerButton.text = timerLabel()
    }

    private fun openGallery() {
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivity(Intent.createChooser(intent, "Choose a photo"))
        } catch (e: Exception) {
            showMessage("Gallery is unavailable.")
        }
    }

    override fun onDestroy() {
        captureTimer.cancel()

        OzielCameraCore.beginCameraStop()

        try {
            cameraProvider?.unbindAll()
        } catch (error: Exception) {
            android.util.Log.w(
                "OzielCamera",
                "Camera cleanup failed.",
                error
            )
        } finally {
            camera = null
            imageCapture = null
            OzielCameraCore.cameraStopped()
        }

        super.onDestroy()
    }

    private fun dp(value: Int): Int {
        return (
            value * resources.displayMetrics.density
        ).toInt()
    }

    private fun showMessage(message: String) {
        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    private class FocusOverlay(
        context: android.content.Context
    ) : View(context) {

        var gridEnabled = true

        private val paint = Paint(
            Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }

        private var focusX = -1f
        private var focusY = -1f

        private val clearFocusRunnable = Runnable {
            focusX = -1f
            focusY = -1f
            invalidate()
        }

        fun showFocus(x: Float, y: Float) {

            removeCallbacks(clearFocusRunnable)

            focusX = x
            focusY = y

            invalidate()
            postDelayed(clearFocusRunnable, 1800)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            if (gridEnabled) {

                val thirdWidth = width / 3f
                val thirdHeight = height / 3f

                paint.alpha = 100

                for (i in 1..2) {
                    canvas.drawLine(
                        thirdWidth * i,
                        0f,
                        thirdWidth * i,
                        height.toFloat(),
                        paint
                    )

                    canvas.drawLine(
                        0f,
                        thirdHeight * i,
                        width.toFloat(),
                        thirdHeight * i,
                        paint
                    )
                }
            }

            if (focusX >= 0f && focusY >= 0f) {

                paint.alpha = 255

                canvas.drawCircle(
                    focusX,
                    focusY,
                    35f,
                    paint
                )

                canvas.drawLine(
                    focusX - 45f,
                    focusY,
                    focusX + 45f,
                    focusY,
                    paint
                )

                canvas.drawLine(
                    focusX,
                    focusY - 45f,
                    focusX,
                    focusY + 45f,
                    paint
                )
            }
        }
    }
}
