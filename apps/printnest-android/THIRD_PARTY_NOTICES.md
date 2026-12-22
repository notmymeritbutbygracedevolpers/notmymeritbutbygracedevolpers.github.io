# Open-source parts of PrintNest

The full licence texts are in `feature/settings/src/main/assets/licences` and inside the app under Settings, Open-source licences.

| Part | Version | Licence |
|---|---|---|
| AndroidX: Core, Activity, Lifecycle, Navigation, Room, DataStore, ExifInterface, SplashScreen, Compose with Material 3 | see `gradle/libs.versions.toml` | Apache 2.0 |
| Kotlin standard library, kotlinx.coroutines | 2.4.21, 1.11.0 | Apache 2.0 |
| Dagger Hilt | 2.61 | Apache 2.0 |
| PdfBox-Android, by Tom Roush, based on Apache PDFBox | 2.0.27.0 | Apache 2.0 |
| Bouncy Castle, used by PdfBox-Android for locked files | as required by PdfBox-Android | Bouncy Castle Licence (MIT style) |
| ZXing core, for QR codes and barcodes | 3.6.0 | Apache 2.0 |
| ML Kit document scanner, by Google | 16.0.0 | Not open source. ML Kit Terms of Service: https://developers.google.com/ml-kit/terms. Its usage logging is switched off in PrintNest |
| Material Symbols icons, by Google | shapes copied as vector drawings | Apache 2.0 |
| Bricolage Grotesque typeface, by the Bricolage Grotesque Project Authors | 2022 | SIL Open Font License 1.1 |

Only used while building and testing, not part of the app: JUnit 4 (EPL 1.0), AndroidX Test and Espresso (Apache 2.0), UI Automator (Apache 2.0), detekt (Apache 2.0), CUPS `ippeveprinter` (Apache 2.0).

All illustrations, the app icon, layouts, templates and texts were made for PrintNest. Nothing was taken from other printing apps.
