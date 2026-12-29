package com.femmetoyt.videoupscaler

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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

@Composable
private fun UpscalerHome(fileNameFor: (Uri) -> String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val selectedUri = remember { mutableStateOf<Uri?>(null) }
    val selectedName = remember { mutableStateOf<String?>(null) }
    val status = remember { mutableStateOf("Choose a video to begin.") }
    val isProcessing = remember { mutableStateOf(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val processor = remember { AiVideoProcessor(context.applicationContext) }

    val exportPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("video/mp4"),
        ) { destination ->
            val source = selectedUri.value
            if (destination != null && source != null) {
                isProcessing.value = true
                status.value = "Starting AI processing…"
                processor.start(
                    source,
                    destination,
                    object : AiVideoProcessor.Callback {
                        override fun onStatus(message: String) {
                            mainHandler.post { status.value = message }
                        }

                        override fun onComplete(message: String) {
                            mainHandler.post {
                                status.value = message
                                isProcessing.value = false
                            }
                        }
                    },
                )
            }
        }

    val picker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent(),
        ) { uri ->
            selectedUri.value = uri
            selectedName.value = uri?.let(fileNameFor)
            status.value = if (uri == null) "No video selected." else "Ready for AI enhancement."
        }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("AI VIDEO UPSCALER", color = Color(0xFF9BA8C2), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(
                "More detail.\nProcessed on-device.",
                color = Color(0xFFF3F5FA),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Real-ESRGAN super-resolution. Your video stays on your device.",
                color = Color(0xFFA6ADBB),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171B25)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "SOURCE VIDEO",
                        color = Color(0xFFB9C2D4),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.weight(1f))
                    androidx.compose.material3.Icon(Icons.Default.Movie, contentDescription = null, tint = Color(0xFF9C8CFF))
                }
                Box(
                    modifier =
                        Modifier.fillMaxWidth().height(150.dp)
                            .background(Color(0xFF10131B), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selectedName.value == null) {
                        Text("Choose a video to begin", color = Color(0xFF8992A3))
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("VIDEO SELECTED", color = Color(0xFF9C8CFF), style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                selectedName.value.orEmpty(),
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Button(
                    onClick = { picker.launch("video/*") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isProcessing.value,
                ) {
                    androidx.compose.material3.Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedUri.value == null) "Select video" else "Change video")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171B25)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "AI ENHANCEMENT",
                        color = Color(0xFFB9C2D4),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.weight(1f))
                    androidx.compose.material3.Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF9C8CFF))
                }
                SettingRow("AI model", "Real-ESRGAN x4")
                HorizontalHorizontalDivider(color = Color(0xFF303746))
                SettingRow("Inference", "NCNN · GPU / CPU fallback")
                HorizontalDivider(color = Color(0xFF303746))
                SettingRow("Output", "Up to 4× resolution")
                HorizontalDivider(color = Color(0xFF303746))
                SettingRow("Audio", "Original audio copied")
                HorizontalDivider(color = Color(0xFF303746))
                SettingRow("Privacy", "On-device processing")
            }
        }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { exportPicker.launch("ai-upscaled-video.mp4") },
            enabled = selectedUri.value != null && !isProcessing.value,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (isProcessing.value) "Processing…" else "AI upscale and export")
        }
        Text(status.value, color = Color(0xFFA6ADBB), style = MaterialTheme.typography.bodySmall)
        Text(
            "First use downloads the AI runtime and model package (about 189 MB). It is stored on your device and works offline afterward.",
            color = Color(0xFF7F899B),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color(0xFF929BAD), style = MaterialTheme.typography.bodyMedium)
        Text(value, color = Color(0xFFE7EAF1), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
