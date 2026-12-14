# Custom Hub

A modular Android utility and digital-wellbeing app built with Jetpack Compose and Material 3. Designed around a clean plugin architecture so new automation and control features can be added quickly without touching existing modules.

## Modular Plugin Architecture (`FeaturePlugin`)

Every feature is self-contained under `app/src/main/java/com/example/custom/features/<name>/` and implements [`FeaturePlugin`](app/src/main/java/com/example/custom/core/plugin/FeaturePlugin.kt):

- **`core/plugin/FeaturePlugin.kt`** — Defines each feature's metadata, enable/disable persistence, live UI state flow, required permissions/system checks, lifecycle hooks (`onAppStart`, `onSystemReschedule`), optional accessibility delegate, and Compose settings screen.
- **`core/plugin/FeatureRegistry.kt`** — Single registry listing all active plugins (`FacebookLimiterFeature`, `NightSleepModeFeature`, `ShabbatModeFeature`). Adding a new feature only requires implementing `FeaturePlugin` and registering it here.
- **`core/accessibility/HubAccessibilityService.kt`** — Shared `AccessibilityService` dispatcher that delegates window events and 1-second active-screen ticks to all enabled feature delegates.

## Included Features

### 1. Daily Facebook Limiter (`FacebookLimiterFeature`)
Limits total Facebook usage to **10 minutes per day** (configurable) across every entry point on Android:
- **Native Meta apps**: Facebook (`com.facebook.katana`), Facebook Lite (`com.facebook.lite`), Business Suite, Ads Manager, Workplace, and Gaming.
- **All web browsers (including Incognito/Private mode)**: Chrome, Firefox, Samsung Internet, Edge, Brave, Opera, DuckDuckGo, Vivaldi, Kiwi, and others via URL bar host inspection (ignoring unrelated search queries such as `google.com/search?q=facebook`).
- **In-app browsers (Chrome Custom Tabs & `WebView`)**: Detects Facebook pages opened inside Messenger, WhatsApp, Telegram, Instagram, Gmail, and other apps. Messenger chats remain available; after the daily Facebook limit, Reels opened inside Messenger (including its Facebook.com Reels view) are blocked.
- **Installed PWAs / WebAPKs & Split-Screen**: Inspects all visible interactive windows simultaneously.
- Automatically resets at midnight and blocks access with an overlay / blocking screen once the daily quota is reached.

### 2. Night Sleep Mode (`NightSleepModeFeature`, default `00:30`–`06:00`)
Automatically locks down distracting apps overnight so only essential tools remain usable:
- **Immediate overnight blocking**: Blocks all non-essential apps between `00:30` and `06:00` (configurable), including Facebook regardless of any remaining daily quota.
- **Smart on-device app classifier (`NightAppClassifier`)**: Scans installed apps using Android `ApplicationInfo.category`, system intent roles (Dialer, SMS, Browser, Launcher, IME), and package/name heuristics to automatically separate **Essential** apps (Phone, SMS, Clock, Camera, Maps, Banking, Health, System/Keyboard) from **Distracting** apps (Social, Video, Games, Browsers, News, Shopping, Chat).
- **Per-app customization**: Search, filter, and override any installed app as allowed or blocked at night.
- **Optional Shizuku power actions**: Force-stops open distracting apps at `00:30` and toggles bedtime grayscale / Do Not Disturb.

### 3. Location-Based Shabbat Mode (`ShabbatModeFeature`)
Automatically turns battery-saving mode on at Friday sunset (*Shkia*) and restores previous device settings at Saturday nightfall (*Tzeit Hakochavim*) based on your current location:
- **Offline astronomical calculation (`SolarZmanimCalculator`)**: Computes NOAA solar sunset and *Tzeit Hakochavim* (configurable `7.083°`, `8.5°`, or `16.1°`) locally with no external network API required.
- **Automatic location updates**: Refreshes location periodically via WorkManager and 45 minutes before Friday sunset so travel updates your Shabbat times automatically.
- **Power-saving & restoration (`ShabbatDeviceController`)**: Captures pre-Shabbat states and disables/enables Location, Battery Saver, Wi-Fi, Bluetooth, Auto-Sync, and optional Do Not Disturb, then restores every setting on Saturday night.
  > **Note for Android 13+**: Android restricts normal apps from toggling system Wi-Fi, Bluetooth, Location, and Battery Saver. Connect **Shizuku** (startable wirelessly on-device via Wireless Debugging) or grant `WRITE_SECURE_SETTINGS` for full automation.
- **Automatic Saturday 09:00 Alarm (`ShabbatAlarmService`)**: Scheduled via `AlarmManager.setAlarmClock` on the `USAGE_ALARM` stream, rings for **1 minute** and stops automatically without touch, waits **5 minutes**, and rings again at **09:06** for 1 minute before stopping automatically.

### 4. Onboarding Wizard & Bilingual Support (English / Hebrew)
- **First-launch guided popup (`OnboardingWizardDialog`)**: Walks through permissions (Location, Background Location, Notifications, Exact Alarms), Accessibility + Display Over Other Apps, and Shizuku setup with live status indicators and 1-tap actions.
- **Language switcher**: Switch between **Hebrew (RTL)** and **English (LTR)** directly from the app's Settings dialog.

### 5. Automatic App Updates
- Checks GitHub Releases in the background every 12 hours and automatically downloads newer APKs after verifying the package, version, and signing certificate.
- Notifies you when an update is ready; Android requires your confirmation to install it.
- Release APKs must always use the same private signing key. Keep `custom-hub-release.jks` and `keystore.properties` private and backed up; neither belongs in Git.
- Before running the APK release workflow, add repository Actions secrets named `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` under **Settings → Secrets and variables → Actions**. Generate the first value locally in PowerShell with `[Convert]::ToBase64String([IO.File]::ReadAllBytes(".\custom-hub-release.jks"))`; get the other values from the ignored `keystore.properties`. Never paste signing material into Git, issues, or chat. The workflow intentionally stops rather than publishing an APK with a different key if these secrets are missing.
- APKs released before v1.0.20 were signed with temporary keys. Moving to the persistent release key requires uninstalling the old app and installing v1.0.20 once; future matching releases can be installed from within the app.

## Building & Testing

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

- **Target / Compile SDK**: 37 (`minSdk` 24)
- **Tech Stack**: Kotlin, Jetpack Compose (Material 3), Coroutines/Flow, WorkManager, Shizuku API, Google Play Services Location.
