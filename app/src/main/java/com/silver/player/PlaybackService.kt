
package com.silver.player

import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import android.os.Handler
import android.os.SystemClock

class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null
    private var volumePreferenceListener: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var resumeAfterDeviceReconnect = false
    private var audioDeviceCallback: android.media.AudioDeviceCallback? = null
    private lateinit var crossfadePlayer: ExoPlayer
    private lateinit var crossfadeHandler: Handler
    private var crossfadeDurationMs = 0L
    private var crossfadeTargetIndex = androidx.media3.common.C.INDEX_UNSET
    private var crossfadeStartedAt = 0L
    private var crossfadePreferenceListener: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null

    private val crossfadeTick = object : Runnable {
        override fun run() {
            if (!::player.isInitialized || !::crossfadePlayer.isInitialized) return
            val fadeMs = crossfadeDurationMs
            if (fadeMs <= 0L || !player.isPlaying) {
                if (crossfadePlayer.isPlaying) crossfadePlayer.pause()
                if (crossfadeTargetIndex == androidx.media3.common.C.INDEX_UNSET) player.volume = 1f
                crossfadeHandler.postDelayed(this, 200L)
                return
            }

            val currentDuration = player.duration
            val nextIndex = player.nextMediaItemIndex
            if (currentDuration <= 0L || nextIndex == androidx.media3.common.C.INDEX_UNSET ||
                nextIndex !in 0 until player.mediaItemCount || player.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) {
                crossfadeHandler.postDelayed(this, 200L)
                return
            }

            val remaining = currentDuration - player.currentPosition
            if (crossfadeTargetIndex == androidx.media3.common.C.INDEX_UNSET && remaining in 1..fadeMs) {
                try {
                    crossfadeTargetIndex = nextIndex
                    crossfadeStartedAt = SystemClock.elapsedRealtime()
                    crossfadePlayer.setMediaItem(player.getMediaItemAt(nextIndex))
                    crossfadePlayer.volume = 0f
                    crossfadePlayer.prepare()
                    crossfadePlayer.play()
                } catch (_: Exception) {
                    crossfadeTargetIndex = androidx.media3.common.C.INDEX_UNSET
                    player.volume = 1f
                }
            }

            if (crossfadeTargetIndex != androidx.media3.common.C.INDEX_UNSET && crossfadePlayer.isPlaying) {
                val progress = (crossfadePlayer.currentPosition.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
                player.volume = 1f - progress
                crossfadePlayer.volume = progress
            }
            crossfadeHandler.postDelayed(this, 200L)
        }
    }

    override fun onCreate() {
        super.onCreate()

        player = ExoPlayer.Builder(this).build().apply {
            // Keep playlist transitions continuous instead of pausing at each track boundary.
            setPauseAtEndOfMediaItems(false)
            setHandleAudioBecomingNoisy(true)
        }
        crossfadePlayer = ExoPlayer.Builder(this).build().apply {
            setHandleAudioBecomingNoisy(false)
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false
            )
        }
        crossfadeHandler = Handler(mainLooper)

        mediaSession = MediaSession.Builder(
            this,
            player
        ).build()

        val prefs = getSharedPreferences("silver_player_preferences", MODE_PRIVATE)
        prefs.edit().putInt("audio_session_id", player.audioSessionId).apply()
        crossfadeDurationMs = prefs.getInt("crossfade_duration_ms", 0).toLong()
        crossfadePreferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { shared, key ->
            if (key == "crossfade_duration_ms") {
                crossfadeDurationMs = shared.getInt(key, 0).toLong()
                if (crossfadeDurationMs == 0L) {
                    crossfadePlayer.pause()
                    crossfadePlayer.clearMediaItems()
                    crossfadeTargetIndex = androidx.media3.common.C.INDEX_UNSET
                    player.volume = 1f
                }
            }
        }.also { prefs.registerOnSharedPreferenceChangeListener(it) }
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                if (crossfadeTargetIndex != androidx.media3.common.C.INDEX_UNSET &&
                    player.currentMediaItemIndex == crossfadeTargetIndex && crossfadePlayer.isPlaying) {
                    val overlapPosition = crossfadePlayer.currentPosition.coerceAtLeast(0L)
                    player.seekTo(overlapPosition)
                    crossfadePlayer.pause()
                    crossfadePlayer.clearMediaItems()
                    crossfadePlayer.volume = 0f
                    player.volume = 1f
                    crossfadeTargetIndex = androidx.media3.common.C.INDEX_UNSET
                } else if (crossfadeTargetIndex != androidx.media3.common.C.INDEX_UNSET) {
                    crossfadePlayer.pause()
                    crossfadePlayer.clearMediaItems()
                    crossfadePlayer.volume = 0f
                    player.volume = 1f
                    crossfadeTargetIndex = androidx.media3.common.C.INDEX_UNSET
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (crossfadeTargetIndex != androidx.media3.common.C.INDEX_UNSET) {
                    if (isPlaying) crossfadePlayer.play() else crossfadePlayer.pause()
                }
            }
        })
        crossfadeHandler.post(crossfadeTick)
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
            if (key == "volume_leveling_enabled") applyVolumeLeveling(shared.getBoolean(key, false))
        }.also { prefs.registerOnSharedPreferenceChangeListener(it) }

        player.addListener(object : androidx.media3.common.Player.Listener {
            @androidx.media3.common.util.UnstableApi
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                prefs.edit().putInt("audio_session_id", audioSessionId).apply()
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

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? {
        return mediaSession
    }

    private fun isHeadsetOrBluetooth(type: Int): Boolean = type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET ||
        type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
        type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET

    override fun onDestroy() {
        audioDeviceCallback?.let {
            (getSystemService(AUDIO_SERVICE) as android.media.AudioManager).unregisterAudioDeviceCallback(it)
        }
        volumePreferenceListener?.let {
            getSharedPreferences("silver_player_preferences", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it)
        }
        crossfadePreferenceListener?.let {
            getSharedPreferences("silver_player_preferences", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it)
        }
        if (::crossfadeHandler.isInitialized) crossfadeHandler.removeCallbacks(crossfadeTick)
        if (::crossfadePlayer.isInitialized) {
            crossfadePlayer.release()
        }
        loudnessEnhancer?.release()
        loudnessEnhancer = null
        mediaSession?.run {
            player.release()
            release()
        }

        mediaSession = null
        super.onDestroy()
    }
}

