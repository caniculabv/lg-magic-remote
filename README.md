# LG Magic (LG webOS Remote)

Zero-bloat, ~49 KB native Android remote for LG webOS TVs built with pure Android platform APIs—no Gradle, Kotlin, AndroidX, or external dependencies.

## Features
- **Instant Wi-Fi Control**: Pure-Java RFC 6455 WebSocket client (`ws://:3000` with automatic `wss://:3001` TLS fallback) and Magic Pointer socket support.
- **Automatic IP-Change Recovery**: If the saved TV IP becomes unreachable, runs SSDP discovery (`urn:lge-com:service:webos-second-screen:1` / `MediaRenderer`), matches your TV's UDN/name, updates the IP, and reconnects.
- **Dedicated Channel & Running Show Banner**:
  - Reads the active channel (`tv/getCurrentChannel`) and running TV program with schedule (`tv/getChannelCurrentProgramInfo`), scrolling long live titles horizontally without shifting the layout.
  - Displays real broadcast channel logos (checking TV metadata first, then fetching & caching PNG/WebP logos from `iptv-org/database`).
  - Persists the last watched channel, show, and cached logo on disk so they remain visible even when the TV is off (`LAST` mode).
- **Magic Wheel & Touchpad**: Switchable between a custom-drawn 4-way metallic ring with a crimson ribbed scroll wheel (tap for `OK`, drag vertically to scroll) and a Magic Pointer touchpad (drag to move, tap to click, two-finger drag to scroll).
- **Wake-on-LAN & Wake-Into-App**:
  - Automatically captures your TV's wired/Wi-Fi MAC address via `com.webos.service.connectionmanager/getinfo` on pairing.
  - Color-coded Power button: **Blue** (TV off), **Green** (waking/connecting), **Red** (connected).
  - Tapping any app or HDMI input while the TV is off wakes the TV and launches directly into that app/input once booted.
- **Persisted App & Input Launchers**: Caches your TV's launcher apps and HDMI inputs locally so buttons remain visible while the TV is off, alongside media transport keys, inline TV keyboard input, and phone hardware volume key support.
- **Adaptive Dark/Light Theme & Low Battery Footprint**: Follows system Dark/Light mode (`minSdk 26`, `targetSdk 35` edge-to-edge), disconnects WebSockets immediately on `onStop()`, and auto-connects only on cold start (`singleTask`).

## Project Structure
- `AndroidManifest.xml` — App metadata, permissions, and `singleTask` launcher activity (`dev.neon.lgremote`)
- `src/dev/neon/lgremote/MainActivity.java` — Adaptive Dark/Light UI, `MagicWheelView`, Touchpad, Channel Banner, and lifecycle management
- `src/dev/neon/lgremote/WebOsClient.java` — SSAP protocol, subscriptions, Wake-on-LAN, wake-into-app queue, and local preference caching
- `src/dev/neon/lgremote/WsClient.java` — Minimal RFC 6455 `ws://` / `wss://` WebSocket client with dedicated async writer thread
- `src/dev/neon/lgremote/SsdpDiscovery.java` — LAN SSDP discovery (`MulticastLock`-scoped) and UDP Wake-on-LAN sender
- `src/dev/neon/lgremote/ChannelLogoLoader.java` — Real channel logo lookup and on-disk bitmap cache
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
3. Open **LG Magic** and accept the one-time pairing prompt on your TV screen. Your `client-key`, MAC address, apps, inputs, and last channel are saved automatically.
