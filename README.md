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

## Build & Test

- **Compile Debug APK:** `gradle :app:assembleDebug`
- **Run Unit Tests:** `gradle :app:testDebugUnitTest`

---

## License

Released under the [MIT License](LICENSE).
