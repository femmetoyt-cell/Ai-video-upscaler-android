# AI Video Upscaler for Android

An offline-first Android video super-resolution app. It uses Real-ESRGAN with NCNN for frame-by-frame AI enhancement, with FFmpeg handling video decode, re-encoding, and audio muxing.

## Current implementation

- Kotlin + Jetpack Compose Android app.
- Android system video picker and MP4 export destination.
- First-run installer downloads the upstream RealSR-NCNN Android runtime/model archive (about 189 MB) into private app storage.
- Runtime installer extracts the ARM64 Real-ESRGAN x4 model, NCNN executable, and required shared libraries.
- FFmpeg extracts source frames; Real-ESRGAN enhances frames individually using tiled inference.
- GPU inference is attempted first, with CPU fallback.
- FFmpeg rebuilds the MP4 and maps the original audio stream; AAC fallback is used if the source audio cannot be muxed directly.
- Processing runs locally. After the one-time runtime download, the AI pipeline works offline.

## Current constraints

- The bundled Real-ESRGAN model is 4×. High-resolution sources can produce very large intermediate frame sets and long processing times.
- The app checks available cache storage before extracting frames.
- The initial runtime download is approximately 189 MB.
- The current pipeline rebuilds the video at its average frame rate; variable-frame-rate timing, subtitles, HDR metadata, and multiple audio tracks are not yet preserved.
- Device-specific GPU driver support varies. The pipeline falls back to CPU inference if NCNN GPU inference fails.

## Build

JDK 17 and Android SDK 35 are required.

```bash
gradle assembleDebug
```

GitHub Actions builds a debug APK on pushes and pull requests.

## Third-party components

- RealSR-NCNN-Android / Real-ESRGAN NCNN runtime and model assets: https://github.com/tumuyan/RealSR-NCNN-Android
- FFmpegKit maintained Android distribution: https://github.com/ffmpegkit-maintained/ffmpeg

Review upstream licenses and notices before redistributing release builds.
