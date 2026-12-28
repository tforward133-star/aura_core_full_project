# AuraOS Master Specification and Status

Date: 2026-12-28
Repo: `tforward133-star/aura_core_full_project`
App: `com.example.auracore` ("AuraOS"), an Android WebView app
Last verified commit: `3c71e39` (GitHub Actions run 52230156826: success)
App version: 1.1 (versionCode 2), bridge version 1.3. Local debug build passed.
The version 1.1 work is in sections 10 and 11.
Demo page with a fake phone bridge for browsers: `demo/index.html`.

This document is the master specification for AuraOS. It also records the
honest status of each feature in this repository.

**Important:** this repository is an Android app foundation. It is not a
replacement operating system. The full AuraOS vision has six pillars, and
most of them are not finished.

## Status words

| Status | Meaning |
| --- | --- |
| Built | The code is in this repo. It passed the Gradle build and the browser test with a mock bridge. It is not yet tested on a phone. |
| Partial | Part of the feature is in this repo. The rest is missing or is only the Android default. |
| Planned | In the vision, but no code in this repo. |
| Not in this repo | Belongs to another project (for example the native ARM64 OS). It is not in this Android app. |
| Not built | No code in this repo and no verified result. |

## Summary status

| Area | Status | Where |
| --- | --- | --- |
| Genesis Android foundation | Built | `MainActivity.kt`, `WebViewScreen.kt`, `assets/index.html` |
| Astra UI and voice | Built (Partial overall) | `assets/index.html`, `AuraNativeBridge.kt`, `AuraBrain.kt` |
| Native Android bridge | Built | `AuraNativeBridge.kt` |
| Local Node server | Not in this repo | Page loads from `file:///android_asset/index.html` |
| Security Center interface | Partial | `runAction('secure')` in `AuraNativeBridge.kt` and page |
| Independent ARM64 foundation | Not in this repo | Separate native OS project |
| Native graphical OS | Not built | - |
| Native VM integration | Not built | - |
| Update manifest verifier | Not built | - |
| Complete automatic updater | Partial | Release check only: `checkForUpdate()` |
| AuraClone | Not built | - |
| Production signing | Not built | Debug signing only |
| Mona hardware integration | Not built | - |

## 1. Astra: personal AI

| Feature | Status | Source | Test result | Verification |
| --- | --- | --- | --- | --- |
| Text command to AuraBrain | Built | `AuraBrain.kt` `think()`, page `submitCommand()` | Browser mock: "hello" gave a brain reply | Not run on phone |
| Keyword replies: hello, status, last, memory | Built | `AuraBrain.kt` | Code read only; no unit tests | Not run on phone |
| Voice input (Android speech recognition) | Built | `AuraNativeBridge.kt` `startVoiceRecognition()` / `stopVoiceRecognition()`, page Listen / Stop | Browser mock callbacks only | Needs phone test with microphone |
| Spoken replies (Android Text-To-Speech) | Built | `AuraNativeBridge.kt` `initializeTextToSpeech()`, `speakText()`, `stopSpeech()`, page Speak | Mock showed READY, speaking, ready, READY | Real TTS needs phone test |
| Session memory | Partial | `AuraBrain.kt` `memory` list | In memory only, resets on app restart | Not persistent |
| Visual assistant presence | Partial | Page logo, busy pulse, boot screen | Browser screenshot | Not viewed on phone |
| Animated face (eyes, mouth, blink, talk) | Planned | - | - | - |
| Groq provider integration | Planned | - | - | - |
| OpenAI provider integration | Planned | - | - | - |
| Persistent assistant memory | Planned | - | - | - |
| System-wide AI assistance | Planned | - | - | - |
| Permission-gated app and device tools | Planned | - | - | - |
| Autonomous tasks with user authorization | Planned | - | - | - |

## 2. Genesis: app and experience foundation

| Feature | Status | Source | Test result | Verification |
| --- | --- | --- | --- | --- |
| Android app shell | Built | `MainActivity.kt`, `AndroidManifest.xml` | `assembleDebug` passed | APK built |
| WebView interface | Built | `ui/WebViewScreen.kt` | Browser mock test | APK contains `assets/index.html` |
| Dark futuristic design with logo | Built | `assets/index.html`, `assets/aura_logo.png` | Browser screenshots | Not viewed on phone |
| Cyan and violet identity | Built | `assets/index.html` | Browser screenshot | Not viewed on phone |
| Boot screen with real startup checks | Built | `assets/index.html` `runBoot()` | Browser: boot showed, stepped, then hid | Not run on phone |
| Dashboard and navigation | Built | `assets/index.html` | Browser mock test | Not run on phone |
| Pillars status screen | Built | `assets/index.html` `showPillars()` | Browser mock test | Not run on phone |
| Command box and text input | Built | `assets/index.html` `submitCommand()` | Browser: `scan`, `hello`, `update` | Not run on phone |
| DOM storage | Built | `WebViewScreen.kt` `domStorageEnabled = true` | Code read | No page data saved yet |
| Device info: battery, memory, storage, network, device | Built | `AuraNativeBridge.kt` `getSystemSnapshot()` | Browser mock only | Real values need phone test |
| Update Center action | Partial | `getUpdaterStatus()`, `checkForUpdate()`, page updater line | Browser mock only | Needs phone with internet |
| Security Center action | Partial | `secureCheck()`, page Secure button | Browser mock only | Needs phone test |
| Microphone permission integration | Built | `AuraNativeBridge.kt` `beginVoiceRecognition()` | Code read | Needs phone test |
| Localhost local server | Not in this repo | - | - | Page uses app assets, not `127.0.0.1` |
| Responsive layout | Partial | `assets/index.html` viewport and max widths | Desktop browser only | Need small and large phone screens |
| CPU telemetry | Planned | - | - | - |
| Bluetooth integration | Planned | - | - | - |
| Wi-Fi Direct integration | Planned | - | - | - |
| App management | Planned | - | - | - |
| Notification integration | Planned | - | - | - |
| Native file management | Planned | - | - | - |
| System settings shortcuts | Planned | - | - | - |

## 3. Independent: native ARM64 operating system

| Feature | Status | Note |
| --- | --- | --- |
| QEMU development and testing | Not in this repo | - |
| Independent build workspace | Not in this repo | - |
| Native graphical desktop | Planned | - |
| Native AuraOS user interface | Planned | - |
| Astra inside the native environment | Planned | - |
| Application runtime | Planned | - |
| Hardware drivers | Planned | - |
| Motorola Mona device support | Planned | - |
| Independent boot and recovery | Planned | - |
| Persistent storage and user accounts | Planned | - |
| Native security enforcement | Planned | - |

A compiled kernel or initramfs alone does not make a complete, hardware-compatible OS.
This Android app cannot replace Android on the phone.

## 4. Aura Security: privacy, permissions and isolation

| Feature | Status | Source | Test result | Verification |
| --- | --- | --- | --- | --- |
| File access restriction | Built | `WebViewScreen.kt` `allowFileAccess = false` | Code read; browser mock page works | Needs phone test |
| Content access restriction | Built | `WebViewScreen.kt` `allowContentAccess = false` | Code read | Needs phone test |
| File-URL cross-origin restriction | Built | `WebViewScreen.kt` `allowFileAccessFromFileURLs = false`, `allowUniversalAccessFromFileURLs = false` | Code read | Needs phone test |
| Popup restriction | Built | `WebViewScreen.kt` `javaScriptCanOpenWindowsAutomatically = false` | Code read | Needs phone test |
| Local-asset-only navigation | Built | `WebViewScreen.kt` `shouldOverrideUrlLoading` | Code read | Needs phone test |
| Runtime microphone permission | Built | `AuraNativeBridge.kt`, `MainActivity.onRequestPermissionsResult` | Code read | Needs phone prompt test |
| Security checks: screen lock, USB debugging, unknown app installs, WebView hardening, network | Built | `AuraNativeBridge.kt` `secureCheck()` | Browser mock only | Needs phone test |
| App sandboxing and process isolation | Planned | Android default only | - | - |
| Permission management | Planned | - | - | - |
| Enforced app policies | Planned | - | - | - |
| Encrypted user storage | Planned | - | - | - |
| Secure boot and verified boot integration | Planned | Android default only | - | - |
| Security event logging | Planned | - | - | - |
| Intrusion detection | Planned | - | - | - |
| Network permission controls | Planned | - | - | - |

## 5. Aura Update: verified software distribution

| Feature | Status | Source | Test result | Verification |
| --- | --- | --- | --- | --- |
| Package ID and version display | Built | `getUpdaterStatus()` | Browser mock only | Needs phone test |
| HTTPS GitHub release lookup | Built | `checkForUpdate()` uses `https://api.github.com/.../releases/latest` | Browser mock only | Needs phone with internet |
| Version comparison for update availability | Built | `compareVersions()` | Code read | Needs real release test |
| Signed release manifest | Planned | - | - | - |
| Ed25519 public-key verification | Planned | - | - | - |
| Manifest schema validation | Planned | - | - | - |
| Minimum SDK validation | Planned | - | - | - |
| SHA-256 artifact integrity check | Planned | - | - | - |
| APK signer fingerprint check | Planned | - | - | - |
| Native manifest and APK download | Planned | - | - | - |
| PackageInstaller install with user approval | Planned | - | - | - |
| Download cancel and resume | Planned | - | - | - |
| End-to-end update test | Not done | - | - | - |
| Production release signing | Not built | Debug signing only | - | - |

The current update check only reads release information. It does not download
or install an APK, and it does not verify a signature.

## 6. AuraConnect: device communication and migration

| Feature | Status |
| --- | --- |
| AuraClone product concept | Planned |
| Device-to-device connectivity | Planned |
| Wi-Fi Direct | Planned |
| Bluetooth | Planned |
| Device discovery | Planned |
| Secure pairing | Planned |
| Data migration | Planned |
| Application and settings transfer | Planned |
| Backup and restore | Planned |
| Device synchronization | Planned |
| AuraClone transfer engine | Not built |

## 7. Development and system management

| Feature | Status | Note |
| --- | --- | --- |
| Gradle build automation | Built | `./gradlew assembleDebug` |
| GitHub Actions build and APK upload | Built | `.github/workflows/android.yml`, run 52228320767 success |
| Java 17 and Gradle 8.6 wrapper | Built | `app/build.gradle`, `gradle/wrapper` |
| Debug APK checksum and manifest | Not built | No release manifest yet |
| Read-only audits and backup workflows | Not in this repo | - |
| APK signature verification in CI | Planned | - |
| Isolated test workspaces and QEMU testing | Not in this repo | - |
| Release validation | Not built | - |

## 8. Proposed applications (not built)

AuraOS App Store, native application manager, file manager, terminal, browser,
system monitor, device manager, backup manager, software updater, network
manager, privacy dashboard, security dashboard, AI productivity tools,
developer tools, virtualization manager, and desktop environment are all
**Planned**. None of them exists in this repo.

## 9. Next steps

1. Test the debug APK on the phone: voice input, TTS, permission prompt,
   real device snapshot, security checks, and update check.
2. Add unit tests for `AuraBrain` and the action builders in `AuraNativeBridge`.
3. Add persistent Astra memory on the device.
4. Add AI provider connection (Groq or OpenAI) with a key stored safely.
5. Add signed update manifest verification (Ed25519, SHA-256, signer check)
   before any download or install code.
6. Keep this status table current after every change.

## 10. Version 1.1 addendum (built and mock-tested)

These features were added to the Android app and passed the local Gradle build and
the browser test with a mock bridge. They are not tested on a phone yet.

| Pillar | Feature | Status | Source | Test result |
| --- | --- | --- | --- | --- |
| Astra | Persistent memory saved on the device and restored on start | Built | `AuraStore.kt`, `AuraBrain.kt` `seed`/`history`, `WebViewScreen.kt` `WebAppInterface`, bridge `loadMemoryList`/`saveMemoryList` | Mock page without errors; phone test needed |
| Astra | Encrypted storage AES-256-GCM with Android Keystore | Built | `AuraStore.kt` | Build passed; phone test needed |
| Astra | Groq and OpenAI provider calls over HTTPS | Built | bridge `askAI`, `getAISettings`, `saveAISettings`, `clearAIKey`; page AI panel | Mock AI reply shown; real provider needs a key and phone test |
| Astra | Animated face: eyes, mouth, blink, talk, listening, thinking | Built | `index.html` `.face`, `setFaceState` | Browser: face got `speaking` class on Speak, cleared after; screenshot viewed |
| Genesis | CPU telemetry: cores, usage percent, load average, uptime | Built | bridge `cpuSample`, `cpuUsagePercent`, `loadAvg1`, `getSystemSnapshot` | Mock snapshot shows CPU 12%; phone test needed |
| Genesis | System settings shortcuts: Wi-Fi, Bluetooth, display, sound, privacy, apps, battery, storage, location, app info | Built | bridge `openSetting`; page chips | Mock: Wi-Fi chip opened settings code path |
| Genesis | Notifications with channel and runtime permission | Built | bridge `sendNotification`, `postNotification`, `onRequestPermissionsResult` | Mock: Notification sent; phone prompt needs test |
| Genesis | App list and launch | Built | bridge `getInstalledApps`, `openApp`; page Apps panel | Mock: list shown, open returned OK |
| Genesis | File picker shows name, type and size | Built | bridge `pickFile`, `onActivityResult` | Mock result shown; phone chooser needs test |
| Genesis | Wi-Fi and Bluetooth capability checks | Built | bridge `getSystemSnapshot`, `getConnectStatus` | Mock values shown |
| Security | Security Center panel: checks, permissions, encrypted storage, event log | Built | bridge `getSecurityCenter`, `logEvent`, `clearSecurityLog`; page Security Center | Mock panel showed checks, permissions, storage, log |
| Security | Security event log, last 30 events, stored encrypted | Built | bridge `logEvent`, `loadLog` | Mock log shown |
| Update | APK signer SHA-256 fingerprint; APK asset digest read from release | Built | bridge `signerSha256`, `checkForUpdate` | Build passed; real release test needed |
| AuraConnect | Local backup export and import of memory and AI settings (no key) | Built | bridge `exportBackup`, `importBackup`, `onActivityResult`; page Connect panel | Mock export/import results shown; phone chooser needs test |
| AuraConnect | Wi-Fi Direct and Bluetooth capability check | Built | bridge `getConnectStatus` | Mock status shown |
| AuraConnect | Device discovery, secure pairing, AuraClone transfer engine, sync | Not built | - | - |

## 11. Still not possible inside this Android app

These parts of the vision need work outside this Android app, or need a real
release setup. They are not built, and the app does not claim them.

| Feature | Why it is not in this app |
| --- | --- |
| Independent native ARM64 OS, kernel, initramfs, desktop, Mona support | Separate operating system project. This repo is an Android app. |
| App sandboxing, process isolation, verified boot, network permission controls | Controlled by Android at system level. The app uses Android defaults. |
| Ed25519 manifest verification, APK download, PackageInstaller install, interrupted update recovery | Not built yet. The app only reads release info and the asset digest. |
| Production release signing | Needs your private keystore. This build uses the debug key. |
| Local Node.js server and localhost hosting | The page runs from app assets in the WebView. A loopback server is not built. |
| Wi-Fi Direct discovery, pairing and device-to-device transfer | Not built yet. Only the capability check and local backup exist. |

## Changes to this document

| Date | Change |
| --- | --- |
| 2026-12-28 | First master spec and status matrix. Added the Pillars screen to the app. |
| 2026-12-28 | Version 1.1 addendum: encrypted memory, AI providers, animated face, CPU telemetry, settings shortcuts, notifications, app list, file picker, Security Center, signer fingerprint, local backup/restore. |
