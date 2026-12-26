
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
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val Background = Color(0xFF090B0D)
private val NeonPurple = Color(0xFFC7A45A)
private val NeonBlue = Color(0xFFB8C0C8)
private val Muted = Color(0xFF8D969F)

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val duration: Long,
    val uri: Uri,
    val artworkUri: Uri?
)

@androidx.media3.common.util.UnstableApi
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            SilverPlayerApp()
        }
    }
}


@Composable
private fun InAppMusicBrowser(
    url: String,
    accent: Color,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageTitle by remember { mutableStateOf("Music website") }
    var pageUrl by remember { mutableStateOf(url) }
    var loading by remember { mutableFloatStateOf(0f) }

    BackHandler {
        val current = webView
        if (current != null && current.canGoBack()) current.goBack() else onClose()
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().background(Background)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF15191E)).padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    val current = webView
                    if (current != null && current.canGoBack()) current.goBack() else onClose()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = accent)
                }
                Column(Modifier.weight(1f)) {
                    Text(pageTitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(pageUrl, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp)
                }
                IconButton(onClick = { webView?.reload() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = accent)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }
            if (loading in 0.01f..99.99f) {
                LinearProgressIndicator(progress = { loading / 100f }, modifier = Modifier.fillMaxWidth(), color = accent)
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webView = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        CookieManager.getInstance().setAcceptCookie(true)
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loading = newProgress.toFloat()
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                pageTitle = title?.takeIf { it.isNotBlank() } ?: "Music website"
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val target = request.url
                                return if (target.scheme == "http" || target.scheme == "https") {
                                    false
                                } else {
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, target)) }
                                    true
                                }
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                if (url != null) pageUrl = url
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (url != null) pageUrl = url
                            }
                        }
                        setDownloadListener(DownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, _ ->
                            val parsed = runCatching { Uri.parse(downloadUrl) }.getOrNull()
                            if (parsed?.scheme != "https") {
                                android.widget.Toast.makeText(ctx, "Only secure HTTPS downloads are allowed.", android.widget.Toast.LENGTH_LONG).show()
                            } else {
                                runCatching {
                                    val request = android.app.DownloadManager.Request(parsed)
                                        .setMimeType(mimeType)
                                        .addRequestHeader("User-Agent", userAgent)
                                        .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                        .setAllowedOverMetered(true)
                                        .setAllowedOverRoaming(false)
                                        .setDestinationInExternalPublicDir(
                                            android.os.Environment.DIRECTORY_DOWNLOADS,
                                            android.webkit.URLUtil.guessFileName(downloadUrl, contentDisposition, mimeType)
                                        )
                                    val cookie = CookieManager.getInstance().getCookie(downloadUrl)
                                    if (!cookie.isNullOrBlank()) request.addRequestHeader("Cookie", cookie)
                                    val manager = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
                                    manager.enqueue(request)
                                    android.widget.Toast.makeText(ctx, "Download added to Android downloads.", android.widget.Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    android.widget.Toast.makeText(ctx, "Could not start this download.", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        })
                        loadUrl(url)
                    }
                },
                update = { view -> webView = view }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.stopLoading()
            webView?.destroy()
            webView = null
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

@androidx.media3.common.util.UnstableApi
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
    var crossfadeEnabled by remember { mutableStateOf(preferences.getBoolean("crossfade_enabled", true)) }
    var visualizerAudioSessionId by remember { mutableIntStateOf(preferences.getInt("visualizer_audio_session_id", 0)) }
    var selectedTheme by remember { mutableStateOf(preferences.getString("selected_theme", "premium") ?: "premium") }
    val activeTheme = silverThemes.firstOrNull { it.id == selectedTheme } ?: silverThemes.first()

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
    var radioQuery by remember { mutableStateOf("") }
    var radioTag by remember { mutableStateOf("All") }
    var loadingOnline by remember { mutableStateOf(false) }
    var loadingRadio by remember { mutableStateOf(false) }
    var onlineError by remember { mutableStateOf("") }
    var inAppBrowserUrl by remember { mutableStateOf<String?>(null) }
    var showVoiceAssistant by remember { mutableStateOf(true) }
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

    DisposableEffect(controllerFuture) {
        onDispose {
            MediaController.releaseFuture(controllerFuture)
        }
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
                    visualizerAudioSessionId = preferences.getInt("visualizer_audio_session_id", visualizerAudioSessionId)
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

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                visualizerAudioSessionId = audioSessionId
                preferences.edit().putInt("visualizer_audio_session_id", audioSessionId).apply()
            }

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

    val searchOnline: () -> Unit = {
        val query = onlineQuery.trim()
        if (query.isNotEmpty() && !loadingOnline) {
            scope.launch {
                loadingOnline = true
                onlineError = ""
                try {
                    onlineTracks = withContext(Dispatchers.IO) {
                        searchOnlineTracks(query)
                    }
                    if (onlineTracks.isEmpty()) {
                        onlineError = "No preview tracks found. Try another search."
                    }
                } catch (e: Exception) {
                    onlineError = "Online search failed. Check your internet connection."
                } finally {
                    loadingOnline = false
                }
            }
        }
    }

    val loadTrendingOnline: () -> Unit = {
        if (!loadingOnline && onlineTracks.isEmpty()) {
            scope.launch {
                loadingOnline = true
                onlineError = ""
                try {
                    onlineTracks = withContext(Dispatchers.IO) { loadTrendingOnlineTracks() }
                    if (onlineTracks.isEmpty()) onlineError = "No trending tracks are available right now."
                } catch (e: Exception) {
                    onlineError = "Online discovery is temporarily unavailable. Search for an artist or track."
                } finally {
                    loadingOnline = false
                }
            }
        }
    }

    val loadRadio: (String, String) -> Unit = { query, tag ->
        if (!loadingRadio) {
            scope.launch {
                loadingRadio = true
                radioError = ""
                try {
                    radioStations = withContext(Dispatchers.IO) {
                        loadPopularRadioStations(query, tag)
                    }
                    if (radioStations.isEmpty()) radioError = "No secure HTTPS stations found. Try another search or genre."
                } catch (e: Exception) {
                    radioError = "Could not load radio stations. Check your connection and retry."
                } finally {
                    loadingRadio = false
                }
            }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == "Online") loadTrendingOnline()
        if (selectedTab == "Radio") loadRadio("", "")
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

        inAppBrowserUrl?.let { url ->
            InAppMusicBrowser(url = url, accent = activeTheme.accent, onClose = { inAppBrowserUrl = null })
        }

        if (showVoiceAssistant) {
            SilverVoiceAssistant(
                accent = activeTheme.accent,
                isLightTheme = activeTheme.id == "light",
                onCommand = { spoken ->
                    val command = spoken.trim().lowercase()
                        .replace('ي', 'ی')
                        .replace('ك', 'ک')
                        .replace('‌', ' ')
                        .replace(Regex("\\s+"), " ")
                    val player = controller

                    if (player == null) {
                        errorMessage = "پخش‌کننده هنوز آماده نیست؛ چند لحظه بعد دوباره فرمان بدهید."
                    } else when {
                        listOf("آهنگ بعدی", "بعدی", "برو بعد", "بعدش", "next song", "next track").any { command.contains(it) } -> {
                            if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                            else errorMessage = "آهنگ بعدی در صف پخش وجود ندارد."
                        }
                        listOf("آهنگ قبلی", "قبلی", "برو قبل", "previous song", "previous track").any { command.contains(it) } -> {
                            if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                            else if (player.currentPosition > 3000L) player.seekTo(0L)
                            else errorMessage = "آهنگ قبلی در صف پخش وجود ندارد."
                        }
                        listOf("مکث", "متوقف کن", "توقف", "فعلا وایسا", "pause", "stop").any { command.contains(it) } -> {
                            player.pause()
                            errorMessage = "پخش متوقف شد."
                        }
                        listOf("ادامه بده", "ادامه پخش", "از سر بگیر", "شروع پخش", "پخش کن", "resume", "play music").any { command.contains(it) } || command == "پخش" -> {
                            player.play()
                            errorMessage = "پخش ادامه پیدا کرد."
                        }
                        listOf("صدای بیشتر", "صدا رو زیاد", "صدا را زیاد", "بلندتر", "زیادتر", "volume up", "increase volume").any { command.contains(it) } -> {
                            player.volume = (player.volume + 0.1f).coerceAtMost(1f)
                            errorMessage = "صدای پخش افزایش یافت."
                        }
                        listOf("صدای کمتر", "صدا رو کم", "صدا را کم", "آهسته تر", "آروم تر", "volume down", "decrease volume").any { command.contains(it) } -> {
                            player.volume = (player.volume - 0.1f).coerceAtLeast(0f)
                            errorMessage = "صدای پخش کاهش یافت."
                        }
                        listOf("بی صدا", "قطع صدا", "صدا قطع", "mute").any { command.contains(it) } -> {
                            player.volume = 0f
                            errorMessage = "صدا قطع شد."
                        }
                        listOf("تصادفی", "پخش تصادفی", "shuffle").any { command.contains(it) } -> {
                            player.shuffleModeEnabled = !player.shuffleModeEnabled
                            errorMessage = if (player.shuffleModeEnabled) "پخش تصادفی فعال شد." else "پخش تصادفی غیرفعال شد."
                        }
                        listOf("جستجو", "بگرد", "پیدا کن", "search").any { command.contains(it) } -> {
                            val query = command.replace(Regex(".*?(جستجو|بگرد|پیدا کن|search)\\s*"), "").trim()
                            if (query.isNotBlank()) {
                                onlineQuery = query
                                selectedTab = "Online"
                                scope.launch {
                                    loadingOnline = true
                                    onlineError = ""
                                    try {
                                        onlineTracks = withContext(Dispatchers.IO) { searchOnlineTracks(query) }
                                        if (onlineTracks.isEmpty()) onlineError = "نتیجه‌ای برای این جستجو پیدا نشد."
                                    } catch (_: Exception) {
                                        onlineError = "جستجوی آنلاین ناموفق بود؛ اتصال اینترنت را بررسی کنید."
                                    } finally { loadingOnline = false }
                                }
                            } else errorMessage = "نام آهنگ یا خواننده را بعد از «جستجو» بگویید."
                        }
                        command.startsWith("پخش ") || command.startsWith("play ") -> {
                            val query = command.removePrefix("پخش ").removePrefix("play ").trim()
                            val match = audioTracks.indexOfFirst {
                                it.title.lowercase().replace('ي', 'ی').replace('ك', 'ک').contains(query) ||
                                    it.artist.lowercase().replace('ي', 'ی').replace('ك', 'ک').contains(query)
                            }
                            if (match >= 0) {
                                playTrack(match)
                                selectedTab = "Library"
                            } else {
                                onlineQuery = query
                                selectedTab = "Online"
                                scope.launch {
                                    loadingOnline = true
                                    onlineError = ""
                                    try {
                                        onlineTracks = withContext(Dispatchers.IO) { searchOnlineTracks(query) }
                                        if (onlineTracks.isEmpty()) onlineError = "این آهنگ در کتابخانه نبود و نتیجه آنلاین پیدا نشد."
                                    } catch (_: Exception) {
                                        onlineError = "جستجوی آنلاین ناموفق بود."
                                    } finally { loadingOnline = false }
                                }
                            }
                        }
                        else -> errorMessage = "فرمان شناخته نشد. بگویید: آهنگ بعدی، مکث، ادامه بده، صدای بیشتر یا جستجو [نام آهنگ]."
                    }
                },
                onClose = { showVoiceAssistant = false }
            )
        }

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
                            }) { Text("Cancel active timer", color = Color(0xFFC7A45A)) }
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
            color = activeTheme.background
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // Adapt the content density to the available window width.
                val compactWidth = maxWidth < 360.dp
                val horizontalPadding = when {
                    maxWidth < 360.dp -> 12.dp
                    maxWidth < 600.dp -> 18.dp
                    else -> 28.dp
                }
                val contentMaxWidth = if (maxWidth >= 840.dp) 760.dp else Dp.Infinity

                Column(
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),

                        contentPadding = PaddingValues(
                            horizontal = horizontalPadding,
                            vertical = if (compactWidth) 14.dp else 20.dp
                        ),

                        verticalArrangement = Arrangement.spacedBy(if (compactWidth) 10.dp else 12.dp)
                    ) {

                    // سربرگ

                    if (selectedTab != "Driving") {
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
                                    color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                    fontSize = if (compactWidth) 24.sp else 28.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 3.sp
                                )

                                Text(
                                    "PLAYER",
                                    color = activeTheme.accent,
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
                                    tint = activeTheme.accent
                                )
                            }
                        }
                    }

                    }

                    // عنوان صفحه

                    if (selectedTab != "Driving") {
                    item(key = "page_title") {

                        Column {

                            Text(
                                when (selectedTab) {
                                    "Library" -> "MY LIBRARY"
                                    "Discover" -> "DISCOVER"
                                    "Tools" -> "YOUR TOOLS"
                                    "Favorites" -> "FAVORITES"
                                    "Search" -> "SEARCH MUSIC"
                                    "Radio" -> "INTERNET RADIO"
                                    "NowPlaying" -> "NOW PLAYING"
                                    "Themes" -> "CHOOSE YOUR THEME"
                                    "Visualizer" -> "DYNAMIC VISUALIZER"
                                    "Driving" -> "CAR DASHBOARD"
                                    "RoadTrip" -> "SILVER ROAD TRIP"
                                    "Queue" -> "PLAY QUEUE"
                                    "History" -> "LISTENING HISTORY"
                                    "ForYou" -> "MADE FOR YOU"
                                    else -> "Feel the music."
                                },
                                color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                fontSize = if (compactWidth) 21.sp else 25.sp,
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

                    }

                    if (selectedTab == "RoadTrip") {
                        item(key = "road_trip_screen") {
                            RoadTripScreen(
                                audioCount = audioTracks.size,
                                accent = activeTheme.accent,
                                themeBackground = activeTheme.background,
                                primaryText = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                secondaryText = activeTheme.secondary,
                                isLightTheme = activeTheme.id == "light",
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

                    if (selectedTab == "Themes") {
                        item(key = "theme_picker_screen") {
                            ThemePickerScreen(
                                selectedTheme = selectedTheme,
                                onSelect = {
                                    selectedTheme = it
                                    preferences.edit().putString("selected_theme", it).apply()
                                }
                            )
                        }
                    }

                    if (selectedTab == "Visualizer") {
                        item(key = "dynamic_visualizer_screen") {
                            VisualizerScreen(
                                playing = playing,
                                accent = activeTheme.accent,
                                audioSessionId = visualizerAudioSessionId,
                                themeBackground = activeTheme.background,
                                primaryText = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                secondaryText = activeTheme.secondary
                            )
                        }
                    }


                    if (selectedTab == "Driving") {
                        item(key = "driving_mode_screen") {
                            DrivingModeScreen(
                                title = currentTitle,
                                artist = currentArtist,
                                playing = playing,
                                accent = activeTheme.accent,
                                accentContent = if (activeTheme.id == "light") Color.White else Color(0xFF090B0D),
                                onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                                onNext = { controller?.seekToNextMediaItem() },
                                onPrevious = { controller?.seekToPreviousMediaItem() },
                                onExit = { selectedTab = "Home" },
                                themeBackground = activeTheme.background,
                                primaryText = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                secondaryText = activeTheme.secondary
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
                                onSleepTimer = { showSleepTimer = true },
                                themeAccent = activeTheme.accent,
                                isLightTheme = activeTheme.id == "light",
                                themeBackground = activeTheme.background
                            )
                        }
                    }

                    else if (selectedTab == "Queue") {
                        item(key = "queue_screen") {
                            val player = controller
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("UP NEXT • ${player?.mediaItemCount ?: 0} TRACKS", color = activeTheme.accent, fontWeight = FontWeight.Bold)
                                if (player == null || player.mediaItemCount == 0) Text("Your playback queue is empty.", color = Muted)
                                else for (index in 0 until player.mediaItemCount) {
                                    val mediaItem = player.getMediaItemAt(index)
                                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = activeTheme.background.copy(alpha = 0.88f)), shape = RoundedCornerShape(14.dp)) {
                                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("${index + 1}", color = activeTheme.accent, modifier = Modifier.width(28.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(mediaItem.mediaMetadata.title?.toString() ?: "Unknown song", color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White, maxLines = 1)
                                                Text(mediaItem.mediaMetadata.artist?.toString() ?: "Unknown artist", color = Muted, fontSize = 11.sp, maxLines = 1)
                                            }
                                            if (index != player.currentMediaItemIndex) {
                                                IconButton(onClick = { player.seekToDefaultPosition(index); player.play() }) { Icon(Icons.Default.PlayArrow, contentDescription = "Play this track", tint = activeTheme.accent) }
                                                IconButton(onClick = { player.removeMediaItem(index) }) { Icon(Icons.Default.Close, contentDescription = "Remove from queue", tint = Color(0xFFC7A45A)) }
                                            } else Text("NOW", color = activeTheme.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else if (selectedTab == "ForYou") {
                        item(key = "for_you_screen") {
                            val recommended = audioTracks.sortedWith(compareByDescending<AudioTrack> { playCounts[it.id] ?: 0 }.thenByDescending { it.id.toString() in favoriteIds }.thenBy { recentlyPlayedIds.indexOf(it.id).let { index -> if (index < 0) Int.MAX_VALUE else index } }).take(30)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("YOUR LISTENING TASTE", color = activeTheme.accent, fontWeight = FontWeight.Bold)
                                Text("Recommendations learn from your listening history and favorites. Your data stays on this device.", color = Muted, fontSize = 12.sp)
                                if (recommended.isEmpty()) Text("Play a few songs to build your personal recommendations.", color = Muted)
                                recommended.forEach { track ->
                                    PlaylistTrackRow(track = track, onClick = { playTrack(trackIndexes[track.id] ?: -1); selectedTab = "NowPlaying" }, onRemove = { }, accent = activeTheme.accent, isLightTheme = activeTheme.id == "light")
                                }
                            }
                        }
                    }
                    else if (selectedTab == "History") {
                        item(key = "history_screen") {
                            val historyTracks = recentlyPlayedIds.mapNotNull { id -> audioTracks.firstOrNull { it.id == id } }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("RECENTLY PLAYED", color = activeTheme.accent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { recentlyPlayedIds = emptyList(); preferences.edit().remove("recently_played_ids").apply() }) { Text("CLEAR", color = Color(0xFFC7A45A)) }
                                }
                                if (historyTracks.isEmpty()) Text("Your listening history will appear here.", color = Muted)
                                historyTracks.forEach { track -> PlaylistTrackRow(track = track, onClick = { playTrack(trackIndexes[track.id] ?: 0); selectedTab = "NowPlaying" }, onRemove = { recentlyPlayedIds = recentlyPlayedIds - track.id; preferences.edit().putString("recently_played_ids", recentlyPlayedIds.joinToString(",")).apply() }, accent = activeTheme.accent, isLightTheme = activeTheme.id == "light") }
                            }
                        }
                    }

                    // صفحه اصلی

                    else if (selectedTab == "Discover") {
                        item(key = "discover_intro") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (activeTheme.id == "light") Color(0xFFF5F6F8) else Color(0xFF151A1F)
                                ),
                                border = BorderStroke(1.dp, activeTheme.accent.copy(alpha = 0.48f))
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("SILVER • SOUND NETWORK", color = activeTheme.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                        Spacer(Modifier.weight(1f))
                                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = activeTheme.accent)
                                    }
                                    Text(
                                        "Beyond the dashboard.",
                                        color = if (activeTheme.id == "light") Color(0xFF202431) else Color(0xFFE7EAED),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text("Explore online sessions and live stations.", color = Muted, fontSize = 12.sp)
                                }
                            }
                        }
                        item(key = "discover_sources") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Card(
                                    modifier = Modifier.weight(1f).height(142.dp).clickable { selectedTab = "Online" },
                                    shape = RoundedCornerShape(15.dp),
                                    colors = CardDefaults.cardColors(containerColor = if (activeTheme.id == "light") Color.White else Color(0xFF1B2025)),
                                    border = BorderStroke(1.dp, activeTheme.accent.copy(alpha = 0.42f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(13.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Icon(Icons.Default.Cloud, contentDescription = null, tint = activeTheme.accent, modifier = Modifier.size(27.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("ONLINE AUDIO", color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text("Search & preview", color = Muted, fontSize = 10.sp)
                                        }
                                        Text("EXPLORE  →", color = activeTheme.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                                    }
                                }
                                Card(
                                    modifier = Modifier.weight(1f).height(142.dp).clickable { selectedTab = "Radio" },
                                    shape = RoundedCornerShape(15.dp),
                                    colors = CardDefaults.cardColors(containerColor = if (activeTheme.id == "light") Color.White else Color(0xFF1B2025)),
                                    border = BorderStroke(1.dp, activeTheme.secondary.copy(alpha = 0.55f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(13.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Icon(Icons.Default.Radio, contentDescription = null, tint = activeTheme.secondary, modifier = Modifier.size(27.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("WORLD RADIO", color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text("Live stations", color = Muted, fontSize = 10.sp)
                                        }
                                        Text("TUNE IN  →", color = activeTheme.secondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                                    }
                                }
                            }
                        }
                    }

                    else if (selectedTab == "Tools") {
                        item(key = "tools_intro") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("YOUR MUSIC TOOLS", color = activeTheme.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                Text("Useful controls for every listening moment.", color = Muted, fontSize = 13.sp)
                            }
                        }
                        item(key = "tools_quick_access") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("QUICK ACCESS", color = activeTheme.accent, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.5.sp)
                                ExploreCard(title = "Appearance & Themes", subtitle = "Choose from four visual styles", icon = Icons.Default.Palette, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Themes" })
                                ExploreCard(title = "Dynamic Visualizer", subtitle = "Open animated playback visualization", icon = Icons.Default.GraphicEq, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Visualizer" })
                                ExploreCard(title = "Car Dashboard", subtitle = "Large, simplified driving controls", icon = Icons.Default.DirectionsCar, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Driving" })
                                ExploreCard(title = "SILVER Voice Assistant", subtitle = "Persian voice commands • hands-free music control", icon = Icons.Default.Mic, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { showVoiceAssistant = true })
                            }
                        }
                        item(key = "tools_road_trip") {
                            ExploreCard(title = "SILVER ROAD TRIP", subtitle = "Build a playlist for your journey time", icon = Icons.Default.Route, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "RoadTrip" })
                        }
                        item(key = "tools_driving") {
                            ExploreCard(title = "Car Dashboard", subtitle = "Large, distraction-reduced playback controls", icon = Icons.Default.DirectionsCar, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Driving" })
                        }
                        item(key = "tools_queue") {
                            ExploreCard(title = "Play Queue", subtitle = "Manage what plays next", icon = Icons.AutoMirrored.Filled.QueueMusic, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Queue" })
                        }
                        item(key = "tools_history") {
                            ExploreCard(title = "Listening History", subtitle = "${recentlyPlayedIds.size} recently played tracks", icon = Icons.Default.History, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "History" })
                        }
                        item(key = "tools_for_you") {
                            ExploreCard(title = "Made for You", subtitle = "Recommendations based on your listening habits", icon = Icons.Default.AutoAwesome, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "ForYou" })
                        }
                        item(key = "tools_themes") {
                            ExploreCard(title = "Appearance & Themes", subtitle = "Four styles • " + activeTheme.name + " selected", icon = Icons.Default.Palette, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Themes" })
                        }
                        item(key = "tools_volume") {
                            ExploreCard(title = "Auto Volume Leveling", subtitle = if (volumeLevelingEnabled) "Enabled • soft loudness boost" else "Disabled • keep original output", icon = Icons.AutoMirrored.Filled.VolumeUp, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = {
                                volumeLevelingEnabled = !volumeLevelingEnabled
                                preferences.edit().putBoolean("volume_leveling_enabled", volumeLevelingEnabled).apply()
                            })
                        }
                        item(key = "tools_crossfade") {
                            ExploreCard(title = "Smart Crossfade", subtitle = if (crossfadeEnabled) "Enabled • 3.5-second equal-power overlap" else "Disabled • standard track transitions", icon = Icons.Default.GraphicEq, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = {
                                crossfadeEnabled = !crossfadeEnabled
                                preferences.edit().putBoolean("crossfade_enabled", crossfadeEnabled).apply()
                            })
                        }
                        item(key = "tools_widget") {
                            ExploreCard(title = "SILVER Home Widget", subtitle = "Find SILVER PLAYER in your phone's widget picker", icon = Icons.Default.Widgets, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = {
                                context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            })
                        }
                    }

                    // صفحه اصلی Premium Dark
                    else if (selectedTab == "Home") {
                        item(key = "home_featured") {
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { selectedTab = "ForYou" },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = if (activeTheme.id == "light") Color(0xFFF5F6F8) else Color(0xFF151A1F)),
                                border = BorderStroke(1.dp, if (activeTheme.id == "light") Color(0xFFB8C0C8) else Color(0xFF59636D))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("SILVER • SIGNATURE AUDIO", color = activeTheme.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                                        Spacer(Modifier.weight(1f))
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = activeTheme.accent)
                                    }
                                    Text("Drive Your Sound.", color = if (activeTheme.id == "light") Color(0xFF202431) else Color(0xFFE7EAED), fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.2.sp)
                                    Text("A refined sound experience, tuned around you.", color = Muted, fontSize = 12.sp)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("MADE FOR YOU", color = activeTheme.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.weight(1f))
                                        Icon(Icons.Default.PlayCircleFilled, contentDescription = "Open Made for You", tint = activeTheme.accent, modifier = Modifier.size(38.dp))
                                    }
                                }
                            }
                        }
                        item(key = "home_mood_heading") {
                            Text("DISCOVER • AUDIO SYSTEMS", color = if (activeTheme.id == "light") Color(0xFF202431) else Color(0xFFCFD4D9), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        }
                        item(key = "home_explore_row_one") {
                            if (compactWidth) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ExploreCard(title = "Radio", subtitle = "Live stations", icon = Icons.Default.Radio, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Radio" })
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ExploreCard(title = "Radio", subtitle = "Live stations", icon = Icons.Default.Radio, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.weight(1f), onClick = { selectedTab = "Radio" })
                                }
                            }
                        }
                        item(key = "home_explore_row_two") {
                            if (compactWidth) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ExploreCard(title = "Road Trip", subtitle = "Music for drives", icon = Icons.Default.Route, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "RoadTrip" })
                                    ExploreCard(title = "Favorites", subtitle = "${favoriteIds.size} saved songs", icon = Icons.Default.Favorite, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "Favorites"; searchQuery = "" })
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ExploreCard(title = "Road Trip", subtitle = "Music for drives", icon = Icons.Default.Route, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.weight(1f), onClick = { selectedTab = "RoadTrip" })
                                    ExploreCard(title = "Favorites", subtitle = "${favoriteIds.size} saved songs", icon = Icons.Default.Favorite, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.weight(1f), onClick = { selectedTab = "Favorites"; searchQuery = "" })
                                }
                            }
                        }
                        item(key = "home_collection_heading") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("MY MEDIA GARAGE", color = if (activeTheme.id == "light") Color(0xFF202431) else Color(0xFFCFD4D9), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { selectedTab = "Library"; searchQuery = "" }) { Text("SEE ALL", color = activeTheme.accent) }
                            }
                        }
                        item(key = "home_library_card") {
                            ExploreCard(title = "Music Library", subtitle = "${audioTracks.size} songs on this device", icon = Icons.Default.LibraryMusic, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = {
                                selectedTab = "Library"
                                searchQuery = ""
                                if (audioTracks.isEmpty()) {
                                    if (hasAudioPermission(context)) refreshLibrary()
                                    else permissionLauncher.launch(audioPermission())
                                }
                            })
                        }
                        item(key = "home_recent_card") {
                            ExploreCard(title = "Recently Played", subtitle = "${recentlyPlayedIds.size} tracks in your history", icon = Icons.Default.History, color = activeTheme.accent, isLightTheme = activeTheme.id == "light", modifier = Modifier.fillMaxWidth(), onClick = { selectedTab = "History" })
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
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = activeTheme.accent)
                                        Text("All playlists", color = activeTheme.accent)
                                    }
                                } else {
                                    Text("YOUR PLAYLISTS", color = activeTheme.accent, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { showCreatePlaylist = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = activeTheme.accent)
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
                                    colors = CardDefaults.cardColors(containerColor = activeTheme.background.copy(alpha = 0.88f)),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = activeTheme.accent, modifier = Modifier.size(30.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(playlist.name, color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White, fontWeight = FontWeight.Bold)
                                            Text("${playlist.trackIds.size} songs", color = Muted, fontSize = 12.sp)
                                        }
                                        IconButton(onClick = {
                                            savePlaylists(playlists.filterNot { it.name == playlist.name })
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete playlist", tint = Color(0xFFC7A45A))
                                        }
                                    }
                                }
                            }
                        } else {
                            val activePlaylist = playlists.firstOrNull { it.name == selectedPlaylistName }
                            val playlistTracks = activePlaylist?.trackIds?.mapNotNull { id -> audioTracks.firstOrNull { it.id == id } } ?: emptyList()
                            item(key = "playlist_detail_title") {
                                Text(selectedPlaylistName ?: "", color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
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
                                    onRemove = { selectedPlaylistName?.let { removeTrackFromPlaylist(it, track.id) } },
                                    accent = activeTheme.accent,
                                    isLightTheme = activeTheme.id == "light"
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
                                        Icon(Icons.Default.Search, contentDescription = null, tint = activeTheme.accent)
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = activeTheme.accent,
                                        unfocusedBorderColor = activeTheme.secondary.copy(alpha = 0.55f),
                                        focusedTextColor = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                        unfocusedTextColor = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                        cursorColor = activeTheme.accent
                                    )
                                )
                                Button(
                                    onClick = searchOnline,
                                    enabled = onlineQuery.isNotBlank() && !loadingOnline,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = activeTheme.accent)
                                ) {
                                    if (loadingOnline) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text("Search online music")
                                }
                                Text(
                                    "Search the Audius open music catalogue for full tracks. Apple Music previews are shown as clearly-labelled extras when available.",
                                    color = Muted,
                                    fontSize = 11.sp
                                )
                                if (onlineError.isNotEmpty()) {
                                    Text(onlineError, color = Color(0xFFC7A45A), fontSize = 12.sp)
                                }
                            }
                        }

                        item(key = "iranian_music_sources") {
                            val iranianSources = listOf(
                                "موزیک‌دل" to "https://musicdel.ir/",
                                "نکس وان موزیک" to "https://nex1music.com/",
                                "موزیک‌فا" to "https://musics-fa.com/",
                                "آپ‌سانگ" to "https://upsong.ir/",
                                "موزیک‌ترین" to "https://musictarin.com/",
                                "آپ موزیک" to "https://upmusics.com/",
                                "آهنگ ایرانی" to "https://ahangirani.ir/",
                                "واو موزیک" to "https://vavmusic.com/",
                                "موزیک پوزیک" to "https://musicpusic.com/",
                                "بیپ‌تونز (قانونی)" to "https://beeptunes.com/"
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "IRANIAN MUSIC SOURCES",
                                    color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Browse supported Persian music sites. Downloads depend on each site's terms and available links.",
                                    color = Muted,
                                    fontSize = 11.sp
                                )
                                iranianSources.forEach { (name, url) ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (activeTheme.id == "light") Color.White else Color(0xFF171B20)
                                        ),
                                        border = BorderStroke(1.dp, activeTheme.accent.copy(alpha = 0.25f))
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Language, contentDescription = null, tint = activeTheme.accent)
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                name,
                                                color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                                modifier = Modifier.weight(1f),
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp
                                            )
                                            TextButton(onClick = {
                                                inAppBrowserUrl = url
                                            }) {
                                                Text("Open in app", color = activeTheme.accent)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        items(onlineTracks, key = { it.id }) { track ->
                            OnlineTrackRow(
                                track = track,
                                onClick = {
                                    playOnlineStream(track.title, track.artist, track.streamUrl)
                                },
                                onDownload = if (!track.isPreview && track.source == "Audius") {
                                    {
                                        runCatching {
                                            enqueueOnlineTrackDownload(context, track)
                                        }.onSuccess {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Download added to queue",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }.onFailure {
                                            android.widget.Toast.makeText(
                                                context,
                                                it.message ?: "Could not start download",
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                } else null
                            )
                        }
                    }

                    else if (selectedTab == "Radio") {

                        item(key = "radio_intro") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    "WORLD RADIO",
                                    color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Find live stations by name or genre. Only secure HTTPS streams are listed.",
                                    color = Muted,
                                    fontSize = 12.sp
                                )
                                OutlinedTextField(
                                    value = radioQuery,
                                    onValueChange = { radioQuery = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    placeholder = { Text("Station, city or country...", color = Muted) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = activeTheme.accent) },
                                    shape = RoundedCornerShape(14.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("All", "Persian", "Pop", "Rock", "Jazz", "News").forEach { tag ->
                                        FilterChip(
                                            selected = radioTag == tag,
                                            onClick = { radioTag = tag },
                                            label = { Text(tag, fontSize = 10.sp) }
                                        )
                                    }
                                }
                                Button(
                                    onClick = { loadRadio(radioQuery, if (radioTag == "All") "" else radioTag) },
                                    enabled = !loadingRadio,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = activeTheme.accent)
                                ) {
                                    if (loadingRadio) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(17.dp),
                                            color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text("Find radio stations")
                                }
                                if (radioError.isNotEmpty()) {
                                    Text(radioError, color = Color(0xFFC7A45A), fontSize = 12.sp)
                                    TextButton(onClick = {
                                        loadRadio(radioQuery, if (radioTag == "All") "" else radioTag)
                                    }) { Text("Retry", color = activeTheme.accent) }
                                }
                            }
                        }

                        items(radioStations, key = { it.id }) { station ->
                            RadioStationRow(station = station) {
                                playOnlineStream(station.name, station.country, station.streamUrl)
                            }
                        }
                    }

                    else if (selectedTab in setOf("Driving", "Themes", "Visualizer", "NowPlaying")) {
                        // These dedicated screens are rendered above; do not fall through to the library UI.
                    }

                    // کتابخانه، علاقه مندی و جستجو

                    else {

                        if (selectedTab == "Library") {
                            item(key = "library_garage_overview") {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (activeTheme.id == "light") Color(0xFFFFFFFF) else Color(0xFF151A1F)
                                    ),
                                    border = BorderStroke(1.dp, activeTheme.accent.copy(alpha = 0.48f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "YOUR AUDIO GARAGE",
                                                    color = activeTheme.accent,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 1.5.sp
                                                )
                                                Text(
                                                    "Local collection",
                                                    color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Icon(
                                                Icons.Default.DriveEta,
                                                contentDescription = null,
                                                tint = activeTheme.accent,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(
                                                Triple(audioTracks.size.toString(), "TRACKS", Icons.Default.MusicNote),
                                                Triple(favoriteIds.size.toString(), "FAVORITES", Icons.Default.Favorite),
                                                Triple(playlists.size.toString(), "PLAYLISTS", Icons.AutoMirrored.Filled.QueueMusic)
                                            ).forEach { (value, label, icon) ->
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(11.dp))
                                                        .background(if (activeTheme.id == "light") Color(0xFFF0F2F6) else Color(0xFF222930))
                                                        .padding(horizontal = 9.dp, vertical = 10.dp),
                                                    horizontalAlignment = Alignment.Start
                                                ) {
                                                    Icon(icon, contentDescription = null, tint = activeTheme.accent, modifier = Modifier.size(16.dp))
                                                    Text(value, color = if (activeTheme.id == "light") Color(0xFF202431) else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                                    Text(label, color = Muted, fontSize = 9.sp, letterSpacing = 0.6.sp)
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                if (loadingLibrary) "SCANNING DEVICE…" else "DEVICE MUSIC INDEX",
                                                color = Muted,
                                                fontSize = 9.sp,
                                                letterSpacing = 1.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = {
                                                    if (hasAudioPermission(context)) refreshLibrary()
                                                    else permissionLauncher.launch(audioPermission())
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, tint = activeTheme.accent, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("RESCAN", color = activeTheme.accent, fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (selectedTab == "Library" || selectedTab == "Favorites") {
                            item(key = "library_shortcuts") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        Triple("Songs", "Library", Icons.Default.LibraryMusic),
                                        Triple("Favorites", "Favorites", Icons.Default.Favorite),
                                        Triple("Playlists", "Playlists", Icons.AutoMirrored.Filled.QueueMusic)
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
                                                selectedContainerColor = activeTheme.accent.copy(alpha = 0.18f),
                                                selectedLabelColor = activeTheme.accent,
                                                selectedLeadingIconColor = activeTheme.accent,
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
                                        tint = activeTheme.accent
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

                                shape = RoundedCornerShape(14.dp),

                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = activeTheme.accent,
                                    unfocusedBorderColor =
                                        activeTheme.secondary.copy(alpha = 0.55f),
                                    focusedTextColor = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                    unfocusedTextColor = if (activeTheme.id == "light") Color(0xFF202431) else Color.White,
                                    cursorColor = activeTheme.accent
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
                                        color = activeTheme.accent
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
                                    accent = activeTheme.accent,
                                    isLightTheme = activeTheme.id == "light",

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
                                color = Color(0xFFC7A45A),
                                fontSize = 12.sp
                            )
                        }
                    }

                    item(key = "bottom_space") {
                        Spacer(Modifier.height(8.dp))
                    }
                }

                // Hide global playback chrome while the dedicated car dashboard is open.
                if (selectedTab != "Driving") {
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
                    },
                    accent = activeTheme.accent,
                    isLightTheme = activeTheme.id == "light"
                )

                }

                // نوار ناوبری

                if (selectedTab != "Driving") NavigationBar(
                    containerColor = if (activeTheme.id == "light") Color(0xFFF5F6F8) else Color(0xFF101418),
                    contentColor = if (activeTheme.id == "light") Color(0xFF202431) else Color(0xFFE4E8EB)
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
                                selectedIconColor = activeTheme.accent,
                                selectedTextColor = activeTheme.accent,
                                indicatorColor = activeTheme.accent.copy(alpha = 0.18f),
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
}

@Composable
fun AudioTrackRow(
    track: AudioTrack,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onAddToPlaylist: () -> Unit = {},
    accent: Color = NeonPurple,
    isLightTheme: Boolean = false
) {
    val cardSurface = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF1B2025)
    val softSurface = if (isLightTheme) Color(0xFFF0F2F6) else Color(0xFF252B31)
    val primaryText = if (isLightTheme) Color(0xFF202431) else Color.White
    val secondaryText = if (isLightTheme) Color(0xFF687080) else Muted

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable {
                onClick()
            },

        shape = RoundedCornerShape(15.dp),

        colors = CardDefaults.cardColors(
            containerColor = cardSurface
        ),

        border = BorderStroke(
            1.dp,
            accent.copy(alpha = 0.32f)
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
                    .background(softSurface),

                contentAlignment = Alignment.Center
            ) {

                Icon(
                    Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = accent
                )
            }

            Spacer(Modifier.width(13.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    track.title,
                    color = primaryText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1
                )

                Text(
                    track.artist,
                    color = secondaryText,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            IconButton(onClick = onAddToPlaylist) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Add to playlist", tint = NeonBlue)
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
                        Color(0xFFC7A45A)
                    else
                        Muted
                )
            }

            Icon(
                Icons.Default.PlayCircle,
                contentDescription = "Play",
                tint = accent,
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
    isLightTheme: Boolean = false,
    onClick: () -> Unit = {}
) {

    val cardSurface = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF1B2025)
    val titleColor = if (isLightTheme) Color(0xFF20232B) else Color.White
    val subtitleColor = if (isLightTheme) Color(0xFF687080) else Muted

    Card(
        modifier = modifier
            .height(94.dp)
            .clickable {
                onClick()
            },

        shape = RoundedCornerShape(12.dp),

        colors = CardDefaults.cardColors(
            containerColor = cardSurface
        ),

        border = BorderStroke(
            1.dp,
            if (isLightTheme) Color(0xFFB8C0C8) else Color(0xFF65717C)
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
                    color = titleColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )

                Text(
                    subtitle,
                    color = subtitleColor,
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
    onSeek: (Long) -> Unit,
    accent: Color = NeonBlue,
    isLightTheme: Boolean = false
) {
    val panelStart = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF171B20)
    val panelEnd = if (isLightTheme) Color(0xFFF0F2F6) else Color(0xFF252B31)
    val primaryText = if (isLightTheme) Color(0xFF202431) else Color.White
    val secondaryText = if (isLightTheme) Color(0xFF687080) else Muted
    val inactiveTrack = if (isLightTheme) Color(0xFFD8DDE6) else Color(0xFF48515A)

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
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        panelStart,
                        panelEnd
                    )
                )
            )
            .border(
                1.dp,
                Color(0xFFC7A45A).copy(alpha = 0.58f),
                RoundedCornerShape(12.dp)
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
                tint = accent,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(27.dp)
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    title,
                    color = primaryText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )

                Text(
                    if (playing)
                        "Now playing"
                    else
                        "Ready to play",

                    color = secondaryText,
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

                    tint = accent,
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
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = inactiveTrack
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
                color = accent,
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
    onRemove: () -> Unit,
    accent: Color = NeonBlue,
    isLightTheme: Boolean = false
) {
    val cardSurface = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF1B2025)
    val primaryText = if (isLightTheme) Color(0xFF202431) else Color.White
    val secondaryText = if (isLightTheme) Color(0xFF687080) else Muted
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = cardSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = null, tint = accent)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, color = primaryText, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(track.artist, color = secondaryText, fontSize = 11.sp, maxLines = 1)
            }
            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = accent)
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, contentDescription = "Remove from playlist", tint = Color(0xFFC7A45A))
            }
        }
    }
}
