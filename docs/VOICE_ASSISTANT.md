# SILVER PLAYER Voice Assistant

The in-app voice assistant uses Android's on-device speech-recognition service when available and requests microphone permission at runtime.

## Privacy and availability
- Listening is active only while the voice-assistant dialog is open.
- The user can pause listening or close the dialog at any time.
- Speech recognition availability, language support, and offline behavior depend on the Android speech service installed on the device.
- The assistant requests Persian (fa-IR) recognition.

## Supported commands
- Playback: play/resume, pause/stop, next track, previous track.
- Audio: volume up, volume down, mute.
- Playback mode: toggle shuffle.
- Discovery: search online catalog for a spoken artist or track.
- Library: find and play a matching local track.

The voice assistant opens automatically when the app starts. It can also be reopened from Tools > SILVER Voice Assistant after being closed.
