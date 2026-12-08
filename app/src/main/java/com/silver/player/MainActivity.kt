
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

    val tracks = ArrayList<AudioTrack>()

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

        while (cursor.moveToNext()) {

            val id = cursor.getLong(idColumn)

            val title = cursor.getString(titleColumn)
                ?: "Unknown song"

            val artist = cursor.getString(artistColumn)
                ?: "Unknown artist"

            val duration = cursor.getLong(durationColumn)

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
                    uri
                )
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

    var playing by remember {
        mutableStateOf(false)
    }

    var currentTitle by remember {
        mutableStateOf("No song selected")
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

    var searchQuery by remember {
        mutableStateOf("")
    }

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
            player.play()

            errorMessage = ""

        } catch (e: Exception) {

            errorMessage = "Could not play this song."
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

                        Column {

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
                                    "Library" ->
                                        "${audioTracks.size} songs found"

                                    "Favorites" ->
                                        "${filteredTracks.size} favorite songs"

                                    "Radio" ->
                                        "Worldwide stations"

                                    else ->
                                        "Your world. Your sound."
                                },
                                color = Muted,
                                fontSize = 13.sp
                            )
                        }
                    }

                    // صفحه اصلی

                    if (selectedTab == "Home") {

                        item(key = "home_library") {

                            ExploreCard(
                                title = "My Music Library",
                                subtitle = "Browse all songs on your phone",
                                icon = Icons.Default.LibraryMusic,
                                color = NeonPurple,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    selectedTab = "Library"
                                    searchQuery = ""

                                    if (audioTracks.isEmpty()) {
                                        if (hasAudioPermission(context)) {
                                            refreshLibrary()
                                        } else {
                                            permissionLauncher.launch(
                                                audioPermission()
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        item(key = "home_favorites") {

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
                        }

                        item(key = "home_online") {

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
                        }

                        item(key = "home_radio") {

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
                        }

                        item(key = "home_collection") {

                            Column {

                                Text(
                                    "YOUR COLLECTION",
                                    color = NeonBlue,
                                    fontSize = 12.sp,
                                    letterSpacing = 2.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Spacer(Modifier.height(8.dp))

                                Text(
                                    "${audioTracks.size} songs in your library",
                                    color = Muted,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    // رادیو و آنلاین

                    else if (
                        selectedTab == "Radio" ||
                        selectedTab == "Online"
                    ) {

                        item(key = "online_card") {

                            ExploreCard(
                                title = if (selectedTab == "Radio")
                                    "Internet Radio"
                                else
                                    "Online Music",

                                subtitle =
                                    "Online playback will be added in the next stage.",

                                icon = if (selectedTab == "Radio")
                                    Icons.Default.Radio
                                else
                                    Icons.Default.Cloud,

                                color = NeonBlue,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // کتابخانه، علاقه مندی و جستجو

                    else {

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
                                        Color(0xFF30283E),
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
                    containerColor = Color(0xFF10101D),
                    contentColor = Color.White
                ) {

                    val tabs = listOf(
                        Triple(
                            "Home",
                            Icons.Default.Home,
                            "Home"
                        ),
                        Triple(
                            "Search",
                            Icons.Default.Search,
                            "Search"
                        ),
                        Triple(
                            "Library",
                            Icons.Default.LibraryMusic,
                            "Library"
                        ),
                        Triple(
                            "Favorites",
                            Icons.Default.Favorite,
                            "Favorites"
                        )
                    )

                    tabs.forEach { (label, icon, key) ->

                        NavigationBarItem(

                            selected = selectedTab == key,

                            onClick = {

                                selectedTab = key
                                searchQuery = ""

                                if (
                                    key == "Library" &&
                                    audioTracks.isEmpty()
                                ) {

                                    if (hasAudioPermission(context)) {
                                        refreshLibrary()
                                    } else {
                                        permissionLauncher.launch(
                                            audioPermission()
                                        )
                                    }
                                }
                            },

                            icon = {
                                Icon(
                                    icon,
                                    contentDescription = label
                                )
                            },

                            label = {
                                Text(
                                    label,
                                    fontSize = 10.sp
                                )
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
            .padding(vertical = 3.dp)
            .clickable {
                onClick()
            },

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
                        Color(0xFFFF4F83)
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
            .height(105.dp)
            .clickable {
                onClick()
            },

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
            .padding(
                horizontal = 12.dp,
                vertical = 10.dp
            )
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

private fun formatDuration(milliseconds: Long): String {

    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000

    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60

    return "%02d:%02d".format(minutes, seconds)
}
