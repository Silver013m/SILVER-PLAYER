
package com.silver.player

import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null
    private var equalizer: android.media.audiofx.Equalizer? = null
    private var bassBoost: android.media.audiofx.BassBoost? = null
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

        mediaSession = MediaSession.Builder(
            this,
            player
        ).build()

        val prefs = getSharedPreferences("silver_player_preferences", MODE_PRIVATE)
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
        fun applySoundLab() {
            try {
                equalizer?.release()
                bassBoost?.release()
                equalizer = null
                bassBoost = null
                val sessionId = player.audioSessionId
                if (sessionId == 0) return

                if (prefs.getBoolean("equalizer_enabled", false)) {
                    equalizer = android.media.audiofx.Equalizer(0, sessionId).apply {
                        enabled = true
                        val range = bandLevelRange
                        val count = numberOfBands.toInt().coerceAtMost(5)
                        for (index in 0 until count) {
                            val requested = prefs.getInt("eq_band_$index", 0) * 100
                            val level = requested.coerceIn(range[0].toInt(), range[1].toInt())
                            setBandLevel(index.toShort(), level.toShort())
                        }
                    }
                }
                if (prefs.getBoolean("bass_boost_enabled", false)) {
                    bassBoost = android.media.audiofx.BassBoost(0, sessionId).apply {
                        setStrength(prefs.getInt("bass_boost_strength", 350).coerceIn(0, 1000).toShort())
                        enabled = true
                    }
                }
            } catch (_: Exception) {
                equalizer?.release()
                bassBoost?.release()
                equalizer = null
                bassBoost = null
            }
        }
        applyVolumeLeveling(prefs.getBoolean("volume_leveling_enabled", false))
        applySoundLab()
        volumePreferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { shared, key ->
            if (key == "volume_leveling_enabled") applyVolumeLeveling(shared.getBoolean(key, false))
            if (key == "equalizer_enabled" || key == "bass_boost_enabled" ||
                key == "bass_boost_strength" || key?.startsWith("eq_band_") == true
            ) applySoundLab()
        }.also { prefs.registerOnSharedPreferenceChangeListener(it) }

        player.addListener(object : androidx.media3.common.Player.Listener {
            @androidx.media3.common.util.UnstableApi
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                applyVolumeLeveling(prefs.getBoolean("volume_leveling_enabled", false))
                applySoundLab()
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
        loudnessEnhancer?.release()
        loudnessEnhancer = null
        equalizer?.release()
        equalizer = null
        bassBoost?.release()
        bassBoost = null
        mediaSession?.run {
            player.release()
            release()
        }

        mediaSession = null
        super.onDestroy()
    }
}

