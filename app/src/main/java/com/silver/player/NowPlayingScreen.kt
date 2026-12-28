package com.silver.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.Html
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject


private data class SilverLyricLine(val timeMs: Long?, val text: String)

private fun normalizePersianLyricsQuery(value: String): String =
    value.lowercase().replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("[\\u200c\\u200f\\u202a-\\u202e]"), " ")
        .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").replace(Regex("\\s+"), " ").trim()

private fun parseSilverLrc(source: String): List<SilverLyricLine> {
    val parsed = mutableListOf<SilverLyricLine>()
    val stamp = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
    source.lineSequence().forEach { raw ->
        val matches = stamp.findAll(raw).toList()
        val lyricText = stamp.replace(raw, "").trim()
        if (matches.isNotEmpty() && lyricText.isNotBlank()) matches.forEach { match ->
            val minutes = match.groupValues[1].toLongOrNull() ?: 0L
            val seconds = match.groupValues[2].toLongOrNull() ?: 0L
            val fractionText = match.groupValues[3]
            val fraction = when (fractionText.length) {
                1 -> (fractionText.toLongOrNull() ?: 0L) * 100L
                2 -> (fractionText.toLongOrNull() ?: 0L) * 10L
                else -> fractionText.take(3).toLongOrNull() ?: 0L
            }
            parsed.add(SilverLyricLine((minutes * 60L + seconds) * 1000L + fraction, lyricText))
        }
    }
    return parsed.sortedBy { it.timeMs ?: 0L }
}

private suspend fun loadSilverLyrics(title: String, artist: String, durationMs: Long): Pair<List<SilverLyricLine>, Boolean> =
    withContext(Dispatchers.IO) {
        fun request(url: String): String? {
            var connection: HttpURLConnection? = null
            return try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 10000; readTimeout = 12000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "SILVER-PLAYER/1.0 (Android)")
                }
                if (connection.responseCode != HttpURLConnection.HTTP_OK) null
                else connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (_: Exception) { null } finally { connection?.disconnect() }
        }
        try {
            val normalizedTitle = normalizePersianLyricsQuery(title)
            val normalizedArtist = normalizePersianLyricsQuery(artist)
            val duration = (durationMs / 1000L).coerceAtLeast(1L)
            val exactQuery = "track_name=" + URLEncoder.encode(title, "UTF-8") +
                "&artist_name=" + URLEncoder.encode(artist, "UTF-8") + "&duration=" + duration
            val exactBody = request("https://lrclib.net/api/get?" + exactQuery)
            if (exactBody != null) {
                val exactJson = JSONObject(exactBody)
                val synced = exactJson.optString("syncedLyrics", "")
                if (synced.isNotBlank() && synced != "null") {
                    val parsed = parseSilverLrc(synced)
                    if (parsed.isNotEmpty()) return@withContext Pair(parsed, true)
                }
                val plain = exactJson.optString("plainLyrics", "")
                val plainLines = plain.lineSequence().map { SilverLyricLine(null, it.trim()) }.filter { it.text.isNotBlank() }.toList()
                if (plainLines.isNotEmpty()) return@withContext Pair(plainLines, false)
            }
            val terms = linkedSetOf(title + " " + artist, normalizedTitle + " " + normalizedArtist, title, artist)
            for (term in terms.filter { it.isNotBlank() }) {
                val body = request("https://lrclib.net/api/search?q=" + URLEncoder.encode(term, "UTF-8")) ?: continue
                val results = try { org.json.JSONArray(body) } catch (_: Exception) { continue }
                var best: JSONObject? = null
                var bestScore = 0
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val candidateTitle = normalizePersianLyricsQuery(item.optString("trackName"))
                    val candidateArtist = normalizePersianLyricsQuery(item.optString("artistName"))
                    val titleMatch = candidateTitle == normalizedTitle ||
                        (normalizedTitle.length >= 4 && candidateTitle.contains(normalizedTitle)) ||
                        (candidateTitle.length >= 4 && normalizedTitle.contains(candidateTitle))
                    val artistMatch = normalizedArtist.isBlank() || candidateArtist == normalizedArtist ||
                        candidateArtist.contains(normalizedArtist) || normalizedArtist.contains(candidateArtist)
                    val score = (if (titleMatch) 2 else 0) + (if (artistMatch) 1 else 0)
                    if (score >= 2 && score > bestScore) { best = item; bestScore = score }
                }
                val candidate = best ?: continue
                val synced = candidate.optString("syncedLyrics", "")
                if (synced.isNotBlank() && synced != "null") {
                    val parsed = parseSilverLrc(synced)
                    if (parsed.isNotEmpty()) return@withContext Pair(parsed, true)
                }
                val plain = candidate.optString("plainLyrics", "")
                val plainLines = plain.lineSequence().map { SilverLyricLine(null, it.trim()) }.filter { it.text.isNotBlank() }.toList()
                if (plainLines.isNotEmpty()) return@withContext Pair(plainLines, false)
            }
            Pair(emptyList<SilverLyricLine>(), false)
        } catch (_: Exception) { Pair(emptyList<SilverLyricLine>(), false) }
    }


private suspend fun translateSilverLyricsToPersian(
    lines: List<SilverLyricLine>,
    sourceLanguage: String
): List<String> = withContext(Dispatchers.IO) {
    val translated = MutableList(lines.size) { "" }
    var usedCharacters = 0
    for (index in lines.indices) {
        val original = lines[index].text.trim()
        if (original.isBlank()) continue
        val byteCount = original.toByteArray(Charsets.UTF_8).size
        // MyMemory accepts up to 500 bytes per request and 5,000 anonymous characters per day.
        if (byteCount > 480 || usedCharacters + original.length > 4500) {
            translated[index] = ""
            continue
        }
        try {
            val url = "https://api.mymemory.translated.net/get?q=" +
                URLEncoder.encode(original, "UTF-8") + "&langpair=" + sourceLanguage + "%7Cfa&mt=1"
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 12000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SILVER-PLAYER/1.0 (Android)")
            }
            val body = try {
                if (connection.responseCode == HttpURLConnection.HTTP_OK)
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                else ""
            } finally { connection.disconnect() }
            if (body.isNotBlank()) {
                val json = JSONObject(body)
                if (json.optInt("responseStatus") == 200) {
                    val rawTranslation = json.optJSONObject("responseData")?.optString("translatedText", "").orEmpty()
                    translated[index] = Html.fromHtml(rawTranslation, Html.FROM_HTML_MODE_LEGACY).toString()
                    usedCharacters += original.length
                }
            }
        } catch (_: Exception) {
            // Keep the original lyric visible when a translation request fails.
        }
        if (index < lines.lastIndex) delay(180)
    }
    translated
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
    onLyricsUpdate: (String, String) -> Unit
) {
    var seekValue by remember(position, duration) {
        mutableFloatStateOf(position.toFloat().coerceIn(0f, duration.coerceAtLeast(1L).toFloat()))
    }
    val context = LocalContext.current
    var lyricLines by remember(title, artist) { mutableStateOf<List<SilverLyricLine>>(emptyList()) }
    var lyricsSynced by remember(title, artist) { mutableStateOf(false) }
    var lyricsLoading by remember(title, artist) { mutableStateOf(false) }
    var lyricsExpanded by remember { mutableStateOf(true) }
    var translationEnabled by remember(title, artist) { mutableStateOf(false) }
    var translationLanguage by remember(title, artist) { mutableStateOf("en") }
    var translatedLyrics by remember(title, artist) { mutableStateOf<List<String>>(emptyList()) }
    var translationLoading by remember(title, artist) { mutableStateOf(false) }
    val lyricsListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val lrcPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val imported = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (!imported.isNullOrBlank()) {
                val parsed = parseSilverLrc(imported)
                lyricLines = if (parsed.isNotEmpty()) parsed else imported.lineSequence()
                    .map { SilverLyricLine(null, it.trim()) }.filter { it.text.isNotBlank() }.toList()
                lyricsSynced = parsed.isNotEmpty()
                lyricsExpanded = true
            }
        }
    }
    val activeLyricIndex = lyricLines.indexOfLast { it.timeMs != null && it.timeMs <= position }.coerceAtLeast(0)

    LaunchedEffect(title, artist, duration) {
        lyricLines = emptyList()
        lyricsSynced = false
        if (duration > 0L && title.isNotBlank() && artist.isNotBlank() &&
            title != "No song selected" && !artist.contains("Live", ignoreCase = true)) {
            lyricsLoading = true
            val result = loadSilverLyrics(title, artist, duration)
            lyricLines = result.first
            lyricsSynced = result.second
            lyricsLoading = false
        } else {
            lyricsLoading = false
        }
    }

    LaunchedEffect(lyricLines, translationEnabled, translationLanguage) {
        translatedLyrics = emptyList()
        if (translationEnabled && lyricLines.isNotEmpty()) {
            translationLoading = true
            translatedLyrics = translateSilverLyricsToPersian(lyricLines, translationLanguage)
            translationLoading = false
        } else {
            translationLoading = false
        }
    }

    LaunchedEffect(activeLyricIndex, translatedLyrics, lyricLines, lyricsSynced) {
        val currentLine = if (lyricsSynced) lyricLines.getOrNull(activeLyricIndex)?.text.orEmpty() else ""
        val currentTranslation = if (lyricsSynced) translatedLyrics.getOrNull(activeLyricIndex).orEmpty() else ""
        onLyricsUpdate(currentLine, currentTranslation)
    }

    LaunchedEffect(activeLyricIndex, lyricsExpanded, lyricsSynced) {
        if (lyricsExpanded && lyricsSynced && activeLyricIndex >= 0 && lyricLines.isNotEmpty()) {
            lyricsListState.animateScrollToItem(activeLyricIndex)
        }
    }
    var artwork by remember(artworkUri) { mutableStateOf<Bitmap?>(null) }
    var artworkAccent by remember(artworkUri) { mutableStateOf(Color(0xFFD4AF37)) }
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

    LaunchedEffect(artworkUri) {
        val loaded = if (artworkUri == null) null else withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(artworkUri)?.use {
                    BitmapFactory.decodeStream(it)
                }
            } catch (_: Exception) {
                null
            }
        }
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
            artworkAccent = Color(0xFFD4AF37)
        } else {
            artworkAccent = Color(0xFFD4AF37)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Back", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("NOW PLAYING", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 13.sp)
                Text("SILVER PLAYER", color = Color(0xFFA8A8A8), fontSize = 9.sp, letterSpacing = 2.sp)
            }
            IconButton(onClick = onSleepTimer) {
                Icon(Icons.Default.Bedtime, contentDescription = "Sleep timer", tint = Color(0xFFF5D76E))
            }
        }

        Spacer(Modifier.height(20.dp))
        Box(
            modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 340.dp).aspectRatio(1f)
                .scale(if (playing) glowScale else 1f)
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(animatedAccent.copy(alpha = 0.48f), Color(0xFF17130A), Color(0xFF090909))))
                .border(1.dp, animatedAccent.copy(alpha = 0.62f), RoundedCornerShape(30.dp)),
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
                Image(bitmap = artwork!!.asImageBitmap(), contentDescription = "Album artwork", modifier = Modifier.fillMaxSize().padding(8.dp).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.size(126.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFFD4AF37), Color(0xFFF5D76E)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(72.dp))
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("SILVER SOUND", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (playing) {
                Box(modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).clip(CircleShape).background(Color(0xCC101522)).padding(10.dp)) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "Playing", tint = animatedAccent, modifier = Modifier.size(22.dp))
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(5.dp))
        Text(artist, color = Color(0xFFAAA5BA), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(24.dp))

        Slider(
            value = seekValue,
            onValueChange = { seekValue = it },
            onValueChangeFinished = { onSeek(seekValue.toLong()) },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            enabled = duration > 0,
            colors = SliderDefaults.colors(thumbColor = animatedAccent, activeTrackColor = animatedAccent, inactiveTrackColor = Color(0xFF49412F))
        )
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(position), color = Color(0xFFF5D76E), fontSize = 11.sp)
            Text(formatDuration(duration), color = Color(0xFFA8A8A8), fontSize = 11.sp)
        }

        Spacer(Modifier.height(18.dp))
        if (playing) {
            GoldAudioVisualizer(modifier = Modifier.fillMaxWidth().height(48.dp))
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SILVER SOUND • READY", color = Color(0xFFA8A8A8), fontSize = 9.sp, letterSpacing = 2.sp)
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.width(24.dp))
            FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(76.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = animatedAccent)) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = Color.White, modifier = Modifier.size(42.dp))
            }
            Spacer(Modifier.width(24.dp))
            IconButton(onClick = onNext, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(34.dp))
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
                    tint = if (shuffleEnabled) Color(0xFFF5D76E) else Color(0xFFA8A8A8),
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(24.dp))
            TextButton(onClick = onRepeatCycle) {
                Icon(
                    if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Repeat",
                    tint = if (repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF) Color(0xFFF5D76E) else Color(0xFFA8A8A8)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when (repeatMode) {
                        androidx.media3.common.Player.REPEAT_MODE_ONE -> "ONE"
                        androidx.media3.common.Player.REPEAT_MODE_ALL -> "ALL"
                        else -> "OFF"
                    },
                    color = if (repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF) Color(0xFFF5D76E) else Color(0xFFA8A8A8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }


        Spacer(Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD4AF37).copy(alpha = 0.38f))
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lyrics, contentDescription = null, tint = Color(0xFFF5D76E), modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("LIVE LYRICS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.4.sp)
                        Text(
                            if (lyricsLoading) "Finding lyrics..." else if (lyricsSynced) "Synchronized with playback" else if (lyricLines.isNotEmpty()) "Lyrics available • no timing data" else "Lyrics not found • Open an LRC file",
                            color = Color(0xFFA8A8A8),
                            fontSize = 9.sp
                        )
                    }
                    TextButton(onClick = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream")) }) {
                        Text("OPEN LRC", color = Color(0xFFD4AF37), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { lyricsExpanded = !lyricsExpanded }) {
                        Text(if (lyricsExpanded) "HIDE" else "SHOW", color = Color(0xFFF5D76E), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TRANSLATE TO فارسی", color = Color(0xFFA8A8A8), fontSize = 9.sp)
                    TextButton(onClick = { translationLanguage = "en"; translationEnabled = true }) {
                        Text("EN → FA", color = if (translationLanguage == "en") Color(0xFFF5D76E) else Color(0xFF8A867D), fontSize = 9.sp)
                    }
                    TextButton(onClick = { translationLanguage = "tr"; translationEnabled = true }) {
                        Text("TR → FA", color = if (translationLanguage == "tr") Color(0xFFF5D76E) else Color(0xFF8A867D), fontSize = 9.sp)
                    }
                    TextButton(onClick = {
                        translationEnabled = !translationEnabled
                        if (!translationEnabled) translatedLyrics = emptyList()
                    }) {
                        Text(if (translationEnabled) "OFF" else "ON", color = Color(0xFFD4AF37), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (translationLoading) {
                    Text("Translating lyrics to Persian…", color = Color(0xFFF5D76E), fontSize = 10.sp)
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFFD4AF37),
                        trackColor = Color(0xFF393329)
                    )
                }
                if (lyricsExpanded) {
                    Spacer(Modifier.height(8.dp))
                    when {
                        lyricsLoading -> Box(Modifier.fillMaxWidth().height(116.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFFD4AF37), modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                        }
                        lyricLines.isEmpty() -> Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                            Text("No lyrics found. Try another track or check the song metadata.", color = Color(0xFFAAA5BA), fontSize = 11.sp)
                        }
                        lyricsSynced -> LazyColumn(
                            state = lyricsListState,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 230.dp),
                            contentPadding = PaddingValues(vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(lyricLines) { index, line ->
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        line.text,
                                        modifier = Modifier.fillMaxWidth(),
                                        color = if (index == activeLyricIndex) Color(0xFFF5D76E) else Color(0xFF85817A),
                                        fontSize = if (index == activeLyricIndex) 17.sp else 13.sp,
                                        fontWeight = if (index == activeLyricIndex) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        lineHeight = 22.sp
                                    )
                                    translatedLyrics.getOrNull(index)?.takeIf { it.isNotBlank() }?.let { translated ->
                                        Text(
                                            translated,
                                            modifier = Modifier.fillMaxWidth(),
                                            color = Color(0xFFB7A77B),
                                            fontSize = 13.sp,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            lineHeight = 20.sp
                                        )
                                    }
                                }
                            }
                        }
                        else -> Column(
                            Modifier.fillMaxWidth().heightIn(max = 230.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            lyricLines.forEachIndexed { index, line ->
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(line.text, color = Color(0xFFD8D3C8), fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                    translatedLyrics.getOrNull(index)?.takeIf { it.isNotBlank() }?.let { translated ->
                                        Text(translated, color = Color(0xFFB7A77B), fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)),
            border = androidx.compose.foundation.BorderStroke(1.dp, animatedAccent.copy(alpha = 0.28f))
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = Color(0xFFF5D76E), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("PLAYBACK SPEED", color = Color(0xFFAAA5BA), fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("${speed}x", color = Color(0xFFF5D76E), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { option ->
                        val selected = speed == option
                        TextButton(onClick = { onSpeedChange(option) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("${option}x", color = if (selected) Color(0xFFF5D76E) else Color(0xFFA8A8A8), fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 12.sp)
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bedtime, contentDescription = null, tint = Color(0xFFD4AF37), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SLEEP TIMER", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(if (sleepTimerMinutes > 0) "Playback stops in $sleepTimerMinutes minutes" else "Automatically stop playback", color = Color(0xFFA8A8A8), fontSize = 10.sp)
                    }
                    TextButton(onClick = onSleepTimer) {
                        Text(if (sleepTimerMinutes > 0) "CHANGE" else "SET", color = Color(0xFFF5D76E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}


@Composable
private fun GoldAudioVisualizer(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "goldVisualizer")
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(31) { index ->
            val peak = if (index % 7 == 0) 0.95f else if (index % 3 == 0) 0.72f else 0.48f
            val level by transition.animateFloat(
                initialValue = 0.12f,
                targetValue = peak,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 320 + (index % 6) * 95, delayMillis = index * 24),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "goldBar$index"
            )
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(level.coerceIn(0.12f, 1f))
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFFF5D76E), Color(0xFFD4AF37), Color(0xFF8C6819))
                        )
                    )
            )
        }
    }
}
