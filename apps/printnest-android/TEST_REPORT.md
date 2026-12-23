# PrintNest test report

Labels: `RAN: PASS`, `RAN: FAIL`, `NOT RUN (reason)`. **Nothing here was tested with a real printer by the developer.** The owner of an Epson L3150 tried version 1.0.21 on the real printer, and it failed. This is what was wrong:

| What the owner saw | Cause | Fix | Test that would have caught it |
|---|---|---|---|
| "This printer needs its own driver. It only accepts a private language (ESCPL2)" | Epson's inkjet language ESC/P-R was missing, and the printer was on the list of printers that cannot work | A driver for ESC/P-R and a list of 586 Epson models. Printers saved by the old version are repaired by themselves | `printsOnAnEpsonL3150ByItsAddress` |
| Printing over USB did nothing | The same missing language. Besides, the app did not register for USB printers, so Android never offered it, a block was given up after 10 seconds and sent again, colour was switched off for every USB printer, and nothing explained the OTG switch of the phone | New USB transport, a follower that saves and selects a printer when it is plugged in, and a help page that shows what the phone sees | `UsbPrinterTest`, 10 steps |
| The collage left wide gaps, or cut the photos | It only knew equal boxes | Photo pages that keep every photo whole | `wholePhotosStandNextToEachOther`, `mixedPhotosFillThePageLikeAMosaic` |

The results belong to the [GitHub Actions run](https://github.com/notmymeritbutbygracedevolpers/notmymeritbutbygracedevolpers.github.io/actions/workflows/printnest-apk.yml) of the newest commit. All Android versions have to pass every check marked PASS, or the run is red. When the branch is merged into `main`, the same workflow repeats the checks on Android 8, 14 and 16 and then publishes the release. The version and commit of a release are on its page.

## Build

| Check | Result |
|---|---|
| `assembleDebug`, `assembleDebugAndroidTest`, `assembleRelease` with R8 | RAN: PASS |
| `test testDebugUnitTest`: 143 tests | RAN: PASS |
| `lintDebug` | RAN: PASS. 0 errors, 79 warnings. They were read one by one. What is left are matters of style, texts with numbers that have a text of their own for "1", hyphens in examples such as "1-3,5", and one class of a library that is not in the finished APK |
| `detekt` | RAN: PASS |
| `apksigner verify`: APK Signature Scheme v2 | RAN: PASS. Signed with the shared test key, see README |
| `zipalign -c -P 16`: aligned for 16 KB memory pages | RAN: PASS |
| Only one class in the finished APK decides about certificates: the app's own check, which knows each printer by its fingerprint. `ci/trust_check.py` | RAN: PASS |
| Known advertising, analytics or tracking libraries among all 335 dependencies | RAN: PASS, none found |
| Google's usage logging, which ML Kit brings along, has nowhere to send to | RAN: PASS. The code is in the APK, but its sender is removed from the manifest |

## Protocols and page languages, on the computer

| Check | Result |
|---|---|
| Paper, page ranges, layout, scaling, booklet, poster, duplex order, job states, printer languages, Epson models, photo pages, unexpected errors: 63 tests | RAN: PASS |
| Epson ESC/P-R against the output of Epson's own Linux driver 1.7.17 for the L3150: 18 paper sizes, 4 borderless sizes, 7 paper types, two qualities, colour and grey, up to 3 pages. Run by hand, not part of CI | RAN: PASS. 48 of 48 cases have the same bytes, apart from the clock time |
| USB transport against a pretend port: long waits, short writes, unplugging, cancelling, answers of the printer: 8 tests | RAN: PASS |
| IPP messages byte by byte, damaged answers, chunked upload: 13 tests | RAN: PASS |
| PWG Raster, Apple Raster, PCL 5, PostScript and ESC/P-R, decoded again by the project's own decoders and compared: 16 tests | RAN: PASS |
| ESC/POS, TSPL and ZPL, decoded again: 4 tests | RAN: PASS |
| LPD, SNMP, address search, connection check, changed certificate refused: 10 tests | RAN: PASS |
| Word, Excel, PowerPoint, CSV, Markdown: 12 tests | RAN: PASS |
| Network scanner client, damaged answers: 4 tests | RAN: PASS |
| Random damage: 22,000 changed Word, Excel and PowerPoint files, 14,000 PDFs cut off at every place, and over a million changed answers of printers and scanners, number formats, texts and page ranges. Run by hand, not part of CI | RAN: PASS. It found three errors that would have ended the app. They are fixed, and each has a test of its own now |
| Discovery records, page edge finder, file types, damaged ends of PDFs: 13 tests | RAN: PASS |
| Decoding PostScript with Ghostscript and PCL with GhostPCL | NOT RUN (running the downloaded programs was not permitted in the build session) |

## Printing over the USB port, on Android 11, 13, 14 and 16

`ci/usb_printer.py` is a USB printer made of software. It describes itself field by field like a real Epson L3150: a scanner, the printer and "EPSON Utility" on one cable. The description comes from [an owner who published it](https://forums.freebsd.org/goto/post?id=526615). Linux takes it for a real device, and the emulator hands it on to Android. Everything between the app and the cable is the real thing: Android's USB system, its permission question, and the transfers. Only the printer behind it is made of software. What it receives is decoded by a second program and compared with the file.

| Step | 11 | 13 | 14 | 16 |
|---|---|---|---|---|
| A printer that is plugged in for the first time is on the first screen, and ready 2 to 5 seconds after "Allow and connect" | PASS | PASS | PASS | PASS |
| Nothing at all is sent to it before the user prints | PASS | PASS | PASS | PASS |
| PDF with 10 pages, printed from the preview: all pages arrive and look like the file | PASS | PASS | PASS | PASS |
| Borderless photo on 4 x 6 paper in best quality, with the right colours | PASS | PASS | PASS | PASS |
| No paper for half a minute in the middle of a job: the app says "Out of paper", goes on by itself, and the pages have no gap | PASS | PASS | PASS | PASS |
| Cable pulled out in the middle of a job: explained, and "Try again" prints all pages | PASS | PASS | PASS | PASS |
| Plugged in again after "Always open PrintNest": ready without a question, mostly in 2.5 seconds, once in 8.5 | PASS | PASS | PASS | PASS |
| A cancelled job ends properly, and the next one is clean | PASS | PASS | PASS | PASS |
| Another app is holding the printer: PrintNest takes it over and prints | PASS | PASS | PASS | PASS |
| Help page, test page | PASS | PASS | PASS | PASS |
| Photo page with four photos: a margin of 5 mm measures 5.01 mm on the paper | PASS | PASS | PASS | PASS |
| **Release APK:** plug in, allow, print the test page | PASS | PASS | PASS | PASS |
| Android 10 | NOT RUN (its emulator does not hand the USB port on to Android) | | | |
| Android 8, 9, 12 and 15 | NOT RUN (not tried) | | | |

All rows marked PASS were run (`RAN`). The emulator images do not declare a USB port, so the test adds that one line to the phone's list of features.

## On Android 8.0, 11, 13, 14 and 16 (emulator with 2 GB memory, virtual printers)

| Check | 8.0 | 11 | 13 | 14 | 16 |
|---|---|---|---|---|---|
| Share a file before the first start, share while another screen is open, share words and a web link, own private files refused | PASS | PASS | PASS | PASS | PASS |
| Every main screen opens. Word file from preview to "Printed" | PASS | PASS | PASS | PASS | PASS |
| The same in dark, and on a tablet screen | NOT RUN | NOT RUN | NOT RUN | PASS | NOT RUN |
| Epson L3150 that the network knows only as "port 9100": recognised, 3 pages of text, borderless photo and black and white | PASS | PASS | PASS | PASS | PASS |
| Four photos from the share menu: arrangements, spaces, dragging, crop, filter, full screen, preview | PASS | PASS | PASS | PASS | PASS |
| Whole, turned, mirrored and cropped photos end up on the page that way. A photo page survives a restart of the screen | PASS | PASS | PASS | PASS | PASS |
| PDF button, newest download in Android's list, preview | NOT RUN (the list of Android 8 only knows files that a browser downloaded) | PASS | PASS | PASS | PASS |
| Connected folder: its newest file is in Files and on Home, and opens | PASS | PASS | PASS | PASS | PASS |
| The first paper size follows the country of the phone's clock, not its language. Android 8.0 and 14 run all tests with the clock of India and American English, so with A4 | PASS | PASS | PASS | PASS | PASS |
| Update from version 1.0.21: printers, queue and recent files survive | PASS | PASS | PASS | PASS | PASS |
| The published version 1.0.21 with a saved Epson L3150 and its failed job: this version is installed over it, and **Try again** prints the same job | PASS | PASS | PASS | PASS | PASS |
| While the keyboard is open, every field and button can still be reached above it | PASS | PASS | PASS | PASS | PASS |
| Word, Excel, PowerPoint, text, CSV, mixed photos and PDF open with the right number of pages | PASS | PASS | PASS | PASS | PASS |
| Word margins are right, and the file opens in under 11 seconds | PASS | PASS | PASS | PASS | PASS |
| Locked, damaged and wrong-password PDF give a clear message, and good files still open afterwards | PASS | PASS | PASS | PASS | PASS |
| 17 damaged files, among them half downloads, empty files and PDFs without pages: each is repaired or named in a message, the app never closes, and a good file opens after each of them | PASS | PASS | PASS | PASS | PASS |
| 60 jobs in quick succession | PASS | PASS | PASS | PASS | PASS |
| Passport photo, card, label and ID card sizes in the PDF | PASS | PASS | PASS | PASS | PASS |
| A web page gets exactly the chosen margins | PASS | PASS | PASS | PASS | PASS |
| When WebView cannot print, the app draws the pages itself, with right margins and no line cut in two | PASS | PASS | PASS | PASS | PASS |
| Android ends WebView's drawing process while a Word file is being opened: the file still opens, and the app keeps running | PASS | PASS | PASS | PASS | PASS |
| Tapping Smart scanner always gives an answer: the scanner, or a hint with the other way to scan | PASS | PASS | PASS | PASS | PASS |
| Page drawn in bands equals the page drawn at once | PASS | PASS | PASS | PASS | PASS |
| PDF tools keep pages, order and rotation | PASS | PASS | PASS | PASS | PASS |
| PDF, PWG Raster and Apple Raster to CUPS `ippeveprinter` | PASS | PASS | PASS | PASS | PASS |
| Two-sided copies of an odd number of pages have a blank back in the right place | PASS | PASS | PASS | PASS | PASS |
| 100-page PDF and 50-megapixel photo without running out of memory | PASS | PASS | PASS | PASS | PASS |
| PCL, PostScript, ESC/POS and TSPL to port 9100, PCL over LPD, decoded on the other side | PASS | PASS | PASS | PASS | PASS |
| Printing from another app through Android's Print dialog | PASS | PASS | PASS | PASS | PASS |
| Release APK: start, make a calendar, open the photo page, add a printer by address, print a test page, and print a download (from Android 10) | PASS | PASS | PASS | PASS | PASS |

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
| USB cable pulled out, no paper, job cancelled over USB | RAN: PASS (virtual printer, see above) |
| Wi-Fi lost on a phone, the same faults on a real printer, permission denied on screen | NOT RUN (needs hardware or a person) |

## Bugs found by these tests, and what was done

| Root cause | Fix | Test that catches it |
|---|---|---|
| The app closed when a job began at the very moment when the print service ended itself. Version 1.0.21 had this too | The service only ends the start that it knows of | `jobsInQuickSuccessionDoNotEndTheApp` |
| A PDF that was cut off spoiled Android 8's own PDF renderer: from then on it refused every good file until the app was started again. Half a page could also have been printed without a word | The end of every PDF is checked first. Half downloads are refused, and a file that only lost its table is written anew | `damagedFilesNeverEndTheApp`, `PdfShapeTest` |
| Half a download, or an odd answer of a printer, could close the app, because libraries report such things with errors that nobody had announced. Found by random damage and by reading the code | Every call into a library, a driver or another app goes through one shield, which turns these errors into messages | `damagedFilesNeverEndTheApp`, `ShieldTest` |
| Messages about damaged files named the private copy instead of the file | They use the name that the user knows | `damagedFilesNeverEndTheApp` |
| The keyboard covered the lower fields and the button of a form | The page moves up | `nothingHidesBehindTheKeyboard` |
| On a real phone the processor sleeps soon after the screen goes dark, and a job could have stopped in the middle of a page. Emulators never sleep, so no test showed it. Found by reading the code | A lock keeps the phone awake for the time of a job | `runningJobCanBeCancelled` checks the lock |
| PrintNest was offered for shared words and links, but did nothing with them | Words become a page, links open as a web page | `sharedWordsBecomeAPage`, `aSharedLinkOpensAsAWebPage` |
| A phone in India that is set to "English (United States)" started with Letter paper instead of A4. Found by reading the code | The country comes from the phone's clock. The language only counts when the clock belongs to no country | `theClockDecidesAboutThePaper` |
| The PDF tools said "1 pages". Found by lint | A text of its own for one page | `ci/texts_check.py` looks for such texts in every build |
| The newest file of a connected folder was added to the left of the visible part of Recent files | The row goes back to its start | `FilesTest` |
| On a phone, the button of the empty photo page was cut off | A start screen of its own | `release_check.py` |
| On Android 8, one bad PDF makes Android's PDF renderer refuse every good file until restart | Files are checked with PdfBox first | `lockedAndDamagedPdf` |
| A printer that drops the line after the last byte was reported as a failed job | Errors after everything was handed over are ignored | `sendsPrinterLanguagesToPort9100` |
| WebView 133, delivered with Android 16, never answers when the side margins add up to about 2 inches or more, so Word files waited 90 seconds | The app adds margins itself, and waits 12 seconds at most before drawing the page on its own | `wordMarginsAreKeptWithoutWaiting` |
| That fix made slides spill onto a second page through rounding | A hair more room, and the exact slide size afterwards | `openOfficeFiles` |
| WebViews on Android 8 and 14 add 1 cm of margin when a page does not name one, found while checking the fix above | The margin is set to zero before printing | `wordMarginsAreKeptWithoutWaiting`, `webPagesGetTheChosenMargins` |
| The pages that the app draws itself cut lines in two, and later left thin slivers of the next line, because WebView scales differently when it draws into a PDF | Each page is drawn once into a picture, and that picture is cut in a gap | `pagesAreDrawnWhenThePrintEngineIsSilent` |
| When Android ends WebView's drawing process, it ends the whole app unless the app answers. Found by reading the code | The converter tries once more, the browser screen explains and offers Try again | `aDyingWebProcessDoesNotEndTheApp` |
| ML Kit's library contained an uploader for usage figures, against the rule of no tracking | Its entry is removed from the manifest, and CI checks every release APK for it | `usageLoggingHasNowhereToGo` |
| While a job waited for paper, the question "is there paper?" had to wait for the job. Found by reading the code | The status has a lock of its own | `step4_anEmptyPaperTrayIsWaitedFor` |
| Pages made in the app, such as passport photos, were shrunk a little to fit into the margins of the last document | They keep their own size now | `step9_aPhotoPageIsPrintedInItsTrueSize` |
| Nothing on screen explained a smart scanner that is slow, missing or broken | Progress line and hints | `smartScannerOpensOrExplains` |
| A file shared before the first start was lost, because the welcome screen came back over it | The welcome waits | `aFileSharedBeforeTheWelcomeOpens` |
| A file shared while another screen was open waited until Home was opened | The app goes to Home first | `aFileSharedWhileAnotherScreenIsOpenReplacesIt` |

## Not verified

- Wi-Fi, Bluetooth, Bluetooth LE, USB and Wi-Fi Direct on real devices: **not verified on hardware**. That includes the new Epson driver: no real printer has printed its data yet. The data is the same as that of Epson's own Linux driver, and the owner above prints with that driver on a real L3150 over USB
- The OTG switches of different phone brands. The help page names them from the makers' own descriptions
- Automatic discovery on a real network, because the emulator has no access to one
- Scanning a page with the smart scanner: on the emulators Google Play services did not start it. Network scanners were only tested against recorded and made-up answers
- TalkBack and 200% font size with a person

## About the test bench

On a fresh emulator Google Play services restarts itself once, and Android then ends every app that is using it at that moment. This happened to PrintNest in one run on Android 14. The log named the cause: "depends on provider com.google.android.gms/.fonts.provider.FontsProvider in dying proc". WebView asks that provider for fonts, so no app with a WebView can prevent it. A test is repeated once if, and only if, the log contains that line.

Two more things that looked like faults of the app came from the test tools:

- **"Detected multithreaded access to SnapshotStateObserver"**, once in many runs. The older test rule of Compose lets work that comes back from the background go on right there, and when its clock moves at that very moment, it measures the whole screen on the wrong thread. In the app itself this work always returns to the main thread. All tests use Compose's newer rule now, which does the same.
- **Tapping a file in Android 11's own list did nothing.** The tool that taps does not say on Android 11 that its taps come from a finger, and that list ignores all others. The test touches the glass of the emulator instead. A person's finger was never affected.

### How you can check it, in five minutes

1. Install the APK over the old version. Switch OTG on in the phone's Settings if it has that switch, and plug the printer in. It should be on the first screen within seconds.
2. Tap **Allow and connect**, then **Details** and **Print test page**. The ruler on the page should measure exactly.
3. Print a photo and a Word file.
4. In Chrome, choose Share, Print, and pick your printer.
5. If something fails, open the printer's page, tap **Run check** and then **Share technical details**.

## Hardware table

| Brand and model | Connection | Result |
|---|---|---|
| Epson L3150 | USB cable, port 9100 | version 1.0.21 FAILED (tried by the owner). This version: untested |
| any Wi-Fi inkjet or laser | IPP | untested |
| any network laser | Port 9100, LPD | untested |
| any USB printer | USB, IPP over USB | untested |
| any 58 mm or 80 mm receipt printer | Bluetooth | untested |
| any label printer | Bluetooth, USB | untested |
| any printer with Wi-Fi Direct | Wi-Fi Direct | untested |
| any all-in-one | Network scan | untested |
