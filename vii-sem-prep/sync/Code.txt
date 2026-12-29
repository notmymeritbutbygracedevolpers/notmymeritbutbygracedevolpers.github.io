/**
 * VII Sem Prep – class progress sync (Google Apps Script web app)
 *
 * Setup (one time):
 *  1. Open your Google Sheet → Extensions → Apps Script. Paste this file, Save.
 *  2. Deploy → New deployment → Web app. Execute as: Me. Who has access: Anyone. Deploy, allow access.
 *  3. Copy the Web app URL (ends with /exec) and paste it in the app: My profile → Cloud sync link.
 *
 * Each student is stored by a scrambled code made from name + roll number + PIN,
 * so a student can only load their own progress. The sheet owner sees everyone's summary.
 */
const SHEET_ID = '';            // leave blank when the script is opened from the sheet (Extensions → Apps Script)
const TAB = 'Progress';
const CHUNK = 45000;            // Sheets allows ~50,000 characters per cell
const HEAD = ['Student code', 'Name', 'Roll no', 'Last sync', 'Topics learned', 'Total topics', '% learned',
  'XP', 'Streak (days)', 'MCQs done', 'MCQ accuracy %', 'Focus hours', 'PYQs practised', 'Last active', 'Saved at (ms)', 'Data parts'];
const DATA_COL = HEAD.length + 1; // data chunks start after the summary columns

function doGet() { return out_({ ok: true, app: 'VII Sem Prep sync', time: new Date().toISOString() }); }

function doPost(e) {
  let req = {};
  try { req = JSON.parse((e && e.postData && e.postData.contents) || '{}'); } catch (err) { return out_({ ok: false, err: 'bad json' }); }
  if (!req.sid || !/^[a-z0-9]{8,40}$/i.test(req.sid)) return out_({ ok: false, err: 'bad student code' });
  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const sh = sheet_();
    if (req.a === 'save') return save_(sh, req);
    if (req.a === 'load') return load_(sh, req);
    return out_({ ok: false, err: 'unknown action' });
  } catch (err) {
    return out_({ ok: false, err: String(err) });
  } finally {
    lock.releaseLock();
  }
}

function sheet_() {
  const ss = SHEET_ID ? SpreadsheetApp.openById(SHEET_ID) : SpreadsheetApp.getActiveSpreadsheet();
  let sh = ss.getSheetByName(TAB);
  if (!sh) sh = ss.insertSheet(TAB);
  if (sh.getLastRow() === 0) {
    sh.appendRow(HEAD);
    sh.setFrozenRows(1);
    sh.getRange(1, 1, 1, HEAD.length).setFontWeight('bold').setBackground('#4F46E5').setFontColor('#FFFFFF');
  }
  return sh;
}

function row_(sh, sid) {
  if (sh.getLastRow() < 2) return 0;
  const f = sh.getRange(2, 1, sh.getLastRow() - 1, 1).createTextFinder(sid).matchEntireCell(true).findNext();
  return f ? f.getRow() : 0;
}

function readData_(sh, r) {
  const parts = Number(sh.getRange(r, HEAD.length).getValue()) || 0;
  if (!parts) return '';
  return sh.getRange(r, DATA_COL, 1, parts).getValues()[0].join('');
}

function save_(sh, q) {
  const data = String(q.data || '');
  if (data.length > CHUNK * 40) return out_({ ok: false, err: 'data too large' });
  let r = row_(sh, q.sid);
  const u = Number(q.u) || Date.now();
  if (r) {
    const old = Number(sh.getRange(r, HEAD.length - 1).getValue()) || 0;
    if (old > u + 2000) return out_({ ok: true, newer: true, u: old, data: readData_(sh, r) }); // cloud copy is newer – send it back
  } else {
    r = sh.getLastRow() + 1;
  }
  const s = q.sum || {};
  const parts = [];
  for (let i = 0; i < data.length; i += CHUNK) parts.push(data.slice(i, i + CHUNK));
  const summary = [q.sid, String(q.name || '').slice(0, 60), String(q.roll || '').slice(0, 30), new Date(),
    s.learned || 0, s.total || 0, (s.pct || 0) / 100, s.xp || 0, s.streak || 0, s.mcq || 0, (s.mcqPct || 0) / 100,
    s.focusH || 0, s.pyq || 0, String(s.last || ''), u, parts.length];
  sh.getRange(r, 1, 1, summary.length).setValues([summary]);
  const oldParts = sh.getLastColumn() - DATA_COL + 1;
  if (oldParts > parts.length) sh.getRange(r, DATA_COL + parts.length, 1, oldParts - parts.length).clearContent();
  if (parts.length) sh.getRange(r, DATA_COL, 1, parts.length).setValues([parts]);
  sh.getRange(r, 7).setNumberFormat('0%');
  sh.getRange(r, 11).setNumberFormat('0%');
  return out_({ ok: true, u: u });
}

function load_(sh, q) {
  const r = row_(sh, q.sid);
  if (!r) return out_({ ok: true, found: false });
  const u = Number(sh.getRange(r, HEAD.length - 1).getValue()) || 0;
  return out_({ ok: true, found: true, u: u, name: sh.getRange(r, 2).getValue(), data: readData_(sh, r) });
}

function out_(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}
