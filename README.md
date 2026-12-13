# Parlo

A free and open-source phone app for Android. Parlo replaces your phone and contacts apps, and records both sides of a call without root and without speakerphone.

> [!NOTE]
> Parlo is in early development and is not ready for everyday use. If you set it as your default phone app to try it, switch back to your usual phone app afterwards so you don't miss calls.

## Features

The full plan is in [docs/ROADMAP.md](docs/ROADMAP.md).

| Feature | Status |
|---|---|
| Default phone app (dialer role) | Works |
| Keypad with T9 contact search, speed dial, `tel:` links | Works |
| Incoming and outgoing calls, hold, mute, speaker, Bluetooth, conference | Works |
| Call screen designs: One UI or Classic, full screen or pop-up | Works |
| Ringtone and vibration | Works. Android plays them, so silent mode, Do Not Disturb and contact ringtones apply |
| Recents: grouped history, filters, search, expandable rows, undoable deletes | Works |
| Contacts: favourites, frequently contacted, groups, editor, trash, duplicates, import and export | Works |
| Search across contacts and call history, typo tolerant | Works |
| Block numbers and quick decline messages | Works |
| Two-way call recording, without root | Works on phones whose audio supports it |
| Automatic recording rules | Works |
| Call recordings library with waveform player | Works |
| Call assistant: answers and takes a voice message | Works; needs testing on more phones |
| One UI design: fluid motion, haptics, Material You accents, light and dark | Works |

## How call recording works

Android keeps call audio (`MediaRecorder.AudioSource.VOICE_CALL`) behind the `CAPTURE_AUDIO_OUTPUT` permission, which normal apps cannot get. The shell user (UID 2000), which runs adb commands, does hold it.

Parlo uses that:

1. Parlo pairs with the phone's own **wireless debugging**, once.
2. Over that connection it starts a small recorder process as the shell user, through `app_process`, then switches wireless debugging off again.
3. The recorder keeps running, records each call to a file, and hands the file to Parlo.

What to expect:

- Works on Android 11 and newer, and fully on Android 14 and newer, on phones whose audio drivers support `VOICE_CALL`.
- The recorder stops at every reboot. Starting it again needs Wi-Fi for a few seconds.
- You need Developer options turned on once, for the pairing.

Without Wi-Fi, you can start the recorder from a computer over USB instead. Turn on USB debugging, connect the phone, allow the prompt, then run (Record calls → Start from a computer shows this command for your install):

```bash
adb shell "content read --uri content://<package name>.recorder.start/script | sh"
```

Parlo serves that start script only to the shell user (or root), and each read creates a new token. The recorder keeps running after you unplug the cable while USB debugging stays on; run the command again after a restart.

> [!WARNING]
> Recording calls is illegal in some places without the consent of everyone on the call. Check the law where you live before you record.

## Building

You need JDK 17 and the Android SDK with platform 37.2.

```bash
./gradlew :app:assembleFullDebug # build a debug APK
./gradlew :app:installFullDebug  # install it on a connected phone
./gradlew :app:runDebug          # install it and open it
./gradlew :app:runDebug -t       # same, again after every saved change
./gradlew testDebugUnitTest      # unit tests
./gradlew :app:lintFullDebug     # Android Lint
./gradlew spotlessApply          # format the code
```

The debug build installs as `io.github.alokdebnath.parlo.debug`, so it can sit next to a release build.

## Project layout

| Module | Contents |
|---|---|
| `app` | Application, main activity, navigation, `InCallService`, call notifications |
| `core:model` | Plain data types shared by every module |
| `core:designsystem` | Theme (Material You) and shared components |
| `core:database` | Room database |
| `core:data` | Repositories |
| `core:telecom` | Call registry, default-dialer role, placing calls |
| `feature:dialer`, `recents`, `contacts`, `recordings`, `settings`, `incall` | One module per screen |
| `recorder:daemon` | The recorder process that runs as the shell user |
| `build-logic` | Gradle convention plugins shared by all modules |

Built with Kotlin, Jetpack Compose with Material 3, Navigation 3, Hilt, Room, and Coroutines with Flow. Parlo uses no Google Play Services and no Firebase, so it can be published on F-Droid.

## Privacy

- Recordings and call data stay on the phone. Android backup and device-to-device transfer are turned off for them.
- Parlo has no analytics, no ads and no tracking.

## Contributing

Issues and pull requests are welcome. Your first build turns on the project's git hooks: a formatting check before each commit, and unit tests and lint before each push.

Before you open a pull request, run:

```bash
./gradlew spotlessApply testDebugUnitTest :app:lintFullDebug :app:assembleFullDebug
```

## Thanks

Parlo stands on the work of many open-source projects. Thank you to all of them.

**Ideas and features**

- [Fossify Phone](https://github.com/FossifyOrg/Phone) and [Fossify Contacts](https://github.com/FossifyOrg/Contacts): the feature set Parlo's roadmap follows.
- [Koler](https://github.com/Chooloo/koler): a modern take on what a dialer can look like.
- [ShizuCallRecorder](https://github.com/kitsumed/ShizuCallRecorder): showed that two-way call recording works without root through a shell-level helper.
- [JemRec](https://github.com/jemcik/JemRec): showed how to start that helper over the phone's own wireless debugging, without a computer.
- [scrcpy](https://github.com/Genymobile/scrcpy): its audio workarounds showed how the shell user can capture call audio; Parlo's recorder follows the same approach.
- [Shizuku](https://github.com/RikkaApps/Shizuku) and [Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next): the shell-access service Parlo can use to start its recorder.

**Code and assets**

- [spake2-java](https://github.com/MuntashirAkon/spake2-java) by Muntashir Al-Islam, for pairing with wireless debugging, and [libadb-android](https://github.com/MuntashirAkon/libadb-android), which showed how the pairing works.
- [Haze](https://github.com/chrisbanes/haze) by Chris Banes, for the frosted-glass blur.
- [Coil](https://github.com/coil-kt/coil), for loading contact photos.
- [libphonenumber](https://github.com/google/libphonenumber), for understanding and formatting numbers.
- [Solar icons](https://www.figma.com/community/file/1166831539721848736) by 480 Design, [Phosphor](https://github.com/phosphor-icons/core) for the WhatsApp logo, and the [Geist](https://github.com/vercel/geist-font) font.

[NOTICE.md](NOTICE.md) lists the licences.

## License

Parlo is licensed under the [GNU General Public License v3.0](LICENSE).
