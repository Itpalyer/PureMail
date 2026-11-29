<div align="center">

# PureMail

**A clean, modern, privacy-first native Android email client with Thunderbird Desktop QR sync & multi-provider AI assistant**

**English** | [简体中文](README_CN.md)

[![Release](https://img.shields.io/github/v/release/Itpalyer/PureMail?style=flat-square&color=1677FF)](https://github.com/Itpalyer/PureMail/releases)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)

</div>

---

## Highlights

- **Thunderbird Desktop QR Sync (Version 1 Protocol)**: Scan single or multi-part QR codes exported by Thunderbird for Windows/Desktop via CameraX + ZXing to import accounts, server settings, and credentials in seconds.
- **Universal Mail Engine**: Built on **Eclipse Angus Mail** (IMAP / POP3 / SMTP) with out-of-the-box compatibility for both global providers (Gmail, Outlook, iCloud, Yahoo, custom servers) and Chinese providers (QQ Mail, 163/126 with RFC 2971 `IMAP ID`, 139 Mail, GBK/GB18030 charset fallback, RFC 2231/2047 filename decoding).
- **Offline-First SSOT Architecture**: Room Single Source of Truth + offline `Operation` queue. Actions (read/unread, star, move, archive, delete, restore, send) update the UI optimistically and sync back reliably in batches.
- **Modern Material 3 & Multi-Theme UI**:
  - Four built-in themes: **Follow System**, **Light**, **Dark**, and **Eye Care (Warm Sepia)**;
  - Bilingual UI (**English** & **简体中文**), auto-detecting your system language on install with instant in-app switching;
  - Dual-pane account/folder drawer, frosted glass floating top bars, smooth `HorizontalPager` swipe between emails, pull-to-refresh & pull-up pagination for older emails, multi-rule message threading, and dedicated **Attachment Center** & **Contacts**.
- **Privacy-First HTML Rendering**:
  - Jsoup XSS sanitization, 1x1 tracking pixel stripping, remote image blocking with per-origin trust whitelist, `cid:` inline image support, wide-email proportional zoom + pinch-to-zoom, dark reading mode, and Punycode external link confirmation.
- **Online Multi-Model AI Assistant**:
  - Bring your own API key (encrypted with Android Keystore AES-256-GCM) for **DeepSeek**, **OpenAI**, **Claude (`/v1/messages`)**, or any OpenAI-compatible endpoint;
  - **Layout-Preserving In-Place Translation**: Translates HTML email text nodes directly in the DOM while keeping all images, tables, buttons, and styling intact;
  - One-tap AI Email Summary & Smart Subject Naming.
- **GitHub Releases Auto-Update Check**: Check for new versions directly from **Settings → Check for Updates**.

---

## Download

Download the latest APK (`PureMail<version>.apk`) from the [GitHub Releases](https://github.com/Itpalyer/PureMail/releases) page.

---

## Module Architecture

PureMail follows a clean 6-module MVVM + UDF + Hilt architecture in pure Kotlin & Jetpack Compose:

```text
puremail/
├── app/                   # Compose UI, Navigation, ViewModels, AI & GitHub Update Checker
├── core/
│   ├── model/             # Pure Kotlin domain models & filter engine
│   ├── designsystem/      # Material 3 themes (Light/Dark/Eye Care), bilingual helper, reusable components
│   ├── database/          # Room SSOT entities/DAOs, DataStore settings, AES-256-GCM CredentialCipher
│   └── mail-engine/       # Angus Mail IMAP/POP3/SMTP engine, MIME parser, HtmlSanitizer, DOM translation helper
└── feature/
    └── tb-qrcode/         # Thunderbird QR Version 1 parser, multi-chunk assembler & CameraX/ZXing scanner
```

---

## Build from Source

### Requirements
- **JDK 21** (or JDK 17+)
- **Android SDK** (`compileSdk = 36`, `minSdk = 26`, `targetSdk = 35`)
- **Gradle Wrapper** (included)

### Build & Test
```bash
# Build debug APK (outputs app/build/outputs/apk/debug/PureMail<version>.apk)
./gradlew :app:assembleDebug

# Run all unit tests
./gradlew :core:model:test testDebugUnitTest
```

---

## Acknowledgements

PureMail is inspired by and references protocol & architecture best practices from the open-source email community:
- [Thunderbird for Android](https://github.com/thunderbird/thunderbird-android) (Apache-2.0) — QR migration protocol & HTML sanitization
- [FairEmail](https://github.com/M66B/FairEmail) (GPL-3.0) — Room SSOT offline operation queue & mail server compatibility
- [Proton Mail Android](https://github.com/ProtonMail/android-mail) (GPL-3.0) — Pure Kotlin + Compose & WebView rendering patterns

---

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
