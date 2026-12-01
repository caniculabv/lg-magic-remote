# LG Magic (LG webOS Remote)

Zero-bloat (~81 KB) native Android remote & 12-hour Electronic Program Guide (EPG) for LG webOS TVs built with pure Android platform APIs—no Gradle, Kotlin, AndroidX, or external dependencies.

## Features
- **Instant Wi-Fi Control**: Pure-Java RFC 6455 WebSocket client (`ws://:3000` with automatic `wss://:3001` TLS fallback) and Magic Pointer socket support.
- **Full-Page 12-Hour EPG Guide (Works Even With TV Off)**:
  - Dedicated EPG view toggled from the top bar (`IC_GUIDE`), returning smoothly to the remote via `REMOTE` or system Back.
  - Fetches, caches (`2h` TTL, `24h` RAM horizon), and stream-parses XMLTV schedules (`epg_ripper_RO1.xml.gz` + `epg_ripper_HU1.xml.gz`) alongside live TV SSAP channel/program queries (`ssap://tv/getChannelList`, `ssap://tv/getChannelProgramInfo`).
  - Displays current airing show (`NOW` progress bar), next-up show preview, remaining 12-hour count, and a scrollable 12-hour schedule drawer per channel.
  - Auto-ticks every 60 seconds while visible and stays browsable & manually syncable (`SYNC`) even when the TV is powered off or before first TV pairing.
  - Supports instant channel tuning (`ssap://tv/openChannel`) and **Wake-Into-Channel** via Wake-on-LAN (`WAKE & WATCH`) when the TV is off.
- **Broadcast Channel Logos & Aliases**:
  - Multi-source logo pipeline (`ChannelLogoLoader` + XMLTV icons + `iptv-org/database`) with a 160-entry `LruCache`, 4-thread parallel downloader, shared in-flight callbacks, and normalized cable alias resolution (`ChannelAliases`).
- **Dedicated Channel & Running Show Banner**:
  - Compact `64dp` banner showing active channel, show schedule, and status pill with the channel number centered beneath (`LIVE` / `LAST` / `SWITCH`), using marginless edge-to-edge or Dark-Mode-ink-adapted HD channel logos.
  - Tapping the channel banner while an app or HDMI input is running displays a `SWITCH` cue and tunes the TV straight back to that Live TV channel.
- **Magic Wheel, Corner Navigation & 3×4 Numeric Pad**:
  - Slim brushed `VOL` (`+ / −`) and `CH` (`▲ / ▼`) rockers flank a frosted capsule `3×4` numeric keypad (`1–9` and **`LIST` | `0` | `MUTE`**) directly above the Magic Wheel / Touchpad card.
  - Switchable between a 4-way metallic ring with a slim crimson ribbed scroll wheel (`OK` / scroll) + corner **`HOME`**, **`MENU`**, **`BACK`**, **`EXIT`** tiles and a Magic Pointer touchpad, with the **`D-PAD | TOUCHPAD`** pill positioned cleanly below the wheel card.
- **Unified Vector Quick Apps & Source Pills**:
  - Crisp native-DPI vector brand logos (`Jellyfin`, `HBO Max`, `YouTube`, `Web Browser`) and HDMI source pills integrated into the same frosted surface language in both Light and Dark themes.
- **Persistent Lockscreen & Out-of-Focus Keepalive**:
  - Holds the TV SSAP and pointer WebSockets open when switching apps or locking the phone via a lightweight `remoteMessaging` foreground service (`TvKeepAliveService`), `WifiLock`, and 20s WebSocket `PING` keepalives, with automatic recovery on unlock unless explicitly powered off.
- **Full Press & Wheel Scroll Haptics**:
  - Immediate `ACTION_DOWN` tactile press feedback across all remote/dialog/EPG buttons plus `CLOCK_TICK` detents on red scroll-wheel and two-finger touchpad scrolling.
- **Wake-on-LAN & Wake-Into-App**:
  - Color-coded Power button: **Blue** (TV off), **Green** (waking/connecting), **Red** (connected).
  - Tapping any app, HDMI input, or EPG channel while the TV is off wakes the TV via WoL and launches/tunes directly once connected.
- **Adaptive Dark/Light Theme & Icon**: Follows system Day/Night mode (`minSdk 26`, `targetSdk 35` edge-to-edge) and switches the launcher icon between dark (`#0E1014`) and light (`#F1F5F9`) palettes with `<monochrome>` support for Android Material You / Samsung Color Palette app icon theming.

## What's Fixed & Newly Implemented (v2.2)

### Layout & Visual Polish
- **Active Channel Card (`MainActivity`)**: Removed the unused media transport bar, refined the banner height to `64dp` while keeping content size intact, centered the channel number cleanly beneath `LIVE`/`LAST`/`SWITCH`, and eliminated white box margins around logos.
- **Reorganized Control Deck (`MainActivity`)**: Narrowed `VOL` and `CH` brushed rockers, moved `HOME` (top-left), `MENU` (top-right), `BACK` (lower-left), and `EXIT` (lower-right) into the four corners of the D-Pad housing, added a `3×4` stadium-pill numeric pad (`1–9` and `LIST` | `0` | `MUTE`), tuned the red scroll wheel proportions (`0.155f × 0.36f`), and placed the `D-PAD | TOUCHPAD` toggle pill below the wheel card.
- **Unified Quick Apps & Source Pills (`MainActivity`)**: Replaced colorful/low-res app gradients and icons with native-DPI vector brand marks (`Jellyfin`, `HBO Max`, `YouTube`, `Web Browser`) and paired HDMI/USB source buttons (`HDMI 1`, `Samsung`, `HDMI 3`) with matching vector connector icons on frosted Light/Dark surfaces.

### Logos, Haptics, Audio & Connection Fixes
- **High-Res Full-Bleed Logos (`ChannelLogoLoader`, `EpgViewController`, `MainActivity`)**: Trimmed transparent/white borders before caching up to `512px` (`800px` Wikimedia SVG thumbs, higher-resolution candidate selection, `32 MB` byte-budgeted `LruCache`), added edge-color pill matching, and lifted dark monochrome/navy wordmark inks for Dark Mode without white backing boxes.
- **Press & Wheel Scroll Haptics (`MainActivity`, `EpgViewController`)**: Added immediate `ACTION_DOWN` haptic feedback across all buttons and dialog controls plus `CLOCK_TICK` detents on red scroll-wheel dragging and two-finger touchpad scrolling.
- **Persistent Connection Out of Focus & Screen-Off (`TvKeepAliveService`, `WsClient`, `WebOsClient`, `MainActivity`)**: Removed disconnect on `onStop()`, added `TvKeepAliveService` (`FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING` + `WifiLock`), added 20s WebSocket `PING` keepalives and `setKeepAlive(true)`, and added automatic reconnect in `onStart()` unless explicitly powered off.
- **External ARC Volume Accuracy (`WebOsClient`)**: Subscribed to both `audio/getVolume` and `audio/getStatus`, added `450ms` post-command sync polling, and suppressed misleading stale shadow numbers (`VOL <n>` → `MUTE`/`MUTED`) when `supportvolume` is `false` under HDMI-ARC (`mastervolume_ext_speaker_arc`).
- **Concurrency & Stability Fixes**: Secured shared `WebOsClient` maps with `ConcurrentHashMap`, validated malformed URIs/hosts and shutdown executors in `WsClient`, self-healed corrupt `.xml.gz` caches in `XmltvGuideLoader`, resolved dotted offline XMLTV channel IDs cleanly on tune, skipped redundant EPG program fetches, fixed multi-touch pointer-up coordinate tracking, and preserved EPG/Touchpad/Keyboard/connection state across Day/Night theme recreations.

## What's Fixed & Newly Implemented (v2.1)

### Fixed
- **TV Keyboard Input (IME)**: Subscribed to `com.webos.service.ime/registerRemoteKeyboard`, changed `insertText` `"replace"` from integer `0` to boolean `false`/`true`, replaced composing-mode substring slicing with prefix diffing so Samsung/Gboard keyboards and pastes never duplicate characters, synced `DEL` / empty-field `KEYCODE_DEL`, guarded Enter double-fires, surfaced inactive-IME hints for custom-keyboard apps (falling back to pointer `ENTER` on `SEND`).
- **Missing Channel Logos**: Fixed single-pass suffix stripping (`Euronews RO HD`), `&` normalization mismatches (`Fishing and Hunting` → `thefishinghuntingchannel`), Wikimedia SVG thumbnail URL step (`320px-` HTTP 400 → `330px-`), `GIF` logo decoding support (`VP TV`), `iptv-org` regional collision priority, coalesced in-flight listener callbacks for HD/SD channel pairs, and verified fallback icons (`Balcan Music TV`, `RTT`).
- **Remote UI & Connection Stability**: Guarded WebSocket callbacks against stale socket close races, cleared `MUTE` display on disconnect, updated `setManualTv` to reset mismatched pairing credentials cleanly on IP changes, added pointer-count reset on two-finger touchpad gestures, and smoothed ripple/stroke styling across Light and Dark modes.
- **ROM vs Minority Guide Priority**: Prioritized Romanian (`.ro`) XMLTV feeds ahead of Hungarian (`.hu`) feeds so dual-listed channels (`Eurosport HD`, `Euronews RO HD`) always display local Romanian schedules.
- **APK Tracking Cleanup**: Untracked build artifact `lg-remote.apk.idsig` and ignored `*.idsig` in `.gitignore`.

### Newly Implemented
- **Adaptive Day/Night & Monochrome Launcher Icon (`res/drawable/`, `res/drawable-night/`, `res/mipmap-anydpi-v26/`)**: Keeps the dark `#0E1014` icon in Dark Mode, switches to a light `#F1F5F9` Magic Remote icon in Light Mode, and adds `<monochrome>` (`ic_launcher_mono.xml`) for Android 13+ / Samsung Color Palette themed icons.
- **Channel Banner Switch Back to Live TV (`WebOsClient`, `MainActivity`)**: Tapping the channel card while an app or external input is active switches the TV input directly back to that channel (falling back through `com.webos.app.livetv` if needed).
- **Full-Body EPG Guide View (`EpgViewController`)**: Channel search by name or number, `ALL CHANNELS` / `HD` filter chips, `NOW` jump-to-current-channel button, independent `SYNC` with last-updated timestamp, 60-second live refresh ticker, expandable 12-hour schedule drawer with elapsed progress bars, and automatic soft-keyboard dismissal on channel selection.
- **12-Hour Offline-Capable XMLTV Engine (`XmltvGuideLoader`)**: Streaming `XmlPullParser` parser for `epg_ripper_RO1.xml.gz` and `epg_ripper_HU1.xml.gz` with 2-hour freshness refresh, offline fallback channel lineup prior to TV pairing, and zero-stall scroll prefetching.
- **Channel List & Tuning APIs (`WebOsClient`)**: Added `getChannelList`, `getChannelProgramInfo`, `openChannel`, persisted `savedChannelsJson`, numeric sorting, and Wake-Into-Channel queuing.
- **Alias Normalization & 4-Thread Logo Loader (`ChannelAliases`, `ChannelLogoLoader`)**: Shared multi-pass suffix stripping, curated cable aliases, 160-item `LruCache`, and 4-worker parallel bitmap loading.

## Project Structure
- `AndroidManifest.xml` — App metadata (`v2.2`), foreground-service permissions, and `singleTask` launcher activity (`dev.neon.lgremote`)
- `src/dev/neon/lgremote/MainActivity.java` — Adaptive Dark/Light UI, Remote/EPG view stack, `3×4` keypad, `MagicWheelView`, Touchpad, and lifecycle management
- `src/dev/neon/lgremote/TvKeepAliveService.java` — `remoteMessaging` foreground service & `WifiLock` keeping TV sockets alive across screen locks
- `src/dev/neon/lgremote/EpgViewController.java` — Searchable channel guide, HD filter, live 60s ticker, and 12-hour schedule drawer
- `src/dev/neon/lgremote/XmltvGuideLoader.java` — Streaming `.xml.gz` XMLTV parser, 12-hour windowing, icon extraction, and offline guide cache
- `src/dev/neon/lgremote/ChannelLogoLoader.java` — Real channel logo lookup, `LruCache`, 4-thread downloader, and disk PNG cache
- `src/dev/neon/lgremote/ChannelAliases.java` — Shared suffix stripping and cable channel alias normalization
- `src/dev/neon/lgremote/WebOsClient.java` — SSAP protocol, EPG/channel RPCs, Wake-on-LAN, wake-into-app/channel queue, and preference caching
- `src/dev/neon/lgremote/WsClient.java` — Minimal RFC 6455 `ws://` / `wss://` WebSocket client with async writer thread
- `src/dev/neon/lgremote/SsdpDiscovery.java` — LAN SSDP discovery and UDP Wake-on-LAN sender
- `res/` — Adaptive launcher icon and Day/Night styles
- `build.sh` & `proguard-rules.pro` — Direct `aapt2` + `javac` + `r8` + `zipalign` + `apksigner` build pipeline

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
