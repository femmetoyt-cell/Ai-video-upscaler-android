# AI Video Upscaler for Android

An offline-first Android video processing app. The target is high-quality, frame-by-frame AI super-resolution with all processing performed locally.

## Implemented

- Kotlin + Jetpack Compose Android application.
- System video picker and user-selected MP4 export destination.
- On-device Media3 video processing.
- Resolution resize capped at 3840 pixels on the longest edge.
- MP4 output with audio retained when the source and device encoder support it.
- GitHub Actions debug APK build.

**Important:** the current export path performs standard scaling and video re-encoding. It is not AI super-resolution yet. The Real-ESRGAN/NCNN inference engine and frame-by-frame video integration remain in development.

## Planned AI pipeline

1. Decode source video frames without loading the full video into memory.
2. Run Real-ESRGAN/NCNN inference on each frame, using GPU acceleration where supported and tiled processing for memory control.
3. Re-encode frames while preserving timestamps, rotation, and the original audio track.
4. Export the completed MP4 to the user's selected location.

## Build

Open in Android Studio with JDK 17 and Android SDK 35, or run:

```bash
./gradlew assembleDebug
```

The GitHub Actions workflow builds a debug APK on pushes and pull requests.
