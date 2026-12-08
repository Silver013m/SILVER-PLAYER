package com.silver.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SoundLabScreen(
    equalizerEnabled: Boolean,
    bands: List<Int>,
    bassBoostEnabled: Boolean,
    bassBoostStrength: Int,
    onEqualizerEnabledChange: (Boolean) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassBoostEnabledChange: (Boolean) -> Unit,
    onBassBoostStrengthChange: (Int) -> Unit,
    onReset: () -> Unit
) {
    val frequencies = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    val accent = Color(0xFFFFC857)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171522)),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("SILVER SOUND LAB", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        Text("Device-supported audio effects", color = Color(0xFF9995AA), fontSize = 11.sp)
                    }
                    TextButton(onClick = onReset) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Text("RESET")
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Equalizer", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Five-band tone controls", color = Color(0xFF9995AA), fontSize = 11.sp)
                    }
                    Switch(checked = equalizerEnabled, onCheckedChange = onEqualizerEnabledChange)
                }
                bands.forEachIndexed { index, value ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(frequencies[index], color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(if (value > 0) "+$value dB" else "$value dB", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = value.toFloat(),
                            onValueChange = { onBandChange(index, it.toInt()) },
                            valueRange = -12f..12f,
                            enabled = equalizerEnabled,
                            steps = 23,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = Color(0xFF494052)
                            )
                        )
                    }
                }
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171522)),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("BASS BOOST", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Low-frequency enhancement", color = Color(0xFF9995AA), fontSize = 11.sp)
                    }
                    Switch(checked = bassBoostEnabled, onCheckedChange = onBassBoostEnabledChange)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Strength", color = Color(0xFF9995AA), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("${bassBoostStrength / 10}%", color = accent, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = bassBoostStrength.toFloat(),
                    onValueChange = { onBassBoostStrengthChange(it.toInt()) },
                    valueRange = 0f..1000f,
                    enabled = bassBoostEnabled,
                    steps = 19,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }
        }
        Text(
            "Audio effects depend on Android device and audio-session support. If an effect is unavailable, playback remains unaffected.",
            color = Color(0xFF9995AA),
            fontSize = 11.sp
        )
    }
}
