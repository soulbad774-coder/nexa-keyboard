# NEXA Keyboard

Privacy-first multilingual offline and hybrid AI Android keyboard.

## Current implementation

This repository is now an Android application project. The first foundation stage provides:
- A launchable Android app with no login or signup.
- A real Android Input Method Service (IME).
- Basic QWERTY text input and editor action handling.
- An Offline build flavor with no INTERNET permission.
- A Hybrid build flavor that adds INTERNET permission for future opt-in cloud features.
- Keyboard height adjustment in app settings and a draggable resize handle on the keyboard.

The toolbar currently exposes planned feature entry points. Clipboard management, emoji browser, language packs, prediction, AI providers and translation are not implemented yet; see the roadmap. They must not be considered functional until implemented and tested.

## Build

Requires JDK 17, Android SDK 35 and Gradle 8.9.

```bash
gradle assembleOfflineDebug assembleHybridDebug
```

APK outputs:
- `app/build/outputs/apk/offline/debug/`
- `app/build/outputs/apk/hybrid/debug/`

GitHub Actions builds both variants on pushes to `main`. Download the `nexa-keyboard-apks` artifact from the Actions run after a successful build.

## Install and enable

1. Install the Offline or Hybrid APK.
2. Open NEXA Keyboard.
3. Tap **Enable NEXA Keyboard** and enable it in Android system settings.
4. Return to NEXA and tap **Choose NEXA Keyboard**.
5. Select NEXA Keyboard from the input method picker.

## Privacy

The Offline flavor has no INTERNET permission. The Hybrid flavor currently has INTERNET permission but does not yet make network requests. No sign-in or account is required.

## Roadmap

See `docs/ROADMAP.md` for the full staged feature set and implementation status.
