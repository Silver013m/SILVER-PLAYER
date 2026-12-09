package com.silver.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun VisualizerScreen(
    playing: Boolean,
    accent: Color,
    themeBackground: Color = Color(0xFF171522),
    primaryText: Color = Color.White,
    secondaryText: Color = Color(0xFF9995AA)
) {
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
                Text(if (playing) "VISUALIZER ACTIVE" else "PLAY A SONG TO START", color = accent, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.5.sp)
                DynamicVisualizer(playing = playing, accent = accent, modifier = Modifier.height(110.dp))
            }
        }
        Text("The lightweight animated visualizer responds to playback state. Live audio-frequency analysis is not enabled in this build.", color = secondaryText, fontSize = 12.sp)
    }
}
