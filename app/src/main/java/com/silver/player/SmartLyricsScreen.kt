package com.silver.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class LyricLine(val timeMs: Long, val text: String)

fun parseLrc(content: String): List<LyricLine> {
    // One lyric line may carry several timestamps, e.g. [00:12.00][00:15.50]Same words.
    val timestampPattern = Regex("""\[(\d{2}):(\d{2})(?:[.:](\d{1,3}))?\]""")
    return content.lineSequence().flatMap { line ->
        val timestamps = timestampPattern.findAll(line).toList()
        if (timestamps.isEmpty()) {
            emptyList()
        } else {
            val lyricText = line.substring(timestamps.last().range.last + 1).trim()
            timestamps.mapNotNull { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val seconds = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                if (seconds !in 0..59) return@mapNotNull null
                val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                LyricLine((minutes * 60 + seconds) * 1000 + fraction, lyricText)
            }
        }
    }.sortedBy { it.timeMs }.toList()
}

@Composable
fun SmartLyricsScreen(
    currentPositionMs: Long,
    savedLyrics: String,
    onSaveLyrics: (String) -> Unit,
    accent: Color = Color(0xFF36CFFF),
    isLightTheme: Boolean = false,
    themeBackground: Color = Color(0xFF171522)
) {
    val primaryText = if (isLightTheme) Color(0xFF20232A) else Color.White
    val secondaryText = if (isLightTheme) Color(0xFF626B78) else Color(0xFF9995AA)
    val cardSurface = if (isLightTheme) Color(0xFFFFFFFF) else themeBackground.copy(alpha = 0.94f)
    val fieldSurface = if (isLightTheme) Color(0xFFF7F8FA) else themeBackground.copy(alpha = 0.78f)
    var draft by remember(savedLyrics) { mutableStateOf(savedLyrics) }
    val lines = remember(savedLyrics) { parseLrc(savedLyrics) }
    val activeIndex = lines.indexOfLast { it.timeMs <= currentPositionMs }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = cardSurface),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SMART LYRICS", color = primaryText, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text("Paste or edit an LRC timed-lyrics file. Lines follow the current playback position and remain available offline.", color = secondaryText, fontSize = 11.sp)
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 250.dp),
                    placeholder = { Text("[00:12.00]Your lyrics line", color = secondaryText) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = primaryText,
                        unfocusedTextColor = primaryText,
                        focusedContainerColor = fieldSurface,
                        unfocusedContainerColor = fieldSurface,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = if (isLightTheme) Color(0xFFB8C0CC) else Color(0xFF494052)
                    )
                )
                Button(
                    onClick = { onSaveLyrics(draft) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) { Text("SAVE OFFLINE LYRICS") }
            }
        }
        if (lines.isEmpty()) {
            Text("No timed lyrics saved yet. Add LRC text above to enable synchronized lyrics.", color = secondaryText, fontSize = 12.sp)
        } else {
            Text("LIVE LYRICS • ${lines.size} LINES", color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(lines) { index, line ->
                    Text(
                        line.text,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 10.dp),
                        color = if (index == activeIndex) accent else secondaryText,
                        fontWeight = if (index == activeIndex) FontWeight.Bold else FontWeight.Normal,
                        fontSize = if (index == activeIndex) 17.sp else 13.sp
                    )
                }
            }
        }
    }
}
