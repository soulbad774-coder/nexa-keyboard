# NEXA Keyboard Manual Test Checklist

Run these checks on a physical Android device after installing a debug APK.

## Installation and activation
- [ ] App launches from the launcher.
- [ ] No sign-in or signup is requested.
- [ ] Enable NEXA from Android keyboard settings.
- [ ] Select NEXA from the input method picker.
- [ ] Confirm keyboard appears in a text field.

## Foundation typing
- [ ] Type all three QWERTY rows.
- [ ] Shift changes letter case.
- [ ] ?123 opens symbols and ABC returns to letters.
- [ ] Backspace deletes one character and selected text.
- [ ] Enter performs the editor action or inserts a newline.
- [ ] Emoji panel inserts a selected emoji.
- [ ] Clipboard toolbar pastes current system clipboard content only after a tap.
- [ ] Number row preference persists after app restart.
- [ ] Height slider and on-keyboard drag handle persist the selected height.
- [ ] Spacebar tap inserts one space; horizontal/vertical gesture opens the system IME picker.

## Privacy and variants
- [ ] Password fields display private-field status.
- [ ] No text-learning or typed-text storage is implemented in this foundation.
- [ ] Inspect merged Offline manifest: INTERNET permission must be absent.
- [ ] Inspect merged Hybrid manifest: INTERNET permission is present.
- [ ] Verify neither variant sends network requests in this stage.

## Known limitations
- This stage has not yet been validated on an emulator or physical device.
- Clipboard history is not implemented; only explicit paste is available.
- Translation and AI are informational placeholders and do not process text.
- Language packs, transliteration, prediction and autocorrect are not implemented.
- Build success must be confirmed by CI before distributing an APK.
