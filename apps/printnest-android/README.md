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
<img src="docs/screenshots/home.webp" width="24%" alt="Home screen with an Epson L3150 that is ready on the USB cable">
<img src="docs/screenshots/photos-other.webp" width="24%" alt="Four photos on one page with nothing cut off">
<img src="docs/screenshots/photos-by-hand.webp" width="24%" alt="Moving and sizing a photo by hand">
<img src="docs/screenshots/crop.webp" width="24%" alt="Cropping a photo">
</p>
<p>
<img src="docs/screenshots/files.webp" width="24%" alt="The newest files of a connected folder">
<img src="docs/screenshots/preview.webp" width="24%" alt="Preview of a PDF with print settings">
<img src="docs/screenshots/create.webp" width="24%" alt="Templates on the Create screen">
<img src="docs/screenshots/home-dark.webp" width="24%" alt="Home screen in the dark look">
</p>

## What it does

**Print over a USB cable**, without Wi-Fi and without a computer. Plug the printer in with an OTG adapter, allow it once, and it is ready. Next time it connects by itself. When the paper runs out, the job waits and goes on.

**Built-in driver for 586 Epson inkjets** such as the L3150, L3110, L805 and ET-2720. Laser printers that understand PCL 5 or PostScript, printers with IPP, and receipt and label printers work as well.

**Photo pages**: several photos next to each other with nothing cut off, in arrangements that fill the paper. Choose the gaps and the margin, or move, size and turn each photo by hand, with lines that show the edges of the page. Crop, straighten, colours, filters, frames and text.

**Quick files**: the newest downloads, recent files with small pictures, and the newest files of folders you connect, such as WhatsApp documents.

**Print** photos, PDF, Word, Excel, PowerPoint, text, CSV, Markdown, HTML and web pages. The preview uses the same drawing code as the printer, also on the full screen, so both always agree. Copies, page ranges, two-sided, colour, paper type, quality, tray, margins, scaling, 1 to 16 pages per sheet, booklets, posters, and only the options that your printer supports.

**Connect** over a USB cable, Wi-Fi and network (IPP, secure IPP, port 9100, LPD), Bluetooth, Bluetooth LE and Wi-Fi Direct. Printers are found automatically, by a search of the network, or by typing an address.

**Scan** with the camera (edge detection, straightening, four filters, text on the page) or from an all-in-one printer on the network.

**Create** passport photos, ID card copies, photo pages, business cards, calendars, labels with QR codes and barcodes, postcards, lined paper, banners and contact lists, all at true size.

**PDF tools**: join, split, reorder, turn, watermark, number, shrink and unlock (when you know the password).

**From other apps**: share files, words or web links to PrintNest, or choose PrintNest in the Print dialog of Chrome, Gmail or Gallery.

## Install

1. Open the release page on your phone and download `printnest.apk`.
2. Open the file. If Android asks, allow your browser to install apps.
3. Start PrintNest. Plug in your printer, or tap **Add a printer** for Wi-Fi and Bluetooth.

## Build it yourself

You need JDK 21 and the Android SDK (platform 37.1).

```
./gradlew assembleDebug                                   # test build
./gradlew test testDebugUnitTest lintDebug detekt         # all checks
./gradlew assembleRelease                                 # small, optimised build
```

GitHub Actions does the same on every push, then runs the app on Android 8, 11, 13, 14 and 16 against virtual printers. One of them is a virtual Epson L3150 on the USB port. See `.github/workflows/printnest-apk.yml` in the root of this repository.

### Sign with your own key

Without a key of your own, the release is signed with the shared test key of this repository. That is fine for installing the app yourself, but Google Play does not accept it, and anybody could sign an update with it. To use your own key:

```
keytool -genkeypair -v -keystore printnest.jks -alias printnest -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 printnest.jks
```

Use the same password for the store and the key. Then add these three repository secrets under Settings, Secrets and variables, Actions: `KEYSTORE_BASE64` (the output of the second command), `KEYSTORE_PASSWORD` and `KEY_ALIAS` (`printnest`). Keep the `.jks` file safe. Phones that already have the test build must uninstall it once.

## Licence

No licence has been chosen for PrintNest's own code yet, so all rights stay with the owner of this repository.
