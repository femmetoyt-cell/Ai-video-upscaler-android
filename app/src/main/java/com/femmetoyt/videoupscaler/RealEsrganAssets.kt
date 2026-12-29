package com.femmetoyt.videoupscaler

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Installs the ARM64 Real-ESRGAN NCNN runtime into private app storage.
 * The upstream archive is downloaded once; inference is then fully offline.
 */
internal class RealEsrganAssets(private val context: Context) {
    companion object {
        const val DOWNLOAD_URL =
            "https://github.com/tumuyan/RealSR-NCNN-Android/releases/download/1.11.1/assets.zip"
        const val ARCHIVE_SIZE_BYTES = 188_851_709L
    }

    data class RuntimeFiles(
        val executable: File,
        val libraryDirectory: File,
        val modelDirectory: File,
    )

    fun ensureInstalled(onDownloadProgress: (Int) -> Unit): RuntimeFiles {
        val root = File(context.filesDir, "realsr-runtime")
        // Android 10+ blocks exec() for downloaded files under writable app storage.
        // The executable and its dependencies are packaged in jniLibs and extracted
        // by PackageManager into this read-only native library directory.
        val nativeDirectory = File(context.applicationInfo.nativeLibraryDir)
        val executable = File(nativeDirectory, "librealsr-ncnn.so")
        val modelDirectory = File(root, "models-Real-ESRGAN")
        val modelParam = File(modelDirectory, "x4.param")
        val modelWeights = File(modelDirectory, "x4.bin")
        val libraries = listOf("libncnn.so", "libomp.so", "libc++_shared.so").map { File(nativeDirectory, it) }

        check(executable.isFile && executable.canExecute() && libraries.all { it.isFile }) {
            "The packaged ARM64 AI runtime is missing. Reinstall the latest app build."
        }
        if (modelParam.exists() && modelWeights.exists()) {
            return RuntimeFiles(executable, nativeDirectory, modelDirectory)
        }

        root.deleteRecursively()
        root.mkdirs()
        val archive = File(context.cacheDir, "realsr-assets-1.11.1.zip")
        downloadArchive(archive, onDownloadProgress)
        extractRuntime(archive, root)
        archive.delete()

        check(modelParam.exists() && modelWeights.exists()) { "The Real-ESRGAN x4 model files are missing." }
        return RuntimeFiles(executable, nativeDirectory, modelDirectory)
    }

    private fun downloadArchive(
        destination: File,
        onProgress: (Int) -> Unit,
    ) {
        if (destination.exists() && destination.length() == ARCHIVE_SIZE_BYTES) return
        destination.delete()
        val connection =
            (URL(DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 120_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AI-Video-Upscaler-Android")
            }
        try {
            connection.connect()
            check(connection.responseCode in 200..299) {
                "AI package download failed (HTTP ${connection.responseCode})."
            }
            val expected = connection.contentLengthLong.takeIf { it > 0 } ?: ARCHIVE_SIZE_BYTES
            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    var count: Int
                    var lastProgress = -1
                    while (input.read(buffer).also { count = it } != -1) {
                        output.write(buffer, 0, count)
                        total += count
                        val progress = ((total * 100) / expected).toInt().coerceIn(0, 100)
                        if (progress != lastProgress) {
                            lastProgress = progress
                            onProgress(progress)
                        }
                    }
                    output.fd.sync()
                }
            }
            check(destination.length() > ARCHIVE_SIZE_BYTES * 9 / 10) {
                "The AI package download was incomplete. Please retry on a stable connection."
            }
        } catch (error: Exception) {
            destination.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun extractRuntime(
        archive: File,
        destination: File,
    ) {
        val modelDirectory = File(destination, "models-Real-ESRGAN").apply { mkdirs() }
        ZipInputStream(BufferedInputStream(archive.inputStream())).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalized = entry.name.replace('\\', '/')
                    val basename = normalized.substringAfterLast('/')
                    val target =
                        when {
                            normalized.endsWith("models-Real-ESRGAN/x4.param") ->
                                File(modelDirectory, "x4.param")
                            normalized.endsWith("models-Real-ESRGAN/x4.bin") ->
                                File(modelDirectory, "x4.bin")
                            else -> null
                        }
                    if (target != null && !target.exists()) {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { output -> zip.copyTo(output) }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }
}
