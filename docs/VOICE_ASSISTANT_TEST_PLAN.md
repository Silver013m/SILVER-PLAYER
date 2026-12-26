# Voice Assistant QA Checklist

Validate on a physical Android device with a Persian-capable speech service installed.

- [ ] First launch requests microphone permission and opens the assistant.
- [ ] Persian speech is recognized and the assistant resumes listening after each command.
- [ ] Stop listening pauses recognition; closing the dialog destroys the recognizer.
- [ ] Next, previous, pause, resume, volume up/down, mute, and shuffle control Media3 playback.
- [ ] A spoken local track title finds and plays the matching library item.
- [ ] A spoken online search phrase opens Online and loads matching catalog results.
- [ ] Denied microphone permission produces a clear explanation without crashing.
- [ ] Missing speech-recognition service produces a clear unavailable state.

- [ ] Confirm recognition is active only while the app's voice-assistant dialog is open; verify it stops after leaving the dialog.
