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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.media3.common.*
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val duration: Long,
    val uri: Uri,
    val artworkUri: Uri?
)

private val Background = Color(0xFF090812)
private val Surface = Color(0xFF171522)
private val NeonBlue = Color(0xFF36CFFF)
private val NeonPurple = Color(0xFFB44CFF)
private val Muted = Color(0xFF9995AA)

private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private fun hasAudioPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED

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
    var visualizerAudioSessionId by remember { mutableIntStateOf(0) }
    var savedLyrics by remember { mutableStateOf(preferences.getString("saved_lrc_lyrics", "") ?: "") }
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

    DisposableEffect(controllerFuture) {
        onDispose {
            MediaController.releaseFuture(controllerFuture)
        }
    }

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

    val trackIndexes = remember(audioTracks) {
        audioTracks.mapIndexed { index, track ->
            track.id to index
        }.toMap()
    }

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
                    if (result.isEmpty()) errorMessage = "No music files found."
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

    LaunchedEffect(controllerFuture) {
        controllerFuture.addListener(
            {
                try {
                    controller = controllerFuture.get()
                    visualizerAudioSessionId = preferences.getInt("visualizer_audio_session_id", 0)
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
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                shuffleEnabled = shuffleModeEnabled
            }
            override fun onRepeatModeChanged(newRepeatMode: Int) {
                repeatMode = newRepeatMode
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentTitle = mediaItem?.mediaMetadata?.title?.toString() ?: "Unknown song"
                currentArtist = mediaItem?.mediaMetadata?.artist?.toString() ?: "Unknown artist"
                currentArtworkUri = mediaItem?.mediaMetadata?.artworkUri
                val playedUri = player?.currentMediaItem?.localConfiguration?.uri
                val playedTrack = audioTracks.firstOrNull { it.uri == playedUri }
                if (playedTrack != null) {
                    recentlyPlayedIds = (listOf(playedTrack.id) + recentlyPlayedIds.filterNot { it == playedTrack.id }).take(30)
                    playCounts = playCounts + (playedTrack.id to ((playCounts[playedTrack.id] ?: 0) + 1))
                    preferences.edit()
                        .putString("recently_played_ids", recentlyPlayedIds.joinToString(","))
                        .putString("play_counts", playCounts.entries.joinToString(",") { "${it.key}:${it.value}" })
                        .apply()
                }
            }
        }
        if (player != null) player.addListener(listener)
        onDispose {
            if (player != null) player.removeListener(listener)
        }
    }

    // ... existing app content remains unchanged ...
