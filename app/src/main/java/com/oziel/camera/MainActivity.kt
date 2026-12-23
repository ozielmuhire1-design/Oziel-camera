package com.oziel.camera

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var report: TextView
    private lateinit var cameraManager: CameraManager

    private val permissionCode = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        cameraManager =
            getSystemService(CAMERA_SERVICE) as CameraManager

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 32, 24, 24)
            setBackgroundColor(Color.rgb(15, 18, 25))
        }

        val title = TextView(this).apply {
            text = "OZIEL CAMERA"
            textSize = 27f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "CAMERA HARDWARE DIAGNOSTICS"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        val scanButton = Button(this).apply {
            text = "SCAN CAMERA HARDWARE"
            setOnClickListener { checkPermissionAndScan() }
        }

        report = TextView(this).apply {
            text = "Welcome to Oziel Camera.\\n\\nPress SCAN to inspect your cameras."
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(8, 24, 8, 24)
        }

        val scroll = ScrollView(this).apply {
            addView(report)
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(scanButton)
        layout.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(layout)
    }

    private fun checkPermissionAndScan() {
        if (checkSelfPermission(Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.CAMERA),
                permissionCode
            )
        } else {
            scanCameras()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == permissionCode &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            scanCameras()
        } else {
            Toast.makeText(
                this,
                "Camera permission is required.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun scanCameras() {
        val output = StringBuilder()

        output.appendLine("OZIEL CAMERA DIAGNOSTIC")
        output.appendLine("==============================")
        output.appendLine("Device: ${android.os.Build.MODEL}")
        output.appendLine("Android: ${android.os.Build.VERSION.RELEASE}")
        output.appendLine("SDK: ${android.os.Build.VERSION.SDK_INT}")
        output.appendLine()

        try {
            val cameraIds = cameraManager.cameraIdList

            output.appendLine("CAMERAS FOUND: ${cameraIds.size}")
            output.appendLine()

            for (id in cameraIds) {
                val c = cameraManager.getCameraCharacteristics(id)

                val facing = when (
                    c.get(CameraCharacteristics.LENS_FACING)
                ) {
                    CameraCharacteristics.LENS_FACING_BACK -> "BACK"
                    CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> "EXTERNAL"
                    else -> "UNKNOWN"
                }

                val level = when (
                    c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
                ) {
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                    else -> "UNKNOWN"
                }

                output.appendLine("------------------------------")
                output.appendLine("CAMERA ID: $id")
                output.appendLine("FACING: $facing")
                output.appendLine("HARDWARE LEVEL: $level")

                val sensor = c.get(
                    CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE
                )
                output.appendLine("PIXEL ARRAY: $sensor")

                val physical = c.get(
                    CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE
                )
                output.appendLine("SENSOR SIZE: $physical")

                val orientation = c.get(
                    CameraCharacteristics.SENSOR_ORIENTATION
                )
                output.appendLine("ORIENTATION: $orientation")

                val iso = c.get(
                    CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE
                )
                output.appendLine("ISO RANGE: $iso")

                val exposure = c.get(
                    CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE
                )
                output.appendLine("EXPOSURE RANGE: $exposure")

                val flash = c.get(
                    CameraCharacteristics.FLASH_INFO_AVAILABLE
                )
                output.appendLine("FLASH: $flash")

                val autofocus = c.get(
                    CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES
                )
                output.appendLine(
                    "AF MODES: ${autofocus?.contentToString()}"
                )

                val capabilities = c.get(
                    CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES
                )

                output.appendLine(
                    "CAPABILITIES: ${capabilities?.contentToString()}"
                )

                val map = c.get(
                    CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP
                )

                val jpegSizes = map?.getOutputSizes(
                    android.graphics.ImageFormat.JPEG
                )

                output.appendLine("JPEG OUTPUT SIZES:")
                jpegSizes?.forEach {
                    output.appendLine("  ${it.width} x ${it.height}")
                }

                val rawSizes = map?.getOutputSizes(
                    android.graphics.ImageFormat.RAW_SENSOR
                )

                output.appendLine("RAW OUTPUT SIZES:")
                if (rawSizes.isNullOrEmpty()) {
                    output.appendLine("  Not available")
                } else {
                    rawSizes.forEach {
                        output.appendLine("  ${it.width} x ${it.height}")
                    }
                }

                output.appendLine()
            }

            output.appendLine("==============================")
            output.appendLine("DIAGNOSTIC COMPLETE")

        } catch (e: Exception) {
            output.appendLine("DIAGNOSTIC ERROR")
            output.appendLine(e.toString())
        }

        report.text = output.toString()
    }
}
