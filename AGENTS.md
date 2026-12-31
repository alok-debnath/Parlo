# AGENTS.md

Instructions for coding agents working on Parlo. Read [README.md](README.md) first for what the app is.

## Project

Parlo is a GPL-3.0 Android phone app: dialer, contacts, messages (SMS and MMS) and two-way call recording without root. It becomes the default phone app (dialer role) and handles calls through an `InCallService`, and can also be the default SMS app. Recording runs in a separate process as the shell user (UID 2000), started through root, Shizuku, the phone's own wireless debugging or adb from a computer, because only the shell user holds `CAPTURE_AUDIO_OUTPUT` for `AudioSource.VOICE_CALL`.

## Commands

```bash
./gradlew :app:assembleFullDebug # build (full flavor; :app:assemblePlayDebug for Play)
./gradlew :app:installFullDebug  # install on a connected phone
./gradlew :app:runDebug -t       # install, open, and repeat after every saved change
./gradlew testDebugUnitTest      # unit tests
./gradlew :app:lintFullDebug     # Android Lint (errors fail the build)
./gradlew spotlessApply          # format; CI runs spotlessCheck
```

Before calling work done, run the same checks CI runs:

```bash
./gradlew spotlessCheck testDebugUnitTest :app:lintFullDebug :app:lintPlayDebug :core:updater:lintDebug
./gradlew :app:assembleFullRelease :app:assemblePlayRelease
```

Run lint and the release builds as two commands, as CI does. In one run, lint can read the release KSP output while the release build regenerates it, and fails with "Unexpected failure during lint analysis".

The release build runs R8, so it catches missing keep rules that the debug build does not.

## Build flavors

- `full` (default; GitHub releases and F-Droid) has everything. `play` (Google Play) has no call recorder.
- The recorder pairs with wireless debugging and runs code as the shell user, which Play's policies don't allow. So `core:adb`, `core:recorder`, `recorder:daemon` and `feature:recorder` are `fullImplementation` dependencies of `app` only.
- Everything else reaches recording through `core:recording`'s `CallRecording` interface. `full` binds `core:recorder`'s `CallRecorder`; `play` binds `NoCallRecording` in `app/src/play`. Flavor-specific navigation lives in `app/src/<flavor>/.../flavor/FlavorFeatures.kt`.
- Never make a shared module depend on a full-only module. CI fails if the play APK contains recorder classes.
- The in-app updater, `core:updater`, is only in GitHub builds: `-Pparlo.distribution=github` (the release workflow's APK). F-Droid forbids apps that update themselves, so without the property `app` doesn't depend on it at all, and play never does. Its manifest brings `REQUEST_INSTALL_PACKAGES`, so no other build has that permission. Screens reach it through `core:data`'s `AppUpdates`; builds without it bind `NoAppUpdates` from `app/src/noUpdater` (`isSupported` false, the UI hides updates).
- Versions come from the release tag: `vX.Y.Z` builds with `-Pparlo.version=X.Y.Z`, which sets `versionName` and `versionCode = X*10000 + Y*100 + Z` (each part 0-99; the build fails otherwise). Never hardcode them in `app/build.gradle.kts`; local builds fall back to 0.1.0 (100). The updater only installs a higher versionCode whose versionName is the release's tag.

## Review before calling work done

After finishing a piece of work (a feature, a screen, a fix) and before committing it, run a separate review pass, ideally a fresh review agent that hasn't seen your reasoning, over the changed code. It checks:

- Code quality and maintainability: clear structure, no duplication, names, module rules above, no dead code.
- Potential issues: bugs, races, lifecycle and threading mistakes, leaks, missing permission or API-level checks, error handling, security (sockets, tokens, intents, exported components).
- Improvements: simpler or faster approaches, missing tests for pure logic.
- UI and UX, judged from the code: visual feedback and haptics on every interaction, animations and transitions, contrast, touch target sizes, TalkBack labels, empty and error states, consistency with the rest of the app.

Fix what it finds, or note why not, before the commit.

## Code quality

Write code the way a thoughtful senior engineer would: simple, efficient, and easy to read.

- Choose the simplest design that solves the problem well. Add abstractions, dependencies, or configuration only when they clearly earn their place.
- Be mindful of performance and resource use, especially memory, I/O, and work inside loops. Don't micro-optimize at the cost of clarity.
- Keep changes focused on the task. Avoid unrelated refactors and speculative features.
- Say more with less: no filler comments, redundant checks, or boilerplate wrappers.
- These are principles, not hard limits. If a different approach is clearly better, use it and briefly explain why.
- Verify your work with tests, linters, or a quick benchmark where it matters.

## Module rules

- `app` wires everything together. It is the only module that depends on feature modules.
- `feature:*` modules never depend on each other. Each exposes a `@Serializable` `NavKey` and a screen composable; `app/navigation/ParloApp.kt` registers them.
- `core:*` modules never depend on `feature:*` or `app`.
- `recorder:daemon` runs outside the app process, as the shell user. Keep it free of Hilt, Compose and app classes. Its entry point is kept by `recorder/daemon/consumer-rules.pro`.
- Anything outside the app that opens messages (notifications, shortcuts, `sms:` links, shares) goes through `MessagesEntryActivity`, never `MainActivity`: messages may be a tab there or an app of their own (`MessagesActivity`), and the setting is read as it opens.
- A new module gets a convention plugin from `build-logic` (`parlo.android.library`, `parlo.android.feature`, `parlo.hilt`, `parlo.room`) instead of repeating Android config. Namespaces come from the module path.
- Add every dependency to `gradle/libs.versions.toml` first, then refer to it as `libs.…`.

## Code conventions

- Kotlin only. UI in Jetpack Compose with Material 3; no XML layouts.
- State flows one way: a `@HiltViewModel` exposes `StateFlow` UI state, and screens collect it with `collectAsStateWithLifecycle()`.
- **Motion is a rule, not polish: nothing may appear, disappear, resize or move instantly.** Every change of state animates from where it was to where it goes: lists use `Modifier.animateItem()`, things that show or hide use `AnimatedVisibility` (expand/shrink plus fade), swapped content uses `AnimatedContent`, colours use `animateColorAsState`, sizes use `animateContentSize()`, screens use `ScreenTransitions`. Use the springs in `ParloMotion` (core/designsystem `motion/Motion.kt`), not fixed tweens, except for very short fades.
- Cards keep their size steady: content swapped inside a card (`AnimatedContent`, `Crossfade`, a state-dependent `Column`) fills the card's width with `Modifier.fillMaxWidth()`, so a card never shrinks to fit its text. A card shows one main action, full width or clearly first; rarer actions are quieter text buttons grouped together, centred under a full-width main action (or lined up with the card's text when there is none).
- **Actions never wait for animations.** A tap takes effect at once (delete, send, archive, toggle); any closing or exit animation runs alongside it, never before it. Never chain "animate out, then act, then animate the result".
- **The first frame shows the real state.** Read cheap state at once (permissions, roles, settings already held in memory) for a `StateFlow`'s initial value. While data loads, show a skeleton, never an error, permission, set-up or empty state that then flips a moment later.
- Every interaction gives feedback: `Modifier.pressable` (press-in plus haptic) or `rememberHaptics()` for custom controls.
- Layered surfaces come from the `Backdrop` table (core/designsystem `theme/Layers.kt`): a raised button, pill or field takes `colorScheme.raisedOn(backdrop)`, and dialogs, sheets and menus take `colorOf(Backdrop.Overlay)`; never hard-code `surfaceContainerHigh`/`Highest` for one. `SurfaceContrastTest` checks every layer, text and icon colour in both palettes (WCAG 4.5:1 text, 3:1 icons, ΔL* ≥ 4 between layers), so a palette change that makes things blend fails the build.
- Never fill a surface with a made-up colour such as `primary.copy(alpha = 0.08f)` (`Modifier.background`, `containerColor`, `container`, `Surface`): it is in no `Backdrop` row, so `SurfaceContrastTest` can't check it and it can blend into the page. Add or reuse a `Backdrop` layer (a new one gets its rows in `SurfaceContrastTest`). `AdHocFillsTest` fails the build on such a fill; a deliberate one (a photo scrim, a drawn preview) goes in `core/designsystem/src/test/resources/.../adhoc-fills-allowlist.txt` with a one-line reason.
- A setting with a few visual options (call display, call background, call screen style) is an illustrated picker: mini drawn previews side by side, label and radio under each (`IllustratedChoice` in core/designsystem), not a plain radio list.
- All user-facing text goes in `res/values/strings.xml` of the module that shows it, prefixed with the module name (`feature_dialer_…`).
- Check `Build.VERSION.SDK_INT` before any API above `minSdk` 29. Lint fails the build on `NewApi`.
- Room schemas are exported to `core/database/schemas/`. Bump the database version and add a migration for every schema change, and commit the new schema file.
- No Google Play Services, Firebase, analytics or ads. F-Droid must be able to build Parlo.

## Pinned versions: don't "fix" these

- **Kotlin stays on 2.4.x** until Hilt reads Kotlin 2.5 metadata. Hilt 2.61 fails with "Provided Metadata instance has version 2.5.0".
- **`ksp.incremental=false`** in `gradle.properties`. KSP 2.3.15's incremental snapshots fail with "Number of loaded files in snapshots differs" after an upstream module changes.
- **compileSdk is 37.2** (`compileSdk { version = release(37) { minorApiLevel = 2 } }`), because the current Compose libraries require it.

## Calls and ringing

- Telecom plays the ringtone and vibration. The manifest deliberately omits `android.telecom.IN_CALL_SERVICE_RINGING`. Don't add it back until Parlo has its own ringer that also handles silent mode, vibrate mode and Do Not Disturb, or incoming calls will ring silently.
- Incoming calls show through `app/telecom/CallNotifier.kt` (a CallStyle notification with a full-screen intent), not by starting an activity from the service.
- A ringing call's notification only goes on the `incoming_calls` channel when it may take over the screen (`ringingCallAlerts`). Its full-screen intent fires again each time it is posted there on a locked phone, so posting it after the user left the call screen would trap them on that screen.
- Notification actions must not start activities from a `BroadcastReceiver` (Android blocks notification trampolines). Answer opens `InCallActivity` directly; Decline and Hang up go to `CallActionReceiver`.

## Testing on a phone

- Call features need a real phone with a SIM. The emulator has no real telephony or microphone.
- Setting Parlo as the default phone app on someone's everyday phone can make them miss calls. Switch the default back after testing.
- Call recording tests record real people. Call a number that is automated, or someone who has agreed to it.

## Reusing other projects' code

- Always credit what Parlo borrows, code or ideas: add the project to the Thanks section of README.md (what it gave Parlo, in one line) and, for code, assets or libraries, to NOTICE.md with its copyright and licence.

- `kitsumed/ShizuCallRecorder` is GPL-3.0, so its code may be copied into Parlo.
- `jemcik/JemRec`, `MuntashirAkon/libadb-android` (Apache-2.0 option) and `Genymobile/scrcpy` are Apache-2.0. Their code may be copied too, but keep their copyright notices and list them in a NOTICE file.
- Never copy code from closed-source apps.

## Git

- Git hooks live in `.githooks/`. Any app build runs `:installGitHooks`, which points `core.hooksPath` there.
  - `pre-commit`: `spotlessCheck`, when a file Spotless formats is staged.
  - `commit-msg`: rejects messages that mention AI tools or agents, including co-author lines for them.
  - `pre-push`: `testDebugUnitTest` and `:app:lintFullDebug`.
- Don't bypass hooks with `--no-verify`. Fix the cause instead.
- Commit as `Alok Debnath <alokdebnath.in@gmail.com>`.
- Never mention AI tools or agents in commit messages, pull requests or code comments, and never add a `Co-Authored-By` line for one. Co-author lines for people are fine.
- Commit or push only when asked.
