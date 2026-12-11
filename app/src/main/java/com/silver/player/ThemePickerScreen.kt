package com.silver.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
    SilverThemeOption("premium", "Luxury Silver", "Deep Black • Metallic Silver • Gold", Color(0xFF07090B), Color(0xFFD6A84B), Color(0xFFC7CDD2)),
    SilverThemeOption("neon", "Neon Future", "Midnight • Cyan • Blue", Color(0xFF071525), Color(0xFF36CFFF), Color(0xFF658BFF)),
    SilverThemeOption("light", "Minimal Light", "Clean • White • Graphite", Color(0xFFF0F1F4), Color(0xFF303846), Color(0xFF697386)),
    SilverThemeOption("purple", "Luxury Purple", "Deep Purple • Silver", Color(0xFF170D20), Color(0xFFC77DFF), Color(0xFFC5C7D0)),
    SilverThemeOption("peugeot405", "Peugeot 405 Reborn", "Automotive • Performance • Black / Silver / Gold", Color(0xFF07090B), Color(0xFFD6A84B), Color(0xFFC7CDD2))
)

@Composable
fun ThemePickerScreen(
    selectedTheme: String,
    onSelect: (String) -> Unit
) {
    val selectedOption = silverThemes.firstOrNull { it.id == selectedTheme } ?: silverThemes.first()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "CHOOSE YOUR SILVER STYLE",
            color = selectedOption.accent,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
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
                Column(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                theme.name,
                                color = if (theme.id == "light") Color(0xFF20232A) else Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 17.sp
                            )
                            Text(theme.description, color = theme.secondary, fontSize = 11.sp)
                        }
                        if (selected) Text("ACTIVE", color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                    if (theme.id == "peugeot405") {
                        Peugeot405ThemePreview()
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

/** A lightweight vector-style side profile inspired by the original 1987–1997 Peugeot 405. */
@Composable
private fun Peugeot405ThemePreview() {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF30363B), Color(0xFF151A1E), Color(0xFF07090B))
                    )
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Canvas(Modifier.fillMaxWidth().height(116.dp)) {
                val sx = size.width / 360f
                val sy = size.height / 120f
                fun pt(x: Float, y: Float) = Offset(x * sx, y * sy)
                fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float) {
                    drawLine(color, pt(x1, y1), pt(x2, y2), strokeWidth = width * sx, cap = StrokeCap.Round)
                }

                // Ground and subtle showroom light.
                drawLine(Color(0xFF6D8B80).copy(alpha = 0.55f), pt(18f, 101f), pt(342f, 101f), 1.2f * sx)
                drawLine(Color(0xFFB7C7C2).copy(alpha = 0.13f), pt(44f, 108f), pt(318f, 108f), 0.8f * sx)

                // The long, angular three-box silhouette: trunk, cabin, bonnet.
                val body = Path().apply {
                    moveTo(pt(24f, 83f).x, pt(24f, 83f).y)
                    lineTo(pt(31f, 70f).x, pt(31f, 70f).y)
                    lineTo(pt(66f, 66f).x, pt(66f, 66f).y)
                    lineTo(pt(91f, 43f).x, pt(91f, 43f).y)
                    lineTo(pt(112f, 31f).x, pt(112f, 31f).y)
                    lineTo(pt(222f, 31f).x, pt(222f, 31f).y)
                    lineTo(pt(250f, 58f).x, pt(250f, 58f).y)
                    lineTo(pt(292f, 62f).x, pt(292f, 62f).y)
                    lineTo(pt(328f, 73f).x, pt(328f, 73f).y)
                    lineTo(pt(337f, 83f).x, pt(337f, 83f).y)
                    lineTo(pt(334f, 91f).x, pt(334f, 91f).y)
                    lineTo(pt(25f, 91f).x, pt(25f, 91f).y)
                    close()
                }
                drawPath(body, Color(0xFFB51F2A))
                drawPath(body, Color(0xFFFF8A80), style = Stroke(width = 1.1f * sx))

                // Dark, sharply angled windows and the characteristic central pillar.
                val glass = Path().apply {
                    moveTo(pt(96f, 42f).x, pt(96f, 42f).y)
                    lineTo(pt(115f, 34f).x, pt(115f, 34f).y)
                    lineTo(pt(163f, 34f).x, pt(163f, 34f).y)
                    lineTo(pt(163f, 59f).x, pt(163f, 59f).y)
                    lineTo(pt(79f, 59f).x, pt(79f, 59f).y)
                    close()
                    moveTo(pt(169f, 34f).x, pt(169f, 34f).y)
                    lineTo(pt(219f, 34f).x, pt(219f, 34f).y)
                    lineTo(pt(242f, 59f).x, pt(242f, 59f).y)
                    lineTo(pt(169f, 59f).x, pt(169f, 59f).y)
                    close()
                }
                drawPath(glass, Color(0xFF211416))
                line(166f, 34f, 166f, 60f, Color(0xFF9B5559), 2f)
                line(78f, 62f, 244f, 62f, Color(0xFF9A5A5D), 0.8f)

                // Door seams, handles, side trim and period-correct lamps.
                line(164f, 62f, 164f, 87f, Color(0xFF74383D), 0.9f)
                line(246f, 63f, 246f, 87f, Color(0xFF596A66), 0.9f)
                line(180f, 69f, 194f, 69f, Color(0xFF653136), 1.6f)
                line(258f, 69f, 270f, 69f, Color(0xFF53635F), 1.6f)
                drawRoundRect(Color(0xFFE7E6D7), topLeft = pt(326f, 72f), size = Size(8f * sx, 7f * sy), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * sx))
                drawRoundRect(Color(0xFFB65C4D), topLeft = pt(27f, 72f), size = Size(7f * sx, 6f * sy), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * sx))
                line(31f, 88f, 330f, 88f, Color(0xFF8C454A), 1.1f)

                // Wheels with silver alloy-style hubs.
                listOf(91f, 278f).forEach { x ->
                    drawCircle(Color(0xFF101516), 17f * sx, pt(x, 88f))
                    drawCircle(Color(0xFF788783), 10.5f * sx, pt(x, 88f))
                    drawCircle(Color(0xFFD8E0DC), 6f * sx, pt(x, 88f))
                    drawCircle(Color(0xFF52625E), 2.2f * sx, pt(x, 88f))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("PEUGEOT 405", color = Color(0xFFE5C477), fontWeight = FontWeight.Black, fontSize = 11.sp, letterSpacing = 2.sp)
            Text("1987 — 1997 • PERFORMANCE EDITION", color = Color(0xFFC7CDD2), fontSize = 8.sp, letterSpacing = 0.7.sp)
        }
    }
}
