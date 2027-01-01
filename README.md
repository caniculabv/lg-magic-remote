<div align="center">

# LG Magic

**Zero-bloat (`817.8 KB`) native Android remote & 12-hour Electronic Program Guide (EPG) for LG webOS TVs.**  
Built 100% with pure Android platform APIs & Java — no Gradle, Kotlin, AndroidX, or external dependencies.

[![Version](https://img.shields.io/badge/release-v2.5-0A84FF?style=flat-square)](https://github.com/caniculabv/lg-magic-remote/releases/tag/v2.5)
[![APK Size](https://img.shields.io/badge/APK-817.8%20KB-16A34A?style=flat-square)](#build--install)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9335)-3DDC84?style=flat-square)](#build--install)
[![Stack](https://img.shields.io/badge/Dependencies-Zero%20(Pure%20Java)-64748B?style=flat-square)](#project-structure)

[Screenshots](#screenshots) • [Features](#features) • [What's New in v2.5](#whats-fixed--newly-implemented-v25) • [Project Structure](#project-structure) • [Build & Install](#build--install) • [Setup](#first-time-tv-setup)

</div>

---

## Agent Handoff & Current State

- **Official Project Directory**: `/Users/catalin/Downloads/LG Magic`
- **Git Remote & HEAD**: `origin` → `https://github.com/caniculabv/lg-magic-remote.git`, branch `main` (`v2.5`)
- **Build & Deploy Commands**:
  ```bash
  ./build.sh
  adb -s R5CY90ZG1RJ install -r lg-remote.apk
  ```
  *(Latest verified build: `lg-remote.apk` = `837431 bytes / 817.8 KB`, installed on `SM_S937B` / `R5CY90ZG1RJ`.)*

---

## Screenshots

### Remote Deck, Keypad, Magic Wheel, Touchpad & Extra Controls

<table>
  <tr>
    <td align="center" width="25%">
      <img src="screenshots/remote-dark.png" width="210" alt="LG Magic Remote Deck in Dark Mode" /><br />
      <strong>Remote Deck (Dark)</strong><br />
      <sub>Live OLED banner, brushed <code>VOL</code>/<code>CH</code> rockers, <code>D-PAD | TOUCHPAD | EXTRA</code> &amp; crimson wheel</sub>
    </td>
    <td align="center" width="25%">
      <img src="screenshots/touchpad-dark.png" width="210" alt="LG Magic Pointer Touchpad Mode" /><br />
      <strong>Magic Touchpad</strong><br />
      <sub>Pointer cursor pad with drag-to-move, tap-to-click &amp; haptic 2-finger scroll</sub>
    </td>
    <td align="center" width="25%">
      <img src="screenshots/extra-dark.png" width="210" alt="LG Magic Extra Controls Grid" /><br />
      <strong>Extra Controls</strong><br />
      <sub><code>RED/GREEN/YELLOW/BLUE</code>, <code>ALL APPS</code>, <code>AUDIO</code>, <code>PICTURE</code>, <code>INPUTS</code> &amp; <code>OPEN URL</code></sub>
    </td>
    <td align="center" width="25%">
      <img src="screenshots/remote-light.png" width="210" alt="LG Magic Remote Deck in Light Mode" /><br />
      <strong>Remote Deck (Light)</strong><br />
      <sub>Frosted Light palette with full Day/Night parity &amp; crisp metallic wheel</sub>
    </td>
  </tr>
</table>

### 12-Hour Offline-Capable EPG & HD Channel Logos

<table>
  <tr>
    <td align="center" width="50%">
      <img src="screenshots/epg-dark.png" width="260" alt="12-Hour EPG Guide with expanded schedule drawer in Dark Mode" /><br />
      <strong>12h Schedule Drawer &amp; Wake-Into-Channel (Dark)</strong><br />
      <sub>Works even when TV is off — live <code>NOW</code> progress bar, upcoming shows &amp; <code>WAKE &amp; WATCH</code></sub>
    </td>
    <td align="center" width="50%">
      <img src="screenshots/epg-light.png" width="260" alt="Broadcast EPG channel list in Light Mode" /><br />
      <strong>Broadcast Guide &amp; HD Logos (Light)</strong><br />
      <sub>Full channel list with marginless HD logos, <code>HD</code> filter, search &amp; quick tune</sub>
    </td>
  </tr>
</table>

---

## Features

- **Instant Wi-Fi Control & Automatic DHCP Recovery**: Pure-Java RFC 6455 WebSocket client (`ws://:3000` with automatic `wss://:3001` TLS fallback), Magic Pointer socket support, and Wi-Fi-bound UDP multicast SSDP auto-discovery (`239.255.255.250:1900`, `ST: urn:lge-com:service:webos-second-screen:1`) that recovers seamlessly if the router reassigns your TV's DHCP IP.
- **Recessed `68dp` OLED Now-Playing Banner & Inline HUD**: Displays live TV channel, non-truncating current EPG programme title + `HH:mm–HH:mm` hours + `2.5dp` hairline progress bar, **LAN Jellyfin Now Playing** (`/Sessions` with `Authorization: MediaBrowser`, poster art, remaining time & Settings dialog), HDMI/app context, Screen Off/Standby status, and dominant-color ambient radial glow. Includes **Swipe-to-Live-TV** parallax underlay with API 29+ right-edge Back-gesture exclusion and a zero-jump inline temporary HUD overlay for volume, mute, digits, screen state, and shared links.
- **Zero-Jump Center Deck & Persistent `D-PAD | TOUCHPAD` Toggle**:
  - Brushed-metal `VOL` (`+ / −`) and `CH` (`▲ / ▼`) rockers lock the fixed-height center deck containing a shared `34dp` **`D-PAD | TOUCHPAD`** segmented toggle permanently anchored at the bottom across both **Default Utility** (`INFO | SUB | SCREEN OFF`, `123 | LIST | MUTE`, `◀◀ | ▶‖ | ▶▶`) and **Media Transport** (`PLAY | PAUSE`, `REW | STOP | FF`, `MUTE | 123`) modes.
  - Expanding `123` cross-fades cleanly over the full 4-row center deck using matching `12dp` 3D bevel keycaps (`UiMaterials`), with a `HOLD ✕` micro-caption on `0` and Back-button collapse support.
  - Switchable between the 4-way metallic D-Pad (`OK` + slim crimson ribbed scroll wheel + corner **`HOME`**, **`MENU`**, **`BACK`**, **`EXIT`** tiles) and a hairline-bordered Magic Pointer Touchpad (with Android API 29+ edge Back-gesture exclusion).
- **Share-to-TV (`ACTION_SEND`)**: Share any `http://` / `https://` link directly from other Android apps. YouTube URLs (`watch`, `youtu.be`, `shorts`, `live`, preserving `t`/`start` timestamps) deep-link directly into the TV's YouTube app; all other links open via `ssap://system.launcher/open`. If the TV is off/in standby, LG Magic automatically queues the link (`20s` expiry), wakes the TV via Wake-on-LAN, and dispatches it on connection.
- **Hardware Volume Key Mapping**: Intercepts physical phone Volume Up, Volume Down, and Volume Mute keys in the foreground via `dispatchKeyEvent` (across Remote, Touchpad, Keyboard, and EPG) to control TV audio directly with repeat throttling, HDMI-ARC awareness, and haptic feedback.
- **150 Bundled App Icons, Dynamic 4-Slot Dock & Unified Modes Sheet**: Includes 150 real high-resolution `256×256` WebP app icons (`AppIconResolver` 3-tier engine: 150 bundled icons → live TV `largeIcon` composited on `iconColor` with disk cache → procedural monogram fallback), a persistent customizable 4-slot Bottom Dock with auto-detection from your TV's `listLaunchPoints`, long-press slot replacement & Open URL, Settings Dock Manager, searchable `ALL APPS` picker, and the **Inputs & Modes** sheet (`ssap://tv/switchInput`, Picture Modes, and Audio Output).
- **Home Screen App Icon Shortcuts**: Native `ShortcutManager` dynamic launcher shortcuts (long-press the **LG Magic** app icon to wake the TV if asleep and launch Jellyfin, HBO Max, YouTube, Netflix, Kodi, or Browser directly via `ssap://system.launcher/launch`).
- **Auto-Populating Phone Keyboard (IME)**: Subscribed to `ssap://com.webos.service.ime/registerRemoteKeyboard`—automatically opens the input bar and calls `InputMethodManager.showSoftInput()` whenever a TV text box focuses, forwarding keystrokes via `insertText`, `deleteCharacters`, and `sendEnterKey`, and closing cleanly on blur.
- **Universal Multi-Country 12-Hour EPG Guide (Works Even With TV Off)**:
  - Configurable **EPG Guide Region** selector (accessible from Settings or by tapping the region badge in the EPG header) supporting **41 countries** (auto-detected from device locale, with RO+HU preserved for existing setups), optional **Secondary Country** feed, and optional **Custom XMLTV URL** (auto-detecting GZIP `.xml.gz` vs plain `.xml` via magic bytes).
  - Eagerly warms cached XMLTV schedules off disk (`2h` TTL, `24h` RAM horizon, UTC-to-local timezone accuracy) before refreshing stale feeds, pushing instant updates to both the EPG screen and Live TV OLED banner via registered listeners.
  - Displays `NOW` elapsed progress bars, next-up preview, remaining 12-hour show counts, search by name/number, `HD` filter, `NOW` jump, and expandable 12-hour schedule drawer.
  - Instant channel tuning (`ssap://tv/openChannel`), **Wake-Into-Channel** via Wake-on-LAN (`WAKE & WATCH`), and two-phase **Auto-Wake & Watch** scheduling with optional end-of-programme **Screen Off** or **Power Off** (`setAlarmClock` + `shortService` + 15s `Keep Watching` grace alert; `END` phase never sends Wake-on-LAN).
- **Universal HD Broadcast Logos & Aliases**: Multi-source pipeline (`ChannelLogoLoader` + XMLTV `<icon src>` registration + country-ranked `iptv-org/database`) up to `512px` with margin trimming, Dark-Mode ink adaptation, `32 MB` `LruCache`, `20 MB` disk cache, 4-thread parallel downloader, and international cable alias normalization (`ChannelAliases`, keeping `+1` timeshift channels distinct).
- **Persistent Lockscreen & Background Keepalive**: Keeps TV SSAP & pointer WebSockets open when switching apps or locking the phone via `TvKeepAliveService` (`remoteMessaging` foreground service + `WifiLock`) and 20s WebSocket `PING` keepalives, recovering cleanly on unlock.
- **Full Press, Wheel Haptics & Optional SoundPool Click**: Tactile key-travel physics (`UiMaterials`), semantic Android haptics (`CONFIRM`, `REJECT`, `TOGGLE_ON/OFF`, `PRIMITIVE_LOW_TICK`), and an optional synthesized 8ms mechanical micro-click.
- **Wake-on-LAN & Wake-Into-App/Channel/Link**: Color-coded Power button (**Blue** TV off, **Green** waking/connecting, **Red** connected). Tapping any app, home-screen shortcut, HDMI input, EPG channel, or sharing a URL while off wakes the TV and executes automatically.
- **Adaptive Day/Night Theme & Monochrome Icon**: Full Light/Dark Mode parity (`minSdk 26`, `targetSdk 35` edge-to-edge) with dark (`#0D1015`), light (`#F1F5F9`), and Android `<monochrome>` adaptive launcher icons.

---

## What's Fixed & Newly Implemented (v2.5)

- **Live Programme Auto-Off Timer (`EpgScheduleManager`, `EpgScheduleService`, `EpgViewController`)**: Arm a **Power Off** or **Screen Off** timer directly on any **currently airing** programme from the EPG 12h drawer. Runs channel-agnostically at the programme's original `endMs` with a 15s `Keep Watching` grace alert, skips Phase 1 (`START`), never sends Wake-on-LAN in Phase 2 (`END`), and shows armed indicators on the collapsed channel row, filter count pill, and **Scheduled Watches** dialog.
- **Two-Phase EPG Auto-Wake & Watch (`EpgScheduleManager`, `EpgScheduleService`, `EpgWakeReceiver`)**: Schedule upcoming programmes to wake the TV via WoL, tune automatically, and optionally power off or blank the screen when the programme ends using Doze-safe `AlarmManager.setAlarmClock` + `shortService`.
- **150 Bundled App Icons & `D-PAD | TOUCHPAD | EXTRA` Deck (`AppIconResolver`, `MainActivity`)**: Added 150 bundled `256×256` WebP app icons with 3-tier resolution (bundled → live TV `largeIcon` → monogram fallback), plus the `EXTRA` deck for color keys, `ALL APPS`, `TV SETUP`, `AUDIO`, `PICTURE`, `OPEN URL`, `KEYBOARD`, `LAST CH`, and `INPUTS`.
- **Unified `123` Keypad Geometry & Clear Exit Affordance (`MainActivity`, `UiMaterials`)**: Replaced pill ovals with crisp `12dp` 3D bevel keycaps matching the default deck in both Dark & Light Mode, added a subtle `HOLD ✕` micro-caption beneath `0`, and wired `onBackPressed()` to collapse `123` mode before exiting.
- **Live TV OLED Banner EPG Fix (`MainActivity`, `XmltvGuideLoader`, `ChannelAliases`, `WebOsClient`)**: Converted `XmltvGuideLoader` to support persistent multi-listener updates and disk-first cache warming before stale network refreshes, added glued-suffix normalization (`HD`/`UHD`/`FHD`/`SD`) and spaceless timezone parsing, split Line 2 into a title + non-truncating right-aligned `HH:mm–HH:mm` layout with `2.5dp` hairline progress bar, retried empty-`appId` Live TV subscriptions, and fixed the Settings EPG cache path.
- **Share-to-TV (`ACTION_SEND`) (`AndroidManifest.xml`, `MainActivity`, `WebOsClient`)**: Accepts `text/plain` shares on cold and warm `singleTask` launches, extracts URLs, deep-links YouTube URLs (`watch`, `youtu.be`, `shorts`, `live` + `t`/`start`), routes other URLs to `ssap://system.launcher/open`, and auto-queues with Wake-on-LAN (`20s` expiry) if the TV is in standby.
- **Dynamic About Version (`MainActivity`)**: Reads `versionName` dynamically from `PackageManager` (`v2.5`).

<details>
<summary><strong>Previous Release Notes (v2.4)</strong></summary>

### Newly Implemented
- **Bottom Input • Picture • Sound Quick-Toggle Strip (`MainActivity`, `WebOsClient`)**: Replaced the bottom HDMI-only pills with a frosted 3-pill strip (**`Inputs`** | **`Picture`** | **`Sound`**) synced live with TV state. Tap any pill for a frosted picker (`Live TV` + all HDMI inputs via `ssap://tv/switchInput`, Picture Modes via `ssap://settings/setSystemSettings`, and Audio Outputs via `ssap://audio/changeSoundOutput` with multi-version fallbacks), or long-press for instant 1-step toggles (**Live TV ↔ HDMI**, **Filmmaker Mode ↔ Game Optimizer**, **TV Speaker ↔ HDMI ARC**).
- **Home Screen App Icon Shortcuts (`MainActivity`, `WebOsClient`)**: Added native `ShortcutManager` dynamic launcher shortcuts with crisp vector/cached icons; supports both cold and `singleTask` `onNewIntent` launches and auto-triggers Wake-on-LAN (`tryWakeForPendingTarget`) when waking a sleeping TV.
- **Auto-Populating Phone Keyboard (`MainActivity`, `WebOsClient`)**: Wired `registerRemoteKeyboard` focus notifications (`onTvKeyboardFocusChanged`) to automatically open the keyboard bar, highlight the header icon, and call `InputMethodManager.showSoftInput()` whenever a TV text box gains focus, auto-dismissing on blur unless opened manually.
- **Resilient SSDP Auto-Discovery & DHCP Lease Recovery (`SsdpDiscovery`, `WebOsClient`)**: Bound `MulticastSocket` to the active Wi-Fi IPv4 interface (`findWifiInterface`), added dual `M-SEARCH` bursts (`sendSearchBurst`) + richer descriptor merging, added unexpected mid-session drop recovery and fast unreachable-IP failover in `onClosed`, and silently hydrates UPnP `udn`/name after static-IP pairing (`hydrateTvIdentityAsync`).

<details>
<summary><strong>Previous Release Notes (v2.3)</strong></summary>

### Newly Implemented
- **Hardware Volume Key Mapping (`MainActivity`)**: Overrode `dispatchKeyEvent` (`ACTION_DOWN` / `ACTION_UP` paired bitmask) so physical phone Volume Up/Down/Mute keys control TV audio directly across all foreground views—even while `EditText` search/keyboard bars are focused—with `90 ms` hold-repeat throttling, tactile haptics, and zero Android volume HUD leaks.
- **Context-Aware `3×4` Keypad ↔ Media Deck (`MainActivity`, `WebOsClient`)**: Automatically swaps the numeric keypad for spacious vector media controls (`PLAY`, `PAUSE`, `REW`, `STOP`, `FF`, synced `MUTE`, and `123` override) whenever a streaming app or external HDMI input is active (`WebOsClient.isMediaContext()`), plus long-press `LIST` to switch manually.
- **Touchpad Edge Gesture Protection (`MainActivity`)**: Registered `setSystemGestureExclusionRects` on both left and right `44dp` edges of `Touchpad` (API 29–35) so edge pointer drags never accidentally trigger Android's predictive Back gesture.

### Visual & Ergonomic Refinements
- **Dark Mode Corner & Touchpad Contrast (`MainActivity`)**: Lifted Dark Mode `TEXT_DIM`, `HINT_COLOR`, D-Pad corner tile foregrounds (`HOME`, `MENU`, `BACK`, `EXIT`), sculpted tile borders, and gave the Touchpad a dedicated `1dp` hairline rim & lifted gradient surface so bounds are crisp in dark rooms.
- **Toned-Down EPG Tune Pills (`EpgViewController`)**: Replaced bright solid-blue row play circles with calm translucent tinted outlined pills (`cyan` / `green`) and wired the `CH <n>` badge to tune directly while row taps expand the 12-hour schedule drawer.
- **Consistent Layout & Fixed Header Slots**: Permanently anchored `D-PAD | TOUCHPAD` below the wheel/touchpad container and kept `[EPG]`, `[Keyboard]`, `[Reconnect]` in fixed top-right header positions across Remote and EPG views.

</details>

<details>
<summary><strong>Previous Release Notes (v2.2)</strong></summary>

### Layout & Visual Polish
- **Active Channel Card (`MainActivity`)**: Removed the unused media transport bar, refined banner height to `64dp` while keeping content size intact, centered the channel number cleanly beneath `LIVE`/`LAST`/`SWITCH`, and eliminated white box margins around logos.
- **Reorganized Control Deck (`MainActivity`)**: Narrowed `VOL` and `CH` brushed rockers, moved `HOME` (top-left), `MENU` (top-right), `BACK` (lower-left), and `EXIT` (lower-right) into the four corners of the D-Pad housing, added a `3×4` stadium-pill numeric pad (`1–9` and `LIST` | `0` | `MUTE`), tuned the crimson scroll wheel proportions (`0.155f × 0.36f`), and placed the `D-PAD | TOUCHPAD` toggle pill below the wheel card.
- **Unified Quick Apps & Source Pills (`MainActivity`)**: Replaced colorful/low-res app gradients and icons with native-DPI vector brand marks (`Jellyfin`, `HBO Max`, `YouTube`, `Web Browser`) and paired HDMI/USB source buttons with matching vector connector icons on frosted Light/Dark surfaces.

### Logos, Haptics, Audio & Connection Fixes
- **High-Res Full-Bleed Logos (`ChannelLogoLoader`, `EpgViewController`, `MainActivity`)**: Trimmed transparent/white borders before caching up to `512px` (`800px` Wikimedia SVG thumbs, higher-resolution candidate selection, `32 MB` byte-budgeted `LruCache`), added edge-color pill matching, and lifted dark monochrome/navy wordmark inks for Dark Mode without white backing boxes.
- **Press & Wheel Scroll Haptics (`MainActivity`, `EpgViewController`)**: Added immediate `ACTION_DOWN` haptic feedback across all buttons and dialog controls plus `CLOCK_TICK` detents on red scroll-wheel dragging and two-finger touchpad scrolling.
- **Persistent Connection Out of Focus & Screen-Off (`TvKeepAliveService`, `WsClient`, `WebOsClient`, `MainActivity`)**: Removed disconnect on `onStop()`, added `TvKeepAliveService` (`FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING` + `WifiLock`), added 20s WebSocket `PING` keepalives and `setKeepAlive(true)`, and added automatic reconnect in `onStart()` unless explicitly powered off.
- **External ARC Volume Accuracy (`WebOsClient`)**: Subscribed to both `audio/getVolume` and `audio/getStatus`, added `450ms` post-command sync polling, and suppressed misleading stale shadow numbers (`VOL <n>` → `MUTE`/`MUTED`) when `supportvolume` is `false` under HDMI-ARC (`mastervolume_ext_speaker_arc`).
- **Concurrency & Stability Fixes**: Secured shared `WebOsClient` maps with `ConcurrentHashMap`, validated malformed URIs/hosts and shutdown executors in `WsClient`, self-healed corrupt `.xml.gz` caches in `XmltvGuideLoader`, resolved dotted offline XMLTV channel IDs cleanly on tune, skipped redundant EPG program fetches, fixed multi-touch pointer-up coordinate tracking, and preserved EPG/Touchpad/Keyboard/connection state across Day/Night theme recreations.

</details>

<details>
<summary><strong>Previous Release Notes (v2.1)</strong></summary>

### Fixed
- **TV Keyboard Input (IME)**: Subscribed to `com.webos.service.ime/registerRemoteKeyboard`, changed `insertText` `"replace"` from integer `0` to boolean `false`/`true`, replaced composing-mode substring slicing with prefix diffing so Samsung/Gboard keyboards and pastes never duplicate characters, synced `DEL` / empty-field `KEYCODE_DEL`, guarded Enter double-fires, and surfaced inactive-IME hints (falling back to pointer `ENTER` on `SEND`).
- **Missing Channel Logos**: Fixed single-pass suffix stripping (`Euronews RO HD`), `&` normalization mismatches (`Fishing and Hunting` → `thefishinghuntingchannel`), Wikimedia SVG thumbnail URL step (`320px-` → `330px-`), `GIF` logo decoding support (`VP TV`), `iptv-org` regional collision priority, and coalesced in-flight listener callbacks for HD/SD channel pairs.
- **Remote UI & Connection Stability**: Guarded WebSocket callbacks against stale socket close races, cleared `MUTE` display on disconnect, updated `setManualTv` to reset mismatched pairing credentials cleanly on IP changes, and added pointer-count reset on two-finger touchpad gestures.
- **ROM vs Minority Guide Priority**: Prioritized Romanian (`.ro`) XMLTV feeds ahead of Hungarian (`.hu`) feeds so dual-listed channels (`Eurosport HD`, `Euronews RO HD`) always display local schedules.
- **APK Tracking Cleanup**: Untracked `lg-remote.apk.idsig` and ignored `*.idsig` in `.gitignore`.

### Newly Implemented
- **Adaptive Day/Night & Monochrome Launcher Icon (`res/drawable/`, `res/drawable-night/`, `res/mipmap-anydpi-v26/`)**: Switches between dark `#0E1014` and light `#F1F5F9` Magic Remote icons with `<monochrome>` Material You support.
- **Channel Banner Switch Back to Live TV (`WebOsClient`, `MainActivity`)**: Tapping the channel card while an app or external input is active switches the TV straight back to Live TV.
- **Full-Body EPG Guide View (`EpgViewController`)**: Search by name/number, `ALL CHANNELS` / `HD` chips, `NOW` jump, `SYNC` with timestamp, 60-second refresh ticker, expandable 12-hour schedule drawer, and soft-keyboard auto-dismiss.
- **12-Hour Offline-Capable XMLTV Engine (`XmltvGuideLoader`)**: Streaming `XmlPullParser` parser with 2-hour freshness refresh, offline fallback lineup prior to TV pairing, and scroll prefetching.
- **Channel List & Tuning APIs (`WebOsClient`)**: Added `getChannelList`, `getChannelProgramInfo`, `openChannel`, persisted `savedChannelsJson`, numeric sorting, and Wake-Into-Channel queuing.
- **Alias Normalization & 4-Thread Logo Loader (`ChannelAliases`, `ChannelLogoLoader`)**: Multi-pass suffix stripping, curated cable aliases, `LruCache`, and 4-worker parallel bitmap loading.

</details>

---

## Project Structure

- [`AndroidManifest.xml`](AndroidManifest.xml) — App metadata (`v2.5`), foreground-service permissions, `ACTION_SEND` share filter, and `singleTask` launcher activity (`dev.neon.lgremote`)
- [`src/dev/neon/lgremote/MainActivity.java`](src/dev/neon/lgremote/MainActivity.java) — Adaptive Dark/Light UI, recessed `68dp` OLED Now-Playing banner, Swipe-to-Live-TV, inline HUD, shared `D-PAD | TOUCHPAD` center deck (`12dp` bevel `123` + utility + media transport), Share-to-TV intake, `ShortcutManager`, auto-IME bar, `MagicWheelView`, edge-protected Touchpad, and hardware volume routing
- [`src/dev/neon/lgremote/UiMaterials.java`](src/dev/neon/lgremote/UiMaterials.java) — Shared 3D bevel keycaps, recessed OLED display surface, brushed-metal rockers, dominant-color extractor, swipe underlay, vector icons, key-travel physics, semantic haptics, and synthesized `SoundPool` micro-click
- [`src/dev/neon/lgremote/JellyfinNowPlayingClient.java`](src/dev/neon/lgremote/JellyfinNowPlayingClient.java) — LAN Jellyfin `/Sessions` poller (`Authorization: MediaBrowser` header), poster loader, remaining-time tracking, and Settings configuration
- [`src/dev/neon/lgremote/WebOsClient.java`](src/dev/neon/lgremote/WebOsClient.java) — SSAP protocol, YouTube/URL Share-to-TV router, Picture/Sound mode RPCs, EPG/channel RPCs, HDMI-ARC audio sync, Wake-on-LAN, wake-into-app/channel/link queue, and DHCP IP recovery
- [`src/dev/neon/lgremote/SsdpDiscovery.java`](src/dev/neon/lgremote/SsdpDiscovery.java) — Wi-Fi-bound UDP multicast SSDP LAN discovery and Wake-on-LAN sender
- [`src/dev/neon/lgremote/TvKeepAliveService.java`](src/dev/neon/lgremote/TvKeepAliveService.java) — `remoteMessaging` foreground service & `WifiLock` keeping TV sockets alive across screen locks
- [`src/dev/neon/lgremote/EpgViewController.java`](src/dev/neon/lgremote/EpgViewController.java) — Searchable channel guide, HD/`HIDE SD` filters, live 60s ticker, 12-hour schedule drawer, and Auto-Wake & Auto Power/Screen Off scheduling dialogs
- [`src/dev/neon/lgremote/EpgScheduleManager.java`](src/dev/neon/lgremote/EpgScheduleManager.java) — Two-phase persistent schedule store (`epg_scheduled_watches_v1`) and Doze-safe `AlarmManager.setAlarmClock` dual-alarm scheduler (`START` + optional `END`)
- [`src/dev/neon/lgremote/EpgWakeReceiver.java`](src/dev/neon/lgremote/EpgWakeReceiver.java) — Internal alarm receiver launching `EpgScheduleService`, plus exported boot/update receiver that only re-arms alarms
- [`src/dev/neon/lgremote/EpgScheduleService.java`](src/dev/neon/lgremote/EpgScheduleService.java) — `shortService` headless worker for Wake-on-LAN + channel tune (`START`) and 15s `Keep Watching` grace alert + no-WoL `turnOff`/`turnOffScreen` (`END`)
- [`src/dev/neon/lgremote/XmltvGuideLoader.java`](src/dev/neon/lgremote/XmltvGuideLoader.java) — Streaming `.xml.gz` XMLTV parser, disk-first warming, multi-listener live refresh, 12-hour windowing, icon extraction, and offline guide cache
- [`src/dev/neon/lgremote/ChannelLogoLoader.java`](src/dev/neon/lgremote/ChannelLogoLoader.java) — Real channel logo lookup, `32 MB` `LruCache`, 4-thread downloader, and trimmed PNG disk cache
- [`src/dev/neon/lgremote/ChannelAliases.java`](src/dev/neon/lgremote/ChannelAliases.java) — Shared suffix stripping (spaced & glued) and cable channel alias normalization
- [`src/dev/neon/lgremote/WsClient.java`](src/dev/neon/lgremote/WsClient.java) — Minimal RFC 6455 `ws://` / `wss://` WebSocket client with async writer thread & 20s PING keepalive
- [`res/`](res/) — Adaptive Day/Night & monochrome launcher icon, styles, and optimized alpha WebP dock/icon drawables (`drawable-nodpi/`)
- [`screenshots/`](screenshots/) — Application screenshots featured in this README
- [`build.sh`](build.sh) & [`proguard-rules.pro`](proguard-rules.pro) — Direct `aapt2` + `javac` + `r8` + `zipalign` + `apksigner` build pipeline

---

## Build & Install

Requires OpenJDK (`JAVA_HOME`) and Android SDK (`platforms;android-35` and `build-tools;35.0.0`).

```bash
./build.sh
adb install -r lg-remote.apk
```

## First-Time TV Setup

1. Ensure your phone and LG webOS TV are on the same Wi-Fi/LAN network.
2. On the TV, enable **Mobile TV On → Turn On via Wi-Fi** (under **Settings → General → Devices → External Devices → TV On With Mobile**, or **Network** on older webOS) for Wake-on-LAN, and **LG Connect Apps** if present.
3. Open **LG Magic** and accept the one-time pairing prompt on your TV screen. Your `client-key`, MAC address, apps, inputs, channel lineup, and last channel are saved automatically. (The 12-hour EPG works immediately even while the TV is off.)
