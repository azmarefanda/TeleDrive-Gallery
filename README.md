# Contributors & Credits

| Contributor | Role |
| :---: | :--- |
| <img src="https://github.com/azmarefanda.png" width="64" alt="azmarefanda"/><br>**[azmarefanda](https://github.com/azmarefanda)** | TeleDrive Gallery lead, UI/UX redesign, Drive & collaboration features, profiles, and workflow adjustments |
| <img src="https://github.com/Mahmud0808.png" width="64" alt="Mahmud0808"/><br>**[Mahmud0808](https://github.com/Mahmud0808)** | Original [TeleDrive](https://github.com/Mahmud0808/TeleDrive) repository (Apache 2.0) |

---

<p align="center"> <img src="assets/readme/banner.png" alt="TeleDrive Gallery Banner" width="100%" /> </p>

# TeleDrive Gallery

**TeleDrive Gallery** is an all-in-one, OLED dark monochrome **gallery, cloud media suite, and collaborative file manager** for Android powered by **Telegram** (TDLib). It seamlessly combines your local device photos and videos with your **TeleDrive Cloud**, **Shared Folders**, **Discord-style User Profiles**, and a **System Media Picker**.

Files that exist both locally and in the cloud are unified cleanly with a cloud status badge, while granular controls let you decide whether to keep, stream, share, or delete items on your device, in the cloud, or both.

> **Version:** `v1.8.4` · **License:** Apache 2.0 · Based on **TeleDrive** by [Mahmud0808](https://github.com/Mahmud0808).

---

## How it works

<p align="center"> <img src="assets/readme/how-it-works.png" alt="How TeleDrive Gallery Works" width="100%" /> </p>

1. **Unified Local & Cloud Library:** Browse device photos/videos alongside your Telegram-backed cloud media in one smooth, top-anchored interface.
2. **Drive & Shared Channels:** Switch between **Gallery mode** and **Drive mode** to organize folders, pin important directories, stream audio/video, and collaborate inside `TeleDrive Shared` channels.
3. **Smart System Picker & Temp Cache:** Select cloud media directly from external apps. Selected cloud files are copied to `cacheDir/shared_temp` (with `.nomedia`) via `FileProvider` so they never clutter your built-in gallery or trigger duplicate re-backups.

---

## Screens

<p align="center"> <img src="assets/readme/screens.png" alt="TeleDrive Gallery Screens" width="100%" /> </p>

---

## Features

<p align="center"> <img src="assets/readme/features.png" alt="TeleDrive Gallery Features" width="100%" /> </p>

### Gallery Mode (HyperOS / MIUI-Inspired)

* **Minimalist Dark Monochrome UI:** Pure black `#000000` background, `#1C1C1E` elevated cards/dialogs, `28.dp` rounded corners, and crisp high-contrast white text inputs.
* **Custom Album Management (Full CRUD):** Create, rename, hide, and completely delete albums. Customize up to **4 pinned slots**, featured albums, manual album covers, and reversible sorting (Date added, Capture date, Filename, File size).
* **Overhauled Media Viewer:** 1:1 horizontal pager swipe with smooth snap/flick physics, HyperOS bottom action sheet (`⋮`), redesigned Details dialog, quick Adjust filters (Original, B&W, Enhanced, Crop), Protective Watermark, and Creativity tools (Collage, Clip, Video editor).
* **Recently Deleted:** 30-day retention tracking with streaming playback previews, persistent deletion tracking, and confirmation dialogs.

### Drive Mode & Collaboration

* **1:1 Uniform Grid & Filter Bar:** Folders, photos, videos, audio, and documents share a clean 1:1 rounded preview card with extension badges (`MP3`, `MOV`, `JPG`, etc.) and instant file-type filters (`All`, `Photos`, `Videos`, `Audio`, `Docs`).
* **Custom Folder Covers & Pinning:** Personalize any folder with an interactive pinch-to-zoom, drag-to-crop 1:1 cover synced across all shared folder members.
* **Centered Audio Player & Broader Streaming:** Dedicated audio player with artwork, seekbar, `±10s` skip, Loop, Auto-play Next, Playback Speed (`0.5x–2.0x`), and Mute. Streams `.mp3`, `.m4a`, `.mov`, `.mkv`, `.webm`, `.avi`, `.wav`, `.ogg`, `.flac`, `.aac`, `.opus`, and more directly from Telegram.
* **Shared Folder Chat & Add People:** Built-in folder/file chat with pinned messages and quick `@username` member invites.

### Discord-Style User Profiles

* **Profile Tab & Cloud Sync:** Dedicated **Profile** tab at the right end of the Drive bottom bar synced via `#profile:<userId>` tags inside the active `TeleDrive Shared` channel.
* **Custom Identity:** Supports **Nickname** (max 32 chars), **Bio** (max 190 chars, `"No bio yet"` fallback), and **Media Captions** (max 100 chars). Telegram `@username` stays visible inside the profile card for easy reference.
* **Interactive 1:1 Avatar Cropper:** WhatsApp/Discord-style circular cropper with a **3×3 grid**, pinch-to-zoom, drag-to-position, and magnetic center snap. Choose from a 12-color palette or custom **HEX color** (`#RRGGBB`) with auto-contrasting initial letters.
* **3 Main Media Showcase:** Highlights your 3 newest or up to 3 pinned profile media items, with a full-screen 3-column grid for browsing, streaming, pinning, and caption editing.

### Granular 3-Way Deletion & System Picker

* **Unified Delete Dialogs:** In both Gallery mode (single & multi-select) and the Media Viewer bottom bar, choose only the relevant options:
  * **Delete from device only** — removes the local file while keeping the cloud copy safe.
  * **Delete from cloud only** — moves the cloud copy to *Recently deleted*, keeps the local copy, and records it in `skip_backup_local_keys` to prevent accidental auto-re-upload.
  * **Delete from both (device & cloud)** — removes both copies with confirmation and haptic feedback.
* **Enhanced System Picker:** Registered for `ACTION_GET_CONTENT` and `ACTION_PICK` with single/multi-select (long-press + drag/tap), a **`Preparing media...`** progress bar with confirmation-protected Cancel, automatic 24-hour `shared_temp` cleanup, and a manual cache clear button.

---

## Setup

1. **Install the APK** and grant access to photos and videos.
2. **Sign in to Telegram:** Open TeleDrive Gallery and sign in with your Telegram account (and API ID/hash if prompted).
3. **Wait for Sync:** Allow your local media and TeleDrive Cloud channels to finish syncing.
4. **Customize Your Profile:** Open the **Drive → Profile** tab to set your nickname, bio, avatar (with 3×3 cropper), and featured media.
5. **Use as a Picker (Optional):** When attaching photos or videos from other apps, choose **TeleDrive Gallery** to pick single or multiple items directly from your library.

---

## License

This project is licensed under the **Apache License 2.0**. See the [LICENSE](LICENSE) file for details.
