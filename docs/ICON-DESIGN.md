# NEXA Keyboard launcher icon

The Android adaptive icon is defined by:

- `app/src/main/res/drawable/ic_launcher_foreground.xml`
- `app/src/main/res/drawable/ic_launcher_background.xml`
- `app/src/main/res/mipmap-anydpi/ic_launcher.xml` (legacy vector fallback)
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`

The foreground is a clean vector keycap with an N monogram and small neural-spark accents. The background is a midnight indigo gradient. For a future high-resolution raster artwork, use this prompt:

> Premium Android adaptive app icon for “NEXA Keyboard”, a refined translucent glass keycap with a beautifully integrated fluid letter N, delicate human-touch neural spark and a tiny luminous pulse, soft teal-to-indigo-to-violet ambient gradient, deep midnight obsidian background, elegant layered glass depth, crisp specular highlights, subtle soft glow, modern human-warm character, strong silhouette readable at 48 px, centered composition, generous adaptive-icon safe-zone, no text except the single N, no mockup, no border, square 1:1.

If replacing the vector with a PNG, export a foreground image with transparent background and keep all important artwork inside the central adaptive-icon safe zone. Keep the adaptive icon XML files and replace only the referenced foreground drawable after converting the image to Android density resources.
