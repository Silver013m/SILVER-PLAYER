package com.silver.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class SilverThemeOption(
    val id: String,
    val name: String,
    val description: String,
    val background: Color,
    val accent: Color,
    val secondary: Color
)

val silverThemes = listOf(
    SilverThemeOption("premium", "Premium Dark", "Black • Gold • Silver", Color(0xFF080812), Color(0xFFFFC857), Color(0xFFC5C7D0)),
    SilverThemeOption("neon", "Neon Future", "Midnight • Cyan • Blue", Color(0xFF071525), Color(0xFF36CFFF), Color(0xFF658BFF)),
    SilverThemeOption("light", "Minimal Light", "Clean • White • Graphite", Color(0xFFF0F1F4), Color(0xFF303846), Color(0xFF697386)),
    SilverThemeOption("purple", "Luxury Purple", "Deep Purple • Silver", Color(0xFF170D20), Color(0xFFC77DFF), Color(0xFFC5C7D0)),
    SilverThemeOption("peugeot405", "Peugeot 405", "Graphite • Silver • Classic Green", Color(0xFF10191A), Color(0xFFB7C7C2), Color(0xFF55776B))
)

@Composable
fun ThemePickerScreen(
    selectedTheme: String,
    onSelect: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("CHOOSE YOUR SILVER STYLE", color = Color(0xFF36CFFF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        silverThemes.forEach { theme ->
            val selected = selectedTheme == theme.id
            Card(
                onClick = { onSelect(theme.id) },
                modifier = Modifier.fillMaxWidth().border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) theme.accent else Color(0xFF494052),
                    RoundedCornerShape(18.dp)
                ),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = theme.background)
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(theme.name, color = if (theme.id == "light") Color(0xFF20232A) else Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                            Text(theme.description, color = theme.secondary, fontSize = 11.sp)
                        }
                        if (selected) Text("ACTIVE", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(theme.background, theme.accent, theme.secondary).forEach { color ->
                            Box(Modifier.size(28.dp).background(color, RoundedCornerShape(50)))
                        }
                    }
                }
            }
        }
        Text("Your selection is saved on this device.", color = Color(0xFF9995AA), fontSize = 11.sp)
    }
}
