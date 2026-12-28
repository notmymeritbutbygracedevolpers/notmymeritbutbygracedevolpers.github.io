# Open-source parts of PrintNest

The full licence texts are in `feature/settings/src/main/assets/licences` and inside the app under Settings, Open-source licences.

| Part | Version | Licence |
|---|---|---|
| AndroidX: Core, Activity, Lifecycle, Navigation, Room, DataStore, ExifInterface, SplashScreen, CameraX, Compose with Material 3 | see `gradle/libs.versions.toml` | Apache 2.0 |
| Kotlin standard library, kotlinx.coroutines | 2.4.21, 1.11.0 | Apache 2.0 |
| Dagger Hilt | 2.61 | Apache 2.0 |
| PdfBox-Android, by Tom Roush, based on Apache PDFBox | 2.0.27.0 | Apache 2.0 |
| Bouncy Castle, used by PdfBox-Android for locked files | as required by PdfBox-Android | Bouncy Castle Licence (MIT style) |
| ZXing core, for QR codes and barcodes | 3.6.0 | Apache 2.0 |
| ML Kit text recognition, by Google, inside the app | 16.0.1 | Not open source. ML Kit Terms of Service: https://developers.google.com/ml-kit/terms. Its usage logging is switched off in PrintNest |
| ML Kit selfie segmentation, by Google, inside the app, for taking the background out of photos | 16.0.0-beta6 | Not open source. ML Kit Terms of Service, as above |
| Material Symbols icons, by Google | shapes copied as vector drawings | Apache 2.0 |

**Typefaces**, all under the SIL Open Font License 1.1, with letters left out that the app does not need. The copyright lines are at the top of `ofl-1.1.txt`:

| Typeface | Used for |
|---|---|
| Bricolage Grotesque | The app itself |
| Inter | Policy covers, addresses, calendars |
| Anek Malayalam, Baloo Chettan 2, Chilanka, Gayathri, Manjari, Noto Serif Malayalam | Malayalam cards and calendars |
| Dyuthi, Karumbi, Keraleeyam, Rachana, Uroob, by Swathanthra Malayalam Computing, unchanged | Malayalam memorial cards |
| Cinzel, Great Vibes, Montserrat, Oswald | English cards and calendars |
| PrintNest Script and PrintNest Display, smaller versions of Dancing Script and Playfair Display, renamed as their licence asks | English cards and calendars |

The names and PIN codes of the post offices of Kerala are facts that India Post publishes.

**Epson printers and scanners.** PrintNest's driver for Epson inkjets is its own code. How the print data has to look, and which paper sizes and types each model takes, was learned from Epson's open-source driver for Linux, `epson-inkjet-printer-escpr` 1.7.17 (copyright Seiko Epson Corporation and AVASYS Corporation, GPL 2.0 or later), and from its printer descriptions. How the scanner is spoken to was learned from the open-source SANE project (backend `epsonds`, GPL 2.0 or later with an exception) by reading what it sends and expects. No code was copied from either. Epson is a trademark of Seiko Epson Corporation. PrintNest is not made or approved by Epson.

Only used while building and testing, not part of the app: JUnit 4 (EPL 1.0), AndroidX Test and Espresso (Apache 2.0), UI Automator (Apache 2.0), detekt (Apache 2.0), CUPS `ippeveprinter` (Apache 2.0).

**Frames, flowers and memorial things.** The pictures in `render/src/main/assets/real` were modelled and rendered for PrintNest with Blender. They are lit with panoramas of Poly Haven (https://polyhaven.com), which are in the public domain (CC0). None of them comes from Canva or another library of pictures.

All illustrations, the app icon, layouts, templates, ornaments and texts were made for PrintNest. Nothing was taken from other printing apps, card shops or design sites.
