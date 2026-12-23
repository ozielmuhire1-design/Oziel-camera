from pathlib import Path

path = Path("app/src/main/java/com/oziel/camera/MainActivity.kt")
source = path.read_text()
original = source

def replace_once(old, new, label):
    global source
    count = source.count(old)
    if count != 1:
        raise SystemExit(
            f"STOP at {label}: expected 1 match, found {count}. "
            "MainActivity was not modified."
        )
    source = source.replace(old, new, 1)

replace_once(
    "import android.content.ContentValues\n",
    "import android.content.ContentValues\nimport android.content.Intent\n",
    "Intent import"
)

replace_once(
    "    private lateinit var focusOverlay: FocusOverlay\n",
    """    private lateinit var focusOverlay: FocusOverlay
    private lateinit var timerButton: Button
    private lateinit var galleryButton: Button

    private lateinit var preferences: CameraPreferences
    private val captureTimer = CaptureTimer()
    private var timerSeconds = 0
    private var latestPhotoUri: android.net.Uri? = null
""",
    "New properties"
)

replace_once(
    "        createInterface()\n        checkPermissions()\n",
    """        preferences = CameraPreferences(this)
        lensFacing = preferences.lensFacing
        flashIndex = preferences.flashMode
        timerSeconds = preferences.timerSeconds
        gridEnabled = preferences.gridEnabled

        createInterface()
        focusOverlay.gridEnabled = gridEnabled
        checkPermissions()
""",
    "Restore preferences"
)

replace_once(
    '            text = "GRID ON"\n            setOnClickListener {\n                gridEnabled = !gridEnabled\n                focusOverlay.gridEnabled = gridEnabled\n',
    '            text = if (gridEnabled) "GRID ON" else "GRID OFF"\n            setOnClickListener {\n                gridEnabled = !gridEnabled\n                preferences.gridEnabled = gridEnabled\n                focusOverlay.gridEnabled = gridEnabled\n',
    "Grid setting"
)

replace_once(
    "        val mainControls = LinearLayout(this).apply {\n",
    """        timerButton = Button(this).apply {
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
""",
    "Timer and gallery buttons"
)

replace_once(
    "        root.addView(exposureControls)\n        root.addView(mainControls)\n",
    "        root.addView(exposureControls)\n        root.addView(extraControls)\n        root.addView(mainControls)\n",
    "Add controls to layout"
)

replace_once(
    """            flashIndex = 0
            exposureIndex = 0

            updateFlashButton()
""",
    """            imageCapture?.flashMode = flashModes[flashIndex]
            exposureIndex = camera?.cameraInfo?.exposureState
                ?.exposureCompensationIndex ?: 0

            updateFlashButton()
""",
    "Restore camera settings"
)

replace_once(
    "        flashIndex = (flashIndex + 1) % flashModes.size\n\n        capture.flashMode = flashModes[flashIndex]\n",
    """        flashIndex = (flashIndex + 1) % flashModes.size
        preferences.flashMode = flashIndex
        capture.flashMode = flashModes[flashIndex]
""",
    "Persist flash setting"
)

replace_once(
    "    private fun takePhoto() {\n",
    """    private fun takePhoto() {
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
""",
    "Capture timer"
)

replace_once(
    """                ) {
                    isCapturing = false
                    statusText.text = "PHOTO SAVED • READY"
""",
    """                ) {
                    isCapturing = false
                    latestPhotoUri = result.savedUri
                    statusText.text = "PHOTO SAVED • READY"
""",
    "Save latest photo URI"
)

replace_once(
    "    private fun switchCamera() {\n\n        val provider = cameraProvider ?: return\n",
    """    private fun switchCamera() {
        if (captureTimer.isRunning) {
            captureTimer.cancel()
            timerButton.isEnabled = true
            statusText.text = "TIMER CANCELLED"
        }

        if (isCapturing) {
            showMessage("Please wait for the photo to finish saving.")
            return
        }

        val provider = cameraProvider ?: return
""",
    "Cancel timer on switch"
)

replace_once(
    "            lensFacing = newFacing\n            bindCamera()\n",
    """            lensFacing = newFacing
            preferences.lensFacing = lensFacing
            bindCamera()
""",
    "Persist lens selection"
)

replace_once(
    "    private fun dp(value: Int): Int {\n",
    """    private fun timerLabel(): String {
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
        super.onDestroy()
    }

    private fun dp(value: Int): Int {
""",
    "Helper methods"
)

if source == original:
    raise SystemExit("STOP: No changes were necessary.")

path.write_text(source)
print("SUCCESS: Camera integration patch applied.")
