# LG Magic (LG webOS Remote)

Zero-bloat (~73 KB) native Android remote & 12-hour Electronic Program Guide (EPG) for LG webOS TVs built with pure Android platform APIs—no Gradle, Kotlin, AndroidX, or external dependencies.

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
  - Reads active channel and live program info, scrolls long titles cleanly without layout shift, and preserves the last watched channel when offline (`LAST` mode).
  - Tapping the channel banner while an app or HDMI input is running displays a `SWITCH` cue and tunes the TV straight back to that Live TV channel.
- **Magic Wheel & Touchpad**: Switchable between a 4-way metallic ring with a ribbed scroll wheel (`OK` / scroll) and a Magic Pointer touchpad (move, tap click, two-finger scroll).
- **Wake-on-LAN & Wake-Into-App**:
  - Color-coded Power button: **Blue** (TV off), **Green** (waking/connecting), **Red** (connected).
  - Tapping any app, HDMI input, or EPG channel while the TV is off wakes the TV via WoL and launches/tunes directly once connected.
- **Adaptive Dark/Light Theme, Adaptive Icon & Low Battery Footprint**: Follows system Day/Night mode (`minSdk 26`, `targetSdk 35` edge-to-edge), switches the launcher icon between dark (`#0E1014`) and light (`#F1F5F9`) palettes with `<monochrome>` support for Android Material You / Samsung Color Palette app icon theming, closes WebSockets on `onStop()`, and auto-connects only on cold start (`singleTask`).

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
- `AndroidManifest.xml` — App metadata (`v2.1`), permissions, and `singleTask` launcher activity (`dev.neon.lgremote`)
- `src/dev/neon/lgremote/MainActivity.java` — Adaptive Dark/Light UI, Remote/EPG view stack, `MagicWheelView`, Touchpad, and lifecycle management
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
