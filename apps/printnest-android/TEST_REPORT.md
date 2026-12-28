# PrintNest and PrintNest Hub: test report

Labels: `RAN: PASS`, `RAN: FAIL`, `NOT RUN (reason)`. **Nothing here was tested with a real printer or scanner by the developer.** The owner of an Epson L3150 tried two earlier versions on the real device. This is what was wrong with them:

| What the owner saw | Cause | Fix | Test that would have caught it |
|---|---|---|---|
| 1.0.88: the name of the customer is missing on covers of New India | The reader expected the name on the line of its label. The paper itself was not at hand, only a picture of the cover without a name. So every way was built in which such a cell can be printed: a little lower, on two lines, below the label, with a number glued to it, beside a label with other words | The name is looked for in all these places. Numbers, "S/O" and the like are left out. If a paper is quite new, the user taps once on the right words, and the app remembers the place for this kind of paper | `theNameIsFoundHoweverItIsPrinted`, `whatWasShownOnceIsFoundOnTheNextPaper` |
| 1.0.51: "The scanner does not work, and the whole app closes" | The finished app is stripped of code that seems unused. Since version 9, Android's build tool also throws away constructors that are only called by their names. Google's scanner is started that way, so in the finished APK a part of it was missing, and a tap on it closed the app. The version for the tests is not stripped, so every test passed. Besides, PrintNest did not know the language in which Epson's all-in-ones scan | A scanner of its own with the camera, and a driver for Epson's scan language, over the cable and over Wi-Fi. Parts that are only found by name are kept | `ci/parts_check.py` looks into every finished APK. It refuses 1.0.51. `ci/release_check.py` uses the camera, the letter reader and a locked PDF in the finished APK, `ci/release_usb.py` scans with it |
| 1.0.51: "Compression is not working" | Every page became a picture of high quality. A normal PDF grew by that, and its letters were no longer sharp | The size can be chosen in KB or MB. First everything unneeded is thrown out without any loss, then only photos are packed tighter, as far as the size asks for. What cannot be reached is said | `aFileBecomesAsSmallAsWanted` |
| 1.0.21: "This printer needs its own driver. It only accepts a private language (ESCPL2)" | Epson's inkjet language ESC/P-R was missing, and the printer was on the list of printers that cannot work | A driver for ESC/P-R and a list of 586 Epson models. Printers saved by the old version are repaired by themselves | `printsOnAnEpsonL3150ByItsAddress` |
| 1.0.21: Printing over USB did nothing | The same missing language. Besides, the app did not register for USB printers, so Android never offered it, a block was given up after 10 seconds and sent again, colour was switched off for every USB printer, and nothing explained the OTG switch of the phone | New USB transport, a follower that saves and selects a printer when it is plugged in, and a help page that shows what the phone sees | `UsbPrinterTest`, 12 steps |
| 1.0.21: The collage left wide gaps, or cut the photos | It only knew equal boxes | Photo pages that keep every photo whole | `wholePhotosStandNextToEachOther`, `mixedPhotosFillThePageLikeAMosaic` |

The results belong to the [GitHub Actions run](https://github.com/notmymeritbutbygracedevolpers/notmymeritbutbygracedevolpers.github.io/actions/workflows/printnest-apk.yml) of the newest commit. All Android versions have to pass every check marked PASS, or the run is red. When the branch is merged into `main`, the same workflow repeats the checks on Android 8, 14 and 16 and then publishes the release. The version and commit of a release are on its page.

All test files are made up. The policies in them have the layout of real ones, with invented names, numbers and amounts.

## Build

| Check | Result |
|---|---|
| Both apps: `assembleDebug`, the test APKs, `assembleRelease` with R8 | RAN: PASS |
| `test`: 313 tests | RAN: PASS |
| `lint` for both apps | RAN: PASS. 0 errors, about 170 warnings each. What is left are matters of style, texts with numbers that have a text of their own for "1", hyphens in examples such as "1-3,5", and one class of a library that is not in the finished APK |
| `detekt` | RAN: PASS |
| `apksigner verify`: APK Signature Scheme v2 | RAN: PASS. Signed with the shared test key, see README |
| `zipalign -c -P 16`: aligned for 16 KB memory pages | RAN: PASS |
| Only one class in each finished APK decides about certificates: the app's own check, which knows each printer by its fingerprint. `ci/trust_check.py` | RAN: PASS |
| Every part of the finished APKs that is only made by its name still has its constructor. `ci/parts_check.py` | RAN: PASS. The same check refuses the APK of version 1.0.51 |
| Nothing is worked out and then dropped: the compiler lists every unused result, and `ci/lost_check.py` refuses those that must arrive somewhere | RAN: PASS |
| Known advertising, analytics or tracking libraries among all 384 dependencies | RAN: PASS, none found |
| Google's usage logging, which ML Kit brings along, has nowhere to send to | RAN: PASS. The code is in the APK, but its sender is removed from the manifest |

## Protocols and page languages, on the computer

| Check | Result |
|---|---|
| Paper, page ranges, layout, scaling, booklet, poster, duplex order, job states, printer languages, Epson models, photo pages, names of files, unexpected errors, TIFF and Photoshop pictures, pages in colour and in black and white, cutting out persons: 85 tests | RAN: PASS |
| Policies of four insurers in six layouts are read completely, amounts are checked against their words, contacts are suggested by name, place and number, a number that was picked once is remembered, words are found where they stand, papers that are no policies are put aside after three pages, places that a user has shown are found on the next paper, messages for WhatsApp: 38 tests. The layouts were also tried with the owner's own files, which are not part of the project | RAN: PASS |
| Funeral cards, calendars, addresses, card copies, passport sheets in 7 sizes on 4 papers, their SVG files, real frames and their openings, candles that stand on their feet, words that stay clear of flowers and frames on wide cards, layouts for papers: 29 tests | RAN: PASS |
| Epson's scan language against `ci/epson_scanner.py`: areas, sharpness, long pages, cancelling, busy scanner, damaged answers: 10 tests. The pretend scanner itself was tried with the free scanner software SANE, which scans with it | RAN: PASS |
| Epson ESC/P-R against the output of Epson's own Linux driver 1.7.17 for the L3150: 18 paper sizes, 4 borderless sizes, 7 paper types, two qualities, colour and grey, up to 3 pages. Run by hand, not part of CI | RAN: PASS. 48 of 48 cases have the same bytes, apart from the clock time |
| What the page of a print run says while papers come out, fail, are stopped, or are deleted from the queue: 4 tests | RAN: PASS |
| USB transport against a pretend port: long waits, short writes, unplugging, cancelling, answers of the printer: 8 tests | RAN: PASS |
| IPP messages byte by byte, damaged answers, chunked upload: 13 tests | RAN: PASS |
| PWG Raster, Apple Raster, PCL 5, PostScript and ESC/P-R, decoded again by the project's own decoders and compared: 16 tests | RAN: PASS |
| ESC/POS, TSPL and ZPL, decoded again: 4 tests | RAN: PASS |
| LPD, SNMP, address search, connection check, changed certificate refused: 10 tests | RAN: PASS |
| Word, Excel, PowerPoint, CSV, Markdown and RTF are read, and Word, Excel, PowerPoint and RTF files are written: 22 tests | RAN: PASS |
| Network scanner client, damaged answers: 4 tests | RAN: PASS |
| Random damage: 22,000 changed Word, Excel and PowerPoint files, 14,000 PDFs cut off at every place, and over a million changed answers of printers and scanners, number formats, texts and page ranges. Run by hand, not part of CI | RAN: PASS. It found three errors that would have ended the app. They are fixed, and each has a test of its own now |
| Discovery records, page edge finder, file types, damaged ends of PDFs, places of writing on a page that is turned or cut: 17 tests | RAN: PASS |
| Decoding PostScript with Ghostscript and PCL with GhostPCL | NOT RUN (running the downloaded programs was not permitted in the build session) |

## Printing over the USB port, on Android 11, 13, 14 and 16

`ci/usb_printer.py` is a USB printer made of software. It describes itself field by field like a real Epson L3150: a scanner, the printer and "EPSON Utility" on one cable. The scanner answers in Epson's scan language and delivers a page of its own. The description comes from [an owner who published it](https://forums.freebsd.org/goto/post?id=526615). Linux takes it for a real device, and the emulator hands it on to Android. Everything between the app and the cable is the real thing: Android's USB system, its permission question, and the transfers. Only the printer behind it is made of software. What it receives is decoded by a second program and compared with the file.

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
| **Scanning over the same cable:** quick look, part of the glass, page with the right colours and size | PASS | PASS | PASS | PASS |
| Cable printing switched off in the app: the lamp is red and says why, and a print is refused with the reason. Switched on again: green | PASS | PASS | PASS | PASS |
| **Release APK:** plug in, allow, print the test page, scan a page | PASS | PASS | PASS | PASS |
| Android 10 | NOT RUN (its emulator does not hand the USB port on to Android) | | | |
| Android 8, 9, 12 and 15 | NOT RUN (not tried) | | | |

All rows marked PASS were run (`RAN`). The emulator images do not declare a USB port, so the test adds that one line to the phone's list of features.

## On Android 8.0, 11, 13, 14 and 16 (emulator with 2 GB memory, virtual printers)

| Check | 8.0 | 11 | 13 | 14 | 16 |
|---|---|---|---|---|---|
| **Policy cover** drawn by the app against the owner's web page drawn by Chrome, with the same invented words: no part is off by more than 0.4 mm | PASS | PASS | PASS | PASS | PASS |
| The cover in the PDF has its true size, 210 x 297 mm | PASS | PASS | PASS | PASS | PASS |
| A policy PDF is recognised, its cover is filled in, then: once in colour, twice in black and white, "Ready to print the cover?", the cover in colour | PASS | PASS | PASS | PASS | PASS |
| A tap on **Print** at the first possible moment prints all copies of a policy and asks for its cover | PASS | PASS | PASS | PASS | PASS |
| An amount that was corrected in the cover studio is on the printed cover | PASS | PASS | PASS | PASS | PASS |
| The phone number is hidden in the policy: the contact that fits is offered, and one tap puts it on the cover | PASS | PASS | PASS | PASS | PASS |
| 28 funeral cards with real frames and flowers and 21 drawn ones, upright and sideways, 16 calendars for a month and for a whole year, 16 sheets for card copies and 5 kinds of address are drawn and not empty | PASS | PASS | PASS | PASS | PASS |
| **A person is cut out** of a portrait for which every dot is known: more than 95% agreement, a wall in plain blue, and the face keeps its colour | PASS | PASS | PASS | PASS | PASS |
| Photos of the photo page and pages of a scan go straight into a layout of cards. An empty layout can be opened from the scanner too | PASS | PASS | PASS | PASS | PASS |
| **Colour page by page:** the first of ten pages is printed in colour, the rest in black and white, as two jobs | PASS | PASS | PASS | PASS | PASS |
| **Magnifying glass:** held picture, white letters on black, and the text is read | says that no camera answers | PASS | says that no camera answers | PASS | says that no camera answers |
| **Campus Print:** sign in, orders arrive, one is printed with the wanted copies in black and white, paid, ready, sign out | PASS | PASS | PASS | PASS | PASS |
| A policy that is new on the phone is announced with a notice, and its button opens it | PASS | PASS | PASS | PASS | PASS |
| A calendar of 12 pages as PDF in true size, SVG, PNG, JPG and WebP | PASS | PASS | PASS | PASS | PASS |
| Galleries, card editor and "My days" of the calendar, used through the screen | PASS | PASS | PASS | PASS | PASS |
| **Every tool of the design editor** changes the saved design: text, font, size, colour, side, spaces, copy, delete, undo, moving, resizing and turning with a finger, layers, drawing, QR code, barcode, background, pages. A change that is a moment old survives leaving the page | PASS | PASS | PASS | PASS | PASS |
| **Every control of the cover studio** changes the saved cover: texts, free texts, place, size, angle, colour, frame, side, own places for all covers, seals, undo | PASS | PASS | PASS | PASS | PASS |
| An address that was typed is on the paper, also without a tap on "Add this address". Two own notes on one day of the calendar are kept | PASS | PASS | PASS | PASS | PASS |
| Passport photos: a photo from Android's own photo page is turned and cut in the exact shape, put on the whole sheet, gets a border and another look, and one copy is changed alone | NOT RUN | NOT RUN | PASS | PASS | PASS |
| Pen stroke and signature are on the page of the new file, and its words are still words. A page that was taken out stays away. Going back with unsaved marks asks first | PASS | PASS | PASS | PASS | PASS |
| Words that are written over a covered place can be seen. What was covered is neither seen nor left in the file | PASS | PASS | PASS | PASS | PASS |
| What was written on a scanned page stays on its place when the page is turned or cut afterwards | PASS | PASS | PASS | PASS | PASS |
| A PDF form is filled in, and the answers become a part of the page | PASS | PASS | PASS | PASS | PASS |
| Save on this phone: the file lies in Downloads with the right size, and the same name can be saved 36 times | PASS | PASS | PASS | PASS | PASS |
| A scan of three pages is shrunk to 1 MB, 500 kB and 200 kB. What cannot be reached is said | PASS | PASS | PASS | PASS | PASS |
| Files with repeated logos, loose pieces and a policy lose more than half of their size without loss: the same words, and pages that are equal to the last dot | PASS | PASS | PASS | PASS | PASS |
| Split by pages, by own parts and by size. Lock with a password. A Word file from a PDF, which the app can open again | PASS | PASS | PASS | PASS | PASS |
| Letters of a scanned page are read, also when the page is stored turned, and they lie where they are seen | PASS | PASS | PASS | PASS | PASS |
| The same tools used through the screen: a download is made smaller, split into parts and turned into a Word file | NOT RUN (the list of Android 8 only knows files that a browser downloaded) | PASS | PASS | PASS | PASS |
| Viewer: search with all places counted, copy all words, the pages for writing and for sorting | PASS | PASS | PASS | PASS | PASS |
| Epson scanner on the network: quick look, crop frame, page, print | PASS | PASS | PASS | PASS | PASS |
| Pages of a scan are kept in files at once, and become a PDF | PASS | PASS | PASS | PASS | PASS |
| Camera: two pages one after the other. Whoever leaves while the app is taking a page by itself hears nothing more of it. A page that was taken with the button is still added | says that no camera answers | PASS | says that no camera answers | PASS | says that no camera answers |
| A scanner that is switched off: the page says so, **Try again** works, and nothing is heard of it once the page was left | PASS | PASS | PASS | PASS | PASS |
| An error that nobody has foreseen is said in words, and the app stays open. Every other test stops as soon as such an error is on the screen | PASS | PASS | PASS | PASS | PASS |
| Going back to the first page while papers come out: its card comes and goes by itself | PASS | PASS | PASS | PASS | PASS |
| **Stop** while printing: the page says that it was stopped, the cover is not asked for, and the first page waits for nothing | PASS | PASS | PASS | PASS | PASS |
| Going back while a PDF tool is still working ends it, and its answer does not come up on another page | PASS | PASS | PASS | PASS | PASS |
| Two quick taps on a button open one page, and two on the back arrow close one page | PASS | PASS | PASS | PASS | PASS |
| Share a file before the first start, share while another screen is open, share words and a web link, own private files refused | PASS | PASS | PASS | PASS | PASS |
| Every main screen opens. A web page is opened and becomes a preview. Word file from preview to "Printed". The words of the last business card are there again | PASS | PASS | PASS | PASS | PASS |
| The same in dark, and on a tablet screen | NOT RUN | NOT RUN | NOT RUN | PASS | NOT RUN |
| With the phone on its side: every main screen, a web page, photo page, policy with its cover, every control of the cover studio, card editor with all its tools, calendar, reader, signature, covering up, typing above the keyboard, scanning with the glass and the camera | PASS | NOT RUN | NOT RUN | PASS | NOT RUN |
| Turning the phone in the middle of a signature: the strokes and all other marks stay | PASS | PASS | PASS | PASS | PASS |
| Epson L3150 that the network knows only as "port 9100": recognised, 3 pages of text, borderless photo and black and white | PASS | PASS | PASS | PASS | PASS |
| Four photos from the share menu: arrangements, spaces, dragging, crop, filter, full screen, preview | PASS | PASS | PASS | PASS | PASS |
| Whole, turned, mirrored and cropped photos end up on the page that way. A photo page survives a restart of the screen | PASS | PASS | PASS | PASS | PASS |
| PDF button, newest download in Android's list, preview | NOT RUN (the list of Android 8 only knows files that a browser downloaded) | PASS | PASS | PASS | PASS |
| Connected folder: its newest file is in Files and on Home, and opens | PASS | PASS | PASS | PASS | PASS |
| The first paper size follows the country of the phone's clock, not its language. Android 8.0 and 14 run all tests with the clock of India and American English, so with A4 | PASS | PASS | PASS | PASS | PASS |
| Update from version 1.0.21: printers, queue and recent files survive | PASS | PASS | PASS | PASS | PASS |
| The published version 1.0.21 with a saved Epson L3150 and its failed job: this version is installed over it, and **Try again** prints the same job | PASS | PASS | PASS | PASS | PASS |
| While the keyboard is open, every field and button can still be reached above it, on the page for a new printer and in the cover studio | PASS | PASS | PASS | PASS | PASS |
| Word, Excel, PowerPoint, text, CSV, mixed photos and PDF open with the right number of pages | PASS | PASS | PASS | PASS | PASS |
| Word margins are right, and the file opens in under 11 seconds | PASS | PASS | PASS | PASS | PASS |
| Locked, damaged and wrong-password PDF give a clear message, and good files still open afterwards | PASS | PASS | PASS | PASS | PASS |
| 17 damaged files, among them half downloads, empty files and PDFs without pages: each is repaired or named in a message, the app never closes, and a good file opens after each of them | PASS | PASS | PASS | PASS | PASS |
| 60 jobs in quick succession | PASS | PASS | PASS | PASS | PASS |
| Card and label sizes in the PDF | PASS | PASS | PASS | PASS | PASS |
| A web page gets exactly the chosen margins | PASS | PASS | PASS | PASS | PASS |
| When WebView cannot print, the app draws the pages itself, with right margins and no line cut in two | PASS | PASS | PASS | PASS | PASS |
| Android ends WebView's drawing process while a Word file is being opened: the file still opens, and the app keeps running | PASS | PASS | PASS | PASS | PASS |
| Page drawn in bands equals the page drawn at once | PASS | PASS | PASS | PASS | PASS |
| PDF tools keep pages, order and rotation | PASS | PASS | PASS | PASS | PASS |
| PDF, PWG Raster and Apple Raster to CUPS `ippeveprinter` | PASS | PASS | PASS | PASS | PASS |
| Two-sided copies of an odd number of pages have a blank back in the right place | PASS | PASS | PASS | PASS | PASS |
| 100-page PDF and 50-megapixel photo without running out of memory | PASS | PASS | PASS | PASS | PASS |
| PCL, PostScript, ESC/POS and TSPL to port 9100, PCL over LPD, decoded on the other side | PASS | PASS | PASS | PASS | PASS |
| Printing from another app through Android's Print dialog | PASS | PASS | PASS | PASS | PASS |
| The list of all files of the phone: newest PDFs on Home and behind the **PDF** button, a new download shows up by itself and opens as a policy, although half a download and a locked file are in the list | PASS | PASS | PASS | PASS | PASS |
| Release APK: start, make a calendar, open the photo page, add a printer by address, print a test page, and print a download (from Android 10) | PASS | PASS | PASS | PASS | PASS |
| Release APK: read a policy and fill in its cover, open a PDF with a password, set a password, read the letters of a scan, open the camera | NOT RUN | NOT RUN | PASS | PASS | PASS |

| All widgets of PrintNest in all sizes, light and dark, and with letters 15% and 30% larger: not one part is cut off, and with usual letters no word of the app is shortened | PASS | PASS | PASS | PASS | PASS |

All rows marked PASS or FAIL were run (`RAN`).

## PrintNest Hub, on Android 8.0, 11, 13, 14 and 16

The world around the hub is made up: `ci/world.js` is the portal of an invented insurer, the user's Google Sheet and a print desk, all in one. All people, numbers and policies in it are invented.

| Check | 8.0 | 11 | 13 | 14 | 16 |
|---|---|---|---|---|---|
| Every page opens: hub, clients and search, a folder with its papers, renewals, a policy, the message for WhatsApp, jobs, books, one month, the year with its chart, portals, premium, age, Google Sheet, settings, widgets, magnifying glass, and Create, Printers and Queue with a way back | PASS | PASS | PASS | PASS | PASS |
| The same in dark and on a tablet | NOT RUN | NOT RUN | NOT RUN | PASS | NOT RUN |
| The same on a phone that lies on its side. All five places are in sight | PASS | NOT RUN | NOT RUN | PASS | NOT RUN |
| RC book, front and back, and Aadhaar are ticked in a folder, go onto one A4 page, are changed in the editor and become a preview. The page is kept in the folder | PASS | PASS | PASS | PASS | PASS |
| A printed policy makes the folder, the renewal and the line in the register by itself. The same person gets one folder, not two | PASS | PASS | PASS | PASS | PASS |
| **Portal:** the login is typed once and only kept after the question. It is filled in by itself at the next sign-in, and also after going back. It can be forgotten | PASS | PASS | PASS | PASS | PASS |
| **Portal:** a list of three renewals is read from the page and taken over. A policy that is downloaded is recognised and announced, also when a script in the page has made the file | PASS | PASS | PASS | PASS | PASS |
| **Google Sheet:** a wrong key is explained. All lines arrive there, papers go to the Drive and come back. A job that was written at the computer arrives on the phone. A change goes out by itself | PASS | PASS | PASS | PASS | PASS |
| **Notices** for a renewal, a job and the morning are in Android's list, with their pictures and buttons, and lead to the right page | PASS | PASS | PASS | PASS | PASS |
| **All nine widgets in all sizes**, light and dark, and with letters 15% and 30% larger: not one part is cut off, and with usual letters no word of the app is shortened | PASS | PASS | PASS | PASS | PASS |
| A widget is put on the home screen through Android's own question | NOT RUN | NOT RUN | PASS | PASS | PASS |
| Seal, covers, designs, signatures and printers come over from PrintNest. A parcel with a name that leads elsewhere does no harm | PASS | PASS | PASS | PASS | PASS |
| **Finished APK, by finger only:** the hub asks PrintNest for its things and gets them, a folder, a job, a page of the register up to the preview, and PrintNest inside | PASS | PASS | PASS | PASS | PASS |

On the computer:

| Check | Result |
|---|---|
| Renewals, groups by days, books, money, premium, age, sync, lists of insurers in Excel and CSV, reading tables and cards of a page, scripts that old web engines understand as well, Campus Print: 50 tests | RAN: PASS |
| What is asked for while a page is still busy waits for its turn, two taps on the same button count once, and an error does not hold up the rest: 3 tests | RAN: PASS |
| The script for the Google Sheet, run with stand-ins for Google's services. `ci/desk/script_check.js` | RAN: PASS |
| The page for the computer as a file, served by the script, and inside Claude: phone, sheet and page change the same data, and all three agree afterwards. The icon beside the clock tells what is due, once. `ci/desk/check.js` | RAN: PASS |
| The scripts for portals in Chrome: a login is found, filled in once, and only on its own computer. Files are caught from links, from scripts that throw them away at once, from frames, out of the link itself, and as the answer to a form. `ci/desk/pages_check.js` | RAN: PASS |
| The real portals of NIC, Star Health, HITPA and mParivahan, a real Google account, WhatsApp | NOT RUN (the developer does not use the logins of others, and WhatsApp is not on the emulators) |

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
| Whoever printed a policy out of a portal and came back found the portal loaded anew, so a list that had been searched for was gone. With the old web engine of Android 8 the page was even empty, and the policy arrived a second time, because that engine calls a download a new page | The page of a portal goes on living while another page of the app is open, and only what has really opened counts as a page | `aPortalKeepsItsLogin` |
| Web engines from before 2020 do not say which button has sent a form, so a policy that is the answer to a form could not be fetched. Found by reading the code | The app remembers the button | `ci/desk/pages_check.js` |
| While a page of the hub was still saving something, the next wish was dropped without a word, for example the pictures of a second paper. In Campus Print, **It is ready** right after **Paid in cash** did nothing. Found on a phone in the cloud that was slow for a moment | Every wish waits for its turn, and Campus Print shows a change at once | `TurnsTest`, `anOrderIsPrintedAsAskedFor` |
| Whoever added pictures of a paper, or tapped a change in Campus Print, and went back at once, interrupted the saving. Found by reading the code | What was begun is finished although the page is closed | none, the time is too short for a test tool |
| On wide memorial cards leaves reached into the dates, and on the card with one large photo the words lay on the face | The words begin where the leaves end, and the photo goes over into the dark beside the face | `onAWideCardTheWordsStandBesideThePhoto`, `everyRealCardIsDrawn` |
| In narrow widgets names, numbers of vehicles and dates ended in dots, and amounts could be cut in two | Smaller letters, two lines for a long name, and below it only as many facts as fit as a whole | `everyWidgetIsDrawnInAllSizes` |
| In low widgets numbers and words were cut in two at the lower edge. The test had only looked whether anything was drawn | Every piece of a widget says how high it is. What does not fit stays out | `everyWidgetIsDrawnInAllSizes`, `largeLettersFitToo` |
| A login could have been kept without its last letters. The app looked at the form every 0.7 seconds, and somebody who types quickly and taps at once is faster | The form is also read in the moment when the finger touches the page | `aPortalKeepsItsLogin` |
| After going back to the login page of a portal the name was there, put in by the page itself, and the password stayed empty | The password is filled in when the name is the same | `aPortalKeepsItsLogin` |
| A file that a script in a portal makes and throws away right after the tap could not be fetched any more. Found by reading the code | The page keeps the last ones for the app | `ci/desk/pages_check.js` |
| In the hub, **Create**, **Printers** and **Print queue** had no way back, because they are tabs in PrintNest | An arrow wherever such a page is no tab | `everyPageOpens` |
| Forms opened only halfway, and their button was out of sight. On a low screen the end of some lists could not be reached | They open in full height, can be scrolled, and the button stays in sight | `ci/hub_check.py`, `everyPageOpens` on its side |
| With five places at the side, the last one lay below the edge of a phone on its side | The places share the height | `everyPageOpens` on its side |
| On a tablet, the picture of a guide was drawn over the text below it | The picture keeps its shape in any box | `aGuideKeepsItsShapeInAnyBox` |
| The samples of styles in the design editor all had the name of the typeface for people who have the screen read to them | Each says the name of its style | `everyToolOfTheEditorWorks` |
| **Letters and colour** opened the field for the words, and with it the keyboard over the page. On a phone on its side, **Print** could not be seen then | It opens the styles | `galleriesAndTheEditor` on its side |
| The keyboard came up over the first page of the hub when somebody typed a name there and went on quickly | It is closed until the page is calm | `everyPageOpens` |
| On its side, title and search field left no room for the clients that were found while the keyboard was open | The title steps aside | pictures of the test on its side |
| In the finished APK, reading the letters of a scan said that the file is damaged. The build had thrown away a constructor that only a name leads to. The same fault closed version 1.0.51 when its scanner was opened | Such parts are kept, and every finished APK is searched for them | `ci/parts_check.py`, "Read a scan" in `ci/release_check.py` |
| A scanner that did not answer could not be asked again: **Try again** stayed grey. When the page had been left once before, the second error was not even said, and the page waited forever. Found by reading the code | The page always comes to rest, and every try has a stop sign of its own | `aScannerThatDoesNotAnswer` |
| Leaving the camera while the app was taking a page by itself brought up "Something went wrong" on the next page. Found on a picture of a test that had passed | A picture that nobody waits for is left out without a word. Every test now ends when an unforeseen error is on the screen | `theCameraTakesPages`, `Walker.calm` |
| A square cut out of the picture of a very long chat is a thin strip. Pulling its edge at the end of the picture closed the app. Found by reading the code | The edge of the picture counts more than the least size of a cut | `theCropFrameFollowsTheFinger` |
| A printer that had got a new name could be in the list twice, with the same address. The list refuses such doubles, and that would have closed the app. Found by reading the code | One address is one printer, and the list takes doubles | `mergesRecordsForOnePrinter` |
| After **Stop**, the page said "Everything is with the printer". After the queue was cleared, the first page said "Printing" until the app was started again. Found by reading the code | The run knows what was stopped, left out and deleted | `RunStateTest`, `aStoppedRunSaysSo` |
| Whoever went back while a PDF tool was working could find its result on the page of another tool. Found by reading the code | Going back ends the work | `aToolThatWasLeftStaysSilent` |
| After **Cover up**, words were written in white as well, so nothing could be seen of them. Found by reading the code | The pen, the marker and the cover each keep a colour of their own | `wordsOverACoveredPlaceAreSeen` |
| Turning the phone threw away what was being written on a page, and closed the place to sign. On its side, the button below that place could not be reached, and the camera page showed its frame in the wrong place. Found by reading the code | Pages go on living when the phone is turned, and tools stand beside the page on a low screen | `marksAndPagesAreKept`, `ScreensTest` and others with the phone on its side |
| On a phone that lay on its side, bars and large buttons left only a strip for the page. In the preview of a policy, things lay on top of each other, and on phones with buttons at the side Android's own buttons covered the edge of some pages. Found on the first pictures of a small phone that really lay on its side | The page gets the height and the tools stand beside it. Nothing lies under Android's buttons or the hole for the camera. While the keyboard is open, titles and large buttons make room for it | `ScreensTest`, `AgentTest`, `aCoverIsFilledInAboveTheKeyboard` and others with the phone on its side |
| Words that were covered up in a PDF could still be copied out of the file, as in most programs. Found by the test for the fault above | A page with a cover becomes a sharp picture, and nothing else of it stays in the file | `wordsOverACoveredPlaceAreSeen` |
| **Turn** in the cutting tool showed nothing before **Done**, and a passport photo that was turned there lost its shape. Found by reading the code | The photo turns at once, and the cut keeps its shape | `aPassportSheetGetsItsPhoto`, `CarryTest` |
| A signature on a scanned page stayed where it was when the page was turned or cut afterwards. Found by reading the code | It goes with the page | `writingStaysOnItsPlace`, `CarryTest` |
| One wrong tap deleted a seal, an earlier cover, a design, a scanned page or all signatures. Found by reading the code | The app asks first | `everyControlOfTheCoverWorks` |
| Whoever tapped **Print** before a policy was recognised got one copy, and nobody asked for the cover. Found by reading the code | The button comes in the moment when the kind of paper is known, after six seconds at the latest | `aQuickTapForgetsNothing` |
| **Read a scan** left out pages that are stored turned, as many scanners do. A scan without a single letter was reported as done. Found by reading the code | The letters are turned with the page. The app says so when it finds none | `turnedScansAreRead` |
| "K.M. Varghese" was saved as "K.M.pdf", and Malayalam names lost the signs of their vowels. Found by reading the code | Only the endings of files are taken off, and every letter stays | `FileNamesTest` |
| On Android 8, the keyboard still covered a web page that had just been opened. Found on a picture of a test | It closes | `everyScreenOpens` |
| Two quick taps on the back arrow closed the first page too, and the app was empty. Two quick taps on **Print cover** could print two covers. Found by reading the code | Each works once | `everyScreenOpens` |
| When something failed that a page had not foreseen, its waiting sign stayed, and its buttons stayed grey. A full phone was called a damaged file. Found by reading the code | All pages end their work in the same way, and the reason is said | `ShieldTest` |
| After the question for the contacts had been refused twice, the button did nothing any more. Found by reading the code | It opens the settings of the phone, and says so | none, Android's question needs a person |
| In the design editor, changes of size, font, colour, place, border and shape were lost. The parameter of a function had the name of another function, and Kotlin takes the parameter. The tests had only typed into the text fields. Found by reading the code | Another name. The compiler's list of unused results is checked in every build | `everyToolOfTheEditorWorks`, `ci/lost_check.py` |
| On Android 8 and 9, "Save on this phone" failed with "No such file or directory". The app asked only for the right to write, but Android opens the storage only when reading is allowed too | It asks for both in one question | `aFileIsSavedOnThePhone` on Android 8 |
| Android refuses the 33rd file with the same name, so "Save" would have stopped working after a month of covers. Found by reading the code | The time becomes a part of the name | `theSameNameCanBeSavedAgainAndAgain` |
| Copying the text of a very long document would have closed the app, because Android's clipboard takes about one megabyte. Found by reading the code | Long texts are not copied. The app says so and offers a text file | `aVeryLongTextIsNotCopied` |
| An address that was typed but not "added" was missing on the paper. Found by reading the code | It counts from the first letter on | `aTypedAddressIsOnThePaper` |
| Pen strokes were lost without a question when somebody went back. The last half second of changes in the design editor and the cover studio was lost when the page was left at once. Found by reading the code | A question, and a last save | `marksAndPagesAreKept`, `everyToolOfTheEditorWorks` |
| The list of all files drew small pictures of PDFs that nobody had checked yet. On old versions of Android, one download that was cut off would have made the app refuse every PDF until it was started again. Found by reading the code | Only files that are whole and not locked are drawn, all others get an icon | `newFilesComeByThemselves` |
| Hundreds of new photos would have pushed older papers off that list. Found by reading the code | Papers and photos have places of their own | `papersAndPhotosHaveTheirOwnPlaces` |
| A cover that was corrected in the studio was printed uncorrected after the papers, because the preview and the print run held copies of their own. Found by reading the code | One draft for each document, which all pages show and print | `aPolicyAndItsCover` |
| Android closed the whole app when the work of a page ended with an error that nobody had foreseen, for example a damaged picture for a signature | Every page works in a scope that says the error in words | `MishapTest` |
| One photo with exactly the shape of its frame stopped the drawing of a whole page. Rounding made the room for moving it smaller than nothing | The room is never below zero | `roundingNeverStopsAPhoto` |
| Shrinking a PDF stopped with "recycled bitmap", because the PDF library keeps a picture that it has unpacked | Pictures are unpacked into a copy of the app's own | `aFileBecomesAsSmallAsWanted` |
| A PDF that is written in hundreds of short pieces did not shrink at all, although most of it was air | The pieces of a page are joined first. Such a file shrinks to a tenth without loss | `aFileIsPackedWithoutAnyLoss` |
| With the cable switched off in the app, the lamp still said "Ready" for a printer on the cable | The lamp looks at the kind of connection | `step9c_theCableCanBeSwitchedOffAndOn` |
| On a small phone the page in the preview was as small as a stamp, and labels were cut off | One long page with a large picture, and labels that break only between words | `ScreensTest` and `AgentTest` on a screen of 360 x 640 |
| Searching for "Line 7" also marked "Line 17" | Only the first word may begin and only the last may end in the middle of a word | `wordsAreFoundWhereTheyStand` |
| On sideways cards, names ran into the wreath around the photo | The words start where the flowers end | `namesStayClearOfTheWreath` |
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
| A file shared before the first start was lost, because the welcome screen came back over it | The welcome waits | `aFileSharedBeforeTheWelcomeOpens` |
| A file shared while another screen was open waited until Home was opened | The app goes to Home first | `aFileSharedWhileAnotherScreenIsOpenReplacesIt` |

## Not verified

- The hub with real portals, a real Google account and WhatsApp. The developer does not sign in with the logins of others. What stands in for them is described above
- Printing and scanning over USB, Wi-Fi, Bluetooth, Bluetooth LE and Wi-Fi Direct on real devices: **not verified on hardware by the developer**. The print data is the same as that of Epson's own Linux driver for the L3150. The scan driver was tested against a scanner made of software, and the free scanner software SANE understands that scanner as well. A real one can still behave differently
- The OTG switches of different phone brands. The help page names them from the makers' own descriptions
- Automatic discovery on a real network, because the emulator has no access to one
- Handing a file or a message to a chosen person in WhatsApp, because WhatsApp is not on the emulators
- Android's own switch for all files. In the test a command moves it, not a finger
- How well the background is taken out of real photos. It was measured with a drawn portrait only
- How well the camera finds real papers. The emulator's camera shows a drawn room. The search for the edges was tested with drawn photos of pages
- TalkBack and 200% font size with a person

## About the test bench

On a fresh emulator Google Play services restarts itself once, and Android then ends every app that is using it at that moment. This happened to PrintNest in one run on Android 14. The log named the cause: "depends on provider com.google.android.gms/.fonts.provider.FontsProvider in dying proc". WebView asks that provider for fonts, so no app with a WebView can prevent it. In two other runs on Android 14 the screen stayed black for a while, because something else on the emulator had come to the front or the emulator drew nothing. A test is repeated if, and only if, the log contains that line, or the test tool reports that something covers the app. The log of the run says so then.

Two more things that looked like faults of the app came from the test tools:

- **"Detected multithreaded access to SnapshotStateObserver"**, once in many runs. The older test rule of Compose lets work that comes back from the background go on right there, and when its clock moves at that very moment, it measures the whole screen on the wrong thread. In the app itself this work always returns to the main thread. All tests use Compose's newer rule now, which does the same.
- **Tapping a file in Android 11's own list did nothing.** The tool that taps does not say on Android 11 that its taps come from a finger, and that list ignores all others. The test touches the glass of the emulator instead. A person's finger was never affected.

### How you can check it, in ten minutes

1. Install the APK over the old version. Switch OTG on in the phone's Settings if it has that switch, and plug the printer in. The lamp on the first screen should be green within seconds.
2. Tap the name of the printer below **Ready**, then **Print test page**. The ruler on the page should measure exactly.
3. Tap **Scan**, then your printer. **Look first** should show what lies on the glass.
4. Open a policy, compare the name, the amount and the dates in the panel with the paper, and print it with its cover.
5. If something fails, open the printer's page, tap **Run check** and then **Share technical details**.
6. In the hub, open a portal under **Portals**, sign in, and let it keep the login. Close the portal, open it again: the login should be filled in.
7. Open the list of renewals there and tap **Read this page**. If nothing is found, download the list as Excel and take it over with **Renewals, +, From a list**.

## Hardware table

| Brand and model | Connection | Result |
|---|---|---|
| Epson L3150 | USB cable | tried by the owner: 1.0.21 did not print. With 1.0.51 the scanner closed the app, about printing nothing was reported. This version: untested |
| any Wi-Fi inkjet or laser | IPP | untested |
| any network laser | Port 9100, LPD | untested |
| any USB printer | USB, IPP over USB | untested |
| any 58 mm or 80 mm receipt printer | Bluetooth | untested |
| any label printer | Bluetooth, USB | untested |
| any printer with Wi-Fi Direct | Wi-Fi Direct | untested |
| any all-in-one | Network scan | untested |
