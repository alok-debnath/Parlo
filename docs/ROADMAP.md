# Roadmap

Parlo aims to match, feature for feature, the best open-source phone, contacts and call-recorder apps for Android, and to do each feature better.

## How features are built

The reference apps below are studied, not copied. For each feature:

1. Read how the reference apps do it, and note the edge cases they handle and the bugs their issue trackers report.
2. Write it again in Parlo's architecture: typed models, a repository over Telecom or the `ContentResolver`, coroutines and Flow, a `@HiltViewModel`, Compose UI. See [AGENTS.md](../AGENTS.md).
3. Add unit tests for the logic, and check the feature on a real phone or the emulator.

Where Parlo's code is substantially derived from a reference app, the file keeps that project's copyright notice and the project is listed in a `NOTICE` file. All the reference apps use licences compatible with Parlo's GPL-3.0.

## Reference apps

| App | Licence | Best reference for |
|---|---|---|
| [Fossify Phone](https://github.com/FossifyOrg/Phone) | GPL-3.0 | The widest set of dialer features: conference calls, speed dial, dual SIM, call screening, call history export |
| [Fossify Contacts](https://github.com/FossifyOrg/Contacts) | GPL-3.0 | Contact editing with every field, groups, vCard import and export, automatic backups |
| [Koler](https://github.com/Chooloo/koler) | GPL-3.0 | Compose and Hilt structure close to Parlo's; missed-call notifications, proximity sensor |
| [ShizuCallRecorder](https://github.com/kitsumed/ShizuCallRecorder) | GPL-3.0 | Recording as the shell user, recording rules, audio formats, Bluetooth and VoIP edge cases |
| [JemRec](https://github.com/jemcik/JemRec) | Apache-2.0 | Built-in wireless-debugging pairing, a recorder daemon that outlives debugging, recovery after reboot |

## Design direction

**Base: Samsung One UI's Phone app**: its feature set, its layout and its behaviour. Examples:

- Large headers that take the top third of the screen, so the content sits within thumb reach, and collapse into a small bar as you scroll.
- Recents grouped by day. Tap a call to expand it with call, message and details buttons; swipe right to call back, left to message.
- Settings grouped into rounded cards, with clear categories.

**From Nothing OS: the cleanliness**: a monochrome palette, the Geist typeface (Nothing OS 5.0's system font, SIL OFL licence) and subtle frosted-glass bars.

Only the look and behaviour are copied. Samsung's and Nothing's fonts, icons and images are not used.

## Phases

Status: ✅ done · 🚧 in progress · ⬜ not started

### Phase 0: Foundation ✅

- ✅ Project structure, build logic, CI, git hooks
- ✅ Default phone app role, `InCallService`, keypad that places calls
- ✅ Basic in-call screen, call notifications, ringing through Telecom

### Phase 1: Calls ✅

| Feature | Reference |
|---|---|
| ✅ Mute, speaker, and audio routing to earpiece, wired headset or Bluetooth | Fossify Phone `AudioRoute`, Koler `AudioRepository` |
| ✅ Hold, call timer, in-call keypad (DTMF) | Fossify Phone `CallActivity` |
| ✅ Add call, swap, merge into a conference, split or end one caller | Fossify Phone `ConferenceActivity` |
| ✅ Call waiting: answer, hold the current call, or end it | Fossify Phone `CallManager` |
| ✅ Dual SIM: choose a SIM per call, remember it per contact | Fossify Phone `SelectSIMDialog` |
| ✅ Proximity sensor turns the screen off near the ear | Koler `ProximityScreenOff` |
| ✅ Swipe to answer; reject with a text message | Fossify Phone |
| ✅ Missed-call notification with Call back and Message | Koler `MissedCallNotification` |
| 🚧 Emergency numbers and MMI codes such as `*#06#` | Fossify Phone (`CALL_PRIVILEGED`) |
| ⬜ Own ringer (replaces Telecom's), respecting silent, vibrate and Do Not Disturb | Fossify Phone `CallService` |
| ✅ Answering and ending: Volume up answers, Side key ends, answer automatically on a headset after a delay | One UI |
| ✅ Call alerts: vibrate when answered, vibrate when the call ends, call-end tone | One UI |
| ✅ Quick decline messages, editable | One UI |
| ✅ Call background: a colour, gradient or picture behind the call screen | One UI |
| ✅ Call display while using other apps: full screen or pop-up | One UI |

### Phase 2: Call history ✅

| Feature | Reference |
|---|---|
| ✅ Call history from the system call log, live-updating, grouped by day | Fossify Phone `RecentsHelper`, Koler `RecentRepository` |
| ✅ Tap a call to expand it with call, message and details; swipe right to call, left to message | One UI |
| ✅ Select several calls with a long press, then delete or block | One UI |
| ✅ Group calls in a row from the same number; call details per group | Fossify Phone `ShowGroupedCallsDialog` |
| ✅ Filter by missed, incoming, outgoing or SIM; search | Fossify Phone |
| ✅ Delete single calls or all; export call history | Fossify Phone `ExportCallHistoryDialog` |
| ✅ Caller name and photo from contacts | Fossify Phone `CallContactHelper` |

### Phase 3: Contacts ✅

| Feature | Reference |
|---|---|
| ✅ Contact list with fast scroll and search | Fossify Contacts, Koler `ContactsScreen` |
| ✅ View contact, with call, message, email and share actions | Fossify Contacts `ViewContactActivity` |
| ✅ Create and edit contacts with every field: names, numbers, emails, addresses, events, organisation, websites, notes, photo, ringtone | Fossify Contacts `EditContactActivity` |
| ✅ Favourites | Fossify Contacts `FavoritesFragment` |
| ✅ Groups: create, rename, add and remove members | Fossify Contacts `GroupsFragment` |
| ✅ Choose which accounts' contacts to show | Fossify Contacts `FilterContactSourcesDialog` |
| ✅ Import and export vCard (`.vcf`); scheduled automatic backups | Fossify Contacts `VcfImporter`, `VcfExporter`, `AutomaticBackupReceiver` |
| ✅ Find and merge duplicates | Fossify Commons |
| ✅ Handle "insert or edit contact" requests from other apps | Fossify Contacts `InsertOrEditContactActivity` |
| ✅ My profile card at the top of contacts | One UI |
| ✅ Trash: deleted contacts kept for 30 days and can be restored | One UI |
| ✅ A–Z index scroller along the edge of the list | One UI |
| ✅ Sort by first or last name; name format | One UI |
| ✅ Default storage location for new contacts (phone, SIM or an account) | One UI |

### Phase 4: Keypad and speed dial ✅

| Feature | Reference |
|---|---|
| ✅ T9 search of contacts while dialling | Fossify Phone `DialpadActivity` |
| ✅ Key tones and vibration, each switchable | Fossify Phone `ToneGeneratorHelper` |
| ✅ Speed dial on keys 2–9; long-press 1 for voicemail | Fossify Phone `ManageSpeedDialActivity` |
| ✅ Paste a number; add the typed number to a contact | Fossify Phone |

### Phase 5: Blocking and screening ✅

| Feature | Reference |
|---|---|
| ✅ Block numbers, using Android's shared block list | Fossify Commons `ManageBlockedNumbersActivity` |
| ✅ Block hidden numbers and numbers not in contacts | Fossify Phone `SimpleCallScreeningService` |
| ✅ Import and export the block list | Fossify Commons |

### Phase 6: Call recording

| Feature | Reference |
|---|---|
| ✅ Pair with the phone's wireless debugging from inside Parlo | JemRec; Parlo's own ADB client in `core:adb` |
| ✅ Start the recorder as the shell user; turn wireless debugging off again | JemRec `DaemonLauncher` |
| 🚧 Record both sides with `VOICE_CALL` (done); uplink and downlink as separate channels | ShizuCallRecorder `AudioRecordCapture` |
| ⬜ Formats: AAC, Opus, FLAC, WAV; quality settings | ShizuCallRecorder |
| ✅ Auto record: all calls, calls from unsaved numbers, or calls with specific numbers (One UI's options) | One UI, ShizuCallRecorder `RecordingDecisionEngine` |
| 🚧 Record button on the in-call screen (done); optional record button over other apps | JemRec |
| 🚧 Recordings library: player, search, share, delete, notes | ShizuCallRecorder |
| ⬜ Bring the recorder back after a reboot | JemRec |
| ⬜ VoIP calls (WhatsApp, Telegram, Signal) on Android 14+ | ShizuCallRecorder, JemRec |
| 🚧 Setup guide for Developer options and pairing, including manufacturer quirks | JemRec |

#### Why the recorder needs debugging left on

Checked on the Android 15 emulator on 2026-12-12:

- **Parlo can't be granted the permission.** `CAPTURE_AUDIO_OUTPUT` is `signature|privileged|role`. `pm grant` refuses it, and every system role that carries it (`SYSTEM_SPEECH_RECOGNIZER`, `SYSTEM_AUDIO_INTELLIGENCE` and others) rejects Parlo with "Package does not qualify for the role". Only the shell user holds it, so recording must happen in a process running as shell.
- **The shell process can't outlive adbd.** A process started over ADB, even with `setsid nohup`, stays in adbd's cgroup (`/uid_0/pid_<adbd>`), and shell may not move itself out (`cgroup.procs` and `mkdir` are denied). When adbd stops, init kills the whole cgroup.
- adbd keeps running while **USB debugging** is on, even with no cable and with wireless debugging off. With USB debugging off, adbd runs only while wireless debugging is on, and wireless debugging turns off when Wi-Fi drops.

So there are two ways to run the recorder, and the setup guide must explain both:

| Mode | Stays on | Records calls when | Catch |
|---|---|---|---|
| Keep USB debugging on (default) | Developer options, USB debugging | Always, until a reboot | Some banking and payment apps refuse to run while debugging is on; some manufacturers switch USB debugging off by themselves |
| Start per call | Developer options, wireless debugging | Only on a Wi-Fi network that wireless debugging trusts | No recording on mobile data; the recorder starts a second or two into the call |

After a reboot, both modes need wireless debugging and Wi-Fi once to start the recorder again.

### Phase 7: Settings and polish

| Feature | Reference |
|---|---|
| ⬜ Call settings organised as One UI does: Block numbers, Record calls, Call display, Call background, Call alerts and ringtone, Answering and ending calls, Quick decline messages, Voicemail, Supplementary services, Other call settings | One UI |
| ⬜ Themes: Classic monochrome or wallpaper colours; light, dark or system | — |
| ⬜ Backup and restore of Parlo's own settings | — |
| ⬜ Translations, accessibility (TalkBack), large fonts | — |
| ⬜ Home screen shortcuts and widgets | — |

### Phase 8: Release

| Feature | Reference |
|---|---|
| ⬜ Signed release builds, reproducible for F-Droid | — |
| ⬜ F-Droid listing; GitHub releases | — |
