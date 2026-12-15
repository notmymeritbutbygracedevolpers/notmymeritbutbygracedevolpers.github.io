# OBG Intranatal Presentation Marks

Mark register for the Obstetrics and Gynaecological Nursing intranatal clinical presentation.

- Enter marks per student (cards on phones, grid on desktop), mark absent, add remarks.
- Download an Excel workbook (live formulas), an A4 landscape mark statement PDF and one-page A4 evaluation sheets.
- Live sync with a Google Sheet through Google Apps Script (`Code.gs`). Works offline and syncs later.
- Criteria, maximum marks, grade scale and report header are editable in Settings.

## Google Sheets sync (one-time, about 3 minutes)
1. Open https://sheets.new and create a blank sheet.
2. Extensions > Apps Script. Delete the sample code and paste `Code.gs`.
3. Run the `setup` function once and allow access. Open the Info tab to see the Sync PIN.
4. Deploy > New deployment > Web app. Execute as: Me. Who has access: Anyone. Copy the URL ending in `/exec`.
5. In the app: Settings > Google Sheets. Paste the URL and PIN, then connect.

The Web app URL and PIN are stored only on your devices and in your Google Sheet, never in this repository.
