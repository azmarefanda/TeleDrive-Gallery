<div align="center">

<img src="assets/readme/banner.png" alt="TeleDrive Gallery" width="100%">

<br/>

# TeleDrive Gallery

**Your photos. Your cloud. Your way.**

A sleek, OLED-dark gallery app for Android that unifies your local media and Telegram cloud storage into one seamless experience — no subscriptions, no third-party servers, no limits.

<br/>

[![Release](https://img.shields.io/github/v/release/azmarefanda/TeleDrive-Gallery?color=white&label=Latest%20Release&style=flat-square)](https://github.com/azmarefanda/TeleDrive-Gallery/releases/latest)
[![License](https://img.shields.io/badge/License-Apache%202.0-white?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-white?style=flat-square&logo=android)](https://github.com/azmarefanda/TeleDrive-Gallery/releases)
[![Language](https://img.shields.io/badge/Kotlin-Multiplatform-white?style=flat-square&logo=kotlin)](https://kotlinlang.org/docs/multiplatform.html)

<br/>

[**Download APK**](https://github.com/azmarefanda/TeleDrive-Gallery/releases/latest) · [**Report Bug**](https://github.com/azmarefanda/TeleDrive-Gallery/issues) · [**Instagram**](https://instagram.com/azdeebo)

</div>

---

## Overview

TeleDrive Gallery turns your Telegram account into a **free, unlimited personal cloud** while keeping the familiar feel of your phone's built-in gallery.

Browse thousands of local photos and videos alongside your Telegram cloud files — all in a pure-black, high-contrast UI designed for OLED displays. Upload to the cloud, free up local storage, and access everything from one place.

<div align="center">
<img src="assets/readme/screens.png" alt="App Screens" width="90%">
</div>

---

## Two Modes, One App

### 🖼️ Gallery Mode
Your photos and videos displayed exactly like a native gallery — grouped by date, browsable by album, with a smooth top-anchored scroll. Local and cloud files appear together, each with a subtle cloud-status badge so you always know what's synced.

### 📂 Drive Mode
A full file manager powered by Telegram. Browse private and shared folders, manage any file format, pin important directories, stream audio and video directly from the cloud, and collaborate through shared channels.

Switch between modes instantly from the main navigation bar.

---

## Features

<details>
<summary><strong>Gallery Mode</strong></summary>
<br/>

- **Pure OLED Dark UI** — `#000000` background with `28dp` rounded cards for crisp contrast on every display
- **Date-grouped timeline** — photos and videos sorted by capture date, just like your native gallery
- **Custom Album Management** — create, rename, hide, or delete albums; set manual covers; pin up to 4 at the top
- **Flexible Sorting** — by date added, capture date, filename, or file size (ascending or descending)
- **Overhauled Media Viewer** — smooth 1:1 swipe paging with snap physics, bottom action sheet, and a full details dialog
- **Quick Adjustments** — Original, B&W, Enhanced, and Crop filters built into the viewer
- **Protective Watermark** — apply a watermark before sharing
- **Creativity Tools** — Collage, Clip editor, and Video editor
- **Recently Deleted** — 30-day retention with streaming previews and persistent tracking

</details>

<details>
<summary><strong>Drive Mode</strong></summary>
<br/>

- **Uniform 1:1 Grid** — folders, photos, videos, audio, and documents share a clean card layout with extension badges
- **Instant File-Type Filters** — All · Photos · Videos · Audio · Docs
- **Custom Folder Covers** — pinch-to-zoom, drag-to-crop 1:1 cover synced across all shared folder members
- **Audio Player** — dedicated player with artwork, seekbar, ±10s skip, Loop, Auto-play Next, and 0.5×–2.0× playback speed
- **Broad Streaming Support** — `.mp3` `.m4a` `.mov` `.mkv` `.webm` `.avi` `.wav` `.ogg` `.flac` `.aac` `.opus` streamed directly from Telegram
- **Shared Folder Chat** — built-in chat with pinned messages and `@username` member invites
- **Private & Shared Folders** — clearly labeled with badges; manage access without leaving the app
- **Trash** — safely remove files with recovery support

</details>

<details>
<summary><strong>Smart Sync & System Integration</strong></summary>
<br/>

- **TeleDrive Backup** — automatic background backup of photos and videos to your Telegram cloud
- **Unified Local + Cloud Library** — files that exist in both places show a single entry with a cloud-status badge
- **System Media Picker** — register TeleDrive Gallery as the picker for any app via `ACTION_GET_CONTENT` and `ACTION_PICK`
- **Temp Cache** — cloud files selected for external apps go to `cacheDir/shared_temp` with `.nomedia`, keeping them out of your native gallery
- **24-hour Auto Cleanup** — shared temp files are removed automatically; manual clear also available

</details>

<details>
<summary><strong>3-Way Deletion Control</strong></summary>
<br/>

Delete with precision — available from both Gallery multi-select and the Media Viewer action sheet:

| Option | What happens |
|---|---|
| **Device only** | Removes the local file; cloud copy stays safe |
| **Cloud only** | Moves cloud copy to Recently Deleted; local file kept; logged to prevent accidental re-upload |
| **Device + Cloud** | Removes both copies with confirmation and haptic feedback |

</details>

<details>
<summary><strong>User Profiles</strong></summary>
<br/>

- **Profile Tab** in Drive — synced via `#profile:<userId>` tags inside the active TeleDrive Shared channel
- **Custom Identity** — Nickname (32 chars), Bio (190 chars), and Media Caption (100 chars)
- **Interactive Avatar Cropper** — WhatsApp-style circular crop with 3×3 grid, pinch-to-zoom, drag-to-position, magnetic center snap, and 12-color palette or custom HEX
- **3 Media Showcases** — highlights your 3 newest or pinned profile items with a full 3-column grid for browsing

</details>

<details>
<summary><strong>Settings & Customization</strong></summary>
<br/>

- **Appearance** — Dark / Light theme toggle
- **Gallery's Picks** — enable "Select best photo" to prioritize highest-resolution shots in albums
- **On This Day** — surface Memories from past years on your timeline
- **HEIF Conversion** — auto-convert HEIF to JPEG before sharing
- **Albums on main tab** — configure how many albums show on the Browse tab (default: 3)
- **Multi-language** — English · Bahasa Indonesia · Bahasa Melayu · Español · Português · Français · Deutsch

</details>

---

## Setup

**Requirements:** Android device with photos/videos permission, a Telegram account.

1. **Download** the latest APK from [Releases](https://github.com/azmarefanda/TeleDrive-Gallery/releases/latest) and install it
2. **Grant permission** for photos and videos when prompted
3. **Sign in to Telegram** — open TeleDrive Gallery and log in with your account (enter your API ID and hash if prompted — get them free at [my.telegram.org](https://my.telegram.org))
4. **Wait for sync** — your local media and TeleDrive Cloud channels will sync automatically
5. **Start using it** — browse Gallery mode for your timeline, or switch to Drive mode for file management

> **Switch to Drive** — tap the Drive button on the main navigation to manage all file formats, private folders, shared folders, and Trash.

---

## Screenshots

<div align="center">
<img src="assets/readme/features.png" alt="Features Overview" width="90%">
</div>

---

## Build from Source

```bash
git clone https://github.com/azmarefanda/TeleDrive-Gallery.git
cd TeleDrive-Gallery
./gradlew :android:assembleRelease
```

The APK will be output to `android/build/outputs/apk/release/`.

---

## License

```
Copyright 2024 Azma Refanda

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```

The original TeleDrive project by [Mahmud0808](https://github.com/Mahmud0808/TeleDrive) is also licensed under Apache 2.0.

---

<div align="center">

Made with ♥ by [azmarefanda](https://github.com/azmarefanda) · [@azdeebo](https://instagram.com/azdeebo)

</div>
