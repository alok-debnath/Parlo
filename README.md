# Parlo

A free and open-source phone app for Android: dialer, contacts and two-way call recording, without root.

> **Status:** early development. Parlo can be set as the default phone app, place calls, ring for incoming calls (Android plays the ringtone and vibration), and show the in-call screen and call notifications. Contacts, call history and recording are not built yet.

## How recording works

Android keeps call audio (`MediaRecorder.AudioSource.VOICE_CALL`) behind the `CAPTURE_AUDIO_OUTPUT` permission, which normal apps cannot get. The shell user (UID 2000) holds it. Parlo will pair with the phone's own wireless debugging once, start a small recorder process as the shell user through `app_process`, and switch wireless debugging off again. The recorder keeps running and records calls; Parlo collects the files.

- Works on Android 11 and newer, fully on Android 14 and newer, on phones whose audio drivers support `VOICE_CALL`.
- The recorder stops at every reboot and needs Wi-Fi for a few seconds to start again.
- Check the law where you live: some places require consent from everyone on the call.

## Building

Requirements: JDK 17 and the Android SDK (platform 37).

```bash
./gradlew :app:assembleDebug            # build a debug APK
./gradlew :app:installDebug             # install it on a connected phone
./gradlew testDebugUnitTest             # unit tests
./gradlew spotlessApply                 # format the code
./gradlew :app:lintDebug                # Android Lint
```

The debug build installs as `io.github.alokdebnath.parlo.debug`, next to a release build.

## Project layout

| Module | Contents |
|---|---|
| `app` | Application, main activity, navigation, `InCallService` |
| `core:model` | Plain data types shared by every module |
| `core:designsystem` | Theme (Material You) and shared components |
| `core:database` | Room database |
| `core:data` | Repositories |
| `core:telecom` | Call registry, default-dialer role, placing calls |
| `feature:*` | One module per screen: dialer, recents, contacts, recordings, settings, in-call |
| `recorder:daemon` | The recorder process that runs as the shell user |
| `build-logic` | Gradle convention plugins shared by all modules |

Stack: Kotlin, Jetpack Compose with Material 3, Navigation 3, Hilt, Room, Coroutines and Flow. No Google Play Services or Firebase.

## License

[GPL-3.0](LICENSE)
