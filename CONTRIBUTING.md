# Contributing to NameShare

Thanks for helping out! Bug reports, ideas and pull requests are all welcome.

## What you need

- **Android Studio** (a recent version), or **JDK 17+** with the Android SDK for API 37. Gradle downloads the JDK it builds with.
- **An Android 10+ phone with NFC and HCE** (host card emulation). Emulators can't do NFC.
- **A second phone** to test real taps.

## Build and test

```powershell
git clone https://github.com/gin496/NameShare.git
cd NameShare
.\gradlew.bat testDebugUnitTest assembleDebug
```

On macOS or Linux, use `./gradlew testDebugUnitTest assembleDebug`.

If Gradle can't find your SDK, open the project once in Android Studio, or set `ANDROID_HOME`.

## Install on your phone

```powershell
adb install -r --user 0 app/build/outputs/apk/debug/app-debug.apk
```

To watch a tap happen:

```powershell
adb logcat -s NFC_HCE NFC_NEARBY NFC_READER
```

## Where things live

Everything is under `app/src/main/java/com/example/nameshareapp/`.

| Package | What's inside |
| --- | --- |
| `data/` | Card models, saved cards and settings (DataStore), photo storage |
| `nfc/` | Card emulation, Type 4 Tag commands, vCard and NDEF encoding, tag reading, Nearby photo transfer |
| `ui/` | Compose screens, shared components and theme |

Unit tests are in `app/src/test/`.

## Opening a pull request

1. Fork the repo and branch from `main`.
2. Keep each pull request to one change, and add or update tests when behavior changes.
3. Run `testDebugUnitTest assembleDebug` and make sure it passes.
4. Describe what changed. Add screenshots (dark and light) for UI changes.
5. For anything in `nfc/`, say which two phones you tested a real tap with.

### Please don't change the AID by accident

`D2760000850101` is the standard NFC Forum ID that phones look for when they read a Type 4 Tag. If it changes, other phones stop recognizing NameShare. It appears in `app/src/main/res/xml/apduservice.xml` and `Type4TagApduHandler.kt`, and both must match. If your change really needs to touch it, explain why in the pull request.

### Keep personal data out

Use made-up names, `example.com` addresses and placeholder phone numbers in code, tests, logs and screenshots.

## License

By contributing, you agree that your work is released under the [GNU AGPL v3](LICENSE), with the additional permission in [NOTICE](NOTICE).
