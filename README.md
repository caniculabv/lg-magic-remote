<div align="center">

# LG Magic

**Zero-bloat (`~93 KB`) native Android remote & 12-hour Electronic Program Guide (EPG) for LG webOS TVs.**  
Built 100% with pure Android platform APIs & Java — no Gradle, Kotlin, AndroidX, or external dependencies.

[![Version](https://img.shields.io/badge/release-v2.4-0A84FF?style=flat-square)](https://github.com/caniculabv/lg-magic-remote/releases/tag/v2.4)
[![APK Size](https://img.shields.io/badge/APK-~93%20KB-16A34A?style=flat-square)](#build--install)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9335)-3DDC84?style=flat-square)](#build--install)
[![Stack](https://img.shields.io/badge/Dependencies-Zero%20(Pure%20Java)-64748B?style=flat-square)](#project-structure)

[Screenshots](#screenshots) • [Features](#features) • [What's New in v2.4](#whats-fixed--newly-implemented-v24) • [Project Structure](#project-structure) • [Build & Install](#build--install) • [Setup](#first-time-tv-setup)

</div>

---

## Agent Handoff & Current State

- **Official Project Directory**: `/Users/catalin/Downloads/LG Magic`
- **Git Remote & HEAD**: `origin` → `https://github.com/caniculabv/lg-magic-remote.git`, branch `main` at `92b4d0a` (`tag: v2.4`)
- **Build & Deploy Commands**:
  ```bash
  ./build.sh
  adb -s R5CY90ZG1RJ install -r lg-remote.apk
  ```
  *(Latest verified build: `lg-remote.apk` = `202049 bytes / 197.3 KB`, installed on `SM_S937B` / `R5CY90ZG1RJ`.)*

### Uncommitted Local Changes Ready for Next Iteration (`v2.5`)
- **`src/dev/neon/lgremote/MainActivity.java`**:
  - **Decluttered Layout**: Collapsed `3×4` keypad into a compact `123 | LIST | MUTE` bar (`buildCompactMidBar`, `setNumPadExpanded`), removed the outer D-Pad card border, and merged the bottom rows into a single frosted dock (`dp(8)` padding, `24dp` radius).
  - **Brushed Metal & Wheel Proportions**: Added procedural vertical brushed-metal grain on `VOL`/`CH` rockers (`brushedPodBg`), concentric lathe-brushed grooves on `MagicWheelView`, `r * 0.48f` dark navy inner well (`0xFF151F30`), `r * 0.088f × r * 0.355f` slim crimson roller with 13 ridges, and solid color-coded `powerBtn` (`stylePowerBtn`).
  - **Transparent `D-PAD | TOUCHPAD` Pill**: Transparent outlined track (`220dp`), center `|` divider, and `#1E2636` active pill with `CYAN` text.
  - **Bundled `.icns` App Icons**: `64dp` square tiles in the bottom dock mapped via `resolveBundledAppIconRes` to `res/drawable-nodpi/ic_app_{jellyfin,hbo,youtube,browser}.png` alongside the `Inputs & Modes` gear tile (`showUnifiedModesDialog`).
- **`src/dev/neon/lgremote/ChannelLogoLoader.java`**: Added `resolveFallbackAppIconUrl` PNG fallbacks in `loadAppIcon` for other TV apps.
- **`res/drawable-nodpi/`**: `256×256` PNGs converted from user-supplied `.icns` files (`ic_app_browser.png`, `ic_app_hbo.png`, `ic_app_jellyfin.png`, `ic_app_youtube.png`).

---

## Screenshots

### Remote Deck, Keypad, Magic Wheel & Touchpad

<table>
  <tr>
    <td align="center" width="33%">
      <img src="screenshots/remote-dark.png" width="240" alt="LG Magic Remote Deck in Dark Mode" /><br />
      <strong>Remote Deck (Dark)</strong><br />
      <sub>WoL ready, cached <code>LAST</code> show, brushed <code>VOL</code>/<code>CH</code> rockers, <code>3×4</code> pad &amp; slim crimson wheel</sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/remote-light.png" width="240" alt="LG Magic Remote Deck in Light Mode" /><br />
      <strong>Remote Deck (Light)</strong><br />
      <sub>Frosted Light palette, anchored <code>D-PAD | TOUCHPAD</code> pill, brushed metallic wheel &amp; vector app pills</sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/touchpad-dark.png" width="240" alt="LG Magic Pointer Touchpad Mode" /><br />
      <strong>Magic Touchpad</strong><br />
      <sub>Pointer cursor pad with drag-to-move, tap-to-click &amp; haptic 2-finger scroll</sub>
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
- **Compact `64dp` Live Channel & Show Banner**: Displays the active/last channel, show schedule, and status pill with centered channel number (`LIVE` / `LAST` / `SWITCH`), paired with marginless Dark-Mode-adapted HD channel logos. Tapping the banner while inside an app or HDMI input switches straight back to Live TV.
- **Ergonomic Control Deck**:
  - Slim brushed `VOL` (`+ / −`) and `CH` (`▲ / ▼`) rockers flanking a context-aware center deck: frosted stadium-pill `3×4` numeric keypad (`1–9` and **`LIST` | `0` | `MUTE`**) during Live TV, automatically swapping to a **Media Transport Deck** (`PLAY`, `PAUSE`, `REW`, `STOP`, `FF`, `MUTE`, `123`) when streaming apps or HDMI inputs are active (plus long-press `LIST` to switch manually).
  - Switchable between the 4-way metallic D-Pad (`OK` + slim crimson ribbed scroll wheel + corner **`HOME`**, **`MENU`**, **`BACK`**, **`EXIT`** tiles) and a hairline-bordered Magic Pointer Touchpad (with Android API 29+ edge Back-gesture exclusion) via the **`D-PAD | TOUCHPAD`** pill permanently anchored below.
- **Hardware Volume Key Mapping**: Intercepts physical phone Volume Up, Volume Down, and Volume Mute keys in the foreground via `dispatchKeyEvent` (across Remote, Touchpad, Keyboard, and EPG) to control TV audio directly with repeat throttling and haptic feedback.
- **Unified Vector Quick Apps & Input/Picture/Sound Quick Strip**: Native-DPI vector brand marks (`Jellyfin`, `HBO Max`, `YouTube`, `Web Browser`), plus a bottom 3-pill strip (**`Inputs`** | **`Picture`** | **`Sound`**) with 1-tap frosted picker sheets (`ssap://tv/switchInput`, Picture Modes like *Filmmaker Mode* / *Game Optimizer*, and Audio Output like *TV Speaker* / *HDMI ARC* / *Bluetooth*) and long-press instant toggles.
- **Home Screen App Icon Shortcuts**: Native `ShortcutManager` dynamic launcher shortcuts (long-press the **LG Magic** app icon to wake the TV if asleep and launch Jellyfin, HBO Max, YouTube, Netflix, Kodi, or Browser directly via `ssap://system.launcher/launch`).
- **Auto-Populating Phone Keyboard (IME)**: Subscribed to `ssap://com.webos.service.ime/registerRemoteKeyboard`—automatically opens the input bar and calls `InputMethodManager.showSoftInput()` whenever a TV text box focuses, forwarding keystrokes via `insertText`, `deleteCharacters`, and `sendEnterKey`, and closing cleanly on blur.
- **Full-Page 12-Hour EPG Guide (Works Even With TV Off)**:
  - Stream-parses cached XMLTV schedules (`epg_ripper_RO1.xml.gz` + `epg_ripper_HU1.xml.gz`, `2h` TTL, `24h` RAM horizon) alongside live TV SSAP channel/program queries.
  - Displays `NOW` elapsed progress bars, next-up preview, remaining 12-hour show counts, search by name/number, `HD` filter, `NOW` jump, and expandable 12-hour schedule drawer.
  - Instant channel tuning (`ssap://tv/openChannel`) and **Wake-Into-Channel** via Wake-on-LAN (`WAKE & WATCH`).
- **HD Broadcast Logos & Aliases**: Multi-source pipeline (`ChannelLogoLoader` + XMLTV icons + `iptv-org/database`) up to `512px` with margin trimming, Dark-Mode ink adaptation, `32 MB` `LruCache`, 4-thread parallel downloader, and cable alias normalization (`ChannelAliases`).
- **Persistent Lockscreen & Background Keepalive**: Keeps TV SSAP & pointer WebSockets open when switching apps or locking the phone via `TvKeepAliveService` (`remoteMessaging` foreground service + `WifiLock`) and 20s WebSocket `PING` keepalives, recovering cleanly on unlock.
- **Full Press & Wheel Haptics**: Immediate `ACTION_DOWN` press feedback across controls plus `CLOCK_TICK` detents on scroll-wheel and two-finger touchpad scrolling.
- **Wake-on-LAN & Wake-Into-App**: Color-coded Power button (**Blue** TV off, **Green** waking/connecting, **Red** connected). Tapping any app, home-screen shortcut, HDMI input, or EPG channel while off wakes the TV and launches/tunes automatically.
- **Adaptive Day/Night Theme & Monochrome Icon**: Follows system Dark/Light mode (`minSdk 26`, `targetSdk 35` edge-to-edge) with dark (`#0E1014`), light (`#F1F5F9`), and Android `<monochrome>` adaptive launcher icons.

---

## What's Fixed & Newly Implemented (v2.4)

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

- [`AndroidManifest.xml`](AndroidManifest.xml) — App metadata (`v2.4`), foreground-service permissions, and `singleTask` launcher activity (`dev.neon.lgremote`)
- [`src/dev/neon/lgremote/MainActivity.java`](src/dev/neon/lgremote/MainActivity.java) — Adaptive Dark/Light UI, Remote/EPG stack, context-aware `3×4` / Media Deck, bottom Input/Picture/Sound strip, `ShortcutManager` integration, auto-IME bar, `MagicWheelView`, edge-protected Touchpad, and hardware volume routing
- [`src/dev/neon/lgremote/WebOsClient.java`](src/dev/neon/lgremote/WebOsClient.java) — SSAP protocol, Picture/Sound mode RPCs, EPG/channel RPCs, audio sync, Wake-on-LAN, wake-into-app/channel queue, and DHCP IP recovery
- [`src/dev/neon/lgremote/SsdpDiscovery.java`](src/dev/neon/lgremote/SsdpDiscovery.java) — Wi-Fi-bound UDP multicast SSDP LAN discovery and Wake-on-LAN sender
- [`src/dev/neon/lgremote/TvKeepAliveService.java`](src/dev/neon/lgremote/TvKeepAliveService.java) — `remoteMessaging` foreground service & `WifiLock` keeping TV sockets alive across screen locks
- [`src/dev/neon/lgremote/EpgViewController.java`](src/dev/neon/lgremote/EpgViewController.java) — Searchable channel guide, HD filter, live 60s ticker, and 12-hour schedule drawer
- [`src/dev/neon/lgremote/XmltvGuideLoader.java`](src/dev/neon/lgremote/XmltvGuideLoader.java) — Streaming `.xml.gz` XMLTV parser, 12-hour windowing, icon extraction, and offline guide cache
- [`src/dev/neon/lgremote/ChannelLogoLoader.java`](src/dev/neon/lgremote/ChannelLogoLoader.java) — Real channel logo lookup, `32 MB` `LruCache`, 4-thread downloader, and trimmed PNG disk cache
- [`src/dev/neon/lgremote/ChannelAliases.java`](src/dev/neon/lgremote/ChannelAliases.java) — Shared suffix stripping and cable channel alias normalization
- [`src/dev/neon/lgremote/WsClient.java`](src/dev/neon/lgremote/WsClient.java) — Minimal RFC 6455 `ws://` / `wss://` WebSocket client with async writer thread & 20s PING keepalive
- [`res/`](res/) — Adaptive Day/Night and monochrome launcher icon & styles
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
