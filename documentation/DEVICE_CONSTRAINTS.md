# Oziel Camera — Device Constraints

## Target Device
Infinix Hot 10i, model PR652B.

## Known Environment
- Android 11
- ARM32 architecture
- Approximately 1.8 GB total RAM
- Approximately 530 MB available RAM at last check
- Approximately 1.9 GB free storage at last check

These measurements are snapshots and may change.

## Engineering Requirements
1. Do not assume every CameraX feature is supported.
2. Query camera capabilities at runtime.
3. Avoid loading full-resolution images into multiple Bitmaps.
4. Keep image processing off the UI thread.
5. Release camera and image-processing resources.
6. Keep AI optional and disable it when memory is insufficient.
7. Validate native library ABI support before adding AI dependencies.
8. Preserve original JPEG files independently of enhancement.
9. Avoid large downloads and local builds on the phone.
10. Perform the final Android build in GitHub Actions.

## AI Model
Zero-DCE is an experimental low-light enhancement model.
Its 512x512 output is not a replacement for a full-resolution
camera photograph. Runtime compatibility and performance on
the target device remain unverified.
