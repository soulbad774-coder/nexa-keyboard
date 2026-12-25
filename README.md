# NEXA Keyboard

Privacy-first multilingual offline and hybrid AI Android keyboard.

## Current implementation — Phase 1 foundation

- Launchable Android app; no login, signup or account.
- Real Android Input Method Service (IME) registration.
- Basic English QWERTY input, shift, symbols, backspace and editor action keys.
- Emoji quick panel with direct insertion.
- Explicit clipboard paste from the system clipboard (not background clipboard monitoring or history).
- Keyboard height setting and draggable resize handle.
- Number-row preference.
- Password-field detection and no-learning behavior (the foundation currently has no typing-learning database).
- Offline and Hybrid build flavors.

The Translate and AI toolbar actions currently explain that those features are not available yet; they do not send text anywhere. Prediction, autocorrect, language packs, Kashmiri typing, clipboard history, themes and AI are future stages.

## Build

Requires JDK 17, Android SDK 35 and Gradle 8.9.

```bash
gradle assembleOfflineDebug assembleHybridDebug
```

APK outputs:
- `app/build/outputs/apk/offline/debug/`
- `app/build/outputs/apk/hybrid/debug/`

GitHub Actions is configured to build both variants on pushes to `main`. A successful run publishes the `nexa-keyboard-apks` artifact. A build has not yet been confirmed successful.

## Install and enable

1. Install the Offline or Hybrid APK.
2. Open NEXA Keyboard.
3. Tap **Enable NEXA Keyboard** and enable it in Android system settings.
4. Return to NEXA and tap **Choose NEXA Keyboard**.
5. Select NEXA Keyboard from the input method picker.
6. Use the test field in the app to verify typing.

## Privacy

The Offline flavor has no INTERNET permission. The Hybrid flavor has INTERNET permission for future user-enabled online services, but this foundation build makes no network requests. No sign-in or account is required. Clipboard access occurs only when the user taps the clipboard toolbar action.

## Roadmap and testing

- `docs/ROADMAP.md` — full staged feature plan and current status.
- `docs/TESTING.md` — manual device test checklist and known limitations.
