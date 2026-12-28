
package com.silver.player

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextOverflow

private val Background = Color(0xFF050505)
private val NeonPurple = Color(0xFFD4AF37)
private val NeonBlue = Color(0xFFF5D76E)
private val Muted = Color(0xFFA8A8A8)

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val duration: Long,
    val uri: Uri,
    val artworkUri: Uri?
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            SilverPlayerApp()
        }
    }
}

private fun audioPermission(): String {
    return if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
}

private fun hasAudioPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        audioPermission()
    ) == PackageManager.PERMISSION_GRANTED
}

private fun queryAudioTracks(context: Context): List<AudioTrack> {

    val tracks = ArrayList<AudioTrack>()

    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.ALBUM_ID
    )

    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

    val sortOrder =
        "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

    context.contentResolver.query(
        collection,
        projection,
        selection,
        null,
        sortOrder
    )?.use { cursor ->

        val idColumn = cursor.getColumnIndexOrThrow(
            MediaStore.Audio.Media._ID
        )

        val titleColumn = cursor.getColumnIndexOrThrow(
            MediaStore.Audio.Media.TITLE
        )

        val artistColumn = cursor.getColumnIndexOrThrow(
            MediaStore.Audio.Media.ARTIST
        )

        val durationColumn = cursor.getColumnIndexOrThrow(
            MediaStore.Audio.Media.DURATION
        )
        val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

        while (cursor.moveToNext()) {

            val id = cursor.getLong(idColumn)

            val title = cursor.getString(titleColumn)
                ?: "Unknown song"

            val artist = cursor.getString(artistColumn)
                ?: "Unknown artist"

            val duration = cursor.getLong(durationColumn)
            val albumId = cursor.getLong(albumIdColumn)
            val artworkUri = if (albumId > 0L) Uri.parse("content://media/external/audio/albumart/$albumId") else null

            val uri = Uri.withAppendedPath(
                collection,
                id.toString()
            )

            tracks.add(
                AudioTrack(
                    id,
                    title,
                    artist,
                    duration,
                    uri,
                    artworkUri
                )
            )
        }
    }

    return tracks
}

@OptIn(UnstableApi::class)
@Composable
fun SilverPlayerApp() {

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    val preferences = remember {
        context.getSharedPreferences(
            "silver_player_preferences",
            Context.MODE_PRIVATE
        )
    }

    var controller by remember {
        mutableStateOf<MediaController?>(null)
    }

    var volumeLevelingEnabled by remember { mutableStateOf(preferences.getBoolean("volume_leveling_enabled", false)) }
    var crossfadeDurationMs by remember { mutableIntStateOf(preferences.getInt("crossfade_duration_ms", 0)) }
    var audioSessionId by remember { mutableIntStateOf(preferences.getInt("audio_session_id", 0)) }

    var playing by remember {
        mutableStateOf(false)
    }

    var currentTitle by remember {
        mutableStateOf("No song selected")
    }
    var currentArtist by remember { mutableStateOf("Choose a song to begin") }
    var currentArtworkUri by remember { mutableStateOf<Uri?>(null) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var sleepTimerJob by remember { mutableStateOf<Job?>(null) }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var recentlyPlayedIds by remember { mutableStateOf<List<Long>>(preferences.getString("recently_played_ids", "")?.split(",")?.mapNotNull { it.toLongOrNull() } ?: emptyList()) }
    var playCounts by remember {
        mutableStateOf<Map<Long, Int>>(
            preferences.getString("play_counts", "")
                ?.split(",")
                ?.mapNotNull { entry ->
                    val parts = entry.split(":")
                    if (parts.size == 2) {
                        val trackId = parts[0].toLongOrNull()
                        val count = parts[1].toIntOrNull()
                        if (trackId != null && count != null) trackId to count else null
                    } else null
                }
                ?.toMap() ?: emptyMap()
        )
    }

    var selectedTab by remember {
        mutableStateOf("Home")
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    var position by remember {
        mutableLongStateOf(0L)
    }

    var duration by remember {
        mutableLongStateOf(0L)
    }

    var audioTracks by remember {
        mutableStateOf<List<AudioTrack>>(emptyList())
    }

    var favoriteIds by remember {
        mutableStateOf(
            preferences.getStringSet(
                "favorite_song_ids",
                emptySet()
            )?.toSet() ?: emptySet()
        )
    }

    var playlists by remember { mutableStateOf(loadLocalPlaylists(preferences)) }
    var selectedPlaylistName by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var trackToAddToPlaylist by remember { mutableStateOf<AudioTrack?>(null) }

    var searchQuery by remember {
        mutableStateOf("")
    }

    var onlineQuery by remember { mutableStateOf("") }
    var onlineTracks by remember { mutableStateOf<List<OnlineTrack>>(emptyList()) }
    var radioStations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var loadingOnline by remember { mutableStateOf(false) }
    var loadingRadio by remember { mutableStateOf(false) }
    var onlineError by remember { mutableStateOf("") }
    var radioError by remember { mutableStateOf("") }

    var loadingLibrary by remember {
        mutableStateOf(false)
    }

    val sessionToken = remember {
        SessionToken(
            context,
            ComponentName(
                context,
                PlaybackService::class.java
            )
        )
    }

    val controllerFuture = remember(sessionToken) {
        MediaController.Builder(
            context,
            sessionToken
        ).buildAsync()
    }

    // ساخت فهرست پخش فقط هنگام تغییر کتابخانه

    val mediaItems = remember(audioTracks) {

        audioTracks.map { track ->

            MediaItem.Builder()
                .setUri(track.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setArtworkUri(track.artworkUri)
                        .build()
                )
                .build()
        }
    }

    // نگهداری شماره هر آهنگ برای جلوگیری از جستجوی تکراری

    val trackIndexes = remember(audioTracks) {
        audioTracks.mapIndexed { index, track ->
            track.id to index
        }.toMap()
    }

    // اسکن کتابخانه فقط هنگام نیاز

    val refreshLibrary: () -> Unit = {
        if (!loadingLibrary) {

            scope.launch {

                loadingLibrary = true
                errorMessage = ""

                try {

                    val result = withContext(Dispatchers.IO) {
                        queryAudioTracks(context)
                    }

                    audioTracks = result

                    if (result.isEmpty()) {
                        errorMessage = "No music files found."
                    }

                } catch (e: Exception) {

                    errorMessage = "Could not scan music files."
                }

                loadingLibrary = false
            }
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {
                refreshLibrary()
            } else {
                errorMessage = "Music permission was not granted."
            }
        }

    LaunchedEffect(Unit) {

        if (hasAudioPermission(context)) {
            refreshLibrary()
        } else {
            permissionLauncher.launch(audioPermission())
        }
    }

    // اتصال به سرویس پخش

    LaunchedEffect(controllerFuture) {

        controllerFuture.addListener(
            {
                try {
                    controller = controllerFuture.get()
                    audioSessionId = preferences.getInt("audio_session_id", 0)
                } catch (e: Exception) {
                    errorMessage =
                        "Playback service connection failed."
                }
            },
            Runnable::run
        )
    }

    // دریافت تغییرات پلیر

    DisposableEffect(controller) {

        val player = controller

        val listener = object : Player.Listener {

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                shuffleEnabled = shuffleModeEnabled
            }

            override fun onRepeatModeChanged(newRepeatMode: Int) {
                repeatMode = newRepeatMode
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                currentTitle =
                    mediaItem?.mediaMetadata?.title?.toString()
                        ?: "Unknown song"
                currentArtist = mediaItem?.mediaMetadata?.artist?.toString() ?: "Unknown artist"
                currentArtworkUri = mediaItem?.mediaMetadata?.artworkUri
                val playedUri = player?.currentMediaItem?.localConfiguration?.uri
                val playedTrack = audioTracks.firstOrNull { it.uri == playedUri }
                if (playedTrack != null) {
                    recentlyPlayedIds = (listOf(playedTrack.id) + recentlyPlayedIds.filterNot { it == playedTrack.id }).take(30)
                    preferences.edit().putString("recently_played_ids", recentlyPlayedIds.joinToString(",")).apply()
                    playCounts = playCounts + (playedTrack.id to ((playCounts[playedTrack.id] ?: 0) + 1))
                    preferences.edit().putString("play_counts", playCounts.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
                }
            }

            override fun onPlayerError(
                error: androidx.media3.common.PlaybackException
            ) {
                errorMessage =
                    "Playback error: ${error.message ?: "Unknown error"}"
            }
        }

        player?.let {
            it.shuffleModeEnabled = preferences.getBoolean("shuffle_enabled", false)
            it.repeatMode = preferences.getInt("repeat_mode", Player.REPEAT_MODE_OFF)
            shuffleEnabled = it.shuffleModeEnabled
            repeatMode = it.repeatMode
            playbackSpeed = preferences.getFloat("playback_speed", 1f)
            it.setPlaybackParameters(PlaybackParameters(playbackSpeed, 1f))
            it.addListener(listener)
        }

        onDispose {
            player?.removeListener(listener)
        }
    }

    // به روزرسانی زمان فقط هنگام پخش

    LaunchedEffect(controller, playing) {

        val player = controller

        if (player == null) {
            position = 0L
            duration = 0L
            return@LaunchedEffect
        }

        if (!playing) {

            position = player.currentPosition.coerceAtLeast(0L)

            duration = if (player.duration > 0) {
                player.duration
            } else {
                0L
            }

            return@LaunchedEffect
        }

        while (true) {

            position = player.currentPosition.coerceAtLeast(0L)

            duration = if (player.duration > 0) {
                player.duration
            } else {
                0L
            }

            delay(1000)
        }
    }

    // علاقه مندی ها

    fun toggleFavorite(track: AudioTrack) {

        val updated = favoriteIds.toMutableSet()

        val key = track.id.toString()

        if (key in updated) {
            updated.remove(key)
        } else {
            updated.add(key)
        }

        favoriteIds = updated

        preferences.edit()
            .putStringSet(
                "favorite_song_ids",
                updated.toSet()
            )
            .apply()
    }

    fun savePlaylists(updated: List<LocalPlaylist>) {
        playlists = updated
        preferences.edit().putString("local_playlists", encodeLocalPlaylists(updated)).apply()
    }

    fun createPlaylist() {
        val name = newPlaylistName.trim()
        if (name.isNotEmpty() && playlists.none { it.name.equals(name, ignoreCase = true) }) {
            savePlaylists(playlists + LocalPlaylist(name = name, trackIds = emptyList()))
            newPlaylistName = ""
            showCreatePlaylist = false
        }
    }

    fun addTrackToPlaylist(playlistName: String, track: AudioTrack) {
        val updated = playlists.map { playlist ->
            if (playlist.name == playlistName && track.id !in playlist.trackIds) {
                playlist.copy(trackIds = playlist.trackIds + track.id)
            } else playlist
        }
        savePlaylists(updated)
        trackToAddToPlaylist = null
    }

    fun removeTrackFromPlaylist(playlistName: String, trackId: Long) {
        savePlaylists(playlists.map { playlist ->
            if (playlist.name == playlistName) playlist.copy(trackIds = playlist.trackIds - trackId) else playlist
        })
    }

    // پخش آهنگ بدون ساخت مجدد فهرست پخش

    fun playTrack(index: Int) {

        val player = controller

        if (player == null) {
            errorMessage = "Player is still connecting."
            return
        }

        if (index !in mediaItems.indices) {
            errorMessage = "Music library is empty."
            return
        }

        try {

            player.setMediaItems(
                mediaItems,
                index,
                C.TIME_UNSET
            )

            player.prepare()
            player.setPlaybackParameters(PlaybackParameters(playbackSpeed, 1f))
            player.play()

            errorMessage = ""

        } catch (e: Exception) {

            errorMessage = "Could not play this song."
        }
    }

    val searchOnlineFor: (String) -> Unit = { requestedQuery ->
        val query = requestedQuery.trim()
        if (query.isNotEmpty() && !loadingOnline) {
            onlineQuery = query
            onlineTracks = emptyList()
            scope.launch {
                loadingOnline = true
                onlineError = ""
                try {
                    onlineTracks = withContext(Dispatchers.IO) {
                        searchOnlineTracks(query)
                    }
                    if (onlineTracks.isEmpty()) {
                        onlineError = "No preview tracks found for this query. Try another title or artist."
                    }
                } catch (e: Exception) {
                    onlineError = "Online search failed. Check your internet connection and try again."
                } finally {
                    loadingOnline = false
                }
            }
        }
    }
    val searchOnline: () -> Unit = { searchOnlineFor(onlineQuery) }

    val loadRadio: () -> Unit = {
        if (!loadingRadio && radioStations.isEmpty()) {
            scope.launch {
                loadingRadio = true
                radioError = ""
                try {
                    radioStations = withContext(Dispatchers.IO) {
                        loadPopularRadioStations()
                    }
                    if (radioStations.isEmpty()) {
                        radioError = "No stations were returned. Try again later."
                    }
                } catch (e: Exception) {
                    radioError = "Could not load radio stations. Check your internet connection."
                } finally {
                    loadingRadio = false
                }
            }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == "Radio") loadRadio()
    }

    fun playOnlineStream(title: String, artist: String, streamUrl: String) {
        val player = controller
        if (player == null) {
            errorMessage = "Player is still connecting."
            return
        }
        try {
            val item = MediaItem.Builder()
                .setUri(streamUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artist)
                        .build()
                )
                .build()
            player.setMediaItem(item)
            player.prepare()
            player.setPlaybackParameters(PlaybackParameters(playbackSpeed, 1f))
            player.play()
            currentTitle = title
            currentArtist = artist
            currentArtworkUri = null
            errorMessage = ""
        } catch (e: Exception) {
            errorMessage = "Could not start online playback."
        }
    }

    fun playDjMix(mood: String) {
        val player = controller
        if (player == null) {
            errorMessage = "Player is still connecting."
            return
        }
        if (audioTracks.isEmpty()) {
            errorMessage = "Your music library is empty."
            return
        }

        val keywords = when (mood) {
            "calm" -> listOf("calm", "relax", "peace", "soft", "acoustic", "piano", "ambient", "آرام", "ملایم")
            "energetic" -> listOf("dance", "party", "workout", "energy", "rock", "remix", "fast", "شاد", "انرژی")
            "romantic" -> listOf("love", "romance", "heart", "lover", "عشق", "عاشقانه", "رمانتیک")
            "sad" -> listOf("sad", "blue", "lonely", "rain", "غم", "دلتنگ", "تنهایی", "غمگین")
            "epic" -> listOf("epic", "cinematic", "battle", "hero", "orchestra", "حماسی", "نبرد")
            "night" -> listOf("night", "sleep", "slow", "calm", "piano", "ambient", "آرام", "شب", "ملایم")
            else -> emptyList()
        }

        val moodMatches = if (mood == "surprise") emptyList() else audioTracks.filter { track ->
            val text = "${track.title} ${track.artist}".lowercase()
            keywords.any { text.contains(it.lowercase()) }
        }
        val source = if (mood == "surprise") audioTracks else if (moodMatches.size >= 3) moodMatches else audioTracks
        val recentSet = recentlyPlayedIds.take(8).toSet()
        val freshSource = source.filterNot { it.id in recentSet }.ifEmpty { source }
        val favoriteSource = freshSource.filter { it.id.toString() in favoriteIds }
        val prioritized = if (favoriteSource.isNotEmpty()) favoriteSource.shuffled() + freshSource.filterNot { it.id.toString() in favoriteIds }.shuffled() else freshSource.shuffled()
        val chosen = prioritized.distinctBy { it.id }.take(25)

        val items = chosen.mapNotNull { track -> trackIndexes[track.id]?.let { mediaItems.getOrNull(it) } }
        if (items.isEmpty()) {
            errorMessage = "Could not create a DJ mix."
            return
        }
        try {
            player.setShuffleModeEnabled(false)
            player.repeatMode = Player.REPEAT_MODE_ALL
            preferences.edit().putBoolean("shuffle_enabled", false).putInt("repeat_mode", Player.REPEAT_MODE_ALL).apply()
            player.setMediaItems(items, 0, C.TIME_UNSET)
            player.prepare()
            player.setPlaybackParameters(PlaybackParameters(playbackSpeed, 1f))
            player.play()
            errorMessage = ""
            selectedTab = "NowPlaying"
        } catch (e: Exception) {
            errorMessage = "Could not start the AI DJ mix."
        }
    }

    // فیلتر بهینه کتابخانه

    val filteredTracks by remember(
        audioTracks,
        searchQuery,
        selectedTab,
        favoriteIds
    ) {
        derivedStateOf {

            audioTracks.filter { track ->

                val matchesSearch =
                    track.title.contains(
                        searchQuery,
                        ignoreCase = true
                    ) ||
                    track.artist.contains(
                        searchQuery,
                        ignoreCase = true
                    )

                val matchesTab =
                    selectedTab != "Favorites" ||
                    track.id.toString() in favoriteIds

                matchesSearch && matchesTab
            }
        }
    }

    MaterialTheme {

        if (showSleepTimer) {
            AlertDialog(
                onDismissRequest = { showSleepTimer = false },
                title = { Text("Sleep timer") },
                text = {
                    Column {
                        Text("Pause playback automatically after:")
                        listOf(10, 15, 20, 30, 45, 60, 90, 120, 180).forEach { minutes ->
                            TextButton(
                                onClick = {
                                    sleepTimerJob?.cancel()
                                    sleepTimerMinutes = minutes
                                    sleepTimerJob = scope.launch {
                                        delay(minutes * 60_000L)
                                        controller?.pause()
                                        sleepTimerMinutes = 0
                                    }
                                    showSleepTimer = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("$minutes minutes") }
                        }
                        if (sleepTimerMinutes > 0) {
                            TextButton(onClick = {
                                sleepTimerJob?.cancel()
                                sleepTimerJob = null
                                sleepTimerMinutes = 0
                                showSleepTimer = false
                            }) { Text("Cancel active timer", color = Color(0xFFFF6B80)) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSleepTimer = false }) { Text("Close") } }
            )
        }

        if (showCreatePlaylist) {
            AlertDialog(
                onDismissRequest = { showCreatePlaylist = false },
                title = { Text("Create playlist") },
                text = {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("Playlist name") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = { createPlaylist() }, enabled = newPlaylistName.isNotBlank()) { Text("Create") }
                },
                dismissButton = {
                    TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") }
                }
            )
        }

        trackToAddToPlaylist?.let { track ->
            AlertDialog(
                onDismissRequest = { trackToAddToPlaylist = null },
                title = { Text("Add to playlist") },
                text = {
                    Column {
                        if (playlists.isEmpty()) {
                            Text("Create a playlist first from Home → My Playlists.")
                        } else {
                            playlists.forEach { playlist ->
                                TextButton(
                                    onClick = { addTrackToPlaylist(playlist.name, track) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(playlist.name, modifier = Modifier.weight(1f))
                                    Text("${playlist.trackIds.size}", color = Muted)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { trackToAddToPlaylist = null }) { Text("Close") } }
            )
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Background
        ) {

            Column(
                modifier = Modifier.fillMaxSize()
            ) {

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),

                    contentPadding = PaddingValues(
                        horizontal = 20.dp,
                        vertical = 20.dp
                    ),

                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                    // سربرگ

                    item(key = "header") {

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.SpaceBetween,
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {

                            Column {

                                Text(
                                    "SILVER",
                                    color = Color.White,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 3.sp
                                )

                                Text(
                                    "PLAYER",
                                    color = NeonBlue,
                                    fontSize = 12.sp,
                                    letterSpacing = 6.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (hasAudioPermission(context)) {
                                        refreshLibrary()
                                    } else {
                                        permissionLauncher.launch(
                                            audioPermission()
                                        )
                                    }
                                }
                            ) {

                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Refresh",
                                    tint = NeonPurple
                                )
                            }
                        }
                    }

                    // عنوان صفحه

                    item(key = "page_title") {
                        Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("SILVER  /  ${selectedTab.uppercase()}", color = Color(0xFFD4AF37), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                            Text(
                                when (selectedTab) {
                                    "Library" -> "My Library"
                                    "Discover" -> "Discover"
                                    "Tools" -> "Your Tools"
                                    "Favorites" -> "Favorites"
                                    "Search" -> "Search Music"
                                    "Radio" -> "Internet Radio"
                                    "NowPlaying" -> "Now Playing"
                                    "Driving" -> "Driving Mode"
                                    "RoadTrip" -> "Silver Road Trip"
                                    "AiDJ" -> "Silver AI DJ"
                                    "Queue" -> "Play Queue"
                                    "History" -> "Listening History"
                                    "ForYou" -> "Made For You"
                                    "Settings" -> "Player Settings"
                                    else -> "Feel the music."
                                },
                                color = Color.White, fontSize = 29.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.5).sp
                            )
                            Text(when (selectedTab) {
                                "Library" -> "${audioTracks.size} tracks in your collection"
                                "Favorites" -> "${filteredTracks.size} saved favorites"
                                "Radio" -> "Curated stations from around the world"
                                "Home" -> "A refined listening experience"
                                else -> "Your world. Your sound."
                            }, color = Color(0xFFAAA397), fontSize = 12.sp)
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color(0xFFD4AF37), Color(0xFF493F2B), Color.Transparent))))
                        }
                    }
                    if (selectedTab == "RoadTrip") {
                        item(key = "road_trip_screen") {
                            RoadTripScreen(
                                audioCount = audioTracks.size,
                                onCreatePlaylist = { targetDurationMs ->
                                    val player = controller
                                    val usableTracks = audioTracks.filter { it.duration > 0L }
                                    if (player == null) {
                                        errorMessage = "Player is still connecting."
                                    } else if (usableTracks.isEmpty()) {
                                        errorMessage = "No playable songs were found in your library."
                                    } else {
                                        val chosen = mutableListOf<AudioTrack>()
                                        var totalDuration = 0L
                                        var cycles = 0
                                        while (totalDuration < targetDurationMs && chosen.size < 2000 && cycles < 200) {
                                            val cycle = usableTracks.shuffled()
                                            cycle.forEach { track ->
                                                if (totalDuration < targetDurationMs && chosen.size < 2000) {
                                                    if (chosen.lastOrNull()?.id != track.id || cycle.size == 1) {
                                                        chosen.add(track)
                                                        totalDuration += track.duration
                                                    }
                                                }
                                            }
                                            cycles++
                                        }
                                        val roadItems = chosen.mapNotNull { track ->
                                            trackIndexes[track.id]?.let { mediaItems.getOrNull(it) }
                                        }
                                        if (roadItems.isEmpty()) {
                                            errorMessage = "Could not create the road trip playlist."
                                        } else {
                                            player.setShuffleModeEnabled(false)
                                            player.repeatMode = Player.REPEAT_MODE_OFF
                                            shuffleEnabled = false
                                            repeatMode = Player.REPEAT_MODE_OFF
                                            preferences.edit()
                                                .putBoolean("shuffle_enabled", false)
                                                .putInt("repeat_mode", Player.REPEAT_MODE_OFF)
                                                .apply()
                                            player.setMediaItems(roadItems, 0, C.TIME_UNSET)
                                            player.prepare()
                                            player.setPlaybackParameters(PlaybackParameters(playbackSpeed, 1f))
                                            player.play()
                                            errorMessage = ""
                                            selectedTab = "NowPlaying"
                                        }
                                    }
                                }
                            )
                        }
                    }

                    if (selectedTab == "Driving") {
                        item(key = "driving_mode_screen") {
                            DrivingModeScreen(
                                title = currentTitle,
                                artist = currentArtist,
                                playing = playing,
                                onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                                onNext = { controller?.seekToNextMediaItem() },
                                onPrevious = { controller?.seekToPreviousMediaItem() },
                                onExit = { selectedTab = "Home" }
                            )
                        }
                    }

                    // صفحه پخش کامل

                    if (selectedTab == "NowPlaying") {
                        item(key = "now_playing_screen") {
                            NowPlayingScreen(
                                title = currentTitle,
                                artist = currentArtist,
                                artworkUri = currentArtworkUri,
                                playing = playing,
                                position = position,
                                duration = duration,
                                speed = playbackSpeed,
                                sleepTimerMinutes = sleepTimerMinutes,
                                shuffleEnabled = shuffleEnabled,
                                repeatMode = repeatMode,
                                onBack = { selectedTab = "Home" },
                                onPlayPause = {
                                    controller?.let { if (it.isPlaying) it.pause() else it.play() }
                                },
                                onNext = { controller?.seekToNextMediaItem() },
                                onPrevious = { controller?.seekToPreviousMediaItem() },
                                onShuffleToggle = { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled; shuffleEnabled = it.shuffleModeEnabled; preferences.edit().putBoolean("shuffle_enabled", it.shuffleModeEnabled).apply() } },
                                onRepeatCycle = { controller?.let { it.repeatMode = when (it.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE; Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL; else -> Player.REPEAT_MODE_OFF }; repeatMode = it.repeatMode; preferences.edit().putInt("repeat_mode", it.repeatMode).apply() } },
                                onSeek = { controller?.seekTo(it) },
                                onSpeedChange = { speed ->
                                    playbackSpeed = speed
                                    preferences.edit().putFloat("playback_speed", speed).apply()
                                    controller?.setPlaybackParameters(PlaybackParameters(speed, 1f))
                                },
                                onSleepTimer = { showSleepTimer = true }
                            )
                        }
                    }

                    else if (selectedTab == "Queue") {
                        item(key = "queue_screen") {
                            val player = controller
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("UP NEXT • ${player?.mediaItemCount ?: 0} TRACKS", color = NeonBlue, fontWeight = FontWeight.Bold)
                                if (player == null || player.mediaItemCount == 0) Text("Your playback queue is empty.", color = Muted)
                                else for (index in 0 until player.mediaItemCount) {
                                    val mediaItem = player.getMediaItemAt(index)
                                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)), shape = RoundedCornerShape(14.dp)) {
                                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("${index + 1}", color = NeonBlue, modifier = Modifier.width(28.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(mediaItem.mediaMetadata.title?.toString() ?: "Unknown song", color = Color.White, maxLines = 1)
                                                Text(mediaItem.mediaMetadata.artist?.toString() ?: "Unknown artist", color = Muted, fontSize = 11.sp, maxLines = 1)
                                            }
                                            if (index != player.currentMediaItemIndex) {
                                                IconButton(onClick = { player.seekToDefaultPosition(index); player.play() }) { Icon(Icons.Default.PlayArrow, contentDescription = "Play this track", tint = NeonBlue) }
                                                IconButton(onClick = { player.removeMediaItem(index) }) { Icon(Icons.Default.Close, contentDescription = "Remove from queue", tint = Color(0xFFFF6B80)) }
                                            } else Text("NOW", color = NeonPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else if (selectedTab == "Equalizer") {
                        item(key = "gold_equalizer_screen") { GoldEqualizerScreen(audioSessionId, preferences) }
                    }

                    else if (selectedTab == "Settings") {
                        item(key = "settings_appearance") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("APPEARANCE", color = NeonBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)),
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.35f))
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp))
                                                .background(Brush.linearGradient(listOf(Color(0xFFD4AF37), Color(0xFF17120A)))),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Palette, contentDescription = null, tint = Color.White)
                                        }
                                        Spacer(Modifier.width(13.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Gold Luxury", color = Color.White, fontWeight = FontWeight.SemiBold)
                                            Text("Deep black • metallic gold • silver", color = Muted, fontSize = 11.sp)
                                        }
                                        Icon(Icons.Default.CheckCircle, contentDescription = "Active theme", tint = NeonBlue)
                                    }
                                }
                            }
                        }
                        item(key = "settings_playback") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("PLAYBACK", color = NeonBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)),
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.28f))
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("Shuffle playback", color = Color.White, fontWeight = FontWeight.Medium)
                                                Text("Play tracks in random order", color = Muted, fontSize = 11.sp)
                                            }
                                            Switch(
                                                checked = shuffleEnabled,
                                                onCheckedChange = { enabled ->
                                                    shuffleEnabled = enabled
                                                    controller?.shuffleModeEnabled = enabled
                                                    preferences.edit().putBoolean("shuffle_enabled", enabled).apply()
                                                },
                                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF080808), checkedTrackColor = NeonBlue)
                                            )
                                        }
                                        HorizontalDivider(color = Color(0xFF302719))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("Volume leveling", color = Color.White, fontWeight = FontWeight.Medium)
                                                Text("Enable the app's soft loudness boost", color = Muted, fontSize = 11.sp)
                                            }
                                            Switch(
                                                checked = volumeLevelingEnabled,
                                                onCheckedChange = { enabled ->
                                                    volumeLevelingEnabled = enabled
                                                    preferences.edit().putBoolean("volume_leveling_enabled", enabled).apply()
                                                },
                                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF080808), checkedTrackColor = NeonBlue)
                                            )
                                        }
                                        HorizontalDivider(color = Color(0xFF302719))
                                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("Gapless playback", color = Color.White, fontWeight = FontWeight.Medium)
                                                    Text("Keep consecutive tracks playing without an intentional pause", color = Muted, fontSize = 11.sp)
                                                }
                                                Text("ON", color = NeonBlue, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            }
                                            HorizontalDivider(color = Color(0xFF302719))
                                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text("Crossfade", color = Color.White, fontWeight = FontWeight.Medium)
                                                        Text(if (crossfadeDurationMs == 0) "Off" else "Overlap tracks for ${crossfadeDurationMs / 1000} seconds", color = Muted, fontSize = 11.sp)
                                                    }
                                                    Text(if (crossfadeDurationMs == 0) "OFF" else "${crossfadeDurationMs / 1000}s", color = NeonBlue, fontWeight = FontWeight.Bold)
                                                }
                                                Slider(
                                                    value = crossfadeDurationMs.toFloat() / 1000f,
                                                    onValueChange = { crossfadeDurationMs = (it * 1000f).toInt() },
                                                    onValueChangeFinished = { preferences.edit().putInt("crossfade_duration_ms", crossfadeDurationMs).apply() },
                                                    valueRange = 0f..12f,
                                                    steps = 11,
                                                    colors = SliderDefaults.colors(thumbColor = NeonBlue, activeTrackColor = NeonBlue, inactiveTrackColor = Color(0xFF493F2B))
                                                )
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("Off", color = Muted, fontSize = 10.sp)
                                                    Text("6 sec", color = Muted, fontSize = 10.sp)
                                                    Text("12 sec", color = Muted, fontSize = 10.sp)
                                                }
                                            }
                                        }
                                        HorizontalDivider(color = Color(0xFF302719))
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("Playback speed", color = Color.White, fontWeight = FontWeight.Medium)
                                                    Text("Adjust the current player speed", color = Muted, fontSize = 11.sp)
                                                }
                                                Text(String.format("%.2fx", playbackSpeed), color = NeonBlue, fontWeight = FontWeight.Bold)
                                            }
                                            Slider(
                                                value = playbackSpeed,
                                                onValueChange = { speed ->
                                                    playbackSpeed = speed
                                                    controller?.setPlaybackParameters(PlaybackParameters(speed, 1f))
                                                },
                                                onValueChangeFinished = {
                                                    preferences.edit().putFloat("playback_speed", playbackSpeed).apply()
                                                },
                                                valueRange = 0.5f..2f,
                                                steps = 14,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = NeonBlue,
                                                    activeTrackColor = NeonBlue,
                                                    inactiveTrackColor = Color(0xFF493F2B)
                                                )
                                            )
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("0.5x", color = Muted, fontSize = 10.sp)
                                                Text("1.0x", color = Muted, fontSize = 10.sp)
                                                Text("2.0x", color = Muted, fontSize = 10.sp)
                                            }
                                        }
                                        HorizontalDivider(color = Color(0xFF302719))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("Repeat mode", color = Color.White, fontWeight = FontWeight.Medium)
                                                Text(
                                                    when (repeatMode) {
                                                        Player.REPEAT_MODE_ONE -> "Repeat current track"
                                                        Player.REPEAT_MODE_ALL -> "Repeat entire queue"
                                                        else -> "Repeat off"
                                                    },
                                                    color = Muted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            TextButton(onClick = {
                                                val next = when (repeatMode) {
                                                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                                                    Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                                                    else -> Player.REPEAT_MODE_OFF
                                                }
                                                repeatMode = next
                                                controller?.repeatMode = next
                                                preferences.edit().putInt("repeat_mode", next).apply()
                                            }) {
                                                Text("CHANGE", color = NeonBlue, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "settings_timer") {
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { showSleepTimer = true },
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.25f))
                            ) {
                                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Bedtime, contentDescription = null, tint = NeonBlue)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Sleep timer", color = Color.White, fontWeight = FontWeight.Medium)
                                        Text("Schedule playback to stop", color = Muted, fontSize = 11.sp)
                                    }
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Muted)
                                }
                            }
                        }
                        item(key = "settings_about") {
                            Text("SILVER PLAYER  •  GOLD LUXURY EDITION", color = Muted, fontSize = 10.sp, letterSpacing = 1.2.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
                        }
                    }
                    else if (selectedTab == "ForYou") {
                        item(key = "for_you_screen") {
                            val recommended = audioTracks.sortedWith(compareByDescending<AudioTrack> { playCounts[it.id] ?: 0 }.thenByDescending { it.id.toString() in favoriteIds }.thenBy { recentlyPlayedIds.indexOf(it.id).let { index -> if (index < 0) Int.MAX_VALUE else index } }).take(30)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("YOUR LISTENING TASTE", color = NeonBlue, fontWeight = FontWeight.Bold)
                                Text("Recommendations learn from your listening history and favorites. Your data stays on this device.", color = Muted, fontSize = 12.sp)
                                if (recommended.isEmpty()) Text("Play a few songs to build your personal recommendations.", color = Muted)
                                recommended.forEach { track ->
                                    PlaylistTrackRow(track = track, onClick = { playTrack(trackIndexes[track.id] ?: -1); selectedTab = "NowPlaying" }, onRemove = { })
                                }
                            }
                        }
                    }
                    else if (selectedTab == "History") {
                        item(key = "history_screen") {
                            val historyTracks = recentlyPlayedIds.mapNotNull { id -> audioTracks.firstOrNull { it.id == id } }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("RECENTLY PLAYED", color = NeonBlue, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { recentlyPlayedIds = emptyList(); preferences.edit().remove("recently_played_ids").apply() }) { Text("CLEAR", color = Color(0xFFFF6B80)) }
                                }
                                if (historyTracks.isEmpty()) Text("Your listening history will appear here.", color = Muted)
                                historyTracks.forEach { track -> PlaylistTrackRow(track = track, onClick = { playTrack(trackIndexes[track.id] ?: 0); selectedTab = "NowPlaying" }, onRemove = { recentlyPlayedIds = recentlyPlayedIds - track.id; preferences.edit().putString("recently_played_ids", recentlyPlayedIds.joinToString(",")).apply() }) }
                            }
                        }
                    }
                    else if (selectedTab == "AiDJ") {
                        item(key = "ai_dj_screen") {
                            AiDjScreen(
                                songCount = audioTracks.size,
                                favoriteCount = favoriteIds.size,
                                onSurprise = { playDjMix("surprise") },
                                onMoodMix = { mood -> playDjMix(mood) },
                                onNightMode = { playDjMix("night") }
                            )
                        }
                    }

                    // صفحه اصلی

                    else if (selectedTab == "Discover") {
                        item(key = "discover_intro") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("DISCOVER SOMETHING NEW", color = NeonBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                Text("Music beyond your library.", color = Muted, fontSize = 13.sp)
                            }
                        }
                        item(key = "discover_online") {
                            ExploreCard(title = "Online Music", subtitle = "Search songs and listen to preview clips", icon = Icons.Default.Cloud, color = NeonBlue, modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Online" })
                        }
                        item(key = "discover_persian_search") {
                            ExploreCard(title = "Persian Music Search", subtitle = "Search Persian song and artist names", icon = Icons.Default.MusicNote, color = Color(0xFFD4AF37), modifier = Modifier.fillMaxWidth(), onClick = {
                                onlineQuery = ""
                                onlineTracks = emptyList()
                                onlineError = "Enter a Persian song or artist name. Current catalog provider may have limited regional coverage."
                                selectedTab = "Online"
                            })
                        }
                        item(key = "discover_radiojavan") {
                            ExploreCard(title = "Radio Javan", subtitle = "Open the official Persian music search and player", icon = Icons.Default.OpenInBrowser, color = Color(0xFFD4AF37), modifier = Modifier.fillMaxWidth(), onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.radiojavan.com/search")))
                                } catch (_: Exception) {
                                    errorMessage = "Could not open Radio Javan."
                                }
                            })
                        }
                        item(key = "discover_radio") {
                            ExploreCard(title = "World Radio", subtitle = "Explore live stations from around the world", icon = Icons.Default.Radio, color = Color(0xFFD4AF37), modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Radio" })
                        }
                        item(key = "discover_ai") {
                            ExploreCard(title = "SILVER AI DJ", subtitle = "Mood mixes and music surprises", icon = Icons.Default.AutoAwesome, color = NeonPurple, modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "AiDJ" })
                        }
                    }

                    else if (selectedTab == "Tools") {
                        item(key = "tools_voice_search") {
                            VoiceSearchCard(onResult = { recognized ->
                                selectedTab = "Online"
                                searchOnlineFor(recognized)
                            })
                        }
                        item(key = "tools_downloads") {
                            ExploreCard(title = "Download Manager", subtitle = "Manage permitted audio downloads", icon = Icons.Default.Download, color = NeonBlue, modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Downloads" })
                        }
                        item(key = "tools_equalizer") {
                            ExploreCard(title = "Professional Equalizer", subtitle = "Live system audio effects and frequency tuning", icon = Icons.Default.Tune, color = NeonBlue, modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Equalizer" })
                        }
                        item(key = "tools_settings") {
                            ExploreCard(title = "Player Settings", subtitle = "Gold Luxury appearance and playback controls", icon = Icons.Default.Settings, color = NeonBlue, modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Settings" })
                        }
                        item(key = "tools_intro") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("YOUR MUSIC TOOLS", color = NeonBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                Text("Useful controls for every listening moment.", color = Muted, fontSize = 13.sp)
                            }
                        }
                        item(key = "tools_road_trip") {
                            ExploreCard(title = "SILVER ROAD TRIP", subtitle = "Build a playlist for your journey time", icon = Icons.Default.Route, color = Color(0xFFD4AF37), modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "RoadTrip" })
                        }
                        item(key = "tools_driving") {
                            ExploreCard(title = "Driving Mode", subtitle = "Large, distraction-reduced playback controls", icon = Icons.Default.DirectionsCar, color = Color(0xFFD4AF37), modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Driving" })
                        }
                        item(key = "tools_queue") {
                            ExploreCard(title = "Play Queue", subtitle = "Manage what plays next", icon = Icons.Default.QueueMusic, color = NeonBlue, modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Queue" })
                        }
                        item(key = "tools_history") {
                            ExploreCard(title = "Listening History", subtitle = "${recentlyPlayedIds.size} recently played tracks", icon = Icons.Default.History, color = Color(0xFFD4AF37), modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "History" })
                        }
                        item(key = "tools_for_you") {
                            ExploreCard(title = "Made for You", subtitle = "Recommendations based on your listening habits", icon = Icons.Default.AutoAwesome, color = Color(0xFFFFC857), modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "ForYou" })
                        }
                        item(key = "tools_volume") {
                            ExploreCard(title = "Auto Volume Leveling", subtitle = if (volumeLevelingEnabled) "Enabled • soft loudness boost" else "Disabled • keep original output", icon = Icons.Default.VolumeUp, color = NeonBlue, modifier = Modifier.fillMaxWidth(), onClick = {
                                volumeLevelingEnabled = !volumeLevelingEnabled
                                preferences.edit().putBoolean("volume_leveling_enabled", volumeLevelingEnabled).apply()
                            })
                        }
                        item(key = "tools_widget") {
                            ExploreCard(title = "SILVER Home Widget", subtitle = "Find SILVER PLAYER in your phone's widget picker", icon = Icons.Default.Widgets, color = NeonPurple, modifier = Modifier.fillMaxWidth(), onClick = {
                                context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            })
                        }
                    }

                    // صفحه اصلی Black & Gold Luxury
                    else if (selectedTab == "Home") {
                        item(key = "home_brand_header") {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("SILVER PLAYER", color = Color(0xFFF5D76E), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                                    Text("THE ART OF SOUND", color = Muted, fontSize = 9.sp, letterSpacing = 2.sp)
                                }
                                Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Color(0xFFF5D76E), Color(0xFF8A6818)))), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.GraphicEq, contentDescription = "Silver Player", tint = Color(0xFF090909), modifier = Modifier.size(25.dp))
                                }
                            }
                        }
                        item(key = "home_featured") {
                            Card(modifier = Modifier.fillMaxWidth().height(248.dp).clickable { selectedTab = "ForYou" }, shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)), border = BorderStroke(1.dp, Color(0xFFD4AF37).copy(alpha = 0.65f))) {
                                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF49350D), Color(0xFF211909), Color(0xFF090909)))).padding(20.dp)) {
                                    Box(Modifier.align(Alignment.CenterEnd).size(166.dp).clip(RoundedCornerShape(100.dp)).background(Brush.radialGradient(listOf(Color(0xFFF5D76E).copy(alpha = .38f), Color(0xFF17120A), Color.Transparent))), contentAlignment = Alignment.Center) {
                                        Box(Modifier.size(126.dp).clip(RoundedCornerShape(100.dp)).background(Color(0xFF080808)).border(1.dp, Color(0xFFD4AF37).copy(alpha = .8f), RoundedCornerShape(100.dp)), contentAlignment = Alignment.Center) {
                                            Box(Modifier.size(92.dp).clip(RoundedCornerShape(100.dp)).background(Brush.radialGradient(listOf(Color(0xFFB88A25), Color(0xFF17120A), Color(0xFF050505)))), contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFF5D76E), modifier = Modifier.size(36.dp))
                                            }
                                        }
                                    }
                                    Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.68f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("PREMIUM COLLECTION", color = Color(0xFFF5D76E), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                                        Text("Your music.\nYour moment.", color = Color.White, fontSize = 28.sp, lineHeight = 31.sp, fontWeight = FontWeight.Black)
                                        Text("A refined listening experience.", color = Color(0xFFC5BDAA), fontSize = 11.sp)
                                        Button(onClick = { selectedTab = "ForYou" }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD4AF37), contentColor = Color(0xFF090909)), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                                            Text("EXPLORE MIX", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                            Spacer(Modifier.width(6.dp))
                                            Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else if (selectedTab == "Playlists") {
                        item(key = "playlists_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectedPlaylistName != null) {
                                    TextButton(onClick = { selectedPlaylistName = null }) {
                                        Icon(Icons.Default.ArrowBack, contentDescription = null, tint = NeonBlue)
                                        Text("All playlists", color = NeonBlue)
                                    }
                                } else {
                                    Text("YOUR PLAYLISTS", color = NeonBlue, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { showCreatePlaylist = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Create")
                                }
                            }
                        }

                        if (selectedPlaylistName == null) {
                            if (playlists.isEmpty()) {
                                item(key = "playlists_empty") {
                                    Text("No playlists yet. Create your first playlist.", color = Muted)
                                }
                            }
                            items(playlists, key = { it.name }) { playlist ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable { selectedPlaylistName = playlist.name },
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.QueueMusic, contentDescription = null, tint = NeonBlue, modifier = Modifier.size(30.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(playlist.name, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text("${playlist.trackIds.size} songs", color = Muted, fontSize = 12.sp)
                                        }
                                        IconButton(onClick = {
                                            savePlaylists(playlists.filterNot { it.name == playlist.name })
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete playlist", tint = Color(0xFFFF6B80))
                                        }
                                    }
                                }
                            }
                        } else {
                            val activePlaylist = playlists.firstOrNull { it.name == selectedPlaylistName }
                            val playlistTracks = activePlaylist?.trackIds?.mapNotNull { id -> audioTracks.firstOrNull { it.id == id } } ?: emptyList()
                            item(key = "playlist_detail_title") {
                                Text(selectedPlaylistName ?: "", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                Text("${playlistTracks.size} songs in this playlist", color = Muted, fontSize = 12.sp)
                            }
                            if (playlistTracks.isEmpty()) {
                                item(key = "playlist_detail_empty") {
                                    Text("This playlist is empty. Open Library and use the add button beside a song.", color = Muted, fontSize = 12.sp)
                                }
                            }
                            items(playlistTracks, key = { it.id }) { track ->
                                PlaylistTrackRow(
                                    track = track,
                                    onClick = { playTrack(trackIndexes[track.id] ?: -1) },
                                    onRemove = { removeTrackFromPlaylist(selectedPlaylistName!!, track.id) }
                                )
                            }
                        }
                    }

                    // جستجوی آنلاین موسیقی و رادیوی اینترنتی

                    else if (selectedTab == "Online") {

                        item(key = "online_search_box") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = onlineQuery,
                                    onValueChange = { onlineQuery = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("Search song or artist...", color = Muted) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Search, contentDescription = null, tint = NeonBlue)
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(18.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NeonPurple,
                                        unfocusedBorderColor = Color(0xFF211B10),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        cursorColor = NeonBlue
                                    )
                                )
                                Button(
                                    onClick = searchOnline,
                                    enabled = onlineQuery.isNotBlank() && !loadingOnline,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                                ) {
                                    if (loadingOnline) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text("Search online previews")
                                }
                                Text(
                                    "Search uses iTunes preview clips. Track availability depends on your region.",
                                    color = Muted,
                                    fontSize = 11.sp
                                )
                                if (onlineError.isNotEmpty()) {
                                    Text(onlineError, color = Color(0xFFFF6B80), fontSize = 12.sp)
                                }
                            }
                        }

                        items(onlineTracks, key = { it.id }) { track ->
                            OnlineTrackRow(track = track) {
                                playOnlineStream(track.title, track.artist, track.previewUrl)
                            }
                        }
                    }

                    else if (selectedTab == "Downloads") {
                        item(key = "downloads_screen") { DownloadManagerScreen() }
                    }

                    else if (selectedTab == "Radio") {

                        item(key = "radio_intro") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "WORLD RADIO",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Live internet stations from the Radio Browser directory.",
                                    color = Muted,
                                    fontSize = 12.sp
                                )
                                if (loadingRadio) {
                                    CircularProgressIndicator(color = NeonBlue)
                                }
                                if (radioError.isNotEmpty()) {
                                    Text(radioError, color = Color(0xFFFF6B80), fontSize = 12.sp)
                                    TextButton(onClick = {
                                        radioStations = emptyList()
                                        loadRadio()
                                    }) { Text("Retry", color = NeonBlue) }
                                }
                            }
                        }

                        items(radioStations, key = { it.id }) { station ->
                            RadioStationRow(station = station) {
                                playOnlineStream(station.name, station.country, station.streamUrl)
                            }
                        }
                    }

                    else if (selectedTab == "Driving") {
                        // Driving controls are rendered above.
                    }

                    // کتابخانه، علاقه مندی و جستجو

                    else {

                        if (selectedTab == "Library" || selectedTab == "Favorites") {
                            item(key = "library_shortcuts") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        Triple("Songs", "Library", Icons.Default.LibraryMusic),
                                        Triple("Favorites", "Favorites", Icons.Default.Favorite),
                                        Triple("Playlists", "Playlists", Icons.Default.QueueMusic)
                                    ).forEach { (label, destination, icon) ->
                                        FilterChip(
                                            selected = selectedTab == destination,
                                            onClick = {
                                                selectedTab = destination
                                                searchQuery = ""
                                                if (destination == "Library" && audioTracks.isEmpty()) {
                                                    if (hasAudioPermission(context)) refreshLibrary()
                                                    else permissionLauncher.launch(audioPermission())
                                                }
                                            },
                                            label = { Text(label, fontSize = 11.sp) },
                                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color(0xFF2A2110),
                                                selectedLabelColor = NeonBlue,
                                                selectedLeadingIconColor = NeonBlue,
                                                labelColor = Muted,
                                                iconColor = Muted
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "search_field") {

                            OutlinedTextField(
                                value = searchQuery,

                                onValueChange = {
                                    searchQuery = it
                                },

                                modifier = Modifier.fillMaxWidth(),

                                placeholder = {
                                    Text(
                                        "Search songs or artists...",
                                        color = Muted
                                    )
                                },

                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = NeonBlue
                                    )
                                },

                                trailingIcon = {

                                    if (searchQuery.isNotEmpty()) {

                                        IconButton(
                                            onClick = {
                                                searchQuery = ""
                                            }
                                        ) {

                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Clear",
                                                tint = Muted
                                            )
                                        }
                                    }
                                },

                                singleLine = true,

                                shape = RoundedCornerShape(18.dp),

                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeonPurple,
                                    unfocusedBorderColor =
                                        Color(0xFF211B10),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = NeonBlue
                                )
                            )
                        }

                        if (loadingLibrary) {

                            item(key = "loading") {

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(30.dp),
                                    contentAlignment = Alignment.Center
                                ) {

                                    CircularProgressIndicator(
                                        color = NeonBlue
                                    )
                                }
                            }

                        } else if (filteredTracks.isEmpty()) {

                            item(key = "empty") {

                                Text(
                                    if (selectedTab == "Favorites")
                                        "No favorite songs yet."
                                    else
                                        "No matching songs found.",

                                    color = Muted,
                                    fontSize = 13.sp
                                )
                            }

                        } else {

                            // فقط آهنگ های قابل مشاهده ساخته می شوند

                            items(
                                items = filteredTracks,
                                key = { track -> track.id }
                            ) { track ->

                                val originalIndex =
                                    trackIndexes[track.id] ?: -1

                                AudioTrackRow(
                                    track = track,

                                    onAddToPlaylist = { trackToAddToPlaylist = track },

                                    isFavorite =
                                        track.id.toString() in favoriteIds,

                                    onClick = {
                                        playTrack(originalIndex)
                                    },

                                    onFavoriteClick = {
                                        toggleFavorite(track)
                                    }
                                )
                            }
                        }
                    }

                    // پیام خطا

                    if (errorMessage.isNotEmpty()) {

                        item(key = "error") {

                            Text(
                                errorMessage,
                                color = Color(0xFFFF6B80),
                                fontSize = 12.sp
                            )
                        }
                    }

                    item(key = "bottom_space") {
                        Spacer(Modifier.height(8.dp))
                    }
                }

                // مینی پلیر

                MiniPlayer(
                    title = currentTitle,
                    onOpen = { selectedTab = "NowPlaying" },
                    playing = playing,
                    position = position,
                    duration = duration,

                    onPlay = {
                        controller?.let {
                            if (it.isPlaying) {
                                it.pause()
                            } else {
                                it.play()
                            }
                        }
                    },

                    onNext = {
                        controller?.seekToNextMediaItem()
                    },

                    onPrevious = {
                        controller?.seekToPreviousMediaItem()
                    },

                    onSeek = {
                        controller?.seekTo(it)
                    }
                )

                // نوار ناوبری

                NavigationBar(
                    containerColor = Color(0xFF080808),
                    contentColor = Color.White
                ) {
                    val tabs = listOf(
                        Triple("Home", Icons.Default.Home, "Home"),
                        Triple("Explore", Icons.Default.Explore, "Discover"),
                        Triple("Player", Icons.Default.Album, "NowPlaying"),
                        Triple("Library", Icons.Default.LibraryMusic, "Library"),
                        Triple("More", Icons.Default.Settings, "Tools")
                    )
                    tabs.forEach { (label, icon, key) ->
                        NavigationBarItem(
                            selected = selectedTab == key,
                            onClick = {
                                selectedTab = key
                                searchQuery = ""
                                if (key == "Library" && audioTracks.isEmpty()) {
                                    if (hasAudioPermission(context)) refreshLibrary()
                                    else permissionLauncher.launch(audioPermission())
                                }
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = NeonBlue,
                                selectedTextColor = NeonBlue,
                                indicatorColor = Color(0xFF2A2110),
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AudioTrackRow(
    track: AudioTrack,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onAddToPlaylist: () -> Unit = {}
) {

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable {
                onClick()
            },

        shape = RoundedCornerShape(15.dp),

        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF101010)
        ),

        border = BorderStroke(
            1.dp,
            NeonPurple.copy(alpha = 0.2f)
        )
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),

            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(45.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF2A2110)),

                contentAlignment = Alignment.Center
            ) {

                Icon(
                    Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = NeonBlue
                )
            }

            Spacer(Modifier.width(13.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    track.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1
                )

                Text(
                    track.artist,
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            IconButton(onClick = onAddToPlaylist) {
                Icon(Icons.Default.PlaylistAdd, contentDescription = "Add to playlist", tint = NeonBlue)
            }

            IconButton(
                onClick = onFavoriteClick
            ) {

                Icon(
                    if (isFavorite)
                        Icons.Default.Favorite
                    else
                        Icons.Default.FavoriteBorder,

                    contentDescription = "Favorite",

                    tint = if (isFavorite)
                        Color(0xFFD4AF37)
                    else
                        Muted
                )
            }

            Icon(
                Icons.Default.PlayCircle,
                contentDescription = "Play",
                tint = NeonPurple,
                modifier = Modifier.size(27.dp)
            )
        }
    }
}

@Composable
fun ExploreCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {

    Card(
        modifier = modifier
            .height(112.dp)
            .clickable {
                onClick()
            },

        shape = RoundedCornerShape(18.dp),

        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF11100D)
        ),

        border = BorderStroke(
            1.dp,
            color.copy(alpha = 0.42f)
        )
    ) {

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),

            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(32.dp)
            )

            Spacer(Modifier.width(16.dp))

            Column {

                Text(
                    title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )

                Text(
                    subtitle,
                    color = Muted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
fun MiniPlayer(
    title: String,
    playing: Boolean,
    onOpen: () -> Unit,
    position: Long,
    duration: Long,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit
) {

    var dragging by remember {
        mutableStateOf(false)
    }

    var draggingPosition by remember {
        mutableFloatStateOf(0f)
    }

    val maxDuration = duration
        .coerceAtLeast(1L)
        .toFloat()

    val sliderPosition = if (dragging) {
        draggingPosition
    } else {
        position.toFloat().coerceIn(0f, maxDuration)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 12.dp,
                vertical = 8.dp
            )
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF241B08),
                        Color(0xFF111111)
                    )
                )
            )
            .border(
                1.dp,
                NeonPurple.copy(alpha = 0.4f),
                RoundedCornerShape(18.dp)
            )
            .padding(
                horizontal = 12.dp,
                vertical = 10.dp
            )
            .clickable(onClick = onOpen)
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = NeonPurple,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(27.dp)
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )

                Text(
                    if (playing)
                        "Now playing"
                    else
                        "Ready to play",

                    color = Muted,
                    fontSize = 10.sp
                )
            }

            IconButton(onClick = onPrevious) {

                Icon(
                    Icons.Default.SkipPrevious,
                    contentDescription = "Previous",
                    tint = Color.White
                )
            }

            IconButton(onClick = onPlay) {

                Icon(
                    if (playing)
                        Icons.Default.Pause
                    else
                        Icons.Default.PlayArrow,

                    contentDescription = "Play or Pause",

                    tint = NeonBlue,
                    modifier = Modifier.size(30.dp)
                )
            }

            IconButton(onClick = onNext) {

                Icon(
                    Icons.Default.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White
                )
            }
        }

        Slider(
            value = sliderPosition,

            onValueChange = { value ->

                dragging = true
                draggingPosition = value
            },

            onValueChangeFinished = {

                if (dragging) {
                    onSeek(draggingPosition.toLong())
                }

                dragging = false
            },

            valueRange = 0f..maxDuration,

            enabled = duration > 0,

            colors = SliderDefaults.colors(
                thumbColor = NeonBlue,
                activeTrackColor = NeonPurple,
                inactiveTrackColor = Color(0xFF49412F)
            ),

            modifier = Modifier
                .fillMaxWidth()
                .height(25.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Text(
                formatDuration(position),
                color = NeonBlue,
                fontSize = 10.sp
            )

            Text(
                formatDuration(duration),
                color = Muted,
                fontSize = 10.sp
            )
        }
    }
}



@Composable
private fun PlaylistTrackRow(
    track: AudioTrack,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = null, tint = NeonBlue)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(track.artist, color = Muted, fontSize = 11.sp, maxLines = 1)
            }
            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = NeonPurple)
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, contentDescription = "Remove from playlist", tint = Color(0xFFFF6B80))
            }
        }
    }
}

@Composable
private fun GoldEqualizerScreen(audioSessionId: Int, preferences: android.content.SharedPreferences) {
    val gold = Color(0xFFD4AF37)
    val shine = Color(0xFFF5D76E)
    val effect = remember(audioSessionId) {
        if (audioSessionId > 0) try { android.media.audiofx.Equalizer(0, audioSessionId) } catch (_: Exception) { null } else null
    }
    DisposableEffect(effect) { onDispose { try { effect?.release() } catch (_: Exception) {} } }
    val count = effect?.numberOfBands?.toInt() ?: 0
    val limits = try { effect?.bandLevelRange ?: shortArrayOf(-1500, 1500) } catch (_: Exception) { shortArrayOf(-1500, 1500) }
    var enabled by remember { mutableStateOf(preferences.getBoolean("equalizer_enabled", false)) }
    var error by remember { mutableStateOf(false) }
    var levels by remember(effect) {
        mutableStateOf((0 until count).map { i ->
            try {
                val saved = preferences.getInt("eq_band_$i", Int.MIN_VALUE)
                if (saved == Int.MIN_VALUE) effect!!.getBandLevel(i.toShort()) else saved.toShort()
            } catch (_: Exception) { 0.toShort() }
        })
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, gold.copy(alpha = .4f))) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SILVER SOUND ENGINE", color = shine, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(if (effect == null) "Start playback to connect audio effects" else "Connected to active audio session", color = Muted, fontSize = 11.sp)
                }
                Switch(checked = enabled, onCheckedChange = {
                    enabled = it
                    preferences.edit().putBoolean("equalizer_enabled", it).apply()
                    try { effect?.enabled = it; error = effect == null } catch (_: Exception) { error = true }
                }, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = gold))
            }
        }
        Text("FREQUENCY CONTROL", color = shine, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        if (count > 0) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, gold.copy(alpha = .3f))) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(Modifier.fillMaxWidth().height(235.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        repeat(count) { i ->
                            val hz = try { effect!!.getCenterFreq(i.toShort()) / 1000 } catch (_: Exception) { 0 }
                            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text("${levels[i].toInt() / 100}dB", color = shine, fontSize = 8.sp)
                                Slider(value = levels[i].toFloat(), onValueChange = { v ->
                                    val level = v.toInt().toShort()
                                    levels = levels.toMutableList().also { it[i] = level }
                                    try { effect?.setBandLevel(i.toShort(), level) } catch (_: Exception) { error = true }
                                }, onValueChangeFinished = { preferences.edit().putInt("eq_band_$i", levels[i].toInt()).apply() },
                                    valueRange = limits[0].toFloat()..limits[1].toFloat(), modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(thumbColor = shine, activeTrackColor = gold, inactiveTrackColor = Color(0xFF493F2B)))
                                Text(if (hz >= 1000) "${hz / 1000}k" else "${hz}Hz", color = Muted, fontSize = 8.sp)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("BASS", color = shine, fontSize = 9.sp)
                        Text("TREBLE", color = shine, fontSize = 9.sp)
                    }
                }
            }
        }
        if (error) Text("This device does not support the requested audio effect.", color = Color(0xFFFFB4A9), fontSize = 11.sp)
        OutlinedButton(onClick = {
            try {
                effect?.usePreset(0)
                levels = List(count) { 0.toShort() }
                for (i in 0 until count) {
                    effect?.setBandLevel(i.toShort(), 0)
                    preferences.edit().putInt("eq_band_$i", 0).apply()
                }
            } catch (_: Exception) { error = true }
        }, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, gold), colors = ButtonDefaults.outlinedButtonColors(contentColor = shine)) {
            Icon(Icons.Default.RestartAlt, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("RESET EQUALIZER")
        }
    }
}
