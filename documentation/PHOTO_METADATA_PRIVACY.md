# Oziel Camera — Photo Metadata Privacy

## Original photographs
The original camera JPEG is preserved without intentional metadata modification.

## Enhanced photographs
Enhanced copies may preserve non-location EXIF information, including:
- Image orientation
- Capture date and time
- Camera make and model
- Exposure and lens information

GPS coordinates must not be copied into enhanced photographs by default.

## Location permissions
The app must not request location permission unless a clearly explained,
user-controlled location-tagging feature is deliberately implemented.

## Important limitation
Removing GPS from an enhanced copy does not remove GPS metadata from
the original photograph. The original remains unchanged.

## Verification requirement
Before release, inspect a sample enhanced JPEG and confirm that its EXIF
metadata contains no GPS latitude, longitude, altitude, or GPS timestamp.
