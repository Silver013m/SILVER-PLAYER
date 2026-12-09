# SILVER PLAYER

A modern Android music player built with Kotlin and Jetpack Compose.

## Current feature set

- Local music library with Android media access and library refresh.
- Playback controls, queue/playlist support, favorites, and persistent playlists.
- Background playback through Media3 ExoPlayer and a MediaSession service.
- Theme selection: Premium Dark, Neon Future, Minimal Light, Luxury Purple, and Peugeot 405 Red.
- Smart Lyrics screen and lyric parsing support.
- Live audio visualizer using Android's audio-effect API when the device permits it.
- Smart Crossfade with a 3.5-second equal-power transition between consecutive tracks.
- Driving Mode, Road Trip playlist planning, AI DJ screen, and home-screen playback widget.
- Responsive Compose layouts intended to adapt to different Android screen sizes.
- Optional volume leveling. No graphic equalizer or Bass Boost is included.

## Requirements

- Android Studio / Android Gradle tooling
- JDK 17
- Android SDK platform 35 and Build Tools 35.0.0
- Gradle 8.9

## Build and test

From the repository root:

```bash
gradle --no-daemon assembleDebug
gradle --no-daemon lintDebug
gradle --no-daemon testDebugUnitTest
```

The GitHub Actions workflow runs the same compile, lint, and unit-test checks on pushes to `main` and `feature/**` branches.

## Permissions and privacy

- Music library access is requested only when the user opens or refreshes the local library.
- The live visualizer may request Android's `RECORD_AUDIO` permission because Android gates audio-effect capture behind it. Audio samples are analyzed on-device; the app does not record or upload microphone audio.
- Road Trip route lookup requires an internet connection and uses Photon geocoding and OSRM routing. Local music playback remains available offline.

## Project status

The project is under active validation. A successful CI build does not replace testing on physical Android devices, especially for background playback, Bluetooth/headset reconnection, audio-session visualizer support, and manufacturer-specific Android behavior.

No release APK is published from the audit workflow.
