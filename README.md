# Android UI Automator (On-Device Visual Workflow Runner)

A lightweight (~3.1 MB) standalone Kotlin Android application for automating repetitive multi-app UI workflows directly on-device—no PC, ADB tether, root access, or external OpenCV SDK required.

## Key Features

- **Multi-App Workflow Support:** Select any installed Android app via `PackageManager` and organize per-app **Tasks** and **Profiles/Accounts** with dynamic add, reorder (`▲▼`), and delete controls.
- **Dual UI Mode (Normal ↔ Floating Overlay):** Configure workflows in a clean dark-themed dashboard, then switch to a draggable floating overlay or minimize to a compact floating bubble over any target app.
- **On-Phone Visual Trainer:** Position a draggable crosshair (`⊕`) over any button or UI element to capture and save visual anchor templates directly on the device.
- **Pure-Kotlin Computer Vision:** Uses a custom grayscale Normalized Cross-Correlation (NCC) template matcher built in Kotlin—eliminating bulky native CV dependencies.
- **Android Accessibility Execution:** Leverages Android 11+ `AccessibilityService` (`takeScreenshot()` and `dispatchGesture()`) for on-device screen inspection, taps, swipes, and global popup/dialog dismissal.

## Architecture Overview

| Component | Responsibility |
| :--- | :--- |
| `MainActivity.kt` | Normal-mode dashboard, runtime permission checks (Overlay & Accessibility), installed app picker, and task/account manager. |
| `FloatingService.kt` | `WindowManager` floating panel, minimize-to-bubble mode, draggable crosshair template trainer, and workflow execution loop. |
| `BotAccessibilityService.kt` | On-device screen capture (`takeScreenshot`) and gesture dispatch (`tap`, `swipe`) via Android Accessibility APIs. |
| `BotStore.kt` | Local JSON persistence (`apps.json`, per-app tasks, global popup templates) and pure-Kotlin grayscale NCC template matching. |

## Tech Stack

- **Language:** Kotlin 2.0.21
- **Platform:** Android SDK 34 (Android 11+ / API 30+ required for `takeScreenshot`)
- **Build System:** Gradle 8.10.2 + Android Gradle Plugin 8.7.3 (compiled via Linux CLI SDK without Android Studio)

## Build From Source

1. Install **JDK 21**, **Android SDK (API 34 + Build Tools 34.0.0)**, and **Gradle 8.10.2**.
2. Create a `local.properties` file in the project root pointing to your Android SDK:
   ```properties
   sdk.dir=/path/to/your/android-sdk
   ```
3. Compile the debug APK:
   ```bash
   gradle assembleDebug
   ```
4. Install on a connected Android device:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## On-Device Setup

1. Open the app and grant **Display over other apps** (Overlay permission).
2. On Android 13+, enable **Settings → Apps → AutoBot → ⋮ → Allow restricted settings** for sideloaded APKs.
3. Enable **AutoBot** under **Accessibility Services**.

## Disclaimer

This project is built for personal productivity, repetitive task automation, and UI/QA workflow testing on devices owned by the user.
