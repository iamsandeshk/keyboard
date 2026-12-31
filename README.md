# keyboard

GlowKeys, an Android keyboard in Kotlin and Jetpack Compose.

**Status: theme preview.** The app currently shows the themes only. It is not yet a keyboard you can enable.

## Build

Needs JDK 17 or newer and the Android SDK (platform 37.2, build tools 36.0.0). Put the SDK path in `local.properties` as `sdk.dir=...`.

    ./gradlew testDebugUnitTest assembleDebug

- APK: `app/build/outputs/apk/debug/app-debug.apk`
- Theme images: `app/build/previews/`

Install with `adb install -r app/build/outputs/apk/debug/app-debug.apk`, then open GlowKeys.
