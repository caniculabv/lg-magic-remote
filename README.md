# LG webOS Remote (~33 KB APK)

Zero-bloat, pure Android SDK LG webOS TV remote built without Gradle, Kotlin, or AndroidX.

## Features
- **Instant Wi-Fi control** via LG webOS SSAP WebSocket (`ws://:3000` with automatic fallback to `wss://:3001`)
- **Auto-fixes TV IP changes**: if the saved TV IP stops responding, automatically runs SSDP LAN discovery (`urn:lge-com:service:webos-second-screen:1`), matches your TV's UUID/name, updates the IP, and reconnects
- **Wake-on-LAN**: auto-reads your TV's MAC address after pairing so the power button can wake the TV from standby
- **D-Pad + Touchpad**: switch between tactile D-Pad and Magic-Remote-style pointer touchpad (drag to move cursor, tap to click, two-finger drag to scroll)
- **Keyboard text input**: send text, backspace, and Enter directly to TV search/login fields
- **Dynamic Quick Launcher**: loads your TV's HDMI inputs and installed apps (`Netflix`, `YouTube`, `Prime Video`, etc.)
- **Hardware volume keys**: uses phone side volume buttons when connected

## Build & Install
```bash
./build.sh
adb install -r lg-remote.apk
```

## First-Time Setup
1. Ensure your phone and LG webOS TV are on the same Wi-Fi network.
2. Enable **LG Connect Apps** (or Mobile TV On / Network IP Control) in your TV's Network settings if disabled.
3. Open **LG Remote** — it auto-discovers your TV and triggers the on-screen pairing prompt once.
4. Accept the prompt on your TV; your `client-key` and TV MAC address are saved for instant future control.
