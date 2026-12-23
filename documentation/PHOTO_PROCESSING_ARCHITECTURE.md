# Oziel Camera — Photo Processing Architecture

## 1. Product objective

Produce natural-looking photographs using the camera hardware available
on the device. Processing must improve the photograph without making it
look artificially generated.

## 2. Non-negotiable rules

- The original CameraX JPEG is immutable.
- Processing creates a separate enhanced photograph.
- Never upscale a low-resolution AI output and present it as original detail.
- Preserve image dimensions whenever the processing method supports it.
- Preserve or correctly transform EXIF orientation.
- Preserve capture metadata where technically possible.
- Do not overwrite an existing photograph.
- Do not claim AI enhancement when only conventional processing is used.
- If processing fails, retain the original and report the failure safely.

## 3. Processing pipeline

1. Capture
   - CameraX ImageCapture produces the original JPEG.
   - Save it to Pictures/Oziel Camera.
   - Confirm the save callback before starting processing.

2. Inspect
   - Read image dimensions and available EXIF metadata.
   - Check available memory before decoding.
   - Reject unsupported or corrupt input safely.

3. Conventional enhancement
   - Natural exposure and brightness correction.
   - Conservative contrast adjustment.
   - Avoid excessive saturation and sharpening.
   - Avoid changing skin tones unnaturally.
   - Keep processing bounded by available memory.

4. Optional AI enhancement
   - Zero-DCE is intended for low-light enhancement.
   - Verify model input/output, runtime compatibility and ARM32 support.
   - Verify delegate availability on the actual device.
   - Never assume GPU support from another phone's test.
   - Run off the main thread.
   - Do not use a 512x512 model output as the final full-resolution photo.
   - If unsupported, disable AI gracefully.

5. Save enhanced copy
   - Save separately from the original.
   - Use a clear filename relationship to the original.
   - Preserve correct orientation and image dimensions.
   - Handle storage errors without deleting the original.

6. User experience
   - Show processing status.
   - Do not block camera controls unnecessarily.
   - Do not process multiple full-resolution images concurrently.
   - Allow the user to keep the original if enhancement fails.

## 4. Memory and performance

Target device constraints:
- Android 11
- ARM32 (armeabi-v7a)
- Approximately 2 GB RAM
- Limited free internal storage

Requirements:
- Avoid holding multiple full-resolution Bitmap objects.
- Prefer bounded decoding and processing strategies.
- Release temporary image buffers promptly.
- Never perform image processing on the UI thread.
- Limit background processing concurrency to one image.
- Handle OutOfMemoryError defensively at processing boundaries.

## 5. AI release gates

Zero-DCE must not be enabled until all of these are verified:

- Runtime supports the device's ARM32 ABI.
- Model loads successfully on the target Android version.
- Required operators are supported.
- CPU or GPU delegate works reliably.
- Input and output tensor shapes and types match.
- Memory use is acceptable.
- Processing completes within an acceptable time.
- Output quality is better than the original in representative low-light scenes.
- Original JPEG remains unchanged.

## 6. Quality validation

Test with:
- Bright daylight
- Indoor daylight
- Indoor low light
- Night scenes
- Human faces and skin tones
- Text and fine details
- Backlit scenes
- Front and rear cameras

Evaluate:
- Exposure
- White balance
- Natural color
- Noise
- Detail retention
- Sharpness and halos
- Orientation
- Resolution
- File integrity

## 7. Failure behavior

If enhancement fails:
- Keep the original.
- Do not save a corrupt enhanced file.
- Release temporary resources.
- Show a clear message.
- Allow normal camera use to continue.

## 8. Completion criteria

The photo engine is not complete until:
- Original capture is reliable.
- Processing is isolated from capture.
- EXIF orientation is correct.
- Enhanced copies are stored separately.
- Memory and concurrency are controlled.
- AI compatibility is verified on the target device.
- Quality tests and failure tests are documented.

## Zero-DCE AI Runtime Integration

- Runtime: LiteRT 2.1.6 CPU Interpreter.
- Model: models/zerodce_512.tflite.
- Input and output: 512 x 512 RGB float tensors.
- Inference runs on the existing background photo-processing executor.
- Two CPU threads are requested.
- The model produces a low-resolution enhancement map.
- The map is interpolated onto the original image, preserving its full
  resolution and original fine detail.
- AI inference failure falls back to the deterministic natural enhancer.
- The original captured JPEG remains unchanged.
- GPU acceleration is not assumed or advertised.
- Runtime compatibility, model output quality, memory use and inference
  time must be tested on the actual Infinix Hot 10i before release.
