AuraOS (WebView + Native Bridge)

Instructions:
1. Open in Android Studio
2. Let Gradle sync
3. Run on device

Features:
- AuraOS neon triangle-eye logo used as the launcher icon, the boot screen and the app header
- Boot screen with logo, progress bar and real startup checks, then it fades into the dashboard
- WebView UI (app/src/main/assets/index.html) with clock and live device status
- Command box and voice input: text goes to AuraBrain, or runs scan, boost, secure and update
- Scan: real checks of battery, memory, storage, network, microphone, voice output and uptime
- Boost: clears the app cache and reports free memory before and after
- Secure: checks screen lock, USB debugging, unknown app installs, WebView hardening and network
- Check update: reads the latest GitHub release of this repo and compares it with the app version
- Voice: text-to-speech output and Android speech recognition input
- Animated Astra face: eyes, mouth, blinking, talking when speaking, glowing when listening
- Astra memory: saved on the device and restored on start
- Astra AI: Groq or OpenAI provider with an API key stored encrypted (Android Keystore); AuraBrain is the fallback
- Encrypted store: AES-256-GCM with Android Keystore
- Security Center: device checks, permissions, encrypted storage status and a security event log
- Apps panel: list of launchable apps with search and open
- Connect panel: export and import local backups (memory and AI settings), and a file picker
- System shortcuts: Wi-Fi, Bluetooth, display, sound, privacy, battery, app info, and a test notification
- CPU telemetry: cores, usage percent, load average and uptime in the live status line
- Update: shows the APK signer SHA-256 fingerprint; reads release asset digest
- Pillars screen: shows the six AuraOS pillars with honest status (Built, Partial, Planned, Not built)
- JS to Android bridges: AuraNative (system features) and Android (AuraBrain text replies)
- Master spec and status matrix: docs/AURAOS_MASTER_SPEC.md
