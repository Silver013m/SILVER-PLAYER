package com.silver.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

@Composable
fun SilverVoiceAssistant(
    accent: Color,
    isLightTheme: Boolean,
    onCommand: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val latestCommand by rememberUpdatedState(onCommand)
    val latestClose by rememberUpdatedState(onClose)
    var listening by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("در حال آماده‌سازی دستیار صوتی…") }
    var transcript by remember { mutableStateOf("") }
    var permissionDenied by remember { mutableStateOf(false) }
    val recognizerAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    val recognizer = remember {
        if (recognizerAvailable) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val listeningState by rememberUpdatedState(listening)

    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "فرمان خود را بگویید")
        }
    }

    fun beginListening() {
        val engine = recognizer
        if (engine == null) {
            status = "سرویس تشخیص گفتار روی دستگاه در دسترس نیست."
            listening = false
            return
        }
        runCatching {
            engine.startListening(speechIntent)
            listening = true
            status = "در حال گوش‌دادن…"
        }.onFailure {
            status = "شروع تشخیص صدا ناموفق بود. دوباره تلاش کنید."
            listening = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) beginListening() else {
            permissionDenied = true
            status = "برای استفاده از دستیار، مجوز میکروفون لازم است."
        }
    }

    LaunchedEffect(Unit) {
        if (!recognizerAvailable) {
            status = "سرویس تشخیص گفتار روی دستگاه پیدا نشد."
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            beginListening()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(recognizer) {
        if (recognizer != null) {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status = "آماده‌ام؛ صحبت کنید." }
                override fun onBeginningOfSpeech() { status = "صدای شما دریافت شد…" }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status = "در حال پردازش فرمان…" }
                override fun onError(error: Int) {
                    if (listeningState) {
                        status = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "صدایی تشخیص داده نشد؛ دوباره گوش می‌دهم."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "اتصال سرویس گفتار مشکل دارد؛ در حال تلاش مجدد."
                            else -> "تشخیص گفتار متوقف شد؛ در حال تلاش مجدد."
                        }
                        handler.postDelayed({
                            if (listeningState) runCatching { recognizer.startListening(speechIntent) }
                        }, 900)
                    }
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val heard = matches?.firstOrNull()?.trim().orEmpty()
                    if (heard.isNotBlank()) {
                        transcript = heard
                        latestCommand(heard)
                        status = "فرمان دریافت شد؛ آمادهٔ فرمان بعدی هستم."
                    }
                    if (listeningState) {
                        handler.postDelayed({
                            if (listeningState) runCatching { recognizer.startListening(speechIntent) }
                        }, 650)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!partial.isNullOrBlank()) transcript = partial
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        onDispose {
            handler.removeCallbacksAndMessages(null)
            runCatching { recognizer?.cancel() }
            runCatching { recognizer?.destroy() }
        }
    }

    val surface = if (isLightTheme) Color(0xFFF5F6F8) else Color(0xFF151A1F)
    val primaryText = if (isLightTheme) Color(0xFF202431) else Color.White
    val secondaryText = if (isLightTheme) Color(0xFF687080) else Color(0xFF9AA4AE)

    AlertDialog(
        onDismissRequest = {
            listening = false
            runCatching { recognizer?.cancel() }
            latestClose()
        },
        containerColor = surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = accent)
                Text("  SILVER VOICE", color = primaryText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    listening = false
                    runCatching { recognizer?.cancel() }
                    latestClose()
                }) { Icon(Icons.Default.Close, contentDescription = "Close", tint = secondaryText) }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = accent.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            if (listening) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(status, color = primaryText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Text("آخرین فرمان", color = secondaryText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(transcript.ifBlank { "هنوز فرمانی دریافت نشده است." }, color = primaryText, fontSize = 15.sp)
                if (permissionDenied) {
                    Text("مجوز میکروفون را از تنظیمات برنامه فعال کنید.", color = secondaryText, fontSize = 11.sp)
                }
                Text(
                    "نمونه: «آهنگ بعدی»، «مکث»، «صدای بیشتر»، «پخش [نام آهنگ]» یا «جستجو [نام خواننده]».",
                    color = secondaryText,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (listening) {
                        listening = false
                        runCatching { recognizer?.cancel() }
                        status = "شنود متوقف شد."
                    } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        beginListening()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF101418))
            ) {
                Icon(if (listening) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = null)
                Text(if (listening) "توقف شنود" else "شروع شنود")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = {
                listening = false
                runCatching { recognizer?.cancel() }
                latestClose()
            }) { Text("بستن", color = primaryText) }
        }
    )
}
