# PrintNest and PrintNest Hub: architecture and specification

## 1. Decisions and reasons

The master prompt asked for six answers first. The project owner asked for a complete build without interruptions, so the options marked "default" were used.

| Question | Decision | Reason |
|---|---|---|
| Minimum Android | 8.0, API 26 | Default |
| Test printers | Virtual printers, one of them an Epson L3150 on the USB port of the phone | Default. Nothing here was verified on real hardware by the developer |
| Office files | Built-in light renderer, plus hand-off of old formats | Default. Keeps the app small and files on the phone |
| Camera scanner | Its own camera page with CameraX. The page is found by the app's own edge finder | The first versions used the ML Kit document scanner. It belongs to Google Play services, so it is missing on some phones and cannot be tested on an emulator |
| Look | Material 3 Expressive, light and dark, tonal cards | Default. Wallpaper colours are one of five themes |
| Distribution | Signed APK on GitHub Releases | Default |

Other decisions:

- **compileSdk 37.1, targetSdk 36.** Compose 1.13 needs the first. The second meets Google Play's rule of 31 August 2026 and avoids Android 17's new permission for local network access, which would block printer search until granted.
- **Everything becomes a PDF.** Photos, text, Office files, web pages and templates are all turned into one private PDF. Preview and print draw that PDF with the same code.
- **Bands, not whole pages.** Page images for printers are drawn about two million pixels at a time, so memory use does not depend on paper size or resolution.
- **Own IPP client.** Standard Android HTTP clients cannot run over USB. One small client works over TCP, TLS, USB and Wi-Fi Direct.
- **A driver for Epson inkjets.** They are the most common home printers in India and take neither PCL nor PostScript. The first version refused them. Their language ESC/P-R is documented by Epson's own open-source driver, so it was added for all 586 models that this driver lists.
- **The printer on the cable comes first.** Whoever plugs a printer in wants to use it. `UsbCable` follows the port, saves a new printer by itself and makes it the active one while it is plugged in.
- **"All files access" is a choice of the user.** The first specification ruled it out. The owner then asked for it as a question that each user answers. It is off at first, asked once on Home with a plain explanation, and can be changed in Settings. Everything works without it.
- **The scanner of an Epson all-in-one** is spoken to in its own language (ESC/I-2), over the cable through a second USB interface, and over the network through port 1865. Epson's small printers offer no driverless scanner over USB. Scanning and printing use different interfaces, so they do not disturb each other.
- **Policy covers are drawn dot for dot like the owner's web page**: 794 x 1123 dots of 1/96 inch, the same typeface, line heights, letter spacing and turning points. One painter serves the screen, the PDF and the pictures. A test compares it with a picture that Chrome has drawn from that page.
- **Designs are data, not pictures.** A funeral card or a calendar is a list of texts, photos, ornaments and month grids in millimetres. The same steps are drawn on the screen, into the PDF and into SVG. Ornaments are drawn by code, so they stay sharp on a banner.
- **Policies are read by position, not by one template.** The reader looks for labels and what stands beside or below them, and checks the amount against the words on the same paper. It never guesses hidden digits of a phone number.
- **Letters on scans** are read by ML Kit's text recognition, bundled in the APK. It knows Latin letters. There is no model for Malayalam.
- **No WorkManager.** A print job is something the user started and wants now. A foreground service of type `connectedDevice` fits better.
- **Two apps from one source.** PrintNest stays small and simple. PrintNest Hub has all of it inside, and adds the desk of an insurance agent. Both are flavours of the module `app`. A small interface, `AppEdition`, says which pages, tabs, notices and widgets an edition has.
- **No automatic sign-in at portals.** The hub fills in a login that the user has typed once, on exactly the computer it belongs to, and the user presses the button. Codes, captchas and payments are always his. An app that signs in behind his back would break the rules of the portals and lock accounts.
- **Lists are read from the page that is open.** Portals have no public interface for agents. So the hub reads the table that the user sees, finds the columns by their headings and by what is in them, and shows what it has found before anything is taken over.
- **The user's own Google account instead of a cloud.** A script that the user puts into his own Google Sheet keeps the sheet and the phone alike. There is no server of PrintNest.
- **Frames and flowers were made for the app.** They come out of a virtual photo studio (Blender) in print size, 1,500 to 2,500 dots. Pictures of Canva and other makers may not be passed on inside an app, so none are in it.
- **WhatsApp events cannot be made by other apps.** WhatsApp offers no way. The hub writes the message with amount and next renewal, and puts the day into the calendar of the phone.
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
| CameraX | 1.6.1 |
| ML Kit text recognition (bundled) | 16.0.1 |
| ML Kit selfie segmentation (bundled) | 16.0.0-beta6 |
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
| READ_CONTACTS | all | Phone number of a customer, addresses, contact list, photos of clients | When the user asks for contacts |
| CAMERA | all | Scanning with the camera, single pictures, magnifying glass | When one of these pages is opened |
| MANAGE_EXTERNAL_STORAGE | 30 and up | Lists the newest PDFs, documents and pictures of the phone | Only when the user says yes on Home or in Settings |
| READ_EXTERNAL_STORAGE | up to 29 | The same | The same |
| WRITE_EXTERNAL_STORAGE | up to 28 | "Save on this phone" | When something is saved |

Every permission that is asked for has an explanation, a denied state and a "blocked, open Settings" state.

## 4. Modules

```
app                 start-up, navigation, welcome, manifest. Two flavours: nest (PrintNest) and hub (PrintNest Hub)
core/model          paper, settings, page ranges, layout, printers, errors, job states, habits, page filters, TIFF and PSD  (pure Kotlin)
core/policy         reads insurance policies, addresses, dates, amounts, PIN codes, matches contacts, fills covers          (pure Kotlin)
core/design         designs, ornaments, templates, calendars, moving guides, SVG                                            (pure Kotlin)
core/hub            clients, policies, renewals, books, money, premium, pages of portals, sync, Campus Print            (pure Kotlin)
core/data           Room, DataStore, repositories, vault for logins, crash note
core/ui             theme, components, illustrations, icons, permission screens
core/camera         one camera for single pictures and for the magnifying glass
core/parts          crop, zoom, marks, signature, save and send, contact picker, guides: used by several features
print/ipp           IPP messages, HTTP client, printer attributes                         (pure Kotlin)
print/raster        PWG Raster, Apple Raster, PCL 5, PostScript, Epson ESC/P-R             (pure Kotlin)
print/escpos        ESC/POS, TSPL, ZPL, dithering                                         (pure Kotlin)
print/net           TCP, pinned TLS, LPD, SNMP, address search, connection check          (pure Kotlin)
print/transport     Bluetooth, Bluetooth LE, USB for printing and for scanning, Wi-Fi Direct
print/discovery     mDNS, USB and Bluetooth lists, merging of duplicates
print/service       USB follower, job queue, runs of several jobs, scanner gateway, print engine, foreground and Android print service
render              PDF pages, sheets and bands, import, folders, web to PDF, photo pages, covers, designs, scans, PDF tools, sharing
convert/office      DOCX, XLSX, PPTX, RTF, CSV, Markdown to HTML, and pages to DOCX, XLSX, PPTX, RTF  (pure Kotlin)
scan/escl           driverless network scanner client                                     (pure Kotlin)
scan/epson          Epson scanner client, ESC/I-2                                         (pure Kotlin)
hub/data            database of the hub, files of clients, logins, portal files, reminders, link to the Google Sheet
feature/*           home, photos, preview, viewer, cover, design, printers, scan, web, templates, history, tools, widgets, campus, settings
feature/hub         all pages of the hub
ci                  virtual printers and scanner, stand-ins for portals and Google, test files and checks for GitHub Actions
```

The pure Kotlin modules have no Android imports, so their output is tested byte by byte on a normal computer.

## 5. Data

Room database, version 2. Complex values are stored as JSON. Version 1 (PrintNest 1.0.21 and older) is upgraded without losing anything.

- **printers:** `id` (key), `name`, `nickname`, `endpoint` (JSON), `capabilities` (JSON), `is_default`, `last_settings` (JSON), `certificate` (pinned SHA-256), `location`, `scanner_url`, `added_at`
- **jobs:** `id` (key), `title`, `printer_id`, `printer_name`, `document_path`, `page_count`, `settings` (JSON), `state`, `sheets_done`, `sheets_total`, `error_title`, `error_message`, `error_next_step`, `can_retry` (new in version 2), `format`, `created_at`, `finished_at`
- **recents:** `document_id` (key), `title`, `kind`, `pages`, `opened_at`

DataStore keeps the light or dark choice, the colour theme, whether the welcome was shown, the switch for the cable, the usual copies for each kind of paper, and the user's own address for envelopes. Covers and seals are in `covers.json`, designs, signatures and scans in folders of their own, all in the private storage of the app. Documents live in private cache folders. They are removed after 30 days, or the oldest first when they take up more than 700 MB, unless a job still needs them. Android itself keeps the list of connected folders.

### The hub

A second Room database, `hub.db`. It has one table, because every record is kept in the same words as its row in the Google Sheet: `id` (key), `sheet` (Clients, Policies, Papers, Jobs, Books or Ledger), `changed` (time of the last change), `gone` (deleted), `cells` (JSON) and `waiting` (the sheet does not have it yet). A new column in the sheet needs no new database. The pages work with all records in memory, so a search answers while you type.

- **Papers and photos** are files in the private storage. Their pictures are drawn small for lists.
- **Logins** are locked with AES-GCM and a key that never leaves the safe part of the phone. The file lies in the folder that Android puts into no backup.
- **Books** are pages of a month. Amounts are whole paise, never fractions.

### The Google Sheet

The phone sends its changed lines to the script in the sheet, together with the time of the last meeting. The script answers with the lines that are newer there. The newer change wins, line by line. Lines that somebody types into the sheet by hand have no time yet; the script gives them one and hands them out. Papers go into a folder of Google Drive. The key in the script has 48 letters and digits, which the phone makes up by chance.

The page for the computer is one HTML file. The script serves it, it works as a file on the computer, and inside Claude it uses the user's own Google connectors.

### From PrintNest to the hub

The hub asks PrintNest for the seal, covers, designs, signatures and printers. PrintNest shows a question, answers only the hub, and hands over one ZIP file through Android's file provider. Names in it that lead elsewhere are ignored.

## 6. Interfaces and job states

| Name in the master prompt | In the code |
|---|---|
| PrinterTransport | `ByteLink` and `LinkFactory`: one two-way byte stream, whatever carries it |
| PrinterDiscoverer | `PrinterDiscoverer`: a Flow of found printers |
| PageSource | `PdfPages`, guarded by a mutex because Android's PDF renderer allows one page at a time |
| PageEncoder | `PageRaster` feeds bands to the PWG, URF, PCL, PostScript, ESC/P-R and thermal encoders |
| CapabilityResolver | `CapabilityResolver` returns an `OutputPlan`: which format, or why none |
| PrintJobManager | `PrintJobManager`: one job at a time per printer, different printers in parallel |

Every failure is a `PrintError` with a title, a plain explanation, a next step and whether a retry makes sense. Calls into libraries, drivers and other apps go through `shielded`, which turns their unchecked errors into expected ones. What still nobody has foreseen ends in `Mishaps`: every page model works in its scope, so the app says what happened and stays open.

```
QUEUED ─> PREPARING ─> SENDING ─> PRINTING ─> PRINTED      the printer confirmed it
                          │          │  ▲
                          │          ▼  │
                          │     NEEDS_ATTENTION            paper out, jam, door open
                          └─> SENT                         handed over, cannot be confirmed

Every unfinished state can also end in CANCELLED or FAILED.
Every finished state can go back to QUEUED (Retry, Print again).
```

Several jobs that belong together form a **run**: every document once for each way of printing it, then the covers. `PrintRuns` starts them in order and waits with the covers until the user says that the empty cover is in the tray.

A job that was cut off because the app was closed is marked FAILED with "Interrupted" at the next start. It is not repeated by itself, because part of it may already be on paper.

## 7. Screens

| Screen | Loading | Empty | Error and denied states |
|---|---|---|---|
| Home | Yellow lamp until printers are read | Red lamp, "Add a printer" | Printer on the cable that needs permission or is not understood. Locked, damaged or unsupported file dialogs |
| Files | Progress bar while folders are read | Invitation to connect a folder | No folder app on this phone |
| USB cable | "Getting your printer ready" | Steps for this brand of phone | No USB port for devices, OTG off, other device, permission missing, private language |
| Photo page | Progress circle | "Put photos on a page" | Photo that cannot be opened, not enough memory |
| Preview | Page placeholder and progress | Not possible, a document is always open | Invalid page range, no printer, unsupported printer with alternatives |
| Printers | Progress circle | Nest illustration and "Find printers" | Status label on each printer |
| Add printer | Search animation | Advice on what to check while the search goes on | Bluetooth off, permission denied, permission blocked, wrong address |
| Printer details | Checking | Not possible | Step-by-step connection check names the step that failed |
| Scan | "Waking the scanner", progress with the picture growing | Camera, printer and pictures to choose from | Scanner busy, cover open, no camera, permission denied. Pages wait when the app is closed |
| Policy cover | Progress while a PDF is read | An empty cover with the seal | PDF without a policy: the fields are filled by hand |
| Viewer | Progress circle | "There are no letters here" for pictures | Locked and damaged files |
| Printing | Moving picture of what the printer does | Not possible | Reason, next step, Try again. Asks before a cover is printed |
| Gallery and editor | Samples appear one by one | "Everything you make is kept here" | Photo that cannot be opened, not enough memory |
| PDF tools | Progress bar | What to choose | A size that cannot be reached, wrong password, wrong page range |
| Web page | Progress bar | Illustration and address bar | Page did not load, warning on http pages |
| Magnifying glass | Black until the camera is awake | Not possible | Camera denied, blocked or missing |
| Campus Print | Progress circle | "No orders" with a picture | Wrong password, no internet, desk closed |
| Hub | Progress circle | Pictures that show the first steps | Not needed |
| Clients, renewals, jobs, books | Progress circle | A picture and one button | Contacts denied or blocked, list without policies |
| Portal | Progress bar | Not possible | Page did not load, bad certificate, file that the portal does not give out |
| Google Sheet | Progress circle | Three steps | Wrong key, script not opened to the phone, no internet |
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
| USB | Class 7: bulk transfer (protocols 1 and 2) and IPP over USB (4), IEEE 1284 device ID, port status for "out of paper" | IPP over USB: yes |
| Wi-Fi Direct | Joins the group, then IPP or port 9100 | With IPP |
| eSCL | Scanner capabilities, scan job, pages | Not applicable |
| Epson ESC/I-2 | Scanner over USB interface 0 or network port 1865: questions about the scanner, settings, picture as JPEG in blocks | Not applicable |

Format chosen for each job, first match wins: PDF, PWG Raster, Apple Raster, JPEG (all over IPP), ESC/P-R, PostScript, PCL 5, ESC/POS, TSPL, ZPL. If nothing matches, nothing is sent.

### USB printing

1. Android tells every app about a new USB device. `UsbCable` listens while the app runs, and looks again whenever the app comes to the front. The manifest also registers PrintNest for USB printers (class 7), so Android offers to open it, and gives the permission without asking again when the user ticks the box.
2. The printer is asked for its IEEE 1284 identity. The answer names the languages it understands. `EpsonModels` adds what is known about Epson inkjets. An unknown language is never guessed.
3. Eight blocks of 16 KB are always on their way (`UsbRequest`). A block is never given up and sent again: nobody knows how much of it has arrived, and one repeated block ruins the page. A printer without paper simply takes no data, for as long as it needs.
4. When it has taken nothing for 6 seconds, its port status is read on the side, and the job shows "Out of paper".
5. What the printer sends back is read and dropped, because some printers stop when nobody collects their messages.
6. A cancelled job still gets its proper end, so the page comes out and the next job starts clean. Only a job that was cut off is followed by the USB reset request.

### Epson ESC/P-R

The printer mixes its inks itself. It gets plain RGB rows at 360 dpi, packed with run-length coding over whole pixels, white rows left out. `EscprEncoder` was compared with the output of Epson's own Linux driver for the L3150: 48 of 48 test pages were the same, byte for byte, apart from the clock time. 3 mm at each edge cannot be printed, except on borderless sizes.

### Photo pages

A page is divided in two again and again until there is one part for each photo. For each way of dividing there is exactly one size at which no photo is cropped and all gaps are as wide as wanted, which follows from two linear equations. Up to 5 photos, every way is tried, up to 12 photos 3,000 different ones, and beyond that rows and columns. The best one covers most of the paper without making one photo tiny. "Another arrangement" goes through the next ones.

| File | Support |
|---|---|
| PDF | Full, including locked files when you know the password. A PDF whose author forbids printing is not printed |
| JPG, PNG, WEBP, BMP, GIF, HEIC (Android 9 and newer) | Full. GIF uses the first frame |
| TIFF, PSD | The first page of a TIFF in the usual packings, and the finished picture inside a Photoshop file with 8 bits |
| AI | When Illustrator has saved it with its PDF inside, which is usual |
| TXT, CSV, Markdown, HTML | Full, with detection of the text encoding |
| DOCX, XLSX, PPTX, RTF | Text, tables, pictures, basic styles. Shows a notice when something cannot be kept |
| DOC, XLS, PPT | Passed on to an Office app |
| INDD | Not possible. Only InDesign itself can read it |

### Shrinking PDFs

`PdfTidy` works without any loss. It removes notes of drawing programs, joins the loose pieces of a page, keeps equal pictures and typefaces only once, packs everything anew with the strongest Deflate, and stores pictures row by row as differences, like PNG files do. `PdfSqueeze` runs it first. Only when a wanted size is not reached, it packs the photos as JPEG, with the highest sharpness and quality that fit, found by halving. Whole pages become pictures only when the user allows it.

### Covers

`Cover` holds the texts and places on a canvas of 794 x 1123 points, the same as the owner's web page. One painter draws it for the screen, the PDF and pictures. The studio, the preview and the printing share one `draft` for each document, so a correction made anywhere is the one that is printed. A phone number that was picked once is found again by the name and the digits that the insurer leaves readable.

### Portals

`LoginPage`, `Pages` and `PageFiles` are three small scripts that run in the page the user sees. The first finds the two fields for signing in. The second lists tables and cards. The third keeps files that a page puts together by itself, also when the page throws them away right after the tap, or gives them out from a frame, as a link with the whole file inside, or as the answer to a form. There is no bridge into the app: the app asks, and the page answers with text. `ci/desk/pages_check.js` tries all of it in Chrome.

### Backgrounds away

ML Kit says for each dot how likely it belongs to the person. `Matte` turns that into a clean edge: small islands are removed, the edge follows the picture, and the colour of the old wall is taken out of the hair. The new wall is a plain colour. Without a person in the picture, the app says so.

### The finished APK

The release build strips code that seems unused. Parts that only a name leads to are listed in the keep rules, and `ci/parts_check.py` looks into every finished APK whether they still have their constructors.

## 9. Known limits

- **Not verified on hardware by the developer.** Everything was tested against virtual printers. See `TEST_REPORT.md`.
- **Not tried on the real portals and in a real Google account.** The developer does not sign in with the logins of others. An invented portal and an invented sheet stand in for them. If a portal builds its list in an unusual way, the hub finds nothing on it and says so. The list can then come from the portal's Excel file.
- The hub reads a list of renewals only while its page is open. No insurer tells an app about renewals by itself.
- Epson inkjets print colour and black, on paper from the rear feed or cassette. Ink levels and head cleaning are not supported.
- Canon, HP and Brother inkjets that have neither IPP nor PCL 5 cannot be used over USB. They usually work over Wi-Fi.
- Printers that accept only their maker's private language cannot work. PrintNest detects many of them and says so.
- Word, Excel and PowerPoint layouts can differ from Microsoft Office. Charts, SmartArt, macros and unusual fonts are not drawn. PowerPoint animations are ignored.
- "Sent" does not prove that paper came out.
- Bluetooth LE printers have no common standard. Support is best effort.
- Scanning speaks Epson's ESC/I-2 and the driverless eSCL. Other scanners on the cable are not supported.
- Reading letters on scans works for Latin letters and digits, not for Malayalam.
- An app cannot press the OTG switch of a phone. PrintNest opens the settings and switches only its own use of the cable.
- No file can be made as small as wanted without any loss. PrintNest packs without loss first, then packs photos tighter, and says when a size cannot be reached.
- PDF to Word or Excel keeps words and tables. Colours, lines and pictures are only kept in the "looks exactly the same" way, where each page is a picture.
- WhatsApp has no official way to hand a file to one chosen person. PrintNest uses the way that WhatsApp's own shortcut uses, and falls back to WhatsApp's list.
- Asking others for a signature needs a server. PrintNest has none, so a paper is signed here or sent for signing.
- Ink levels and tray lists appear only when the printer reports them.
- Shared Windows (SMB) printers, email printing and vendor clouds are not supported.
- Error texts are in English only.
- The release is signed with a shared test key until the owner adds a private one. See `README.md`.

## 10. Test plan

| Part | How it is tested |
|---|---|
| USB | A printer made of software (`ci/usb_printer.py`) is plugged into the test computer with the kernel's USB/IP port and handed on to the emulator. Android's own USB code finds it, asks for permission and prints on it. What arrives is decoded and compared with the file |
| Epson | A second decoder, written for the tests, checks every command. A network printer that answers like an L3150 on port 9100 |
| Epson scanner | `ci/epson_scanner.py` answers like the scanner of an L3150, on the USB port and on port 1865. The program `scanimage` of the SANE project scans from it as well, so both sides follow the same language |
| Covers | Picture by picture comparison with Chrome |
| Policies | Made-up policies, set like the real ones of four insurers |
| Protocols and encoders | Exact-byte and malformed-input tests on the computer. Output of every page language is decoded again and compared with the source image |
| IPP | CUPS `ippeveprinter` as three virtual printers: PDF, PWG only, Apple Raster only |
| Port 9100, LPD | A capture server. What it receives is decoded and checked |
| Faults | Nobody listening, a line that drops in the middle, a changed certificate, silent and damaged SNMP answers, cancelling, the app being killed |
| Android parts | Instrumented tests on Android 8, 11, 13, 14 and 16 |
| Portals | `ci/world.js` is an invented insurer with a login, a list of renewals and policies to download. The scripts also run in Chrome against awkward pages |
| Google Sheet | The script itself runs with stand-ins for Google's services. Phone, sheet and page for the computer change the same data and are compared |
| Campus Print | An invented print desk gives out orders and takes back their state |
| Widgets | Every widget in every size, light and dark, is drawn, photographed and looked at. One is put on the home screen by hand |
| Notices | They are read out of Android's own list, and their buttons are pressed |
| Android's Print dialog | UI Automator prints from the system dialog through PrintNest |
| Screens | Every main screen is opened and photographed on a phone in light and dark, and on a tablet |

The master prompt's modules 1 to 11 were built in its order, except that Office conversion and scanning were built before the screens that use them.
