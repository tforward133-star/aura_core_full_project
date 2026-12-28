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
- Pillars screen: shows the six AuraOS pillars with honest status (Built, Partial, Planned, Not built)
- JS to Android bridges: AuraNative (system features) and Android (AuraBrain text replies)
- Master spec and status matrix: docs/AURAOS_MASTER_SPEC.md
