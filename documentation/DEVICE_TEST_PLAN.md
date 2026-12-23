# Oziel Camera — Device Test Plan

## 1. Test Environment
- Primary device: Infinix Hot 10i (PR652B)
- Android version: Android 11
- Architecture: ARM32 (armeabi-v7a)
- Available memory: Limited
- Camera framework: CameraX
- Minimum Android version: 6.0 (API 23)
- Target SDK: 35

## 2. Camera Operation
- [ ] App opens without crashing.
- [ ] Rear camera starts successfully.
- [ ] Front camera starts successfully when available.
- [ ] Switching cameras works repeatedly.
- [ ] Preview orientation matches device orientation.
- [ ] Preview remains stable after screen lock and unlock.
- [ ] Camera resources are released when the app closes.

## 3. Capture Quality
- [ ] Capture produces a readable JPEG.
- [ ] Original photo is saved before enhancement.
- [ ] Original photo is never overwritten.
- [ ] Image orientation is correct.
- [ ] Image dimensions are preserved.
- [ ] Indoor and outdoor exposure is acceptable.
- [ ] Flash OFF, AUTO and ON behave correctly where supported.
- [ ] Tap-to-focus works where supported.
- [ ] Zoom stays within camera-supported limits.
- [ ] Exposure compensation behaves correctly where supported.

## 4. Photo Processing
- [ ] Processing runs away from the main UI thread.
- [ ] Processing does not block another camera preview.
- [ ] Enhancement produces a separate JPEG.
- [ ] Enhancement failure preserves the original photo.
- [ ] Unsupported image formats fail safely.
- [ ] Large images do not cause application crashes.
- [ ] Bitmap memory is released after processing.
- [ ] Processing does not create duplicate enhanced images.
- [ ] Enhanced photos retain correct orientation.
- [ ] GPS metadata is excluded from enhanced copies by default.

## 5. Storage and Permissions
- [ ] Camera permission is requested when needed.
- [ ] Denied permission is handled without crashing.
- [ ] Photos are saved under Pictures/Oziel Camera.
- [ ] MediaStore entries are finalized correctly.
- [ ] Failed saves do not leave incomplete media entries.
- [ ] Storage errors are communicated clearly.
- [ ] Android 6–9 storage permission behavior is verified.
- [ ] Android 10 and newer scoped storage behavior is verified.

## 6. Controls and User Experience
- [ ] Capture button prevents duplicate captures.
- [ ] Capture timer starts and cancels correctly.
- [ ] Focus indicator appears and disappears correctly.
- [ ] Zoom controls reflect actual camera state.
- [ ] Exposure controls reflect actual camera state.
- [ ] Unsupported flash controls are disabled.
- [ ] Status messages reflect real operation results.
- [ ] Gallery action opens the intended photo-selection experience.

## 7. Reliability and Performance
- [ ] Repeated captures do not cause memory leaks.
- [ ] Repeated camera switching does not crash the app.
- [ ] Backgrounding and reopening the app works.
- [ ] Screen rotation does not break camera operation.
- [ ] Low-memory conditions fail safely.
- [ ] Processing errors do not terminate the camera.
- [ ] No unnecessary background threads remain active.
- [ ] App remains usable on the primary device.

## 8. Release Gates
- [ ] Source code review completed.
- [ ] Manifest and permission audit completed.
- [ ] Dependency and license audit completed.
- [ ] Unit tests added and reviewed.
- [ ] Device test results documented.
- [ ] Documentation updated.
- [ ] Git working tree reviewed.
- [ ] Final source committed and pushed.
- [ ] Only after all gates pass: one final build.
- [ ] Final APK installed and tested on the primary device.

## 9. Important Limitations
- Image quality depends on the physical camera sensor, lens and lighting.
- Software processing cannot guarantee iPhone-equivalent image quality.
- AI enhancement must not be advertised as supported until runtime
  compatibility and output quality are verified on the target device.
- The original captured JPEG must remain available if processing fails.
