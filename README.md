# AI Video Upscaler for Android

An offline-first Android video upscaler focused on output quality. The target architecture is native video decode/encode with an on-device super-resolution model; source video and audio should remain local.

## Current status

Project bootstrap. The Android shell and media workflow are being built first. AI inference is not yet implemented, so this repository does not yet produce AI-upscaled output.

## Planned pipeline

1. Select a video using Android's system photo picker.
2. Inspect resolution, frame rate, duration, and available storage.
3. Run frame-by-frame super-resolution on-device, with hardware-aware tiling and memory limits.
4. Re-encode video while preserving audio, rotation, and timestamps.
5. Export MP4 to a user-selected location.

## Build

Open this project in Android Studio with JDK 17 and Android SDK 35, or run:

```bash
./gradlew assembleDebug
```

The GitHub Actions workflow builds the debug APK on pushes and pull requests.
