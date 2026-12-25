# NEXA Keyboard

One combined Android APK: local/offline typing foundation plus optional provider-backed online translation. No account or signup.

## Implemented in source

- Single combined APK build; one application variant.
- Launchable app with IME enable/select instructions and a test field.
- Basic English QWERTY keyboard, shift, symbols, backspace, editor action, emoji panel, clipboard paste and adjustable height and width, plus left/center/right one-handed alignment.
- Offline starter language-pack manager with install/remove controls for bundled English (India) and Roman Hinglish suggestion dictionaries. Packs are local word lists, not translation models.
- Local clipboard history (up to 500 entries), search, pin/unpin and seven-day expiry for unpinned items; captured only while the keyboard is visible with sensitive-pattern filtering.
- Light, Dark, AMOLED, Ocean and iOS keyboard themes selectable in settings; app System appearance follows Android night mode.
- Basic script-mapped Hindi Devanagari, Kashmiri Devanagari, Kashmiri Arabic, Urdu Arabic and Punjabi Gurmukhi key output; these are simple phonetic mappings, not standards-compliant full language keyboard layouts.
- Optional double-space period insertion with sentence capitalization.
- AI Writing Studio with provider-backed grammar correction, natural rewrite, concise rewrite, professional/friendly tone, smart reply, summary, Hinglish translation and custom prompt. Results can be copied; online consent and a configured provider are required.
- Optional provider-backed selected-text translation to Hinglish. The source language can be selected as English or Kashmiri. Only the provider's Hinglish result is inserted.
- Gemini and OpenAI-compatible providers (including compatible GPT/Grok endpoints) with configurable endpoint and model.
- API key encrypted at rest using Android Keystore AES-GCM.
- Online translation requires a separate user consent toggle and an explicit tap on Translate. Password/private fields are blocked.
- Optional local typing personalization stores word counts and short two-word context patterns only, never complete messages; suggestions use locally learned next-word patterns and can be cleared. The top 30 learned words are also passed as vocabulary hints to a translation request after the user explicitly selects text and taps Translate; they are used only to guide wording, never to override meaning. Learning is off by default and excludes sensitive editor types.

## Limitations — not complete

- Kashmiri translation quality depends on the selected remote model; it has not been validated by Kashmiri native speakers. There is no bundled verified Kashmiri offline model or dictionary.
- Offline mode keeps keyboard typing functional but does not currently provide full offline English/Kashmiri translation.
- No standards-compliant full multilingual keyboard layouts, advanced predictive autocorrect engine, swipe typing, voice typing, floating mode or bundled offline translation model yet.
- Provider credentials are encrypted on-device, but any API key used by a client app can still be extracted by a sufficiently capable attacker from a compromised device/runtime. A private backend is safer for production.

## Build

Requires JDK 17, Android SDK 35 and Gradle 8.9.

```bash
gradle assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions uploads one artifact named `nexa-keyboard-combined-apk`.

## Setup

1. Install the APK and open NEXA Keyboard.
2. Enable NEXA in Android keyboard settings, then choose it in the input-method picker.
3. In NEXA settings choose provider, endpoint, model and API key.
4. Enable online translation consent.
5. Select source language (English or Kashmiri), select text in an app, then tap the keyboard's ⇄ Translate button.

For Gemini use an endpoint containing `{model}`, for example:
`https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`

For GPT/Grok/custom OpenAI-compatible services use that provider's chat-completions endpoint and a supported model name.

## Privacy

Basic typing remains local. Translation sends only selected text after the user enables consent and taps Translate. The API key is stored encrypted with Android Keystore. Local word learning is opt-in, stores word counts and adjacent-word frequency pairs only (not messages), and avoids password/email/URI and no-personalized-learning fields. Clear learned words at any time in app settings.


## AI provider setup (v0.25.0)

AI setup is simplified to three choices: provider, API key, and a model picker populated from the models exposed to that API key. Gemini models are loaded from Google's `models.list` API and filtered to models supporting `generateContent`; OpenAI and Grok chat model IDs are loaded from their provider model-list endpoints. API endpoints are selected internally and are no longer editable in the setup screen. Model availability and inference capacity remain controlled by each provider and account.


## Keyboard UX refresh (v0.26.0)

- Gboard-inspired compact toolbar with emoji moved to the bottom row.
- Removed the extra cursor-selection row; hold and slide across the spacebar to move the caret.
- Backspace repeats while held.
- Keyboard height resize scales key rows to use more of the available keyboard area.
- In-keyboard AI writing panel and quick controls for provider setup, theme, height and typing layout.
- Swipe-path capture with a lightweight offline dictionary-based glide decoder. Accuracy is not equivalent to a trained Gboard neural decoder.

Clipboard history remains local (up to 500 items), with sensitive-text filtering, text search, pinning, expiry, and screenshot/image capture from compatible Android clipboard URI items. Screenshot images are stored privately on-device (maximum 8 MB each), previewable and deletable from the keyboard.
