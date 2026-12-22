# PrintNest

A free Android app that prints, scans and prepares documents. No ads, no account, no tracking, no server.

| | |
|---|---|
| Works on | Android 8.0 (API 26) and newer, phones and tablets |
| Download | [Latest release](https://github.com/notmymeritbutbygracedevolpers/notmymeritbutbygracedevolpers.github.io/releases/tag/printnest-android) |
| How to use it | [USER_GUIDE.md](USER_GUIDE.md) |
| How it is built | [ARCHITECTURE_AND_SPEC.md](ARCHITECTURE_AND_SPEC.md) |
| What was tested | [TEST_REPORT.md](TEST_REPORT.md) |
| Privacy | [PRIVACY.md](PRIVACY.md) |
| Open-source parts | [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) |

<p>
<img src="docs/screenshots/home.webp" width="24%" alt="Home screen with a connected printer">
<img src="docs/screenshots/create.webp" width="24%" alt="Templates on the Create screen">
<img src="docs/screenshots/preview.webp" width="24%" alt="Preview of a Word file with print settings">
<img src="docs/screenshots/home-dark.webp" width="24%" alt="Home screen in the dark look">
</p>

## What it does

**Print** photos, PDF, Word, Excel, PowerPoint, text, CSV, Markdown, HTML and web pages. The preview uses the same drawing code as the printer, so both always agree. Copies, page ranges, two-sided, colour, quality, tray, margins, scaling, 1 to 16 pages per sheet, booklets, posters, and only the options that your printer supports.

**Connect** over Wi-Fi and network (IPP, secure IPP, port 9100, LPD), Bluetooth, Bluetooth LE, USB cable and Wi-Fi Direct. Printers are found automatically, by a search of the network, or by typing an address.

**Scan** with the camera (edge detection, straightening, four filters, text on the page) or from an all-in-one printer on the network.

**Create** passport photos, ID card copies, collages, business cards, calendars, labels with QR codes and barcodes, postcards, lined paper, banners and contact lists, all at true size.

**PDF tools**: join, split, reorder, turn, watermark, number, shrink and unlock (when you know the password).

**From other apps**: use the Share menu, or choose PrintNest in the Print dialog of Chrome, Gmail or Gallery.

## Install

1. Open the release page on your phone and download `printnest.apk`.
2. Open the file. If Android asks, allow your browser to install apps.
3. Start PrintNest and tap **Add a printer**.

## Build it yourself

You need JDK 21 and the Android SDK (platform 37.1).

```
./gradlew assembleDebug                                   # test build
./gradlew test testDebugUnitTest lintDebug detekt         # all checks
./gradlew assembleRelease                                 # small, optimised build
```

GitHub Actions does the same on every push, then runs the app on Android 8, 14 and 16 against virtual printers. See `.github/workflows/printnest-apk.yml` in the root of this repository.

### Sign with your own key

Without a key of your own, the release is signed with the shared test key of this repository. That is fine for installing the app yourself, but Google Play does not accept it, and anybody could sign an update with it. To use your own key:

```
keytool -genkeypair -v -keystore printnest.jks -alias printnest -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 printnest.jks
```

Use the same password for the store and the key. Then add these three repository secrets under Settings, Secrets and variables, Actions: `KEYSTORE_BASE64` (the output of the second command), `KEYSTORE_PASSWORD` and `KEY_ALIAS` (`printnest`). Keep the `.jks` file safe. Phones that already have the test build must uninstall it once.

## Licence

No licence has been chosen for PrintNest's own code yet, so all rights stay with the owner of this repository.
