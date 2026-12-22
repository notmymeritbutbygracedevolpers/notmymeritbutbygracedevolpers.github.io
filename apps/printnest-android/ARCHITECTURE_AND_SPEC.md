# PrintNest: architecture and specification

## 1. Decisions and reasons

The master prompt asked for six answers first. The project owner asked for a complete build without interruptions, so the options marked "default" were used.

| Question | Decision | Reason |
|---|---|---|
| Minimum Android | 8.0, API 26 | Default |
| Test printers | Virtual printers | Default. Nothing here was verified on real hardware |
| Office files | Built-in light renderer, plus hand-off of old formats | Default. Keeps the app small and files on the phone |
| Camera scanner | ML Kit document scanner, plus a photo route that works without Google Play services | Default, with a fallback so that no phone is left out |
| Look | Material 3 Expressive, light and dark, tonal cards | Default. Wallpaper colours are one of five themes |
| Distribution | Signed APK on GitHub Releases | Default |

Other decisions:

- **compileSdk 37.1, targetSdk 36.** Compose 1.13 needs the first. The second meets Google Play's rule of 31 August 2026 and avoids Android 17's new permission for local network access, which would block printer search until granted.
- **Everything becomes a PDF.** Photos, text, Office files, web pages and templates are all turned into one private PDF. Preview and print draw that PDF with the same code.
- **Bands, not whole pages.** Page images for printers are drawn about two million pixels at a time, so memory use does not depend on paper size or resolution.
- **Own IPP client.** Standard Android HTTP clients cannot run over USB. One small client works over TCP, TLS, USB and Wi-Fi Direct.
- **No WorkManager.** A print job is something the user started and wants now. A foreground service of type `connectedDevice` fits better.
- **Network scanning from all-in-one printers is included**, because the owner asked for all features. SMB printers are not.

## 2. Versions and licences

All versions are pinned in `gradle/libs.versions.toml`. They were read from the Maven repositories on 22 December 2026, not from memory. Licences are in `THIRD_PARTY_NOTICES.md`.

| Part | Version |
|---|---|
| Android Gradle Plugin / Gradle | 9.5.3 / 9.6.0 |
| Kotlin / KSP | 2.4.21 / 2.3.16 |
| Compose BOM | 2026.12.00 |
| Hilt | 2.61 |
| Room / DataStore | 2.8.5 / 1.3.0 |
| Navigation / Lifecycle | 2.10.2 / 2.11.1 |
| Coroutines | 1.11.0 |
| PdfBox-Android | 2.0.27.0 |
| ML Kit document scanner | 16.0.0 |
| ZXing core | 3.6.0 |

There is no advertising or tracking library. ML Kit brings Google's `datatransport` library, which would send usage figures. The manifest removes its `TransportBackendDiscovery` entry, so it finds nowhere to send them. CI stops the build if that entry, or a known advertising or analytics library, comes back.

## 3. Permissions

| Permission | API range | Reason | Asked |
|---|---|---|---|
| INTERNET, ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE, CHANGE_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE | all | Network printers, discovery, Wi-Fi Direct, web pages | Granted at install |
| BLUETOOTH_SCAN (`neverForLocation`), BLUETOOTH_CONNECT | 31 and up | Bluetooth printers | On the Bluetooth page of Add printer |
| BLUETOOTH, BLUETOOTH_ADMIN | up to 30 | The same | Granted at install |
| NEARBY_WIFI_DEVICES (`neverForLocation`) | 33 and up | Wi-Fi Direct | When searching for Wi-Fi Direct printers |
| ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION | up to 32 | Older Android needs location for Bluetooth and Wi-Fi Direct search | The same moments |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_CONNECTED_DEVICE | all, 34 and up | Keeps a running job alive | Granted at install |
| POST_NOTIFICATIONS | 33 and up | Progress of a job | At the first print |
| READ_CONTACTS | all | Contact list template | When that template is used |

There is no storage permission. There is no CAMERA permission either: ML Kit and the phone's own camera app take the pictures. Every permission that is asked for has an explanation, a denied state and a "blocked, open Settings" state.

## 4. Modules

```
app                 start-up, navigation, welcome, manifest
core/model          paper, settings, page ranges, layout, printers, errors, job states   (pure Kotlin)
core/data           Room, DataStore, repositories
core/ui             theme, components, illustrations, icons, permission screens
print/ipp           IPP messages, HTTP client, printer attributes                         (pure Kotlin)
print/raster        PWG Raster, Apple Raster, PCL 5, PostScript                           (pure Kotlin)
print/escpos        ESC/POS, TSPL, ZPL, dithering                                         (pure Kotlin)
print/net           TCP, pinned TLS, LPD, SNMP, address search, connection check          (pure Kotlin)
print/transport     Bluetooth, Bluetooth LE, USB, Wi-Fi Direct
print/discovery     mDNS, USB and Bluetooth lists, merging of duplicates
print/service       job queue, print engine, foreground service, Android print service
render              PDF pages, sheets and bands, import, web to PDF, photos, templates
convert/office      DOCX, XLSX, PPTX, CSV and Markdown to HTML                            (pure Kotlin)
scan/escl           network scanner client                                                (pure Kotlin)
feature/*           home, preview, printers, scan, web, templates, history, tools, settings
ci                  virtual printers, test files and checks for GitHub Actions
```

The pure Kotlin modules have no Android imports, so their output is tested byte by byte on a normal computer.

## 5. Data

Room database, version 1. Complex values are stored as JSON.

- **printers:** `id` (key), `name`, `nickname`, `endpoint` (JSON), `capabilities` (JSON), `is_default`, `last_settings` (JSON), `certificate` (pinned SHA-256), `location`, `scanner_url`, `added_at`
- **jobs:** `id` (key), `title`, `printer_id`, `printer_name`, `document_path`, `page_count`, `settings` (JSON), `state`, `sheets_done`, `sheets_total`, `error_title`, `error_message`, `error_next_step`, `format`, `created_at`, `finished_at`
- **recents:** `document_id` (key), `title`, `kind`, `pages`, `opened_at`

DataStore keeps the light or dark choice, the colour theme, and whether the welcome was shown. Documents live in private cache folders and are removed after 7 days, unless a job still needs them.

## 6. Interfaces and job states

| Name in the master prompt | In the code |
|---|---|
| PrinterTransport | `ByteLink` and `LinkFactory`: one two-way byte stream, whatever carries it |
| PrinterDiscoverer | `PrinterDiscoverer`: a Flow of found printers |
| PageSource | `PdfPages`, guarded by a mutex because Android's PDF renderer allows one page at a time |
| PageEncoder | `PageRaster` feeds bands to the PWG, URF, PCL, PostScript and thermal encoders |
| CapabilityResolver | `CapabilityResolver` returns an `OutputPlan`: which format, or why none |
| PrintJobManager | `PrintJobManager`: one job at a time per printer, different printers in parallel |

Every failure is a `PrintError` with a title, a plain explanation, a next step and whether a retry makes sense.

```
QUEUED ─> PREPARING ─> SENDING ─> PRINTING ─> PRINTED      the printer confirmed it
                          │          │  ▲
                          │          ▼  │
                          │     NEEDS_ATTENTION            paper out, jam, door open
                          └─> SENT                         handed over, cannot be confirmed

Every unfinished state can also end in CANCELLED or FAILED.
Every finished state can go back to QUEUED (Retry, Print again).
```

A job that was cut off because the app was closed is marked FAILED with "Interrupted" at the next start. It is not repeated by itself, because part of it may already be on paper.

## 7. Screens

| Screen | Loading | Empty | Error and denied states |
|---|---|---|---|
| Home | "Hello" card until printers are read | "Let's find your printer" | Locked, damaged or unsupported file dialogs |
| Preview | Page placeholder and progress | Not possible, a document is always open | Invalid page range, no printer, unsupported printer with alternatives |
| Printers | Progress circle | Nest illustration and "Find printers" | Status label on each printer |
| Add printer | Search animation | Advice on what to check while the search goes on | Bluetooth off, permission denied, permission blocked, wrong address |
| Printer details | Checking | Not possible | Step-by-step connection check names the step that failed |
| Scan | Progress while scanning | Three ways to start | Scanner busy or empty, no Google Play services |
| Web page | Progress bar | Illustration and address bar | Page did not load, warning on http pages |
| Create | Not needed | Tiles | Missing photo or text explained on the form |
| Print queue | Progress bar per job | "Nothing printed yet" | Reason and next step on each failed job |
| Settings | Not needed | Not needed | Not needed |

Phones have a floating bar at the bottom, wide screens a rail at the side. Touch targets are at least 48 dp, all text is in string resources except the texts of `PrintError` and of a few enum labels, which are still English in code.

## 8. Protocols and formats

| Connection | How | Confirms printing |
|---|---|---|
| IPP, IPPS | HTTP/1.1 with chunked upload. Get-Printer-Attributes, Validate-Job, Print-Job, Create-Job, Send-Document, Get-Job-Attributes, Cancel-Job. IPPS pins the certificate on first use | Yes |
| Port 9100 | Stream with timeouts and cancel | No |
| LPD | Control and data file | No |
| Bluetooth Classic | Serial port profile, small paced chunks | No |
| Bluetooth LE | Writable characteristic, best effort | No |
| USB | Class 7: IPP over USB (protocol 4) and bulk transfer (1 and 2), IEEE 1284 device ID | IPP over USB: yes |
| Wi-Fi Direct | Joins the group, then IPP or port 9100 | With IPP |
| eSCL | Scanner capabilities, scan job, pages | Not applicable |

Format chosen for each job, first match wins: PDF, PWG Raster, Apple Raster, JPEG (all over IPP), PostScript, PCL 5, ESC/POS, TSPL, ZPL. If nothing matches, nothing is sent.

| File | Support |
|---|---|
| PDF | Full, including locked files when you know the password. A PDF whose author forbids printing is not printed |
| JPG, PNG, WEBP, BMP, GIF | Full. GIF uses the first frame |
| TXT, CSV, Markdown, HTML | Full, with detection of the text encoding |
| DOCX, XLSX, PPTX | Text, tables, pictures, basic styles. Shows a notice when something cannot be kept |
| DOC, XLS, PPT | Passed on to an Office app |

## 9. Known limits

- **Not verified on hardware.** Everything was tested against virtual printers. See `TEST_REPORT.md`.
- Printers that accept only their maker's private language cannot work. PrintNest detects many of them and says so.
- Word, Excel and PowerPoint layouts can differ from Microsoft Office. Charts, SmartArt, macros and unusual fonts are not drawn. PowerPoint animations are ignored.
- "Sent" does not prove that paper came out.
- Bluetooth LE printers have no common standard. Support is best effort.
- The smart scanner needs Google Play services and downloads its module on first use.
- Ink levels and tray lists appear only when the printer reports them.
- Shared Windows (SMB) printers, email printing and vendor clouds are not supported.
- Error texts are in English only.
- The release is signed with a shared test key until the owner adds a private one. See `README.md`.

## 10. Test plan

| Part | How it is tested |
|---|---|
| Protocols and encoders | Exact-byte and malformed-input tests on the computer. Output of every page language is decoded again and compared with the source image |
| IPP | CUPS `ippeveprinter` as three virtual printers: PDF, PWG only, Apple Raster only |
| Port 9100, LPD | A capture server. What it receives is decoded and checked |
| Faults | Nobody listening, a line that drops in the middle, a changed certificate, silent and damaged SNMP answers, cancelling, the app being killed |
| Android parts | Instrumented tests on Android 8, 14 and 16 |
| Android's Print dialog | UI Automator prints from the system dialog through PrintNest |
| Screens | Every main screen is opened and photographed on a phone in light and dark, and on a tablet |

The master prompt's modules 1 to 11 were built in its order, except that Office conversion and scanning were built before the screens that use them.
