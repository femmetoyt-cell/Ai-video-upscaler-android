import java.io.File
import java.net.URL
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jlleitschuh.gradle.ktlint")
}

val prepareRealEsrganNativeRuntime by tasks.registering {
    val runtimeDir = layout.buildDirectory.dir("generated/realsr-jni/arm64-v8a")
    outputs.dir(runtimeDir)
    outputs.upToDateWhen {
        val dir = runtimeDir.get().asFile
        listOf("librealsr-ncnn.so", "libncnn.so", "libomp.so", "libc++_shared.so")
            .all { File(dir, it).isFile }
    }
    doLast {
        val dir = runtimeDir.get().asFile
        dir.mkdirs()
        val archive = layout.buildDirectory.file("downloads/realsr-assets-1.11.1.zip").get().asFile
        archive.parentFile.mkdirs()
        if (!archive.isFile || archive.length() < 170_000_000L) {
            archive.delete()
            val connection = URL(
                "https://github.com/tumuyan/RealSR-NCNN-Android/releases/download/1.11.1/assets.zip",
            ).openConnection()
            connection.connectTimeout = 30_000
            connection.readTimeout = 180_000
            connection.getInputStream().use { input ->
                archive.outputStream().use { output -> input.copyTo(output) }
            }
        }

        val wanted = setOf("realsr-ncnn", "libncnn.so", "libomp.so", "libc++_shared.so")
        val found = mutableSetOf<String>()
        ZipFile(archive).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (!entry.isDirectory) {
                    val basename = entry.name.substringAfterLast('/').substringAfterLast('\\')
                    val hasAbiDirectory = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
                        .any { entry.name.contains(it) }
                    val isArm64Entry = entry.name.contains("arm64-v8a") || !hasAbiDirectory
                    if (isArm64Entry && basename in wanted && basename !in found) {
                        val targetName = if (basename == "realsr-ncnn") "librealsr-ncnn.so" else basename
                        zip.getInputStream(entry).use { input ->
                            java.io.File(dir, targetName).outputStream().use { output -> input.copyTo(output) }
                        }
                        found += basename
                    }
                }
            }
        }
        check(found == wanted) { "Real-ESRGAN ARM64 runtime is incomplete. Found: $found" }
    }
}

android {
    namespace = "com.femmetoyt.videoupscaler"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.femmetoyt.videoupscaler"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    sourceSets.getByName("main").jniLibs.srcDir(layout.buildDirectory.dir("generated/realsr-jni"))

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }
}

tasks.configureEach {
    if (name.startsWith("merge") && (name.endsWith("JniLibFolders") || name.endsWith("NativeLibs"))) {
        dependsOn(prepareRealEsrganNativeRuntime)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.9")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
