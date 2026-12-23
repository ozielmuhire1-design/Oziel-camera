# Oziel Camera — Implementation Plan

## 1. Product Vision
Build a lightweight Android camera that produces natural,
high-quality photographs using available camera hardware
and carefully validated computational photography.

## 2. Target Device
- Infinix Hot 10i
- Android 11
- ARM32 (armeabi-v7a) compatibility required
- Limited RAM and storage

## 3. Core Principles
1. Preserve original full-resolution photographs.
2. Never alter identity, facial structure or skin tone.
3. Never invent details absent from the captured scene.
4. Prefer native camera hardware processing.
5. Run image processing off the main thread.
6. Avoid unnecessary bitmap copies.
7. AI enhancement must be optional and safely fall back.
8. Never claim unsupported camera capabilities.

## 4. Architecture

### Camera Layer
- CameraX Preview and ImageCapture
- Lifecycle-safe camera binding
- Front and rear camera selection
- Flash capability detection
- Tap-to-focus and focus indicator
- Exposure compensation
- Zoom controls
- Capture timer
- Camera capability detection

### User Interface Layer
- Camera preview
- Focus indicator
- Grid overlay
- Capture controls
- Exposure and zoom controls
- Camera settings
- Capture status and error messages

### Image Processing Layer
- Preserve original JPEG
- Inspect image dimensions and metadata
- Memory-conscious processing
- Natural color handling
- Optional enhancement pipeline
- Safe processing fallback

### AI Layer
- Experimental Zero-DCE model
- Validate model input and output
- Validate ARM32 runtime compatibility
- Validate CPU and GPU delegate support
- Process only when memory permits
- Never block camera capture
- Never replace original with a 512x512 result

### Storage Layer
- Save original photographs
- Use MediaStore
- Use unique filenames
- Handle failed and interrupted saves
- Avoid unnecessary duplicate files

### Reliability Layer
- Lifecycle-safe camera binding
- Permission handling
- Camera unavailable handling
- Processing cancellation
- Memory pressure handling
- Automated tests

## 5. Implementation Phases
1. Camera controls and interaction.
2. Capture quality and camera capabilities.
3. Image processing architecture.
4. AI compatibility and optional enhancement.
5. Interface, settings and gallery experience.
6. Privacy, testing, documentation and final audit.

## 6. Release Rule
Do not build an APK until all planned implementation,
static checks, dependency reviews and source inspections
are complete.
