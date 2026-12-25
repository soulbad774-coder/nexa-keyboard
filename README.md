# NEXA Keyboard

A single combined Android keyboard APK with a launcher app and an offline-first foundation. The same installation is intended to keep basic typing available without internet and use online services only when those features are implemented and explicitly enabled.

## Current implementation — foundation

- One combined APK build; no separate Offline and Hybrid variants.
- Launchable Android app; no login, signup or account.
- Real Android Input Method Service (IME) registration.
- Basic English QWERTY input, shift, symbols, backspace and editor action keys.
- Emoji quick panel with direct insertion.
- Explicit clipboard paste from the system clipboard.
- Keyboard height setting and draggable resize handle.
- Number-row preference.
- Password-field detection; no typing-learning database is currently implemented.
- Internet/network permissions are present for future optional online features.

## Important feature status

Translation, Kashmiri input, Hinglish generation, AI writing, daily-use personalization, provider/API-key settings, prediction, autocorrect and offline language models are **not implemented yet**. The Translate and AI toolbar actions are currently informational placeholders. This build does not yet perform real English-to-Hinglish or Kashmiri-to-Hinglish translation and does not upload typed text.

The requested translation behavior is specifically **English → Hinglish** and **Kashmiri → Hinglish**, with only the Hinglish result inserted/shown. Kashmiri support must use Kashmiri-validated language data rather than treating Urdu as Kashmiri. Personalization should be local and opt-in, exclude password/sensitive fields, and provide a clear reset/disable control.

## Build

Requires JDK 17, Android SDK 35 and Gradle 8.9.

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds and uploads one artifact named `nexa-keyboard-combined-apk` after pushes to `main`.

## Install and enable

1. Install the combined APK.
2. Open NEXA Keyboard from the app drawer.
3. Tap **Enable NEXA Keyboard** and enable it in Android system settings.
4. Return to NEXA and tap **Choose NEXA Keyboard**.
5. Select NEXA Keyboard from the input method picker.
6. Use the test field in the app to verify typing.

## Privacy and network behavior

This combined APK declares internet permission to support future online services. Basic keyboard input is local. Online AI/translation is not active in this foundation build. Before any future provider request, the app must clearly disclose what selected text is sent and obtain user consent. API keys must never be committed to the repository or logged.

## Roadmap and testing

- `docs/ROADMAP.md` — staged feature plan and current status.
- `docs/TESTING.md` — manual device test checklist and known limitations.
