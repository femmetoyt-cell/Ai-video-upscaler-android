package com.femmetoyt.videoupscaler

import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * Offline video pipeline: decode frames with FFmpeg, enhance every frame with
 * Real-ESRGAN NCNN, then re-encode video and copy the source audio stream.
 */
internal class AiVideoProcessor(private val context: Context) {
    interface Callback {
        fun onStatus(message: String)

        fun onComplete(message: String)
    }

    private val worker = Executors.newSingleThreadExecutor()

    fun start(
        source: Uri,
        destination: Uri,
        callback: Callback,
    ) {
        worker.execute {
            try {
                process(source, destination, callback)
            } catch (error: Exception) {
                callback.onComplete("Processing failed: ${error.message ?: "unknown error"}")
            }
        }
    }

    private fun process(
        source: Uri,
        destination: Uri,
        callback: Callback,
    ) {
        val work = File(context.cacheDir, "ai-video-${System.currentTimeMillis()}").apply { mkdirs() }
        val input = File(work, "source.mp4")
        val framesIn = File(work, "frames-in").apply { mkdirs() }
        val framesOut = File(work, "frames-ai").apply { mkdirs() }
        val encoded = File(work, "upscaled.mp4")

        try {
            callback.onStatus("Copying source video…")
            context.contentResolver.openInputStream(source)?.use { inputStream ->
                FileOutputStream(input).use { output -> inputStream.copyTo(output) }
            } ?: error("Could not read the selected video.")

            check(input.length() > 0L) { "The selected video is empty." }
            val availableBytes = StatFs(context.cacheDir.absolutePath).availableBytes
            val requiredBytes = input.length() * 8L + 512L * 1024L * 1024L
            check(availableBytes >= requiredBytes) {
                "Not enough free storage for frame processing. Free up space and try again."
            }

            callback.onStatus("Checking video frame rate…")
            val frameRate = probeFrameRate(input)
            callback.onStatus("Preparing the on-device AI engine…")
            val runtime =
                RealEsrganAssets(context).ensureInstalled { percent ->
                    callback.onStatus("Downloading AI engine and models: $percent% (one-time, about 189 MB)…")
                }

            callback.onStatus("Extracting video frames…")
            val extractCommand = "-hide_banner -y -i ${quote(input)} -map 0:v:0 -vsync 0 -q:v 2 ${quote(File(framesIn, "frame-%08d.jpg"))}"
            executeFfmpeg(extractCommand, "Could not decode the source video.")

            val frameCount = framesIn.listFiles()?.count { it.isFile && it.extension.equals("jpg", true) } ?: 0
            check(frameCount > 0) { "No video frames could be extracted." }

            callback.onStatus("Running Real-ESRGAN on $frameCount frames…")
            var exitCode = runRealEsrgan(runtime, framesIn, framesOut, useGpu = true)
            if (exitCode != 0) {
                framesOut.listFiles()?.forEach { it.delete() }
                callback.onStatus("GPU inference was unavailable. Retrying with CPU…")
                exitCode = runRealEsrgan(runtime, framesIn, framesOut, useGpu = false)
            }
            check(exitCode == 0) { "Real-ESRGAN failed on this device (exit code $exitCode)." }

            val enhancedCount = framesOut.listFiles()?.count { it.isFile && it.extension.equals("jpg", true) } ?: 0
            check(enhancedCount == frameCount) {
                "AI processing returned $enhancedCount of $frameCount frames."
            }

            callback.onStatus("Rebuilding video and preserving original audio…")
            val frameSequence = quote(File(framesOut, "frame-%08d.jpg"))
            val videoAndAudioCopy = "-hide_banner -y -framerate $frameRate -i $frameSequence -i ${quote(
                input,
            )} -map 0:v:0 -map 1:a? -c:v h264_mediacodec -b:v 24M -c:a copy -shortest -movflags +faststart ${quote(encoded)}"
            var encodeSession = FFmpegKit.execute(videoAndAudioCopy)
            if (!ReturnCode.isSuccess(encodeSession.returnCode)) {
                encoded.delete()
                val videoAndAac = "-hide_banner -y -framerate $frameRate -i $frameSequence -i ${quote(
                    input,
                )} -map 0:v:0 -map 1:a? -c:v h264_mediacodec -b:v 24M -c:a aac -b:a 192k -shortest -movflags +faststart ${quote(encoded)}"
                encodeSession = FFmpegKit.execute(videoAndAac)
            }
            if (!ReturnCode.isSuccess(encodeSession.returnCode)) {
                encoded.delete()
                val softwareFallback = "-hide_banner -y -framerate $frameRate -i $frameSequence -i ${quote(
                    input,
                )} -map 0:v:0 -map 1:a? -c:v mpeg4 -q:v 2 -c:a aac -b:a 192k -shortest -movflags +faststart ${quote(encoded)}"
                encodeSession = FFmpegKit.execute(softwareFallback)
            }
            check(ReturnCode.isSuccess(encodeSession.returnCode) && encoded.exists() && encoded.length() > 0) {
                "Video encoding failed: ${encodeSession.failStackTrace ?: encodeSession.allLogsAsString.takeLast(600)}"
            }

            callback.onStatus("Saving upscaled MP4…")
            context.contentResolver.openOutputStream(destination, "w")?.use { output ->
                encoded.inputStream().use { sourceStream -> sourceStream.copyTo(output) }
            } ?: error("Could not open the selected export location.")
            callback.onComplete("AI upscaling complete. The MP4 was saved.")
        } finally {
            work.deleteRecursively()
        }
    }

    private fun probeFrameRate(input: File): String {
        val command = "-v error -select_streams v:0 -show_entries stream=avg_frame_rate -of default=noprint_wrappers=1:nokey=1 ${quote(
            input,
        )}"
        val output = FFprobeKit.execute(command).output.trim().lineSequence().firstOrNull().orEmpty()
        val parts = output.split('/')
        if (parts.size == 2) {
            val numerator = parts[0].toLongOrNull() ?: 0L
            val denominator = parts[1].toLongOrNull() ?: 0L
            if (numerator > 0 && denominator > 0) return "$numerator/$denominator"
        }
        return "30/1"
    }

    private fun executeFfmpeg(
        command: String,
        failure: String,
    ) {
        val session = FFmpegKit.execute(command)
        check(ReturnCode.isSuccess(session.returnCode)) {
            "$failure ${session.failStackTrace ?: session.allLogsAsString.takeLast(500)}"
        }
    }

    private fun runRealEsrgan(
        runtime: RealEsrganAssets.RuntimeFiles,
        inputDirectory: File,
        outputDirectory: File,
        useGpu: Boolean,
    ): Int {
        val command =
            listOf(
                runtime.executable.absolutePath,
                "-i", inputDirectory.absolutePath,
                "-o", outputDirectory.absolutePath,
                "-s", "4",
                "-t", "128",
                "-m", runtime.modelDirectory.absolutePath,
                "-g", if (useGpu) "0" else "-1",
            )
        val builder =
            ProcessBuilder(command)
                .directory(runtime.libraryDirectory)
                .redirectErrorStream(true)
        builder.environment()["LD_LIBRARY_PATH"] = runtime.libraryDirectory.absolutePath
        val process = builder.start()
        process.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { /* Drain native output to prevent the process pipe filling. */ }
        }
        return process.waitFor()
    }

    private fun quote(file: File): String = "'" + file.absolutePath.replace("'", "'\\''") + "'"
}
