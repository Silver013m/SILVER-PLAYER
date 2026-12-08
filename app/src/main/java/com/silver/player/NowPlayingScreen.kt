package com.silver.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NowPlayingScreen(
    title: String,
    artist: String,
    artworkUri: Uri?,
    audioSessionId: Int,
    playing: Boolean,
    position: Long,
    duration: Long,
    speed: Float,
    sleepTimerMinutes: Int,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSleepTimer: () -> Unit,
    onEqualizer: () -> Unit
) {
    var seekValue by remember(position, duration) {
        mutableFloatStateOf(position.toFloat().coerceIn(0f, duration.coerceAtLeast(1L).toFloat()))
    }
    val context = LocalContext.current
    var artwork by remember(artworkUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(artworkUri) {
        artwork = if (artworkUri == null) null else withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(artworkUri)?.use {
                    BitmapFactory.decodeStream(it)
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Back", tint = Color.White)
            }
            Text("NOW PLAYING", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onSleepTimer) {
                Icon(Icons.Default.Bedtime, contentDescription = "Sleep timer", tint = Color(0xFF36CFFF))
            }
        }

        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF44205F), Color(0xFF12364B), Color(0xFF171522)))),
            contentAlignment = Alignment.Center
        ) {
            if (artwork != null) {
                Image(
                    bitmap = artwork!!.asImageBitmap(),
                    contentDescription = "Album artwork",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Color(0xFF36CFFF), modifier = Modifier.size(100.dp))
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                        listOf(20, 38, 55, 30, 68, 42, 24, 50, 34, 60, 26).forEachIndexed { index, height ->
                            Box(
                                Modifier.width(7.dp).height((if (playing) height else 8).dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (index % 2 == 0) Color(0xFFB44CFF) else Color(0xFF36CFFF))
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(artist, color = Color(0xFF9995AA), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(20.dp))

        Slider(
            value = seekValue,
            onValueChange = { seekValue = it },
            onValueChangeFinished = { onSeek(seekValue.toLong()) },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            enabled = duration > 0,
            colors = SliderDefaults.colors(thumbColor = Color(0xFF36CFFF), activeTrackColor = Color(0xFFB44CFF))
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(position), color = Color(0xFF36CFFF), fontSize = 11.sp)
            Text(formatDuration(duration), color = Color(0xFF9995AA), fontSize = 11.sp)
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = onPrevious) { Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(34.dp)) }
            Spacer(Modifier.width(20.dp))
            FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(68.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFB44CFF))) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = Color.White, modifier = Modifier.size(38.dp))
            }
            Spacer(Modifier.width(20.dp))
            IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(34.dp)) }
        }

        Spacer(Modifier.height(22.dp))
        Text("PLAYBACK SPEED", color = Color(0xFF9995AA), fontSize = 10.sp, letterSpacing = 2.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speedOption ->
                TextButton(onClick = { onSpeedChange(speedOption) }) {
                    Text("${speedOption}x", color = if (speed == speedOption) Color(0xFF36CFFF) else Color(0xFF9995AA), fontWeight = if (speed == speedOption) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        Text(
            if (sleepTimerMinutes > 0) "Sleep timer: $sleepTimerMinutes min" else "Sleep timer off",
            color = if (sleepTimerMinutes > 0) Color(0xFF36CFFF) else Color(0xFF9995AA),
            fontSize = 11.sp
        )
        TextButton(onClick = onSleepTimer) {
            Icon(Icons.Default.Timer, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Set sleep timer")
        }
        TextButton(onClick = onEqualizer, enabled = audioSessionId > 0) {
            Icon(Icons.Default.Equalizer, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Open equalizer")
        }
    }
}
