package com.silver.player

import android.media.audiofx.Equalizer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EqualizerScreen(
    audioSessionId: Int,
    onBack: () -> Unit
) {
    val equalizer = remember(audioSessionId) {
        if (audioSessionId > 0) runCatching { Equalizer(0, audioSessionId) }.getOrNull() else null
    }
    DisposableEffect(equalizer) {
        onDispose { runCatching { equalizer?.release() } }
    }
    var isEnabled by remember(equalizer) {
        mutableStateOf(runCatching { equalizer?.enabled == true }.getOrDefault(false))
    }
    var equalizerError by remember(equalizer) { mutableStateOf("") }
    LaunchedEffect(equalizer) {
        if (equalizer != null) {
            runCatching {
                equalizer.enabled = true
                isEnabled = equalizer.enabled
            }.onFailure { equalizerError = it.message ?: "Could not enable the equalizer." }
        }
    }

    val bandCount = equalizer?.numberOfBands?.toInt() ?: 0
    val range = equalizer?.bandLevelRange
    var levels by remember(equalizer) {
        mutableStateOf<List<Float>>(
            if (equalizer != null && range != null) {
                List(bandCount) { index -> equalizer.getBandLevel(index.toShort()).toFloat() }
            } else emptyList()
        )
    }
    var selectedPreset by remember { mutableStateOf("Custom") }
    val presetNames = remember(equalizer) {
        if (equalizer == null) emptyList() else {
            runCatching {
                (0 until equalizer.numberOfPresets.toInt()).map { equalizer.getPresetName(it.toShort()).toString() }
            }.getOrDefault(emptyList())
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column {
                Text("SILVER EQUALIZER", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Tune your sound", color = Color(0xFF9995AA), fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(18.dp))
        if (equalizer == null || range == null || bandCount == 0) {
            Text(
                "The device equalizer is not available for this audio session. Start playing a track and try again.",
                color = Color(0xFFFFB86B)
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("EQUALIZER POWER", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        if (isEnabled) "Audio effects are enabled" else "Audio effects are turned off",
                        color = if (isEnabled) Color(0xFF36CFFF) else Color(0xFFFFB86B),
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = isEnabled,
                    onCheckedChange = { checked ->
                        runCatching {
                            equalizer.enabled = checked
                            isEnabled = equalizer.enabled
                            equalizerError = ""
                        }.onFailure {
                            equalizerError = it.message ?: "The device could not change equalizer power."
                        }
                    }
                )
            }
            if (equalizerError.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(equalizerError, color = Color(0xFFFFB86B), fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            Text("PRESETS", color = Color(0xFF36CFFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedPreset == "Custom",
                    onClick = {
                        selectedPreset = "Custom"
                        for (i in 0 until bandCount) equalizer.setBandLevel(i.toShort(), 0)
                        levels = List(bandCount) { 0f }
                    },
                    label = { Text("Flat") }
                )
                presetNames.forEachIndexed { index, name ->
                    FilterChip(
                        selected = selectedPreset == name,
                        onClick = {
                            runCatching {
                                equalizer.usePreset(index.toShort())
                                levels = List(bandCount) { band -> equalizer.getBandLevel(band.toShort()).toFloat() }
                                selectedPreset = name
                            }
                        },
                        label = { Text(name.replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("FREQUENCY BANDS", color = Color(0xFF36CFFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            levels.forEachIndexed { index, level ->
                val frequency = equalizer.getCenterFreq(index.toShort()) / 1000f
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (frequency >= 1000f) "${"%.1f".format(frequency / 1000f)} kHz" else "${frequency.toInt()} Hz",
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Text("${(level / 100f).let { "%.1f".format(it) }} dB", color = Color(0xFF36CFFF), fontSize = 12.sp)
                    }
                    Slider(
                        value = level,
                        onValueChange = { value ->
                            equalizer.setBandLevel(index.toShort(), value.toInt().toShort())
                            levels = levels.mapIndexed { bandIndex, oldValue -> if (bandIndex == index) value else oldValue }
                            selectedPreset = "Custom"
                        },
                        valueRange = range[0].toFloat()..range[1].toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF36CFFF),
                            activeTrackColor = Color(0xFFB44CFF)
                        )
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        for (i in levels.indices) equalizer.setBandLevel(i.toShort(), 0)
                        levels = List(bandCount) { 0f }
                        selectedPreset = "Custom"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Reset equalizer") }
        }
    }
}
