# GlowKeys

An Android keyboard in Kotlin and Jetpack Compose. Works offline: it has no internet permission.

## What it does

- **Typing (English):** suggestions, next words, autocorrect with undo, letter popups, long-press accents, emoji, number pads, space-bar cursor control, slide on delete to remove words
- **Themes:** fifteen (3D, neon, glass and flat), with a custom accent colour, key height, key borders, number row and one-handed mode
- **Tools:** calculator, inline sums (`12*4=`), unit and currency converter with your own rates, clipboard shelf, text shortcuts (`;date`), notes, text editing pad
- **Privacy:** learns nothing and stores no clipboard in password or no-learning fields; learned words can be erased

Not built yet: swipe typing, Kannada, Hindi and transliteration, voice input, AI rewrite.

## Build

Needs JDK 17 or newer and the Android SDK (platform 37.2, build tools 36.0.0). Put the SDK path in `local.properties` as `sdk.dir=...`.

    ./gradlew testDebugUnitTest assembleDebug

- APK: `app/build/outputs/apk/debug/app-debug.apk`
- Theme images written by the tests: `app/build/previews/`

## Install

1. `adb install -r app/build/outputs/apk/debug/app-debug.apk`, or open the APK on the phone
2. Open GlowKeys and follow the two setup steps on Home

## Licences

The English word list and word pairs come from SymSpell (MIT). The licence is in `app/src/main/assets/dict/LICENSE-symspell.txt`. To rebuild them, see `tools/build_dictionary.py`.
