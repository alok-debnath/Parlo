# Third-party notices

Parlo is licensed under the GNU General Public License v3.0. It includes the following third-party material.

## Fonts

| Font | Copyright | Licence | Files |
|---|---|---|---|
| [Geist](https://github.com/vercel/geist-font) | Copyright 2026 The Geist Project Authors | SIL Open Font License 1.1 ([text](third_party/fonts/Geist-OFL.txt)) | `core/designsystem/src/main/res/font/geist.ttf` |

The fonts are bundled unmodified.

## Icons

| Icons | Copyright | Licence | Files |
|---|---|---|---|
| [Solar Icons Set](https://www.figma.com/community/file/1166831539721848736) by 480 Design, via the [`@iconify-json/solar`](https://www.npmjs.com/package/@iconify-json/solar) package | Copyright 480 Design | CC BY 4.0 ([text](third_party/icons/Solar-LICENSE.txt)) | `core/designsystem/src/main/kotlin/io/github/alokdebnath/parlo/core/designsystem/icon/ParloIcons.kt` |
| [Phosphor](https://github.com/phosphor-icons/core) (WhatsApp logo only) | Copyright (c) 2023 Phosphor Icons | MIT License ([text](third_party/icons/Phosphor-LICENSE.txt)) | the same file |

Changes: the Linear icons are redrawn with a 1.75 stroke instead of 1.5, and converted to Android vector code by `tools/icons/generate_icons.py`. The keypad, voicemail and record icons are Parlo's own drawings in Solar's style. The WhatsApp paths are copied unmodified from Phosphor.

## Libraries

| Library | Copyright | Licence |
|---|---|---|
| [Haze](https://github.com/chrisbanes/haze) | Copyright Chris Banes | Apache License 2.0 |
| [Conscrypt](https://github.com/google/conscrypt) | Copyright The Android Open Source Project | Apache License 2.0 |
| [spake2-java](https://github.com/MuntashirAkon/spake2-java) | Copyright Muntashir Al-Islam | LGPL 3.0 |
| [Shizuku API](https://github.com/RikkaApps/Shizuku-API) (`dev.rikka.shizuku:api`, `provider`; full build only) | Copyright RikkaW | Apache License 2.0 |
| [Coil](https://github.com/coil-kt/coil) | Copyright Coil Contributors | Apache License 2.0 |
| [AOSP Messaging](https://android.googlesource.com/platform/packages/apps/Messaging) MMS PDU library (`mmslib`), converted to Kotlin and modified (`core/mms`) | Copyright (C) 2007-2008 Esmertec AG; Copyright (C) 2007-2008 The Android Open Source Project | Apache License 2.0 |
| [libphonenumber](https://github.com/google/libphonenumber) | Copyright The Libphonenumber Authors | Apache License 2.0 |
| [ez-vcard](https://github.com/mangstadt/ez-vcard) | Copyright Michael Angstadt | BSD 2-Clause License |
| [AndroidX Media3](https://github.com/androidx/media) | Copyright The Android Open Source Project | Apache License 2.0 |
| AndroidX, Jetpack Compose, Kotlin, Hilt | Copyright Google LLC and JetBrains s.r.o. | Apache License 2.0 |

## Approaches adapted

| Project | Copyright | Licence | Where |
|---|---|---|---|
| [scrcpy](https://github.com/Genymobile/scrcpy) `Workarounds` | Copyright Genymobile and Romain Vimont | Apache License 2.0 | `recorder/daemon/.../ShellEnvironment.kt` |
