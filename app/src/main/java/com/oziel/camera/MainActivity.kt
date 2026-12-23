package com.oziel.camera

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView

    private lateinit var permissionLauncher:
        ActivityResultLauncher<Array<String>>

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        permissionLauncher =
            registerForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->

                val granted = results.values.all { it }

                if (granted) {
                    startCamera()
                } else {
                    showMessage("Camera permission is required.")
                }
            }

        createInterface()
        checkPermissions()
    }

    private fun createInterface() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(12, 14, 19))
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }

        val title = TextView(this).apply {
            text = "OZIEL CAMERA"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, dp(2))
        }

        statusText = TextView(this).apply {
            text = "Preparing camera..."
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(4), 0, dp(10))
        }

        previewView = PreviewView(this).apply {
            implementationMode =
                PreviewView.ImplementationMode.COMPATIBLE

            scaleType = PreviewView.ScaleType.FILL_CENTER
            setBackgroundColor(Color.BLACK)
        }

        val captureButton = Button(this).apply {
            text = "TAKE PHOTO"
            textSize = 16f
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

        val flashButton = Button(this).apply {
            text = "FLASH OFF"
            setOnClickListener {
                changeFlashMode()
            }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        controls.addView(
            switchButton,
            LinearLayout.LayoutParams(0, dp(58), 1f)
        )

        controls.addView(
            captureButton,
            LinearLayout.LayoutParams(0, dp(58), 1.5f)
        )

        controls.addView(
            flashButton,
            LinearLayout.LayoutParams(0, dp(58), 1f)
        )

        root.addView(title)

        root.addView(statusText)

        root.addView(
            previewView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        root.addView(controls)

        setContentView(root)

        flashButton.tag = "flash"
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
            checkSelfPermission(it) !=
                PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            startCamera()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun startCamera() {

        statusText.text = "Starting camera..."

        val future = ProcessCameraProvider.getInstance(this)

        future.addListener({

            try {
                cameraProvider = future.get()
                bindCamera()

            } catch (e: Exception) {
                statusText.text = "Camera initialization failed."
                showMessage(e.message ?: "Camera error")
            }

        }, mainExecutor)
    }

    private fun bindCamera() {

        val provider = cameraProvider ?: return

        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        try {

            provider.unbindAll()

            val preview = Preview.Builder()
                .build()

            preview.setSurfaceProvider(
                previewView.surfaceProvider
            )

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(
                    ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                )
                .setJpegQuality(95)
                .setFlashMode(
                    ImageCapture.FLASH_MODE_OFF
                )
                .build()

            camera = provider.bindToLifecycle(
                this,
                selector,
                preview,
                imageCapture
            )

            flashIndex = 0

            statusText.text =
                if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                    "REAR CAMERA • READY"
                } else {
                    "FRONT CAMERA • READY"
                }

        } catch (e: Exception) {

            statusText.text = "Unable to start selected camera."

            lensFacing =
                if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                    CameraSelector.LENS_FACING_FRONT
                } else {
                    CameraSelector.LENS_FACING_BACK
                }

            showMessage(
                e.message ?: "Camera unavailable"
            )
        }
    }

    private fun takePhoto() {

        val capture = imageCapture ?: run {
            showMessage("Camera is not ready.")
            return
        }

        statusText.text = "Capturing photo..."

        val timestamp = SimpleDateFormat(
            "yyyyMMdd_HHmmss",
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
                    statusText.text = "PHOTO SAVED • READY"

                    showMessage(
                        "Photo saved in Pictures/Oziel Camera"
                    )
                }

                override fun onError(
                    exception: ImageCaptureException
                ) {
                    statusText.text = "Photo capture failed."

                    showMessage(
                        exception.message ?: "Capture error"
                    )
                }
            }
        )
    }

    private fun switchCamera() {

        lensFacing =
            if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }

        bindCamera()
    }

    private fun changeFlashMode() {

        val activeCamera = camera
        val capture = imageCapture

        if (activeCamera == null || capture == null) {
            showMessage("Camera is not ready.")
            return
        }

        if (!activeCamera.cameraInfo.hasFlashUnit()) {
            showMessage("Flash is not available on this camera.")
            return
        }

        flashIndex = (flashIndex + 1) % flashModes.size

        val mode = flashModes[flashIndex]

        capture.flashMode = mode

        val label = when (mode) {
            ImageCapture.FLASH_MODE_AUTO -> "FLASH AUTO"
            ImageCapture.FLASH_MODE_ON -> "FLASH ON"
            else -> "FLASH OFF"
        }

        statusText.text = label
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun showMessage(message: String) {
        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }
}
