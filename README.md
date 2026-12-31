<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="96" alt="Parlo icon">
</p>

<h1 align="center">Parlo</h1>

<p align="center">
  A free and open-source phone app for Android. Parlo replaces your phone, contacts and messaging apps, and records both sides of a call without speakerphone, with or without root.
</p>

<p align="center">
  <a href="https://github.com/alok-debnath/Parlo/releases/latest"><img src="https://img.shields.io/github/v/release/alok-debnath/Parlo?label=download" alt="Latest release"></a>
  <a href="https://github.com/alok-debnath/Parlo/actions/workflows/ci.yml"><img src="https://github.com/alok-debnath/Parlo/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/alok-debnath/Parlo" alt="License: GPL-3.0"></a>
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10 and newer">
</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="24%" alt="Incoming call on the Poster call screen">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="24%" alt="Recents with grouped call history">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="24%" alt="Choosing the call screen design">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" width="24%" alt="Contacts with favourites">
</p>
<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="24%" alt="Messages sorted into people, codes and updates">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" width="24%" alt="Copying a verification code from a text">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.jpg" width="24%" alt="Keypad with contact suggestions">
</p>

> [!NOTE]
> Parlo is moving fast. New features land often, and screens, settings and behaviour can change a lot between releases.

## Features

The full plan is in [docs/ROADMAP.md](docs/ROADMAP.md).

| Feature | Status |
|---|---|
| Default phone app (dialer role) | Works |
| Keypad with T9 contact search, a cursor to edit the number, speed dial, `tel:` links | Works |
| In-call keypad that keeps what you typed, with Copy and Call after the call | Works |
| Incoming and outgoing calls, hold, mute, speaker, Bluetooth, conference | Works |
| Call screen designs: Poster (the caller's photo full screen), Aurora or Classic, with frosted glass controls and a live preview | Works |
| Ringtone and vibration | Works. Android plays them, so silent mode, Do Not Disturb and contact ringtones apply |
| Recents: grouped history, filters, search, expandable rows, undoable deletes | Works |
| Contacts: favourites, frequently contacted, groups, editor, trash, duplicates, import and export | Works |
| Search across contacts and call history, typo tolerant | Works |
| Block numbers and quick decline messages | Works |
| Two-way call recording: root, Shizuku, wireless debugging or a computer, with a guided setup | Works on phones whose audio supports it |
| Automatic recording rules | Works |
| Call recordings library with waveform player | Works |
| Call assistant: answers and takes a voice message | Works; needs testing on more phones |
| Messages: default SMS app with texts, picture messages (MMS), group MMS and dual SIM | New; needs testing on phones |
| Conversations: pin, archive, mute, trash, drafts, starred messages, chat themes, iPhone reactions | New |
| Writing: quick replies, scheduled send, undo send, forward, voice messages, camera photos, contact cards, location, simple characters | New |
| Notifications with reply and Copy code, message sounds, "Remind in 1 hr" | New |
| Inbox filters for people, codes, transactions, updates and offers, with payment cards and bill reminders | New |
| Search through every message, with filters for unread, known, unknown, starred, images, videos, links and places | New |
| Offline scam warnings, blocked words and senders, auto-delete of old codes and offers | New |
| Message backup and restore (also from SMS Backup & Restore), sharing into Parlo | New |
| Messages as a separate app, with its own icon and window (Settings, Appearance) | New |
| Fluid motion, haptics, Material You accents, light and dark | Works |
| Four app icon styles, each with matching Contacts and Messages icons | Works |

Parlo has no RCS chat: Android offers RCS to no app but Google Messages.

## How call recording works

Android keeps call audio (`MediaRecorder.AudioSource.VOICE_CALL`) behind the `CAPTURE_AUDIO_OUTPUT` permission, which normal apps cannot get. The shell user (UID 2000), which runs adb commands, does hold it.

Parlo uses that: it starts a small recorder process that runs as the shell user, through `app_process`. The recorder records each call to a file and hands the file to Parlo. Record calls in Settings guides you through starting it in one of four ways, and recommends the easiest one your phone supports:

| Way | Needs | After a restart |
|---|---|---|
| Root | A rooted phone (Magisk, KernelSU, APatch) | Starts by itself |
| Shizuku | [Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next) or Shizuku running | Starts by itself while Shizuku runs; Shizuku-Next can start on boot |
| Wireless debugging | Developer options once, Wi-Fi for a few seconds | Starts by itself after a restart, once Parlo has been allowed to switch wireless debugging on (the "Restart recording by itself" switch, on by default for this way) |
| A computer | USB debugging and adb on a computer | Run the command again |

Recording works on Android 11 and newer, and fully on Android 14 and newer, on phones whose audio drivers support `VOICE_CALL`.

The computer route uses this command, which Record calls shows for your install:

```bash
adb shell "content read --uri content://<package name>.recorder.start/script | sh"
```

Parlo serves that start script only to the shell user (or root), and each read creates a new token. The recorder keeps running after you unplug the cable while USB debugging stays on.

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

Two flavors: `full` (GitHub and F-Droid) has everything; `play` (Google Play) leaves the call recorder out.

The APK published on GitHub is built with `-Pparlo.distribution=github`, which adds the in-app updater (`core:updater`) and its install permission:

```bash
./gradlew :app:assembleFullRelease -Pparlo.distribution=github
```

Without the property, as F-Droid builds it (F-Droid doesn't allow apps that update themselves), the full build has no updater code and no install permission. Play builds never have it.

The debug build installs as `io.github.alokdebnath.parlo.debug`, so it can sit next to a release build.

## Releasing

Push a tag `vMAJOR.MINOR.PATCH`, such as `v0.2.0`. The release workflow builds the signed GitHub APK and the Play bundle with `-Pparlo.version=0.2.0` and publishes them as a GitHub release. The signing key and the Google Play upload key are secrets of the repository's `release` environment, which only `v*` tags can use. The version sets `versionName`, and `versionCode` follows from it as `major × 10000 + minor × 100 + patch` (0.2.0 is 200), so each part must stay at 99 or below and every release must have a higher version than the last. Builds without `-Pparlo.version` are 0.1.0 (versionCode 100).

## Project layout

| Module | Contents |
|---|---|
| `app` | Application, main activity, navigation, `InCallService`, call notifications |
| `core:model` | Plain data types shared by every module |
| `core:designsystem` | Theme (Material You) and shared components |
| `core:database` | Room database |
| `core:data` | Repositories |
| `core:telecom` | Call registry, default-dialer role, placing calls |
| `core:recording` | The recording interface every flavor uses |
| `core:messaging` | Sending, receiving and storing texts and picture messages |
| `core:mms` | Reading and writing the MMS message format |
| `core:updater` | Checks GitHub for new releases, downloads, verifies and installs them (GitHub builds only) |
| `core:adb`, `core:recorder` | Wireless debugging pairing, and starting and talking to the recorder (full flavor only) |
| `feature:dialer`, `recents`, `contacts`, `messages`, `search`, `recordings`, `settings`, `incall`, `onboarding` | One module per screen |
| `feature:recorder` | Record calls and voicemail settings (full flavor only) |
| `recorder:daemon` | The recorder process that runs as the shell user (full flavor only) |
| `build-logic` | Gradle convention plugins shared by all modules |

Built with Kotlin, Jetpack Compose with Material 3, Navigation 3, Hilt, Room, and Coroutines with Flow. Parlo uses no Google Play Services and no Firebase, so it can be published on F-Droid.

## Privacy

- Recordings and call data stay on the phone. Android backup and device-to-device transfer are turned off for them.
- Parlo has no analytics, no ads and no tracking.
- The APK from GitHub asks GitHub for the newest release once a day, which you can turn off in Settings, About Parlo. The request carries nothing about you, your calls or your contacts; like any website, GitHub sees the address it comes from. Builds from F-Droid and Google Play never do this.
- The full policy is in [PRIVACY.md](PRIVACY.md).

## Contributing

Issues and pull requests are welcome. Please report security problems privately, as [SECURITY.md](SECURITY.md) describes. Your first build turns on the project's git hooks: a formatting check before each commit, and unit tests and lint before each push.

Before you open a pull request, run the same checks CI runs:

```bash
./gradlew spotlessCheck testDebugUnitTest :app:lintFullDebug :app:lintPlayDebug :core:updater:lintDebug
./gradlew :app:assembleFullRelease :app:assemblePlayRelease
```

## Thanks

Parlo stands on the work of many open-source projects. Thank you to all of them.

**Ideas and features**

- [Fossify Phone](https://github.com/FossifyOrg/Phone) and [Fossify Contacts](https://github.com/FossifyOrg/Contacts): the feature set Parlo's roadmap follows.
- [Koler](https://github.com/Chooloo/koler): a modern take on what a dialer can look like.
- [ShizuCallRecorder](https://github.com/kitsumed/ShizuCallRecorder): showed that two-way call recording works without root through a shell-level helper.
- [JemRec](https://github.com/jemcik/JemRec): showed how to start that helper over the phone's own wireless debugging, without a computer.
- [scrcpy](https://github.com/Genymobile/scrcpy): its audio workarounds showed how the shell user can capture call audio; Parlo's recorder follows the same approach.
- [Fossify Messages](https://github.com/FossifyOrg/Messages) and [QUIK](https://github.com/quik-sms/quik): how a default SMS app stores, sends and receives texts and picture messages, and QUIK's way of fitting photos to the carrier's own MMS limits.
- [Shizuku](https://github.com/RikkaApps/Shizuku) and [Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next): the shell-access service Parlo can use to start its recorder, and the idea of turning wireless debugging on by itself (with the secure-settings permission) to bring the helper back after a restart.

**Code and assets**

- [spake2-java](https://github.com/MuntashirAkon/spake2-java) by Muntashir Al-Islam, for pairing with wireless debugging, and [libadb-android](https://github.com/MuntashirAkon/libadb-android), which showed how the pairing works.
- [Haze](https://github.com/chrisbanes/haze) by Chris Banes, for the frosted-glass blur.
- The [Android Open Source Project's Messaging app](https://android.googlesource.com/platform/packages/apps/Messaging), whose MMS library Parlo's picture messages are built on, converted to Kotlin.
- [Coil](https://github.com/coil-kt/coil), for loading contact photos.
- [libphonenumber](https://github.com/google/libphonenumber), for understanding and formatting numbers.
- [Solar icons](https://www.figma.com/community/file/1166831539721848736) by 480 Design, [Phosphor](https://github.com/phosphor-icons/core) for the WhatsApp logo, and the [Geist](https://github.com/vercel/geist-font) font.

[NOTICE.md](NOTICE.md) lists the licences.

## License

Parlo is licensed under the [GNU General Public License v3.0](LICENSE).
