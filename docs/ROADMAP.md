# NEXA Keyboard Development Roadmap

## Phase 1 — Functional foundation

- [x] Launchable app; no sign-in or signup
- [x] Android InputMethodService registration
- [x] Basic English QWERTY text insertion
- [x] Shift, symbols, backspace and editor action key
- [x] Quick emoji insertion panel
- [x] Explicit user-triggered system clipboard paste
- [x] Adjustable keyboard height and draggable resize handle
- [x] Number-row preference
- [x] Password-field detection; no typing-learning persistence
- [x] Offline and Hybrid product flavors
- [ ] Verify both APK builds and install on physical Android devices
- [ ] Accessibility, landscape and small-screen polish

## Phase 2 — Language engine

- [ ] English → Hinglish and Kashmiri → Hinglish translation; show/insert only Hinglish output
- [ ] English, Hindi and Hinglish typing
- [x] One combined APK; no separate Offline/Hybrid product flavors
- [x] Selected-text online translation pipeline: English/Kashmiri source selector, Hinglish-only Roman output, Gemini/OpenAI-compatible endpoint support
- [x] API key encryption with Android Keystore; online translation requires explicit consent
- [x] Opt-in on-device word-frequency learning and local word suggestions; no message history stored
- [ ] Kashmiri Arabic-based, Devanagari and Roman modes
- [ ] Kashmiri-specific Unicode characters and native-speaker-validated data
- [ ] Urdu, Arabic, Punjabi, Bengali, Marathi, Gujarati, Tamil, Telugu, Malayalam, French, Spanish, German and Russian packs
- [ ] Modular offline dictionaries, transliteration and script conversion where reliable
- [x] Basic offline starter-pack install/remove management for English (India) and Roman Hinglish word suggestions
- [ ] Downloadable language packs with verified updates and full dictionary data

## Phase 3 — Typing intelligence

- [x] Basic local word suggestions and opt-in adjacent-word / two-word-context next-word learning
- [ ] Advanced context-aware next-word ranking and model-backed suggestions
- [x] Conservative offline typo corrections and personal dictionary
- [ ] Advanced autocorrect engine
- [ ] Multi-word context ranking, phrase completion and shortcuts
- [ ] Double-space punctuation and capitalization
- [ ] Cursor movement and selection assistance
- [x] Adjustable width and left/center/right one-handed alignment
- [ ] Floating keyboard
- [ ] Swipe typing feasibility evaluation

## Phase 4 — Appearance and ergonomics

- [ ] Gboard-inspired refined key geometry and adaptive row sizing
- [x] Light, Dark, AMOLED, Ocean and iOS keyboard themes; app System appearance follows Android night mode
- [ ] Custom colors, fonts, key shapes, borders and shadows
- [ ] Custom colors, fonts, key shapes, borders and shadows
- [ ] Background image through Android Photo Picker
- [x] Width, height and spacing controls
- [x] Sound and vibration controls

## Phase 5 — Clipboard and privacy

- [x] Local clipboard history (up to 500 entries)
- [x] Search, pin, expiry and clear controls
- [x] Context-aware OTP, password, email and payment-card filtering
- [x] Incognito mode (disables personalized suggestions, learning, clipboard capture and AI/translation handoff)
- [ ] Strict password-field and sensitive-editor behavior
- [ ] Respect Android clipboard access and background restrictions

## Phase 6 — AI and translation

- [x] Local opt-in word and context learning with disable/reset controls; private fields excluded
- [x] AI Writing Studio with arbitrary custom prompts
- [x] Grammar, rewrite, tone and smart replies
- [ ] Natural translation and supported offline phrase packs
- [ ] Asynchronous requests and offline fallback
- [x] Explicit consent before sending selected text to a provider

## Phase 7 — Provider manager

- [ ] Gemini, OpenAI, xAI and custom compatible endpoints
- [ ] Multiple providers, model selection and priority
- [ ] Android Keystore-backed credential protection
- [ ] Connection tests, status and safe error messages
- [ ] Never commit keys or log typed text/credentials

## Phase 8 — Offline intelligence

- [ ] Efficient local prediction models
- [ ] Offline English/Kashmiri-to-Hinglish translation model or verified phrase packs
- [ ] Quantized on-device models only where useful
- [ ] Local templates and supported grammar/translation
- [ ] Measure memory, startup and battery costs on budget devices

## Phase 9 — Release

- [ ] Automated unit and instrumentation tests
- [ ] Physical-device compatibility testing
- [ ] Security and privacy review
- [ ] Performance profiling
- [ ] Signed single combined release APK (offline-first with optional online services)
- [ ] Installation, provider setup and release documentation

## Non-negotiable product requirements

- No account, sign-in or signup.
- Offline APK must not declare INTERNET permission.
- Hybrid online processing is opt-in and clearly disclosed.
- No fake AI or fake feature-completion claims.
- No hardcoded API credentials.
- Keyboard input must remain responsive if network services fail.
- Kashmiri must use validated Kashmiri data, not an Urdu dictionary relabeled as Kashmiri.
