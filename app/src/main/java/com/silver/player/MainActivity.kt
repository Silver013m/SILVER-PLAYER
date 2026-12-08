
package com.silver.player

import android.Manifest
import android.content.ComponentName
import android.content.Context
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
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Background = Color(0xFF080812)
private val NeonPurple = Color(0xFFB44CFF)
private val NeonBlue = Color(0xFF36CFFF)
private val Muted = Color(0xFF9995AA)

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val duration: Long,
    val uri: Uri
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
    val tracks = mutableListOf<AudioTrack>()
    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION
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

        val idColumn =
            cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)

        val titleColumn =
            cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)

        val artistColumn =
            cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

        val durationColumn =
            cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idColumn)
            val title = cursor.getString(titleColumn) ?: "Unknown song"
            val artist = cursor.getString(artistColumn) ?: "Unknown artist"
            val duration = cursor.getLong(durationColumn)

            val uri = Uri.withAppendedPath(
                collection,
                id.toString()
            )

            tracks.add(
                AudioTrack(id, title, artist, duration, uri)
            )
        }
    }

    return tracks
}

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

    var playing by remember { mutableStateOf(false) }
    var currentTitle by remember {
        mutableStateOf("No song selected")
    }

    var selectedTab by remember {
        mutableStateOf("Home")
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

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

    var searchQuery by remember {
        mutableStateOf("")
    }

    var loadingLibrary by remember {
        mutableStateOf(false)
    }

    val sessionToken = remember {
        SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )
    }

    val controllerFuture = remember(sessionToken) {
        MediaController.Builder(context, sessionToken)
            .buildAsync()
    }

    val refreshLibrary: () -> Unit = {
        scope.launch {
            loadingLibrary = true
            errorMessage = ""

            try {
                audioTracks = withContext(Dispatchers.IO) {
                    queryAudioTracks(context)
                }

                if (audioTracks.isEmpty()) {
                    errorMessage = "No music files found."
                }
            } catch (e: Exception) {
                errorMessage = "Could not scan music files."
            }

            loadingLibrary = false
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

    LaunchedEffect(controllerFuture) {
        controllerFuture.addListener(
            {
                try {
                    controller = controllerFuture.get()
                } catch (e: Exception) {
                    errorMessage = "Playback service connection failed."
                }
            },
            Runnable::run
        )
    }

    DisposableEffect(controller) {
        val player = controller

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                currentTitle =
                    mediaItem?.mediaMetadata?.title?.toString()
                        ?: "Unknown song"
            }

            override fun onPlayerError(
                error: androidx.media3.common.PlaybackException
            ) {
                errorMessage =
                    "Playback error: ${error.message ?: "Unknown error"}"
            }
        }

        player?.addListener(listener)

        onDispose {
            player?.removeListener(listener)
        }
    }

    LaunchedEffect(controller) {
        while (true) {
            controller?.let { player ->
                duration = if (player.duration > 0) {
                    player.duration
                } else {
                    0L
                }

                position = player.currentPosition.coerceAtLeast(0L)
                playing = player.isPlaying
            }

            delay(500)
        }
    }

    fun toggleFavorite(track: AudioTrack) {
        val updated = favoriteIds.toMutableSet()
        val key = track.id.toString()

        if (updated.contains(key)) {
            updated.remove(key)
        } else {
            updated.add(key)
        }

        favoriteIds = updated

        preferences.edit()
            .putStringSet("favorite_song_ids", updated.toSet())
            .apply()
    }

    fun playTrack(index: Int) {
        val player = controller

        if (player == null) {
            errorMessage = "Player is still connecting."
            return
        }

        if (audioTracks.isEmpty() || index !in audioTracks.indices) {
            errorMessage = "Music library is empty."
            return
        }

        try {
            val mediaItems = audioTracks.map { track ->
                MediaItem.Builder()
                    .setUri(track.uri)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .build()
                    )
                    .build()
            }

            player.setMediaItems(
                mediaItems,
                index,
                C.TIME_UNSET
            )

            player.prepare()
            player.play()
            errorMessage = ""

        } catch (e: Exception) {
            errorMessage = "Could not play this song."
        }
    }

    val filteredTracks = audioTracks.filter { track ->
        val matchesSearch =
            track.title.contains(searchQuery, ignoreCase = true) ||
            track.artist.contains(searchQuery, ignoreCase = true)

        val matchesTab =
            selectedTab != "Favorites" ||
            favoriteIds.contains(track.id.toString())

        matchesSearch && matchesTab
    }

    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Background
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                ) {

                    Spacer(Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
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
                            onClick = { refreshLibrary() }
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = NeonPurple
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    Text(
                        when (selectedTab) {
                            "Library" -> "MY LIBRARY"
                            "Favorites" -> "FAVORITES"
                            "Search" -> "SEARCH MUSIC"
                            "Radio" -> "INTERNET RADIO"
                            else -> "Feel the music."
                        },
                        color = Color.White,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        when (selectedTab) {
                            "Library" -> "${audioTracks.size} songs found"
                            "Favorites" -> "${filteredTracks.size} favorite songs"
                            "Radio" -> "Worldwide stations"
                            else -> "Your world. Your sound."
                        },
                        color = Muted,
                        fontSize = 13.sp
                    )

                    Spacer(Modifier.height(20.dp))

                    if (selectedTab == "Home") {

                        ExploreCard(
                            title = "My Music Library",
                            subtitle = "Browse all songs on your phone",
                            icon = Icons.Default.LibraryMusic,
                            color = NeonPurple,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                selectedTab = "Library"
                                searchQuery = ""
                                if (hasAudioPermission(context)) {
                                    refreshLibrary()
                                } else {
                                    permissionLauncher.launch(audioPermission())
                                }
                            }
                        )

                        Spacer(Modifier.height(14.dp))

                        ExploreCard(
                            title = "Favorites",
                            subtitle = "Your favorite songs",
                            icon = Icons.Default.Favorite,
                            color = NeonPurple,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                selectedTab = "Favorites"
                                searchQuery = ""
                            }
                        )

                        Spacer(Modifier.height(14.dp))

                        ExploreCard(
                            title = "Online Music",
                            subtitle = "Discover music online",
                            icon = Icons.Default.Cloud,
                            color = NeonBlue,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                selectedTab = "Online"
                            }
                        )

                        Spacer(Modifier.height(14.dp))

                        ExploreCard(
                            title = "Internet Radio",
                            subtitle = "Listen to stations worldwide",
                            icon = Icons.Default.Radio,
                            color = Color(0xFF00E6B8),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                selectedTab = "Radio"
                            }
                        )

                        Spacer(Modifier.height(25.dp))

                        Text(
                            "YOUR COLLECTION",
                            color = NeonBlue,
                            fontSize = 12.sp,
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "${audioTracks.size} songs in your library",
                            color = Muted,
                            fontSize = 13.sp
                        )

                    } else if (selectedTab == "Radio" ||
                        selectedTab == "Online") {

                        ExploreCard(
                            title = if (selectedTab == "Radio")
                                "Internet Radio"
                            else
                                "Online Music",
                            subtitle = "Online playback will be added in the next stage.",
                            icon = if (selectedTab == "Radio")
                                Icons.Default.Radio
                            else
                                Icons.Default.Cloud,
                            color = NeonBlue,
                            modifier = Modifier.fillMaxWidth()
                        )

                    } else {

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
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
                                        onClick = { searchQuery = "" }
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
                                unfocusedBorderColor = Color(0xFF30283E),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = NeonBlue
                            )
                        )

                        Spacer(Modifier.height(18.dp))

                        if (loadingLibrary) {
                            CircularProgressIndicator(color = NeonBlue)
                        } else if (filteredTracks.isEmpty()) {
                            Text(
                                if (selectedTab == "Favorites")
                                    "No favorite songs yet."
                                else
                                    "No matching songs found.",
                                color = Muted,
                                fontSize = 13.sp
                            )
                        } else {
                            filteredTracks.forEach { track ->
                                val originalIndex = audioTracks.indexOf(track)

                                AudioTrackRow(
                                    track = track,
                                    isFavorite = favoriteIds.contains(
                                        track.id.toString()
                                    ),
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

                    if (errorMessage.isNotEmpty()) {
                        Spacer(Modifier.height(15.dp))
                        Text(
                            errorMessage,
                            color = Color(0xFFFF6B80),
                            fontSize = 12.sp
                        )
                    }

                    Spacer(Modifier.height(25.dp))
                }

                MiniPlayer(
                    title = currentTitle,
                    playing = playing,
                    position = position,
                    duration = duration,
                    onPlay = {
                        controller?.let {
                            if (it.isPlaying) it.pause() else it.play()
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

                NavigationBar(
                    containerColor = Color(0xFF10101D),
                    contentColor = Color.White
                ) {
                    val tabs = listOf(
                        Triple("Home", Icons.Default.Home, "Home"),
                        Triple("Search", Icons.Default.Search, "Search"),
                        Triple("Library", Icons.Default.LibraryMusic, "Library"),
                        Triple("Favorites", Icons.Default.Favorite, "Favorites")
                    )

                    tabs.forEach { (label, icon, key) ->
                        NavigationBarItem(
                            selected = selectedTab == key,
                            onClick = {
                                selectedTab = key
                                searchQuery = ""

                                if (key == "Library" &&
                                    !hasAudioPermission(context)) {
                                    permissionLauncher.launch(audioPermission())
                                } else if (key == "Library") {
                                    refreshLibrary()
                                }
                            },
                            icon = {
                                Icon(icon, contentDescription = label)
                            },
                            label = {
                                Text(label, fontSize = 10.sp)
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = NeonBlue,
                                selectedTextColor = NeonBlue,
                                indicatorColor = Color(0xFF29203D),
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
    onFavoriteClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF171522)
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
                    .background(Color(0xFF29203D)),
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

            IconButton(onClick = onFavoriteClick) {
                Icon(
                    if (isFavorite) Icons.Default.Favorite
                    else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) Color(0xFFFF4F83) else Muted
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
            .height(105.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF171522)
        ),
        border = BorderStroke(
            1.dp,
            color.copy(alpha = 0.35f)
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
    position: Long,
    duration: Long,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var draggingPosition by remember { mutableFloatStateOf(0f) }

    val maxDuration = duration.coerceAtLeast(1L).toFloat()

    val sliderPosition = if (dragging) {
        draggingPosition
    } else {
        position.toFloat().coerceIn(0f, maxDuration)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF251438),
                        Color(0xFF142033)
                    )
                )
            )
            .border(
                1.dp,
                NeonPurple.copy(alpha = 0.4f),
                RoundedCornerShape(18.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = NeonPurple,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(27.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )

                Text(
                    if (playing) "Now playing" else "Ready to play",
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
                    if (playing) Icons.Default.Pause
                    else Icons.Default.PlayArrow,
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
                onSeek(value.toLong())
            },
            onValueChangeFinished = {
                dragging = false
            },
            valueRange = 0f..maxDuration,
            enabled = duration > 0,
            colors = SliderDefaults.colors(
                thumbColor = NeonBlue,
                activeTrackColor = NeonPurple,
                inactiveTrackColor = Color(0xFF494052)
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
