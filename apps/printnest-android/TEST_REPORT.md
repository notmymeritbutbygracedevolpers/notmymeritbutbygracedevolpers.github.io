# PrintNest test report

Labels: `RAN: PASS`, `RAN: FAIL`, `NOT RUN (reason)`. Nothing here was tested with a real printer. Every result comes from GitHub Actions run @RUN@ (commit @SHA@, 22 December 2026) unless a line says otherwise.

## Build

| Check | Result |
|---|---|
| `assembleDebug`, `assembleDebugAndroidTest`, `assembleRelease` with R8 | RAN: PASS |
| `test testDebugUnitTest`: 89 tests | RAN: PASS |
| `lintDebug` without errors | RAN: PASS |
| `detekt` | RAN: PASS |
| `apksigner verify`: APK Signature Scheme v2 | RAN: PASS. Signed with the shared test key, see README |
| `zipalign -c -P 16`: aligned for 16 KB memory pages | RAN: PASS |
| Advertising, analytics or tracking library | None in `gradle/libs.versions.toml` |

## Protocols and page languages, on the computer

| Check | Result |
|---|---|
| Paper, page ranges, layout, scaling, booklet, poster, duplex order, job states: 29 tests | RAN: PASS |
| IPP messages byte by byte, damaged answers, chunked upload: 13 tests | RAN: PASS |
| PWG Raster, Apple Raster, PCL 5, PostScript, decoded again by the project's own decoders and compared: 11 tests | RAN: PASS |
| ESC/POS, TSPL and ZPL, decoded again: 4 tests | RAN: PASS |
| LPD, SNMP, address search, connection check, changed certificate refused: 10 tests | RAN: PASS |
| Word, Excel, PowerPoint, CSV, Markdown: 10 tests | RAN: PASS |
| Network scanner client, damaged answers: 3 tests | RAN: PASS |
| Discovery records, page edge finder, file types: 9 tests | RAN: PASS |
| Decoding PostScript with Ghostscript and PCL with GhostPCL | NOT RUN (running the downloaded programs was not permitted in the build session) |

## On Android 8.0, 14 and 16 (emulator with 2 GB memory, virtual printers)

| Check | 8.0 | 14 | 16 |
|---|---|---|---|
| Share a file before the first start, share while another screen is open, own private files refused | PASS | PASS | PASS |
| Every main screen opens. Word file from preview to "Printed" | PASS | PASS | PASS |
| The same in dark, and on a tablet screen | NOT RUN | PASS | NOT RUN |
| Word, Excel, PowerPoint, text, CSV, mixed photos and PDF open with the right number of pages | PASS | PASS | PASS |
| Word margins are right, and the file opens in under 11 seconds | PASS | PASS | PASS |
| Locked, damaged and wrong-password PDF give a clear message, and good files still open afterwards | PASS | PASS | PASS |
| Passport photo, card, label and ID card sizes in the PDF | PASS | PASS | PASS |
| Page drawn in bands equals the page drawn at once | PASS | PASS | PASS |
| PDF tools keep pages, order and rotation | PASS | PASS | PASS |
| PDF, PWG Raster and Apple Raster to CUPS `ippeveprinter` | PASS | PASS | PASS |
| Two-sided copies of an odd number of pages have a blank back in the right place | PASS | PASS | PASS |
| 100-page PDF and 50-megapixel photo without running out of memory | PASS | PASS | PASS |
| PCL, PostScript, ESC/POS and TSPL to port 9100, PCL over LPD, decoded on the other side | PASS | PASS | PASS |
| Printing from another app through Android's Print dialog | PASS | PASS | PASS |
| Release APK: start, make a calendar, add a printer by address, print a test page | PASS | PASS | PASS |

All rows marked PASS or FAIL were run (`RAN`).

## Faults

| Fault | Result |
|---|---|
| Nobody answers at the address | RAN: PASS |
| Printer switched off in the middle of a job (line dropped) | RAN: PASS |
| Printer with a private language: nothing is sent | RAN: PASS |
| Job cancelled while sending | RAN: PASS |
| App killed while sending: the job is explained at the next start and not repeated | RAN: PASS |
| Certificate changed | RAN: PASS (unit test) |
| Wi-Fi lost on a phone, USB unplugged, paper out on a real printer, permission denied on screen | NOT RUN (needs hardware or a person) |

## Bugs found by these tests, and what was done

| Root cause | Fix | Test that catches it |
|---|---|---|
| On Android 8, one bad PDF makes Android's PDF renderer refuse every good file until restart | Files are checked with PdfBox first | `lockedAndDamagedPdf` |
| A printer that drops the line after the last byte was reported as a failed job | Errors after everything was handed over are ignored | `sendsPrinterLanguagesToPort9100` |
| WebView 133, delivered with Android 16, never answers when the side margins add up to about 2 inches or more, so Word files waited 90 seconds | The app adds margins itself, and waits 12 seconds at most before drawing the page on its own | `wordMarginsAreKeptWithoutWaiting` |
| That fix made slides spill onto a second page through rounding | A hair more room, and the exact slide size afterwards | `openOfficeFiles` |
| A file shared before the first start was dropped behind the welcome screen | The welcome waits | `aFileSharedBeforeTheWelcomeOpens` |
| A file shared while another screen was open waited until Home was opened | The app goes to Home first | `aFileSharedWhileAnotherScreenIsOpenReplacesIt` |

## Not verified

- Wi-Fi, Bluetooth, Bluetooth LE, USB and Wi-Fi Direct on real devices: **not verified on hardware**
- Automatic discovery on a real network, because the emulator has no access to one
- The ML Kit scanner and network scanners
- TalkBack and 200% font size with a person

### How you can check it, in five minutes

1. Install the APK, tap **Add a printer** and wait 10 seconds. Your printer should appear.
2. Open its page and tap **Print test page**. The ruler on the page should measure exactly.
3. Print a photo and a Word file.
4. In Chrome, choose Share, Print, and pick your printer.
5. If something fails, open the printer's page, tap **Run check** and then **Share technical details**.

## Hardware table

| Brand and model | Connection | Result |
|---|---|---|
| any Wi-Fi inkjet or laser | IPP | untested |
| any network laser | Port 9100, LPD | untested |
| any USB printer | USB, IPP over USB | untested |
| any 58 mm or 80 mm receipt printer | Bluetooth | untested |
| any label printer | Bluetooth, USB | untested |
| any printer with Wi-Fi Direct | Wi-Fi Direct | untested |
| any all-in-one | Network scan | untested |
