# VII Sem Prep (v11) – CHN II, NR&S, OBG I & II

Study app for the BSc Nursing VII semester exams (DRMGR-ERI pattern). Static site, no build step, works offline after the first visit.

- **Home** – countdown, a "study partograph" (topics learned against an alert and action line), what to do now, subjects, all tools
- **Learn** – 140 topics; each has a 15, 5 and 2-mark answer, quick revision, outline, pearls, past questions, quiz, and links to its books, papers and PDF page
- **Practise** – 1,378 MCQs, flashcards, model, predicted and mock papers
- **PYQs** – every question with its papers; year-wise papers with answers
- **Library** – PDF answer books, textbook chapters, past papers, Google Docs and folders. Every link opens inside the app

## Files
`index.html`, `app.js`, `styles.css`, `sw.js` (offline cache), `data/` (content), `assets/` (fonts under the SIL Open Font License, spider maps), `pdf/` (answer books), `vendor/pdfjs` (PDF reader), `sync/` (optional Google Sheets sync script).

To run it on a computer, serve the folder (for example `python3 -m http.server`) and open `http://localhost:8000`. Opening `index.html` directly also works, except for the PDF reader and offline mode.
