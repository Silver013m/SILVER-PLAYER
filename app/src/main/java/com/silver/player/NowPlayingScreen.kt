package com.silver.player

import android.graphics.Bitmap
import android.media.AudioManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private fun loadAlbumArtwork(context: android.content.Context, uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    try {
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val largestDimension = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (largestDimension / sampleSize > 512) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    } catch (_: Exception) {
        return null
    }
}

@Composable
fun NowPlayingScreen(
    title: String,
    artist: String,
    artworkUri: Uri?,
    playing: Boolean,
    position: Long,
    duration: Long,
    speed: Float,
    sleepTimerMinutes: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatCycle: () -> Unit,
    onSeek: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSleepTimer: () -> Unit,
    themeAccent: Color = Color(0xFF36CFFF),
    isLightTheme: Boolean = false,
    themeBackground: Color = Color(0xFF090B0D)
) {
    val primaryText = if (isLightTheme) Color(0xFF20232A) else Color.White
    val secondaryText = if (isLightTheme) Color(0xFF626B78) else Color(0xFF9AA3AC)
    val panelSurface = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF151A1F)
    var seekValue by remember(position, duration) {
        mutableFloatStateOf(position.toFloat().coerceIn(0f, duration.coerceAtLeast(1L).toFloat()))
    }
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val compactScreen = configuration.screenWidthDp < 360
    val artworkMaxWidth = if (isLandscape) 300.dp else 420.dp
    var artwork by remember(artworkUri) { mutableStateOf<Bitmap?>(null) }
    var artworkAccent by remember(artworkUri) { mutableStateOf(themeAccent) }
    val animatedAccent by animateColorAsState(
        targetValue = artworkAccent,
        animationSpec = tween(durationMillis = 900),
        label = "artworkAccent"
    )
    val glowTransition = rememberInfiniteTransition(label = "coverGlow")
    val glowScale by glowTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowScale"
    )

    DisposableEffect(artwork) {
        val displayedBitmap = artwork
        onDispose {
            displayedBitmap?.recycle()
        }
    }

    LaunchedEffect(artworkUri) {
        val loaded = if (artworkUri == null) null else withContext(Dispatchers.IO) {
            loadAlbumArtwork(context, artworkUri)
        }
        try {
            // If this effect was cancelled after decoding, do not leak an unowned bitmap.
            currentCoroutineContext().ensureActive()
            artwork = loaded
            if (loaded != null && loaded.width > 0 && loaded.height > 0) {
                val candidates = mutableListOf<Int>()
                for (row in 1..5) {
                    for (column in 1..5) {
                        val x = (loaded.width * column / 6).coerceIn(0, loaded.width - 1)
                        val y = (loaded.height * row / 6).coerceIn(0, loaded.height - 1)
                        candidates.add(loaded.getPixel(x, y))
                    }
                }
                val vivid = candidates.maxByOrNull { pixel ->
                    val hsv = FloatArray(3)
                    android.graphics.Color.colorToHSV(pixel, hsv)
                    hsv[1] * hsv[2]
                }
                val hsv = FloatArray(3)
                if (vivid != null) android.graphics.Color.colorToHSV(vivid, hsv)
                artworkAccent = if (vivid != null && hsv[1] > 0.18f && hsv[2] > 0.20f) {
                    Color(vivid)
                } else {
                    themeAccent
                }
            } else {
                artworkAccent = themeAccent
            }
        } catch (cancelled: CancellationException) {
            if (loaded != null && loaded !== artwork) loaded.recycle()
            throw cancelled
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = if (compactScreen) 10.dp else 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Back", tint = primaryText)
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("NOW PLAYING", color = primaryText, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 13.sp)
                Text("SILVER PLAYER", color = secondaryText, fontSize = 9.sp, letterSpacing = 2.sp)
            }
            IconButton(onClick = onSleepTimer) {
                Icon(Icons.Default.Bedtime, contentDescription = "Sleep timer", tint = themeAccent)
            }
        }

        Spacer(Modifier.height(20.dp))
        Box(
            modifier = Modifier.widthIn(max = artworkMaxWidth).fillMaxWidth()
                .padding(horizontal = if (compactScreen) 4.dp else 14.dp).aspectRatio(1f)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF343B42), Color(0xFF11161B), Color(0xFF252B31))))
                .border(1.dp, Color(0xFFC7A45A).copy(alpha = 0.72f), RoundedCornerShape(30.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.fillMaxSize(0.82f)
                    .then(Modifier)
                    .background(
                        Brush.radialGradient(
                            listOf(animatedAccent.copy(alpha = if (playing) 0.38f else 0.20f), Color.Transparent)
                        ),
                        shape = CircleShape
                    )
            )
            if (artwork != null) {
                artwork?.let { albumArt ->
                    Image(bitmap = albumArt.asImageBitmap(), contentDescription = "Album artwork", modifier = Modifier.fillMaxSize().padding(8.dp).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.size(126.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFFC7A45A), Color(0xFF8F969D)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = primaryText, modifier = Modifier.size(72.dp))
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("SILVER SOUND", color = primaryText.copy(alpha = 0.85f), fontSize = 12.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (playing) {
                Box(modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).clip(CircleShape).background(Color(0xCC101522)).padding(10.dp)) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "Playing", tint = animatedAccent, modifier = Modifier.size(22.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        DynamicVisualizer(playing = playing, accent = animatedAccent)
        Spacer(Modifier.height(14.dp))
        Text(title, color = primaryText, fontSize = if (compactScreen) 19.sp else 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(5.dp))
        Text(artist, color = secondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(24.dp))

        Slider(
            value = seekValue,
            onValueChange = { seekValue = it },
            onValueChangeFinished = { onSeek(seekValue.toLong()) },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            enabled = duration > 0,
            colors = SliderDefaults.colors(thumbColor = animatedAccent, activeTrackColor = animatedAccent, inactiveTrackColor = Color(0xFF4A535C))
        )
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(position), color = themeAccent, fontSize = 11.sp)
            Text(formatDuration(duration), color = secondaryText, fontSize = 11.sp)
        }

        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = primaryText, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.width(24.dp))
            FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(76.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = animatedAccent)) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = primaryText, modifier = Modifier.size(42.dp))
            }
            Spacer(Modifier.width(24.dp))
            IconButton(onClick = onNext, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = primaryText, modifier = Modifier.size(34.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onShuffleToggle) {
                Icon(
                    Icons.Default.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (shuffleEnabled) themeAccent else secondaryText,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(24.dp))
            TextButton(onClick = onRepeatCycle) {
                Icon(
                    if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Repeat",
                    tint = if (repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF) themeAccent else secondaryText
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when (repeatMode) {
                        androidx.media3.common.Player.REPEAT_MODE_ONE -> "ONE"
                        androidx.media3.common.Player.REPEAT_MODE_ALL -> "ALL"
                        else -> "OFF"
                    },
                    color = if (repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF) themeAccent else secondaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // System media volume controls (independent from playback seek controls)
        val audioManager = remember(context) {
            context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
        }
        val maxMediaVolume = remember(audioManager) {
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        }
        var mediaVolume by remember(audioManager) {
            mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                mediaVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            }) {
                Icon(Icons.Default.VolumeDown, contentDescription = "Decrease volume", tint = secondaryText)
            }
            Slider(
                value = mediaVolume.toFloat(),
                onValueChange = { value ->
                    mediaVolume = value.toInt().coerceIn(0, maxMediaVolume)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, mediaVolume, 0)
                },
                valueRange = 0f..maxMediaVolume.toFloat(),
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = animatedAccent, activeTrackColor = animatedAccent)
            )
            IconButton(onClick = {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                mediaVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            }) {
                Icon(Icons.Default.VolumeUp, contentDescription = "Increase volume", tint = secondaryText)
            }
        }

        Spacer(Modifier.height(14.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = panelSurface),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB8C0C8).copy(alpha = 0.32f))
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = themeAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("DRIVE AUDIO • PLAYBACK SPEED", color = secondaryText, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("${speed}x", color = themeAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { option ->
                        val selected = speed == option
                        TextButton(onClick = { onSpeedChange(option) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("${option}x", color = if (selected) themeAccent else secondaryText, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 12.sp)
                        }
                    }
                }
                HorizontalDivider(color = primaryText.copy(alpha = 0.07f))
                Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bedtime, contentDescription = null, tint = themeAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AUTO STOP TIMER", color = primaryText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(if (sleepTimerMinutes > 0) "Playback stops in $sleepTimerMinutes minutes" else "Automatically stop playback", color = secondaryText, fontSize = 10.sp)
                    }
                    TextButton(onClick = onSleepTimer) {
                        Text(if (sleepTimerMinutes > 0) "CHANGE" else "SET", color = themeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}
