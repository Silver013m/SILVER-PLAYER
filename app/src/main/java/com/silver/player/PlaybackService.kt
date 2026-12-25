
package com.silver.player

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

@androidx.media3.common.util.UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var crossfadePlayer: ExoPlayer
    private val mainHandler = Handler(Looper.getMainLooper())
    private val crossfadeMonitor = object : Runnable {
        override fun run() {
            updateCrossfade()
            if (::player.isInitialized) mainHandler.postDelayed(this, 50L)
        }
    }
    private var crossfadeEnabled = true
    private var crossfadeActive = false
    private var crossfadeTargetUri: Uri? = null
    private var crossfadeDurationMs = 3_500L
    private var crossfadeElapsedMs = 0L
    private var crossfadeLastTickMs = 0L
    private var crossfadeOriginalVolume = 1f
    private var crossfadePrimaryTransitioned = false
    private var crossfadeListener: Player.Listener? = null
    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null
    private var volumePreferenceListener: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var resumeAfterDeviceReconnect = false
    private var audioDeviceCallback: android.media.AudioDeviceCallback? = null

    override fun onCreate() {
        super.onCreate()

        player = ExoPlayer.Builder(this).build().apply {
            // Keep playlist transitions continuous instead of pausing at each track boundary.
            setPauseAtEndOfMediaItems(false)
            setHandleAudioBecomingNoisy(true)
        }

        crossfadePlayer = ExoPlayer.Builder(this)
            .setHandleAudioBecomingNoisy(false)
            .build().apply { volume = 0f }

        val prefs = getSharedPreferences("silver_player_preferences", MODE_PRIVATE)
        crossfadeEnabled = prefs.getBoolean("crossfade_enabled", true)
        crossfadeDurationMs = prefs.getInt("crossfade_duration_ms", 3500).toLong().coerceIn(1_000L, 10_000L)
        prefs.edit().putInt("visualizer_audio_session_id", player.audioSessionId).apply()

        crossfadeListener = object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (crossfadeActive && reason != Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    cancelCrossfade(restorePrimaryVolume = true)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (!crossfadeActive) return
                val transitionedUri = mediaItem?.localConfiguration?.uri
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    transitionedUri == crossfadeTargetUri &&
                    crossfadePlayer.playbackState == Player.STATE_READY
                ) {
                    crossfadePrimaryTransitioned = true
                } else {
                    cancelCrossfade(restorePrimaryVolume = true)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!crossfadeActive) return
                if (isPlaying) {
                    if (crossfadePlayer.playbackState == Player.STATE_READY) crossfadePlayer.play()
                } else {
                    crossfadePlayer.pause()
                    crossfadeLastTickMs = 0L
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                if (crossfadeActive) crossfadePlayer.playbackParameters = playbackParameters
            }
        }
        player.addListener(crossfadeListener!!)
        mainHandler.post(crossfadeMonitor)

        mediaSession = MediaSession.Builder(
            this,
            player
        ).build()

        fun applyVolumeLeveling(enabled: Boolean) {
            try {
                loudnessEnhancer?.release()
                loudnessEnhancer = if (enabled && player.audioSessionId != 0) {
                    android.media.audiofx.LoudnessEnhancer(player.audioSessionId).apply {
                        setTargetGain(500)
                        setEnabled(true)
                    }
                } else null
            } catch (_: Exception) {
                loudnessEnhancer = null
            }
        }
        applyVolumeLeveling(prefs.getBoolean("volume_leveling_enabled", false))
        volumePreferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { shared, key ->
            when (key) {
                "volume_leveling_enabled" -> applyVolumeLeveling(shared.getBoolean(key, false))
                "crossfade_enabled" -> {
                    crossfadeEnabled = shared.getBoolean(key, true)
                    if (!crossfadeEnabled) cancelCrossfade(restorePrimaryVolume = true)
                }
                "crossfade_duration_ms" -> {
                    crossfadeDurationMs = shared.getInt(key, 3500).toLong().coerceIn(1_000L, 10_000L)
                    cancelCrossfade(restorePrimaryVolume = true)
                }
            }
        }.also { prefs.registerOnSharedPreferenceChangeListener(it) }

        player.addListener(object : androidx.media3.common.Player.Listener {
            @androidx.media3.common.util.UnstableApi
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                prefs.edit().putInt("visualizer_audio_session_id", audioSessionId).apply()
                applyVolumeLeveling(prefs.getBoolean("volume_leveling_enabled", false))
            }
        })
        // Apply the effect immediately as well, in case the session ID was created
        // before this listener was registered.
        applyVolumeLeveling(prefs.getBoolean("volume_leveling_enabled", false))

        audioDeviceCallback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removedDevices: Array<android.media.AudioDeviceInfo>) {
                val relevant = removedDevices.any { isHeadsetOrBluetooth(it.type) }
                if (relevant && player.isPlaying) {
                    resumeAfterDeviceReconnect = true
                    player.pause()
                }
            }
            override fun onAudioDevicesAdded(addedDevices: Array<android.media.AudioDeviceInfo>) {
                val relevant = addedDevices.any { isHeadsetOrBluetooth(it.type) }
                if (relevant && resumeAfterDeviceReconnect) {
                    resumeAfterDeviceReconnect = false
                    player.play()
                }
            }
        }
        (getSystemService(AUDIO_SERVICE) as android.media.AudioManager)
            .registerAudioDeviceCallback(audioDeviceCallback, android.os.Handler(mainLooper))
    }

    private fun updateCrossfade() {
        if (!::player.isInitialized || !::crossfadePlayer.isInitialized || !crossfadeEnabled) return

        if (!crossfadeActive) {
            if (!player.isPlaying || player.mediaItemCount < 2) return
            val duration = player.duration
            if (duration <= crossfadeDurationMs + 500L || duration == androidx.media3.common.C.TIME_UNSET) return
            val remaining = duration - player.currentPosition
            if (remaining > crossfadeDurationMs || remaining < 0L) return
            val nextIndex = player.nextMediaItemIndex
            if (nextIndex == androidx.media3.common.C.INDEX_UNSET || nextIndex !in 0 until player.mediaItemCount) return
            val nextItem = player.getMediaItemAt(nextIndex)
            val nextUri = nextItem.localConfiguration?.uri ?: return
            val currentUri = player.currentMediaItem?.localConfiguration?.uri
            if (nextUri == currentUri) return

            try {
                crossfadeTargetUri = nextUri
                crossfadeOriginalVolume = player.volume.coerceIn(0f, 1f)
                crossfadeElapsedMs = 0L
                crossfadeLastTickMs = 0L
                crossfadePrimaryTransitioned = false
                crossfadePlayer.stop()
                crossfadePlayer.clearMediaItems()
                crossfadePlayer.setMediaItem(nextItem)
                crossfadePlayer.playbackParameters = player.playbackParameters
                crossfadePlayer.volume = 0f
                crossfadePlayer.prepare()
                crossfadePlayer.play()
                crossfadeActive = true
            } catch (_: Exception) {
                cancelCrossfade(restorePrimaryVolume = true)
            }
            return
        }

        if (!player.isPlaying) {
            crossfadePlayer.pause()
            crossfadeLastTickMs = 0L
            return
        }
        if (crossfadePlayer.playbackState != Player.STATE_READY) {
            if (crossfadePrimaryTransitioned) cancelCrossfade(restorePrimaryVolume = true)
            crossfadeLastTickMs = 0L
            return
        }
        if (!crossfadePlayer.isPlaying) crossfadePlayer.play()

        val now = SystemClock.elapsedRealtime()
        if (crossfadeLastTickMs != 0L) {
            crossfadeElapsedMs = advanceCrossfadeElapsed(
                elapsedMediaMs = crossfadeElapsedMs,
                wallClockDeltaMs = now - crossfadeLastTickMs,
                playbackSpeed = player.playbackParameters.speed
            )
        }
        crossfadeLastTickMs = now
        val progress = (crossfadeElapsedMs.toFloat() / crossfadeDurationMs).coerceIn(0f, 1f)
        val gains = calculateCrossfadeGains(progress)
        player.volume = crossfadeOriginalVolume * gains.outgoing
        crossfadePlayer.volume = crossfadeOriginalVolume * gains.incoming

        if (progress >= 1f && crossfadePrimaryTransitioned &&
            player.currentMediaItem?.localConfiguration?.uri == crossfadeTargetUri
        ) {
            val handoffPosition = crossfadePlayer.currentPosition.coerceAtLeast(0L)
            player.seekTo(handoffPosition)
            player.volume = crossfadeOriginalVolume
            crossfadePlayer.volume = 0f
            crossfadePlayer.pause()
            crossfadePlayer.clearMediaItems()
            clearCrossfadeState()
        }
    }

    private fun cancelCrossfade(restorePrimaryVolume: Boolean) {
        if (::player.isInitialized && restorePrimaryVolume && crossfadeActive) {
            player.volume = crossfadeOriginalVolume
        }
        if (::crossfadePlayer.isInitialized) {
            crossfadePlayer.volume = 0f
            crossfadePlayer.pause()
            crossfadePlayer.clearMediaItems()
        }
        clearCrossfadeState()
    }

    private fun clearCrossfadeState() {
        crossfadeActive = false
        crossfadeTargetUri = null
        crossfadeElapsedMs = 0L
        crossfadeLastTickMs = 0L
        crossfadePrimaryTransitioned = false
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? {
        return mediaSession
    }

    private fun isHeadsetOrBluetooth(type: Int): Boolean =
        type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET) ||
            type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET

    override fun onDestroy() {
        audioDeviceCallback?.let {
            (getSystemService(AUDIO_SERVICE) as android.media.AudioManager).unregisterAudioDeviceCallback(it)
        }
        volumePreferenceListener?.let {
            getSharedPreferences("silver_player_preferences", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it)
        }
        mainHandler.removeCallbacks(crossfadeMonitor)
        cancelCrossfade(restorePrimaryVolume = true)
        crossfadeListener?.let { player.removeListener(it) }
        crossfadeListener = null
        if (::crossfadePlayer.isInitialized) crossfadePlayer.release()
        loudnessEnhancer?.release()
        loudnessEnhancer = null
        mediaSession?.release()
        mediaSession = null
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }
}

