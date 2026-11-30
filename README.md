# TypeLoop

> **Keep them waiting... without typing a word.**

A customizable Android keyboard that automatically generates, types, and erases random text in a continuous loop using native Android IME APIs.

---

## Project Overview

TypeLoop is an Android application and custom Input Method Service (`InputMethodService`) built in Kotlin with zero third-party runtime dependencies. It automatically generates, types, and erases random text in a continuous loop inside a compatible, empty text field—helping keep the **“typing…”** indicator active in supported messaging apps so it appears you are still composing a message while the recipient waits for your response.

> **Platform Note:** Whether a typing indicator appears, how long it remains active, and whether third-party keyboards are permitted depend on the messaging platform and target app. TypeLoop only uses standard public Android `InputMethodService` and `InputConnection` APIs.

TypeLoop is built for safe, hands-free control:

- **Control over when typing starts and stops**: Dedicated **Start**, **Pause / Resume**, **Stop**, and **Switch keyboard** buttons on the IME panel.
- **No automatic message sending**: TypeLoop never implements a Send, Enter, or submit action—no message is ever sent.
- **Strict editor safety checks**: Refuses to start in non-empty fields, password fields, non-text inputs, or fields flagged with `IME_FLAG_NO_PERSONALIZED_LEARNING`, and halts immediately without deleting if focus or cursor position changes unexpectedly.

---

## Key Features

### Highlights
- **Continuous typing indicator**: Keeps composing activity going in supported messaging apps by cycling text through the active input field *(indicator behavior depends on the messaging platform)*.
- **Automatic random text generation**: Produces fresh, space-separated chunks of random lowercase letters and digits (`a–z`, `0–9`) on every cycle.
- **Automatic typing and erasing**: Types generated characters at a configurable pace, erases only the characters TypeLoop inserted, verifies the field is empty, and immediately loops with a new sequence.
- **No automatic message sending**: A control-only IME panel with zero Send, Enter, or submit actions—nothing is ever transmitted.
- **Customizable typing speed and appearance**: Fine-tune cycle counts, chunk length ranges, typing/erase delays, themes, custom RGB colors, visual quality presets, and 12 animated Canvas effects.
- **Control over when typing starts and stops**: Start, pause, resume, or stop (which cleanly erases TypeLoop's draft) directly from the keyboard, or switch back to your primary keyboard in one tap.

### Automated Loop Keyboard (`TypeLoopImeService`)
- **Configurable cycle parameters**:
  - Chunks per cycle: `1–500` (default: `15`)
  - Chunk length range: min `4–60`, max `4–80` characters (default: `18–22`)
  - Typing delay per character: `100–2000 ms` in `50 ms` steps (default: `300 ms`)
  - Erase delay per character: `50–1000 ms` in `25 ms` steps (default: `150 ms`)
- **Live IME telemetry**: Displays active phase (`Idle`, `Typing`, `Erasing`, `Paused`, `Stopped`, `Completed`), progress bar, chunk counter, animated waveform, and status messages.
- **Safe deletion tracking**: Tracks inserted character count and expected cursor offset, verifying the field is empty before starting the next cycle.

### Companion Console & Visual Customization (`MainActivity`)
- **Console**:
  - Interactive **Live Preview** card demonstrating the type-and-erase cycle locally with play/pause and restart controls.
  - One-tap setup buttons to open Android input method settings and the system keyboard picker.
  - Scroll-wheel configuration pickers for all cycle timings and chunk bounds.
- **Appearance**:
  - **8 built-in themes**: *Cyberpunk Neon*, *Matrix*, *AMOLED*, *Ocean*, *Sunset*, *Liquid Glass*, *RGB Gaming*, and *Minimal Premium*.
  - **Custom RGB color pickers** for Accent, Gradient Start, and Gradient End.
  - **Fine-grained controls** for glow intensity, animation speed (`0.50×–2.00×`), particle density, border thickness, background transparency, and subtle haptics.
  - **3 visual quality presets**: *Battery Saver*, *Balanced*, and *Ultra Visual*.
- **Effects Studio**:
  - Toggle and individually preview **12 custom Canvas-rendered visual effects**: *RGB Chroma*, *Neon Pulse*, *Matrix Rain*, *Aurora Waves*, *Floating Particles*, *Digital Glitch*, *Liquid Plasma*, *Electric Border*, *Starfield*, *Holographic Glow*, *Energy Ripple*, and *Animated Gradient*.
  - Automatically respects Android's system animator scale and accessibility touch-exploration settings.

---

## Technology Stack

- **Language**: Kotlin `2.2.20` (JVM target `17`)
- **Android SDK**: `minSdk 26` (Android 8.0) · `compileSdk 36` · `targetSdk 36`
- **Build System**: Gradle `9.4.1` (Kotlin DSL) · Android Gradle Plugin `9.2.1`
- **Core Android APIs**:
  - `android.inputmethodservice.InputMethodService` & `InputConnection`
  - `android.view.inputmethod.EditorInfo` & `InputMethodManager`
  - Native Android `View` hierarchy, custom `Canvas` / `Drawable` rendering, `ValueAnimator`, and edge-to-edge `WindowInsets`
  - `SharedPreferences` persistence
- **Testing**: JUnit 4 (`junit:junit:4.13.2`)

---

## Build Instructions

### Prerequisites
- **JDK 17** or newer (Android Studio's bundled JBR works out of the box)
- **Android SDK Platform 36** and matching Build-Tools

### Build from the Command Line

1. Clone the repository:
   ```bash
   git clone https://github.com/samdavi-ai/TypeLoop.git
   cd TypeLoop
   ```
2. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
   The generated APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
3. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```
4. Build the release APK (unsigned by default):
   ```bash
   ./gradlew assembleRelease
   ```

### Build in Android Studio

1. Open the repository root folder (containing `settings.gradle.kts`) in Android Studio.
2. Allow Gradle to sync and install **Android SDK Platform 36** if prompted.
3. Choose **Build > Build Bundle(s) / APK(s) > Build APK(s)** or run directly on a connected device/emulator.

---

## Installation Instructions

### Install from GitHub Releases (Debug APK)

Download the prebuilt debug APK (`TypeLoop-v1.0.0-debug.apk`) from the [Releases](https://github.com/samdavi-ai/TypeLoop/releases) page on your Android device (Android 8.0 / API 26 or higher) and open it to install.

### Install via ADB

```bash
./gradlew installDebug
```

Or install the built APK directly:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Sideload a Local Build

Transfer `app/build/outputs/apk/debug/app-debug.apk` to your Android device (Android 8.0 / API 26 or higher) and open it to install.

---

## Usage Instructions

1. Launch **TypeLoop** on your Android device.
2. On the **Console** tab, tap **Enable TypeLoop keyboard** and toggle on **Universal Android Keyboard** (`TypeLoop`) in Android's on-screen keyboard settings.
3. Return to TypeLoop and tap **Choose TypeLoop keyboard** to select it as the active input method.
4. *(Optional)* Adjust chunks per cycle, typing/erasing delays, and chunk lengths, then tap **Save settings**. Customize colors, themes, and effects in the **Appearance** and **Effects** tabs.
5. Open any compatible app, tap an **empty** standard text field, and press **Start** on the TypeLoop keyboard panel.
6. Use **Pause / Resume** to hold mid-cycle or **Stop** to erase TypeLoop's generated text and return to idle. Tap **Switch keyboard** at any time to revert to your normal keyboard.

### Safety & Limitations
- **Empty field required**: TypeLoop will not start if any text or selection is already present in the target field.
- **Excluded fields**: Password fields (`TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD`), non-text inputs (such as number-only fields), and fields marked with `IME_FLAG_NO_PERSONALIZED_LEARNING` are blocked.
- **Unexpected changes**: If focus moves, the keyboard hides, the cursor shifts, or the target app rejects input updates, TypeLoop aborts immediately without deleting remaining text so unrelated text is never affected.
- **Platform & app behavior**: Typing indicator behavior (such as whether `"typing…"` is displayed, how quickly it expires, and whether third-party keyboards are allowed) depends on the messaging platform and host application.

---

## Project Structure

```text
TypeLoop/
├── .gitignore
├── README.md
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts
├── gradlew
├── gradlew.bat
├── gradle/
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/typeloop/app/
        │   │   ├── AppearancePages.kt          # Appearance & Effects Studio UI pages
        │   │   ├── AppearanceSettings.kt       # Themes, visual presets, and effect definitions
        │   │   ├── ConsolePage.kt              # Setup controls, live preview, and cycle settings UI
        │   │   ├── EditorFieldPolicy.kt        # Field compatibility & sensitive-input filter
        │   │   ├── KeyboardVisuals.kt          # Custom IME panel UI, waveform, progress & controls
        │   │   ├── LocalPreview.kt             # In-app animated local typing demo view
        │   │   ├── MainActivity.kt             # Host activity, navigation chrome, dialogs & edge-to-edge
        │   │   ├── RandomTextGenerator.kt      # Alphanumeric chunk generator & cycle progress tracker
        │   │   ├── TypeLoopBranding.kt         # Vector infinity/cursor mark & animated launch splash
        │   │   ├── TypeLoopImeService.kt       # InputMethodService lifecycle & safe typing/erasing loop
        │   │   ├── TypeLoopSettings.kt         # SharedPreferences config & legacy migration
        │   │   ├── TypingSessionState.kt       # Typing session state machine (IDLE/TYPING/PAUSED/ERASING)
        │   │   ├── VisualEffects.kt            # Custom Canvas shader & particle effect renderer
        │   │   └── VisualUi.kt                 # Shared theming, glass cards, vector icons & contrast helpers
        │   └── res/
        │       ├── anim/                       # Dialog enter/exit animations
        │       ├── drawable/                   # Adaptive launcher icon layers
        │       ├── mipmap-anydpi-v26/          # Adaptive launcher icon
        │       ├── mipmap-anydpi-v33/          # Monochrome launcher icon support
        │       ├── values/                     # Strings & base Material theme styles
        │       ├── values-v31/                 # Android 12+ splash screen theme attributes
        │       └── xml/                        # IME metadata (method.xml)
        └── test/
            └── java/com/typeloop/app/
                ├── EditorFieldPolicyTest.kt    # Unit tests for text field compatibility policy
                ├── TypeLoopCycleTest.kt        # Unit tests for cycle progression & state machine
                └── TypeLoopSettingsMigrationTest.kt # Unit tests for settings migration
```
