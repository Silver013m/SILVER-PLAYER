package com.silver.player

import android.Manifest
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

@Composable
fun VisualizerScreen(
    playing: Boolean,
    accent: Color,
    audioSessionId: Int = 0,
    themeBackground: Color = Color(0xFF171522),
    primaryText: Color = Color.White,
    secondaryText: Color = Color(0xFF9995AA)
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var liveLevels by remember { mutableStateOf(emptyList<Float>()) }
    var captureError by remember { mutableStateOf("") }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        captureError = if (granted) "" else "Microphone permission is needed by Android to analyze this playback session."
    }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    DisposableEffect(audioSessionId, hasPermission, playing) {
        var effect: Visualizer? = null
        var active = true
        if (audioSessionId > 0 && hasPermission && playing) {
            try {
                val visualizer = Visualizer(audioSessionId)
                visualizer.captureSize = Visualizer.getCaptureSizeRange()[1]
                visualizer.setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            val levels = fft?.let(::calculateFftLevels).orEmpty()
                            mainHandler.post {
                                if (active) liveLevels = levels
                            }
                        }
                    },
                    minOf(Visualizer.getMaxCaptureRate(), 20_000),
                    false,
                    true
                )
                visualizer.enabled = true
                effect = visualizer
                captureError = ""
            } catch (_: SecurityException) {
                captureError = "Android denied audio analysis. Allow microphone access to use live visualization."
            } catch (_: Exception) {
                captureError = "Live audio analysis is unavailable on this device."
            }
        } else {
            liveLevels = emptyList()
        }
        onDispose {
            active = false
            effect?.let {
                try {
                    it.enabled = false
                    it.setDataCaptureListener(null, 0, false, false)
                    it.release()
                } catch (_: Exception) {
                    // The platform may already have released the audio effect.
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = themeBackground.copy(alpha = 0.94f))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("SILVER VISUALIZER", color = primaryText, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text(
                    when {
                        !playing -> "PLAY A SONG TO START"
                        audioSessionId <= 0 -> "AUDIO SESSION UNAVAILABLE"
                        hasPermission -> "LIVE AUDIO ANALYSIS"
                        else -> "PERMISSION REQUIRED"
                    },
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp
                )
                DynamicVisualizer(
                    playing = playing,
                    accent = accent,
                    liveLevels = liveLevels,
                    modifier = Modifier.height(110.dp)
                )
                if (playing && audioSessionId > 0 && !hasPermission) {
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) { Text("ENABLE LIVE VISUALIZER", color = Color.White) }
                }
                if (captureError.isNotBlank()) {
                    Text(captureError, color = secondaryText, fontSize = 11.sp)
                }
            }
        }
        Text(
            "Live frequency bars are read from the player's audio session. Audio data is processed on-device and is not recorded or uploaded.",
            color = secondaryText,
            fontSize = 12.sp
        )
    }
}
