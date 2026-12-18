# Call Recorder (transparent / consent-based)

A Kotlin + Jetpack Compose app that records incoming and outgoing calls,
with the recording clearly disclosed to everyone on the call:

- An audible tone plays right before capture starts.
- A visible, non-dismissable notification stays up for the whole recording.
- A first-run screen explains what's recorded, how it's stored, and that
  the user is responsible for complying with local consent laws.
- Files are named `<sanitized-number>_<yyyyMMdd_HHmmss>.m4a` and saved via
  MediaStore under `Music/CallRecorder/` — no legacy storage permissions.

This is **not** a stealth/background-surveillance tool: if the user never
completes the consent screen, `CallStateReceiver` is a no-op and nothing is
ever recorded (see `ConsentPrefs`).

## 1. Why call recording is hard on modern Android (10–16+), honestly

Android has steadily locked down in-call audio access because it's the same
capability that enables wiretapping apps. The practical state of play:

| Audio source | What it captures | Availability |
|---|---|---|
| `MediaRecorder.AudioSource.VOICE_CALL` | Both sides of the call | **Blocked for third-party apps on stock AOSP / Pixel-style builds since Android 10.** Works on a meaningful number of OEM ROMs (various China-market MIUI/ColorOS/etc. builds, some carrier builds, some older/custom ROMs) that never implemented the restriction, purely because those vendors chose not to lock it down — not because there's an app-level trick that reliably bypasses it. |
| `MediaRecorder.AudioSource.VOICE_COMMUNICATION` | Processed call audio (AEC/NS applied) | Same restriction pattern as `VOICE_CALL` on most devices; occasionally available where `VOICE_CALL` isn't. |
| `MediaRecorder.AudioSource.MIC` | Only the phone's own microphone (your side + ambient room audio) | **Always available** with `RECORD_AUDIO`, on every device and Android version. This is the only universally reliable fallback for a normal, non-privileged app, and it will *not* reliably capture the other party's voice through the earpiece/speaker — results vary by device and call volume. |

**What this means for this project:**
- `AudioRecorder` requests `VOICE_CALL` first and the service treats a
  failure there (exception or silent/empty recording) as a signal to fall
  back to `MIC`. On a locked-down device you'll reliably get your own side
  only — that's an OS restriction, not a bug in this app.
- Reliable two-way capture on **every** device requires one of:
  1. **Being the device's default/system dialer or an `InCallService`** with
     the right system-level privileges (realistically needs a signed
     system app or OEM partnership — not achievable for a sideloaded app).
  2. **Root** (Magisk/KernelSU), hooking the audio path below the app
     sandbox (e.g. a Magisk module patching audio policy, or an
     ALSA/TinyCap-level capture on devices that expose one). This app does
     **not** implement that path — it's root-specific, device-specific, and
     outside what a portable Kotlin/Compose app can offer; if you need it,
     treat it as a separate, device-tailored module layered underneath
     `AudioRecorder`, not as something this codebase guesses at.
  3. **OEM ROMs that still allow `VOICE_CALL`** for ordinary apps — this is
     what `AudioRecorder` targets by default.
- `NEW_OUTGOING_CALL` (used to read the dialed number early) is deprecated
  since API 29 and blocked for non-system apps on many API 29+ builds;
  `CallStateReceiver` still declares it for the OEM ROMs where it works, and
  the UI/README both note that `READ_CALL_LOG` is the only universally
  reliable way to resolve the outgoing number after the fact.

## 2. Project layout

```
app/src/main/java/com/example/callrecorder/
  call/
    CallStateReceiver.kt     # listens for ringing/offhook/idle + outgoing number
    CallRecordingService.kt  # foreground service: tone -> record -> notify -> stop
    TonePlayer.kt            # audible pre-recording disclosure tone
    AudioRecorder.kt         # MediaRecorder + MediaStore file creation
  storage/
    RecordingRepository.kt   # MediaStore queries for the UI (list/search/delete)
  data/
    Recording.kt             # UI-facing model
  util/
    FileNaming.kt            # phone-number sanitization + timestamped file names
    ConsentPrefs.kt          # gate: has the user accepted the disclosure screen?
  ui/
    MainActivity.kt          # permission flow + top-level navigation
    ConsentScreen.kt         # first-run disclosure/consent
    RecordingsListScreen.kt  # search, play, share, delete
    RecordingsViewModel.kt
  CallRecorderApp.kt
```

## 3. Required permissions (already in `AndroidManifest.xml`)

- `READ_PHONE_STATE` — detect ringing/offhook/idle.
- `READ_CALL_LOG` — resolve the counterparty's number reliably on API 29+.
- `PROCESS_OUTGOING_CALLS` — best-effort early outgoing number on older/OEM builds.
- `RECORD_AUDIO` — capture audio.
- `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` — run the recording
  service with a visible notification while the mic is in use (required by
  Android 14+).
- `POST_NOTIFICATIONS` — show that notification on API 33+.
- `MODIFY_AUDIO_SETTINGS` — for the disclosure tone.
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — optional, user-approved exemption
  so the receiver isn't killed mid-call by aggressive OEM battery managers;
  this is a standard system dialog, not a hidden background-persistence trick.

All of `READ_PHONE_STATE`, `READ_CALL_LOG`, `RECORD_AUDIO`, and (API 33+)
`POST_NOTIFICATIONS` are requested at runtime in `MainActivity` right after
the user accepts the consent screen.

## 4. Build steps

**Option A — Android Studio (simplest):** open this folder in Android
Studio (Giraffe/Koala or newer). It will offer to generate the Gradle
wrapper and download the Android SDK/dependencies automatically, then
Build > Build Bundle(s)/APK(s) > Build APK(s), or just press Run.

**Option B — command line, with Gradle installed:**
```bash
# From the project root. No gradlew wrapper is checked in (this project
# wasn't built with network access to Gradle's own distribution servers),
# so use a system `gradle` install instead of `./gradlew` here, or run
# `gradle wrapper` once to generate one for yourself.
gradle assembleDebug

# Output: app/build/outputs/apk/debug/app-debug.apk
```
Requires JDK 17 and the Android SDK (Platform 35 / Build-Tools) installed,
with `ANDROID_HOME` pointing at it.

**Option C — GitHub Actions (no local Android setup at all):** push this
repo to GitHub as-is. `.github/workflows/build.yml` installs JDK 17, the
Android SDK, and Gradle, builds `assembleDebug`, and uploads the resulting
`app-debug.apk` as a downloadable workflow artifact — useful if you don't
want to install the Android SDK locally just to get one APK.

## 5. ADB verification helpers

Useful commands while testing on a real device (replace `com.example.callrecorder`
as needed, and `<serial>` with your device id from `adb devices` if you have
more than one attached):

```bash
# Confirm the app holds the permissions it needs
adb shell dumpsys package com.example.callrecorder | grep -A2 "READ_PHONE_STATE\|RECORD_AUDIO\|READ_CALL_LOG\|POST_NOTIFICATIONS"

# Watch call-state broadcasts live (useful to confirm CallStateReceiver
# is actually being invoked during a real call)
adb logcat | grep -i "CallStateReceiver\|CallRecordingService"

# Confirm the foreground service is alive during a call
adb shell dumpsys activity services com.example.callrecorder

# List saved recordings on-device (MediaStore-backed path)
adb shell ls -la "/sdcard/Music/CallRecorder/"

# Pull a recording off the device to inspect locally
adb pull "/sdcard/Music/CallRecorder/<file>.m4a" .

# Check whether battery optimization is currently exempting the app
adb shell dumpsys deviceidle whitelist | grep com.example.callrecorder

# Simulate an incoming call on an emulator (for UI/notification testing;
# does NOT exercise real VOICE_CALL audio, since emulators have no modem)
adb emu gsm call 5551234567
adb emu gsm accept 5551234567
adb emu gsm cancel 5551234567
```

Note: the emulator has no real telephony audio path, so use it to verify the
receiver/service/notification/file-naming/UI flow, and verify actual
two-way audio capture on a physical device, where the `VOICE_CALL`
vs. `MIC` fallback behavior described in section 1 will actually differ by
device.

## 6. What you still need to decide for your jurisdiction

This app plays a tone and shows a disclosure screen, but it does not, and
cannot, know the law that applies to your specific situation (one-party vs.
all-party consent, cross-border calls, workplace/compliance rules, etc.).
Treat the consent screen text as a starting point to adapt with your own
legal guidance, not as a substitute for it.
