package com.silver.player

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player

@Composable
fun PlaybackVoiceCommands(enabled: Boolean, player: Player?) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestPlayer by rememberUpdatedState(player)
    var microphoneGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { microphoneGranted = it }

    LaunchedEffect(enabled) {
        if (enabled && !microphoneGranted) permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    DisposableEffect(enabled, microphoneGranted, lifecycleOwner) {
        if (!enabled || !microphoneGranted || !SpeechRecognizer.isRecognitionAvailable(context)) {
            onDispose { }
        } else {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            val handler = Handler(Looper.getMainLooper())
            var active = false
            var disposed = false
            var recognitionInFlight = false
            lateinit var startListening: () -> Unit
            val restart = Runnable { if (active && !disposed) startListening() }

            fun handleCommand(raw: String) {
                val command = raw.lowercase()
                    .replace("‌", "")
                    .replace(" ", "")
                    .replace("ي", "ی")
                    .replace("ك", "ک")
                    .filter { it.isLetterOrDigit() }
                val current = latestPlayer ?: return
                when {
                    command.contains("بعدی") || command.contains("آهنگبعد") || command.contains("بروبعد") ->
                        if (current.hasNextMediaItem()) current.seekToNextMediaItem()
                    command.contains("قبلی") || command.contains("آهنگقبل") || command.contains("بروقبل") -> {
                        if (current.hasPreviousMediaItem()) current.seekToPreviousMediaItem()
                        else current.seekTo(0L)
                    }
                    listOf("توقف", "قطعپخش", "مکث", "وایسا", "استپ").any(command::contains) ->
                        current.pause()
                    listOf("ادامه", "پخشکن", "شروعپخش", "راهاندازیپخش").any(command::contains) ->
                        current.play()
                    (command.contains("صدا") || command.contains("ولوم") || command.contains("بلندی")) &&
                        (command.contains("زیاد") || command.contains("بیشتر") || command.contains("بلندتر") || command.contains("بالا")) -> {
                        (context.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager)
                            ?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    }
                    (command.contains("صدا") || command.contains("ولوم") || command.contains("بلندی")) &&
                        (command.contains("کم") || command.contains("پایین") || command.contains("آرومتر") || command.contains("کمتر")) -> {
                        (context.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager)
                            ?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    }
                }
            }

            startListening = {
                if (active && !disposed && !recognitionInFlight) {
                    runCatching {
                        recognitionInFlight = true
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                        }
                        recognizer.startListening(intent)
                    }.onFailure {
                        recognitionInFlight = false
                        if (active && !disposed) handler.postDelayed(restart, 1200)
                    }
                }
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    recognitionInFlight = false
                    if (active && !disposed) {
                        val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500L else 900L
                        handler.removeCallbacks(restart)
                        handler.postDelayed(restart, delay)
                    }
                }
                override fun onResults(results: Bundle?) {
                    recognitionInFlight = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) handleCommand(spoken)
                    if (active && !disposed) {
                        handler.removeCallbacks(restart)
                        handler.postDelayed(restart, 650)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        active = true
                        handler.removeCallbacks(restart)
                        startListening()
                    }
                    Lifecycle.Event.ON_STOP -> {
                        active = false
                        handler.removeCallbacks(restart)
                        recognitionInFlight = false
                        runCatching { recognizer.cancel() }
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                active = true
                startListening()
            }
            onDispose {
                disposed = true
                active = false
                handler.removeCallbacks(restart)
                lifecycleOwner.lifecycle.removeObserver(observer)
                runCatching { recognizer.cancel(); recognizer.destroy() }
            }
        }
    }
}
