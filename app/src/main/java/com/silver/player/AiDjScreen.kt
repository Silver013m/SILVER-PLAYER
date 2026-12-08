package com.silver.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AiDjScreen(
    songCount: Int,
    favoriteCount: Int,
    onSurprise: () -> Unit,
    onMoodMix: (String) -> Unit,
    onNightMode: () -> Unit
) {
    val purple = Color(0xFFB44CFF)
    val blue = Color(0xFF36CFFF)
    val muted = Color(0xFF9995AA)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171522))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(Color(0xFF40205F), Color(0xFF142D49))))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = blue, modifier = Modifier.size(34.dp))
                    Text("SILVER AI DJ", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                    Text("Your personal music selector", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
                    Text("$songCount songs • $favoriteCount favorites", color = blue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Button(
            onClick = onSurprise,
            modifier = Modifier.fillMaxWidth().height(62.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = purple)
        ) {
            Icon(Icons.Default.Shuffle, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text("SURPRISE ME", fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        }

        Text("CHOOSE YOUR MOOD", color = blue, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)

        MoodCard("Calm & Relax", "Soft, peaceful listening", "calm", onMoodMix, muted)
        MoodCard("Energetic", "Bring up the energy", "energetic", onMoodMix, Color(0xFFFFB44C))
        MoodCard("Romantic", "A warmer, softer selection", "romantic", onMoodMix, Color(0xFFFF6B9A))
        MoodCard("Sad & Deep", "For quiet, emotional moments", "sad", onMoodMix, Color(0xFF8C9EFF))
        MoodCard("Epic", "Big, dramatic atmosphere", "epic", onMoodMix, purple)

        OutlinedButton(
            onClick = onNightMode,
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = blue)
        ) {
            Icon(Icons.Default.Bedtime, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("NIGHT MODE")
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Favorite, contentDescription = null, tint = purple, modifier = Modifier.size(17.dp))
            Text("Picks are made on your device from your library and favorites. No account needed.", color = muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun MoodCard(
    title: String,
    subtitle: String,
    mood: String,
    onMoodMix: (String) -> Unit,
    accent: Color
) {
    Card(
        onClick = { onMoodMix(mood) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF171522))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(42.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Color(0xFF9995AA), fontSize = 11.sp)
            }
            Icon(Icons.Default.FlashOn, contentDescription = null, tint = accent)
        }
    }
}
