<p align="center">
  <img src="docs/logo.svg" width="112" alt="NameShare logo" />
</p>

<h1 align="center">NameShare</h1>

<p align="center">
  <strong>Tap-to-share contacts & social links for Android 10+; no Quick Share, no internet, no app needed on the receiving phone.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+" />
  <img src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-AGPL_v3-blue" alt="GNU AGPL v3 License" /></a>
  <img src="https://img.shields.io/badge/Version-3.0-informational" alt="Version 3.0" />
</p>

<p align="center">
  <img src="docs/screenshots/my-cards-dark.png" width="200" alt="My Cards in dark mode" />
  <img src="docs/screenshots/tap-share.png" width="200" alt="Ready to Share sheet" />
  <img src="docs/screenshots/create-card-dark.png" width="200" alt="New Card editor in dark mode" />
  <img src="docs/screenshots/nfc-status-dark.png" width="200" alt="NFC Status in dark mode" />
</p>

<details>
<summary><strong>See it in light mode</strong></summary>
<p align="center">
  <img src="docs/screenshots/my-cards-light.png" width="200" alt="My Cards in light mode" />
  <img src="docs/screenshots/create-card-light.png" width="200" alt="New Card editor in light mode" />
  <img src="docs/screenshots/nfc-status-light.png" width="200" alt="NFC Status in light mode" />
</p>
</details>

## Try it

1. **[Download the APK from Releases](https://github.com/gin496/NameShare/releases)** and install it.
2. Make a card with your contact details, or a single link such as your Instagram.
3. Hold your phone back to back with another unlocked phone.

## Why NameShare?

| | **NameShare** | Google Tap to Share | Apple NameDrop |
| --- | --- | --- | --- |
| **You need** | Android 10+ with NFC | Android 17+ on a supported phone | iOS 17.1+ |
| **They need** | An unlocked phone with NFC | Android 17+ on a supported phone | iOS 17.1+ |
| **Works without internet** | Yes | Yes, phone to phone | Yes, phone to phone |
| **They need no extra app** | Yes | Yes, built in | Yes, built in |
| **Contact cards** | To Android | Android to Android | iPhone to iPhone |
| **Social link cards** | To Android and iPhone | No Android-to-iPhone taps | No iPhone-to-Android taps |

**Sharing to an iPhone?** Use a link card. iPhone XS and later open link tags without an app, but they don't open contact cards this way. Opening the link itself still needs a connection.

<sub>Checked December 2026. Sources: [Tap to Share](https://www.androidauthority.com/android-tap-to-share-explained-3742731/), [NameDrop](https://support.apple.com/guide/personal-safety/ips97e16d3b1/web), [iPhone tag reading](https://developer.apple.com/documentation/corenfc/adding-support-for-background-tag-reading).</sub>

## How it works

Your phone pretends to be an NFC tag, so the other phone reads it like any sticker or card.

- **NFC Type 4 Tag:** Android's host card emulation (HCE) makes your phone act as a standard NFC Forum Type 4 Tag.
- **Contact cards:** sent as vCard 3.0, which Android can open in Contacts. A small photo is included.
- **Link cards:** sent as an NDEF URI, the same format as a tap-to-open NFC sticker.
- **Sharper photos:** if both phones have NameShare, it upgrades the photo over Nearby Connections, directly between the phones.

NameShare doesn't request Android's internet permission. Your cards are saved on your phone.

## Build from source

```powershell
git clone https://github.com/gin496/NameShare.git
cd NameShare
.\gradlew.bat testDebugUnitTest assembleDebug
adb install -r --user 0 app/build/outputs/apk/debug/app-debug.apk
```

On macOS or Linux, use `./gradlew`. See [CONTRIBUTING.md](CONTRIBUTING.md) for setup and project layout.

## Contributing

Ideas, bug reports and pull requests are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md) or [open an issue](https://github.com/gin496/NameShare/issues/new/choose).

## License

[GNU AGPL v3](LICENSE) © 2026 Ahmed Faiaz

You can use, change and share NameShare, including commercially. If you distribute a version of it, or let people use a modified one over a network, you must offer those users its full source code under the same license.

[NOTICE](NOTICE) adds a permission for the Google Play services library that NameShare uses. The v3.0 release was published under the MIT License.

Made by **Ahmed Faiaz** · [GitHub](https://github.com/gin496) · [LinkedIn](https://www.linkedin.com/in/gin496/)
