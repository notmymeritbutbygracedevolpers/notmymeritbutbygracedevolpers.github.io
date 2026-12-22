# PrintNest test report

Labels: `RAN: PASS`, `RAN: FAIL`, `NOT RUN (reason)`. **Nothing here was tested with a real printer.**

The results belong to the [GitHub Actions run](https://github.com/notmymeritbutbygracedevolpers/notmymeritbutbygracedevolpers.github.io/actions/workflows/printnest-apk.yml) of the newest commit. All three Android versions have to pass every check marked PASS, or the run is red. When the branch is merged into `main`, the same workflow repeats all checks and then publishes the release. The version and commit of a release are on its page.

## Build

| Check | Result |
|---|---|
| `assembleDebug`, `assembleDebugAndroidTest`, `assembleRelease` with R8 | RAN: PASS |
| `test testDebugUnitTest`: 89 tests | RAN: PASS |
| `lintDebug` | RAN: PASS. 0 errors, 96 warnings, which were not worked through |
| `detekt` | RAN: PASS |
| `apksigner verify`: APK Signature Scheme v2 | RAN: PASS. Signed with the shared test key, see README |
| `zipalign -c -P 16`: aligned for 16 KB memory pages | RAN: PASS |
| Known advertising, analytics or tracking libraries among all 335 dependencies | RAN: PASS, none found |
| Google's usage logging, which ML Kit brings along, has nowhere to send to | RAN: PASS. The code is in the APK, but its sender is removed from the manifest |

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
| A web page gets exactly the chosen margins | PASS | PASS | PASS |
| When WebView cannot print, the app draws the pages itself, with right margins and no line cut in two | PASS | PASS | PASS |
| Android ends WebView's drawing process while a Word file is being opened: the file still opens, and the app keeps running | PASS | PASS | PASS |
| Tapping Smart scanner always gives an answer: the scanner, or a hint with the other way to scan | PASS | PASS | PASS |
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
| WebViews on Android 8 and 14 add 1 cm of margin when a page does not name one, found while checking the fix above | The margin is set to zero before printing | `wordMarginsAreKeptWithoutWaiting`, `webPagesGetTheChosenMargins` |
| The pages that the app draws itself cut lines in two, and later left thin slivers of the next line, because WebView scales differently when it draws into a PDF | Each page is drawn once into a picture, and that picture is cut in a gap | `pagesAreDrawnWhenThePrintEngineIsSilent` |
| When Android ends WebView's drawing process, it ends the whole app unless the app answers. Found by reading the code | The converter tries once more, the browser screen explains and offers Try again | `aDyingWebProcessDoesNotEndTheApp` |
| ML Kit's library contained an uploader for usage figures, against the rule of no tracking | Its entry is removed from the manifest, and CI checks every release APK for it | `usageLoggingHasNowhereToGo` |
| Nothing on screen explained a smart scanner that is slow, missing or broken | Progress line and hints | `smartScannerOpensOrExplains` |
| A file shared before the first start was lost, because the welcome screen came back over it | The welcome waits | `aFileSharedBeforeTheWelcomeOpens` |
| A file shared while another screen was open waited until Home was opened | The app goes to Home first | `aFileSharedWhileAnotherScreenIsOpenReplacesIt` |

## Not verified

- Wi-Fi, Bluetooth, Bluetooth LE, USB and Wi-Fi Direct on real devices: **not verified on hardware**
- Automatic discovery on a real network, because the emulator has no access to one
- Scanning a page with the smart scanner: on the emulators Google Play services did not start it. Network scanners were only tested against recorded and made-up answers
- TalkBack and 200% font size with a person

## About the test bench

On a fresh emulator Google Play services restarts itself once, and Android then ends every app that is using it at that moment. This happened to PrintNest in one run on Android 14. The log named the cause: "depends on provider com.google.android.gms/.fonts.provider.FontsProvider in dying proc". WebView asks that provider for fonts, so no app with a WebView can prevent it. A test is repeated once if, and only if, the log contains that line.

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
