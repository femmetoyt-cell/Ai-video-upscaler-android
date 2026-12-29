package com.femmetoyt.videoupscaler

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B0D12)) {
                    UpscalerHome(fileNameFor = { uri -> displayName(uri) })
                }
            }
        }
    }

    private fun displayName(uri: Uri): String {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) return cursor.getString(index)
        }
        return uri.lastPathSegment ?: "Selected video"
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun UpscalerHome(fileNameFor: (Uri) -> String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val selectedUri = remember { mutableStateOf<Uri?>(null) }
    val selectedName = remember { mutableStateOf<String?>(null) }
    val status = remember { mutableStateOf("Choose a video to begin.") }
    val isExporting = remember { mutableStateOf(false) }

    val exportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { destination ->
        val source = selectedUri.value
        if (destination != null && source != null) {
            isExporting.value = true
            status.value = "Preparing video…"
            exportResizedVideo(context, source, destination) { message ->
                status.value = message
                isExporting.value = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedUri.value = uri
        selectedName.value = uri?.let(fileNameFor)
        status.value = if (uri == null) "No video selected." else "Ready to export."
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("VIDEO UPSCALER", color = Color(0xFF9BA8C2), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text("More detail.\nLocally processed.", color = Color(0xFFF3F5FA), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
            Text("On-device video resizing and MP4 export.", color = Color(0xFFA6ADBB), style = MaterialTheme.typography.bodyMedium)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171B25))
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("SOURCE VIDEO", color = Color(0xFFB9C2D4), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    androidx.compose.material3.Icon(Icons.Default.Movie, contentDescription = null, tint = Color(0xFF9C8CFF))
                }
                Box(
                    modifier = Modifier.fillMaxWidth().height(150.dp).background(Color(0xFF10131B), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedName.value == null) {
                        Text("Choose a video to begin", color = Color(0xFF8992A3))
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("VIDEO SELECTED", color = Color(0xFF9C8CFF), style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(selectedName.value.orEmpty(), color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Button(onClick = { picker.launch("video/*") }, modifier = Modifier.fillMaxWidth(), enabled = !isExporting.value) {
                    androidx.compose.material3.Icon(Icons.Default.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedUri.value == null) "Select video" else "Change video")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171B25))
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("EXPORT", color = Color(0xFFB9C2D4), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                SettingRow("Processing", "On-device")
                Divider(color = Color(0xFF303746))
                SettingRow("Resize", "Up to 2×")
                Divider(color = Color(0xFF303746))
                SettingRow("Container", "MP4")
                Divider(color = Color(0xFF303746))
                SettingRow("Audio", "Preserved when supported")
            }
        }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { exportPicker.launch("upscaled-video.mp4") },
            enabled = selectedUri.value != null && !isExporting.value,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isExporting.value) "Processing…" else "Export MP4")
        }
        Text(status.value, color = Color(0xFFA6ADBB), style = MaterialTheme.typography.bodySmall)
        Text(
            "Current build uses standard video scaling, not AI super-resolution. The NCNN/Real-ESRGAN model is still being integrated.",
            color = Color(0xFF7F899B),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@OptIn(UnstableApi::class)
private fun exportResizedVideo(
    context: Context,
    source: Uri,
    destination: Uri,
    onFinished: (String) -> Unit
) {
    val retriever = MediaMetadataRetriever()
    val tempFile = File(context.cacheDir, "video-upscale-${System.currentTimeMillis()}.mp4")
    try {
        retriever.setDataSource(context, source)
        val sourceWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            ?: error("Could not read video width.")
        val sourceHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            ?: error("Could not read video height.")
        val longest = maxOf(sourceWidth, sourceHeight)
        val scale = minOf(2f, 3840f / longest.toFloat())
        val outputWidth = ((sourceWidth * scale).toInt() / 2) * 2
        val outputHeight = ((sourceHeight * scale).toInt() / 2) * 2
        retriever.release()

        val effects = Effects(
            emptyList(),
            listOf(Presentation.createForWidthAndHeight(outputWidth.coerceAtLeast(2), outputHeight.coerceAtLeast(2), Presentation.LAYOUT_SCALE_TO_FIT))
        )
        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(source)).setEffects(effects).build()
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: androidx.media3.transformer.Composition, exportResult: ExportResult) {
                    try {
                        val input = tempFile.inputStream()
                        val output = context.contentResolver.openOutputStream(destination, "w")
                            ?: error("Could not open the selected export location.")
                        input.use { sourceStream -> output.use { destinationStream -> sourceStream.copyTo(destinationStream) } }
                        tempFile.delete()
                        onFinished("Export complete. MP4 saved.")
                    } catch (exception: Exception) {
                        tempFile.delete()
                        onFinished("Export could not be saved: ${exception.message ?: "unknown error"}")
                    }
                }

                override fun onError(
                    composition: androidx.media3.transformer.Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    tempFile.delete()
                    onFinished("Export failed: ${exportException.message ?: "unsupported video"}")
                }
            })
            .build()
        transformer.start(editedItem, tempFile.absolutePath)
    } catch (exception: Exception) {
        try { retriever.release() } catch (_: Exception) { }
        tempFile.delete()
        onFinished("Could not start export: ${exception.message ?: "unsupported video"}")
    }
}

@Composable
private fun SettingRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color(0xFF929BAD), style = MaterialTheme.typography.bodyMedium)
        Text(value, color = Color(0xFFE7EAF1), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
