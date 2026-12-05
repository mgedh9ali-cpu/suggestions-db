# VpnFlow

**VpnFlow** is a free, open-source native Android automation and smart VPN toggle app built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, **DataStore**, and **Firebase AI Logic (Gemini)**.

It supports **Arabic (RTL)** by default alongside **English (LTR)**, and is engineered to survive aggressive OEM background process managers (Xiaomi HyperOS/MIUI, Samsung OneUI, Oppo/Realme ColorOS, Vivo FuntouchOS, and Huawei EMUI).

---

## Key Features

- **Unlimited App & VPN Automation Rules:** Automatically connect/disconnect VPNs or trigger device shortcuts on App Open/Close, Wi-Fi connection, Daily Schedule, or Manual/Voice triggers.
- **Multiple Execution Strategies:** Smart UI Auto-Click (`AccessibilityService`), **Gemini Vision** screen coordinate detection, Direct Intent (WireGuard / OpenVPN), and Quick Settings Tile fallback.
- **Auto-Restore State (Revert on Exit):** Snapshots screen brightness, media volume, and Do Not Disturb (DND) state before entering an app and automatically restores them on exit.
- **Gemini Voice & AI Studio:**
  - Home Screen **Gemini Voice Command** button to trigger existing rules or create new automation rules by speaking naturally in Arabic or English.
  - Natural-language rule builder, real-time **Gemini Live** audio assistant, and **Thinking Mode HIGH** compatibility troubleshooting.
- **Battery & Background Doctor (`BatteryDoctorScreen`):** Real-time battery telemetry (charge %, charging source, temperature, voltage, health, Power Saver, Doze exemption, and background restriction status) with a survival reliability score and OEM-specific anti-kill guidance.
- **Contextual Floating Bubble & Notification Rules:** Per-app translucent shortcut bubble, OTP extraction, and Gemini smart auto-reply.
- **Templates, QR/JSON Sharing & Execution Debugger:** Built-in Arabic/English starter templates, JSON/QR workflow export/import, and step-by-step permission quick-fix logs.

---

## Architecture

- **UI:** Jetpack Compose + Material 3 (`enableEdgeToEdge()`, adaptive layouts for phones/tablets)
- **State Management:** MVVM (`DashboardViewModel`, `AiStudioViewModel`) with `StateFlow` and `collectAsStateWithLifecycle`
- **Persistence:** Room (`AppDatabase`, `AutomationRule`, `ExecutionLogEntity`, `NotificationRuleEntity`) + Jetpack DataStore (`UserPreferencesRepository`)
- **AI Layer:** Firebase AI Logic (`Firebase.ai`) + App Check (`AiAutomationRepository`)
- **Automation & System Telemetry:** `AppMonitorAccessibilityService`, `VpnMonitorForegroundService`, `BatteryHealthMonitor`, `OemCompatibilityManager`, `StateSnapshotManager`

---

## Firebase AI Logic

Local VPN routines and text drafts work in the public build. To build with cloud Gemini features:

1. Register the Android app with package name `com.aistudio.vpnflow.qmkxzt` in the intended Firebase project. Save its client configuration as `app/google-services.json`.
2. Run the Firebase AI Logic setup in the Firebase console and select **Gemini Developer API**, the provider used by the app.
3. For a private debug build, register the per-install App Check debug token in Firebase. For a signed release, register the signing certificate's SHA-256 with the Play Integrity provider and configure the attestation policy for your distribution channel. Alternatively, register the reCAPTCHA Android provider and pass its Android site key as `-PfirebaseRecaptchaSiteKey=...` when building the release.
4. Build using `./gradlew :app:assembleDebug -PrequireFirebase=true` or the corresponding signed release task. Open **Check Gemini connection** in the app to test a real text request. Verify dictation and Gemini Live separately on the phone.

Keep debug tokens and signing keys private. The public GitHub workflow builds the app from source without access to a Firebase project.

## Build & Test

- **Compile Debug APK:** `gradle :app:assembleDebug`
- **Run Unit Tests:** `gradle :app:testDebugUnitTest`

---

## License

Released under the [MIT License](LICENSE).
