/**
 * @OnlyCurrentDoc
 *
 * OBG Intranatal Clinical Presentation - Mark Register
 * Google Sheets live-sync backend for the web app.
 *
 * Setup (one time, about 3 minutes, easiest on a computer):
 *   1. Open the Google Sheet that will store the marks, then Extensions > Apps Script.
 *   2. Replace everything in Code.gs with this file and press Save.
 *   3. Choose "setup" in the function list and press Run. Allow access when Google asks.
 *      The sheet gets Marks, Summary and Info tabs. Your Sync PIN is shown in the Info tab.
 *   4. Deploy > New deployment > Select type: Web app.
 *      Execute as: Me.  Who has access: Anyone.  Press Deploy and copy the Web app URL (ends with /exec).
 *   5. In the app: Settings > Google Sheets live sync > paste the URL and the PIN > Connect.
 *
 * After changing this code later: Deploy > Manage deployments > Edit (pencil) > Version: New version > Deploy.
 * The Web app URL stays the same.
 */

var APP_ID = 'obg-icp-marks';
var BACKEND_VERSION = '1.0.0';
var MARKS = 'Marks', SUMMARY = 'Summary', INFO = 'Info';
var KEY_ROW = 1, HEAD_ROW = 2, FIRST_ROW = 3;
var BASE_KEYS = ['order', 'reg', 'name', 'status', 'date', 'topic'];
var TAIL_KEYS = ['total', 'pct', 'grade', 'result', 'remarks', 'evaluator', 'updated', 'by', 'id', 'ts'];
var LABELS = { order: 'S.No', reg: 'Reg. No', name: 'Name of the Student', status: 'Status', date: 'Date', topic: 'Case / Topic', total: 'Total', pct: '%', grade: 'Grade', result: 'Result', remarks: 'Remarks', evaluator: 'Evaluated by', updated: 'Updated at', by: 'Updated by', id: 'Record ID', ts: 'Sync stamp' };
var WIDTHS = { order: 52, reg: 120, name: 240, status: 92, date: 96, topic: 190, crit: 96, total: 78, pct: 70, grade: 64, result: 96, remarks: 240, evaluator: 150, updated: 140, by: 140, id: 100, ts: 120 };
var BRAND = '#8C1D4F', TINT = '#FBF3F6';
var MIN_ROWS = 300;

var DEFAULT_CONFIG = {
  institute: '', faculty: '', department: 'Department of Obstetrics and Gynaecological Nursing', course: 'B.Sc. Nursing', semester: '', year: '',
  subject: 'Obstetrics and Gynaecological Nursing', assessment: 'Intranatal Clinical Presentation', area: 'Labour Ward', hospital: '', period: '',
  signs: [{ title: 'Clinical Instructor / Evaluator', name: '' }, { title: 'Head of the Department', name: '' }, { title: 'Principal', name: '' }],
  criteria: [
    { id: 'ast', label: 'Assessment', desc: 'Assessment and introduction of the mother: history, antenatal and intranatal assessment', max: 5 },
    { id: 'knw', label: 'Knowledge', desc: 'Knowledge and understanding of the condition and stage of labour', max: 10 },
    { id: 'prs', label: 'Presentation', desc: 'Presentation skills: organisation, clarity, confidence and time management', max: 10 },
    { id: 'ncp', label: 'Care plan', desc: 'Validity and relevance of the nursing care plan for intranatal care', max: 10 },
    { id: 'avd', label: 'A.V. aids', desc: 'Preparation and use of audio-visual aids', max: 5 },
    { id: 'qna', label: 'Answering', desc: 'Ability to answer questions', max: 5 },
    { id: 'sub', label: 'Submission', desc: 'Submission on time with references and bibliography', max: 5 }
  ],
  grades: [
    { g: 'O', min: 85, label: 'Outstanding' }, { g: 'A+', min: 80, label: 'Excellent' }, { g: 'A', min: 75, label: 'Very good' },
    { g: 'B+', min: 65, label: 'Good' }, { g: 'B', min: 60, label: 'Above average' }, { g: 'C', min: 50, label: 'Average' }, { g: 'F', min: 0, label: 'Fail' }
  ],
  pass: 50, showGrade: true
};

/* ------------------------------------------------------------------ menu + one-time setup */

function onOpen() {
  SpreadsheetApp.getUi().createMenu('OBG Marks')
    .addItem('Set up or repair the sheet', 'setup')
    .addItem('Show sync PIN', 'showPin')
    .addItem('Create a new sync PIN', 'newPin')
    .addItem('Recalculate totals', 'recalculate')
    .addToUi();
}

function setup() {
  var ss = book_();
  var cfg = config_().data;
  var pin = pin_();
  var sh = layout_(ss, cfg, true);
  recalcSheet_(sh, cfg);
  summary_(ss, sh, cfg);
  info_(ss, cfg, pin);
  var blank = ss.getSheetByName('Sheet1');
  if (blank && blank.getLastRow() === 0 && ss.getSheets().length > 1) ss.deleteSheet(blank);
  var msg = 'Setup complete.\n\nSync PIN: ' + pin + '\n\nNext: Deploy > New deployment > Web app (Execute as: Me, Who has access: Anyone). Then paste the Web app URL and this PIN into the app under Settings > Google Sheets live sync.';
  Logger.log(msg);
  alert_(msg);
  return pin;
}

function showPin() { alert_('Sync PIN: ' + pin_() + '\n\nEnter it in the app together with the Web app URL.'); }

function newPin() {
  var pin = makePin_();
  PropertiesService.getScriptProperties().setProperty('PIN', pin);
  info_(book_(), config_().data, pin);
  alert_('New sync PIN: ' + pin + '\n\nEvery connected device must enter this new PIN (Settings > Google Sheets live sync > Disconnect, then Connect).');
}

function recalculate() {
  var ss = book_(), cfg = config_().data, sh = layout_(ss, cfg, false);
  recalcSheet_(sh, cfg);
  alert_('Totals, percentages, grades and results were recalculated.');
}

/* ------------------------------------------------------------------ web app */

function doGet() {
  return json_({ ok: true, app: APP_ID, version: BACKEND_VERSION, message: 'OBG Mark Register sync service is running. Paste this Web app URL into the app (Settings > Google Sheets live sync).' });
}

function doPost(e) {
  var req;
  try { req = JSON.parse((e && e.postData && e.postData.contents) || '{}'); } catch (err) { return json_({ ok: false, code: 'bad', error: 'The request could not be read.' }); }
  if (normPin_(req.pin) !== normPin_(pin_())) return json_({ ok: false, code: 'pin', error: 'The Sync PIN does not match. Open the Info tab of your Google Sheet to see the current PIN.' });
  var lock = LockService.getScriptLock();
  try { lock.waitLock(25000); } catch (err) { return json_({ ok: false, code: 'busy', error: 'The Google Sheet is busy. Try again in a few seconds.' }); }
  try {
    var ss = book_();
    var stored = config_();
    var cfgChanged = false;
    if (req.config && req.config.data && Array.isArray(req.config.data.criteria) && Number(req.config.ts) > Number(stored.ts || 0)) {
      stored = { data: cleanConfig_(req.config.data), ts: Number(req.config.ts) };
      saveConfig_(stored);
      cfgChanged = true;
    }
    var cfg = stored.data;
    var sh = layout_(ss, cfg, cfgChanged);
    var res = { applied: [], stale: [] };
    if (Array.isArray(req.rows) && req.rows.length) res = applyRows_(ss, sh, cfg, req.rows, String(req.device || 'App').slice(0, 60));
    if (cfgChanged) { summary_(ss, sh, cfg); info_(ss, cfg, pin_()); }
    var state = readState_(ss, sh, cfg);
    return json_({ ok: true, app: APP_ID, version: BACKEND_VERSION, serverTime: Date.now(), sheetUrl: ss.getUrl(), config: stored.ts ? stored : null, rows: state, deleted: tombs_(), applied: res.applied, stale: res.stale });
  } catch (err) {
    return json_({ ok: false, code: 'server', error: 'Google Sheets error: ' + (err && err.message ? err.message : String(err)) });
  } finally {
    lock.releaseLock();
  }
}

/* ------------------------------------------------------------------ manual edits in the sheet */

function onEdit(e) {
  try {
    if (!e || !e.range) return;
    var sh = e.range.getSheet();
    if (sh.getName() !== MARKS) return;
    var r0 = e.range.getRow(), r1 = r0 + e.range.getNumRows() - 1;
    if (r1 < FIRST_ROW) return;
    var keys = keys_(sh), col = index_(keys);
    if (col.ts === undefined || col.total === undefined) return;
    var cfg = config_().data, tz = sh.getParent().getSpreadsheetTimeZone(), start = Math.max(r0, FIRST_ROW), n = r1 - start + 1;
    var vals = sh.getRange(start, 1, n, keys.length).getValues();
    var now = Date.now(), changed = false;
    var taken = {};
    for (var i = 0; i < vals.length; i++) {
      var v = vals[i];
      if (!str_(v[col.reg], tz) && !str_(v[col.name], tz)) continue;
      var o = rowFromValues_(v, col, tz);
      if (!o.status && Object.keys(o.marks).length) o.status = 'present';
      if (!o.id) o.id = newId_(o.reg, o.name, taken);
      o.updatedAt = now; o.by = 'Sheet edit';
      vals[i] = valuesFromRow_(o, cfg, col, keys.length, v);
      changed = true;
    }
    if (changed) sh.getRange(start, 1, n, keys.length).setValues(vals);
  } catch (err) {
    /* simple triggers must never fail loudly */
  }
}

/* ------------------------------------------------------------------ storage helpers */

function book_() { return SpreadsheetApp.getActiveSpreadsheet(); }

function alert_(msg) { try { SpreadsheetApp.getUi().alert('OBG Mark Register', msg, SpreadsheetApp.getUi().ButtonSet.OK); } catch (e) { /* run from the editor: see the execution log */ } }

function json_(o) { return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON); }

function pin_() {
  var p = PropertiesService.getScriptProperties(), pin = p.getProperty('PIN');
  if (!pin) { pin = makePin_(); p.setProperty('PIN', pin); }
  return pin;
}

function makePin_() {
  var A = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789', bytes = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, Utilities.getUuid() + ':' + Date.now() + ':' + Math.random()), s = '';
  for (var i = 0; i < 8; i++) s += A.charAt((bytes[i] + 256) % 32);
  return s.slice(0, 4) + '-' + s.slice(4);
}

function normPin_(p) { return String(p || '').toUpperCase().replace(/[^A-Z0-9]/g, ''); }

function config_() {
  var raw = PropertiesService.getScriptProperties().getProperty('CONFIG');
  if (raw) { try { var c = JSON.parse(raw); if (c && c.data && Array.isArray(c.data.criteria) && c.data.criteria.length) return c; } catch (e) { /* fall back */ } }
  return { data: cleanConfig_(DEFAULT_CONFIG), ts: 0 };
}

function saveConfig_(c) {
  var s = JSON.stringify(c);
  if (s.length > 8800) throw new Error('The report settings are too long to store. Shorten the criteria descriptions.');
  PropertiesService.getScriptProperties().setProperty('CONFIG', s);
}

function cleanConfig_(c) {
  var out = JSON.parse(JSON.stringify(DEFAULT_CONFIG)), k;
  var keys = ['institute', 'faculty', 'department', 'course', 'semester', 'year', 'subject', 'assessment', 'area', 'hospital', 'period'];
  for (k = 0; k < keys.length; k++) if (c[keys[k]] != null) out[keys[k]] = String(c[keys[k]]).slice(0, 180);
  var seen = {};
  out.criteria = (c.criteria || []).map(function (x, i) {
    var id = String(x.id || ('c' + i)).toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 12) || ('c' + i);
    while (seen[id]) id = id + i;
    seen[id] = true;
    var max = Number(x.max);
    return { id: id, label: String(x.label || ('Criterion ' + (i + 1))).slice(0, 40), desc: String(x.desc || '').slice(0, 220), max: max > 0 ? Math.min(1000, Math.round(max * 100) / 100) : 5 };
  });
  if (!out.criteria.length) out.criteria = JSON.parse(JSON.stringify(DEFAULT_CONFIG.criteria));
  if (Array.isArray(c.grades) && c.grades.length) out.grades = c.grades.map(function (g) { return { g: String(g.g || '').slice(0, 4), min: Math.max(0, Math.min(100, Number(g.min) || 0)), label: String(g.label || '').slice(0, 30) }; }).filter(function (g) { return g.g; });
  out.grades.sort(function (a, b) { return b.min - a.min; });
  if (c.pass != null && !isNaN(Number(c.pass))) out.pass = Math.max(0, Math.min(100, Number(c.pass)));
  if (Array.isArray(c.signs)) out.signs = c.signs.slice(0, 4).map(function (s) { return { title: String(s.title || '').slice(0, 60), name: String(s.name || '').slice(0, 80) }; });
  out.showGrade = c.showGrade !== false;
  return out;
}

function tombs_() {
  var raw = PropertiesService.getScriptProperties().getProperty('DELETED');
  try { return raw ? JSON.parse(raw) : {}; } catch (e) { return {}; }
}

function saveTombs_(t) {
  var cut = Date.now() - 200 * 86400000, out = {};
  Object.keys(t).forEach(function (id) { if (t[id] > cut) out[id] = t[id]; });
  PropertiesService.getScriptProperties().setProperty('DELETED', JSON.stringify(out));
}

/* ------------------------------------------------------------------ sheet layout */

function wantKeys_(cfg) { return BASE_KEYS.concat(cfg.criteria.map(function (c) { return 'c:' + c.id; }), TAIL_KEYS); }

function keys_(sh) {
  var lc = sh.getLastColumn();
  if (lc < 1) return [];
  var ks = sh.getRange(KEY_ROW, 1, 1, lc).getValues()[0].map(function (k) { return String(k || '').trim(); });
  var end = ks.indexOf('ts');
  if (end >= 0) return ks.slice(0, end + 1);
  var out = [];
  for (var i = 0; i < ks.length && ks[i]; i++) out.push(ks[i]);
  return out;
}

function index_(keys) { var m = {}; keys.forEach(function (k, i) { if (k && m[k] === undefined) m[k] = i; }); return m; }

function letter_(n) { var s = ''; while (n > 0) { var m = (n - 1) % 26; s = String.fromCharCode(65 + m) + s; n = Math.floor((n - 1) / 26); } return s; }

function layout_(ss, cfg, force) {
  var sh = ss.getSheetByName(MARKS), fresh = !sh;
  if (!sh) sh = ss.insertSheet(MARKS, 0);
  var want = wantKeys_(cfg), have = keys_(sh);
  var same = have.length === want.length && want.every(function (k, i) { return have[i] === k; });
  if (!same) rebuild_(ss, sh, cfg, have, want);
  if (!same || force || fresh) { headers_(sh, cfg, want); format_(sh, cfg, want); }
  return sh;
}

function rebuild_(ss, sh, cfg, have, want) {
  var tz = ss.getSpreadsheetTimeZone(), oldW = have.length, newW = want.length, lastRow = sh.getLastRow(), objs = [], raws = [];
  if (oldW && lastRow >= FIRST_ROW) {
    raws = sh.getRange(FIRST_ROW, 1, lastRow - FIRST_ROW + 1, oldW).getValues();
    var colOld = index_(have);
    objs = raws.map(function (v) { return rowFromValues_(v, colOld, tz); });
  }
  var dataRange = sh.getRange(FIRST_ROW, 1, Math.max(1, sh.getMaxRows() - FIRST_ROW + 1), Math.max(1, Math.min(sh.getMaxColumns(), Math.max(oldW, 1))));
  dataRange.clearDataValidations();
  if (oldW === 0) {
    if (sh.getMaxColumns() < newW) sh.insertColumnsAfter(sh.getMaxColumns(), newW - sh.getMaxColumns());
  } else if (newW > oldW) {
    sh.insertColumnsAfter(oldW, newW - oldW);
  } else if (newW < oldW) {
    sh.deleteColumns(newW + 1, oldW - newW);
  }
  sh.getRange(KEY_ROW, 1, 1, newW).setValues([want]);
  if (objs.length) {
    var col = index_(want);
    var out = objs.map(function (o) {
      if (!o.id && !o.reg && !o.name) return blankRow_(newW);
      return valuesFromRow_(o, cfg, col, newW, null);
    });
    sh.getRange(FIRST_ROW, 1, out.length, newW).setValues(out);
  }
}

function blankRow_(w) { var a = []; for (var i = 0; i < w; i++) a.push(''); return a; }

function headers_(sh, cfg, want) {
  var byId = {};
  cfg.criteria.forEach(function (c) { byId['c:' + c.id] = c.label + ' (' + fmt_(c.max) + ')'; });
  var max = maxOf_(cfg);
  var labels = want.map(function (k) { return byId[k] || (k === 'total' ? 'Total (' + fmt_(max) + ')' : LABELS[k] || k); });
  sh.getRange(HEAD_ROW, 1, 1, want.length).setValues([labels]);
}

function format_(sh, cfg, want) {
  var W = want.length, col = index_(want);
  if (sh.getMaxRows() < MIN_ROWS) sh.insertRowsAfter(sh.getMaxRows(), MIN_ROWS - sh.getMaxRows());
  var rows = sh.getMaxRows() - FIRST_ROW + 1;
  sh.setFrozenRows(HEAD_ROW);
  sh.setFrozenColumns(3);
  sh.hideRows(KEY_ROW);
  sh.setTabColor(BRAND);
  sh.getRange(HEAD_ROW, 1, 1, W).setBackground(BRAND).setFontColor('#FFFFFF').setFontWeight('bold').setHorizontalAlignment('center').setVerticalAlignment('middle').setWrap(true);
  sh.setRowHeight(HEAD_ROW, 44);
  want.forEach(function (k, i) { sh.setColumnWidth(i + 1, k.indexOf('c:') === 0 ? WIDTHS.crit : (WIDTHS[k] || 100)); });
  var body = sh.getRange(FIRST_ROW, 1, rows, W);
  body.clearDataValidations();
  body.setVerticalAlignment('middle').setFontColor('#22191C');
  function colRange(k) { return sh.getRange(FIRST_ROW, col[k] + 1, rows, 1); }
  ['reg', 'name', 'topic', 'remarks', 'evaluator', 'by', 'id'].forEach(function (k) { colRange(k).setNumberFormat('@'); });
  colRange('date').setNumberFormat('dd-mm-yyyy');
  colRange('updated').setNumberFormat('dd-mm-yyyy hh:mm');
  colRange('pct').setNumberFormat('0.0%');
  colRange('ts').setNumberFormat('0');
  ['order', 'reg', 'status', 'date', 'total', 'pct', 'grade', 'result'].forEach(function (k) { colRange(k).setHorizontalAlignment('center'); });
  ['name', 'topic', 'remarks', 'evaluator', 'by'].forEach(function (k) { colRange(k).setHorizontalAlignment('left'); });
  colRange('total').setFontWeight('bold');
  colRange('result').setFontWeight('bold');
  colRange('status').setDataValidation(SpreadsheetApp.newDataValidation().requireValueInList(['Present', 'Absent'], true).setAllowInvalid(false).setHelpText('Present or Absent').build());
  cfg.criteria.forEach(function (c) {
    var r = colRange('c:' + c.id);
    r.setHorizontalAlignment('center');
    r.setDataValidation(SpreadsheetApp.newDataValidation().requireNumberBetween(0, Number(c.max)).setAllowInvalid(false).setHelpText(c.label + ': enter a mark from 0 to ' + fmt_(c.max)).build());
  });
  var st = letter_(col.status + 1), nm = letter_(col.name + 1);
  var rules = [
    SpreadsheetApp.newConditionalFormatRule().whenFormulaSatisfied('=$' + st + FIRST_ROW + '="Absent"').setFontColor('#8A7A80').setBackground('#F3EEF0').setRanges([body]).build(),
    SpreadsheetApp.newConditionalFormatRule().whenTextEqualTo('Fail').setFontColor('#BA1A1A').setRanges([colRange('result')]).build(),
    SpreadsheetApp.newConditionalFormatRule().whenTextEqualTo('Pass').setFontColor('#006A65').setRanges([colRange('result')]).build(),
    SpreadsheetApp.newConditionalFormatRule().whenTextEqualTo('Incomplete').setFontColor('#A86300').setRanges([colRange('result')]).build(),
    SpreadsheetApp.newConditionalFormatRule().whenFormulaSatisfied('=AND(ISEVEN(ROW()),$' + nm + FIRST_ROW + '<>"")').setBackground(TINT).setRanges([body]).build()
  ];
  sh.setConditionalFormatRules(rules);
  sh.getProtections(SpreadsheetApp.ProtectionType.RANGE).forEach(function (p) { if (p.getDescription() === 'OBG Marks calculated columns') p.remove(); });
  var calc = sh.getRange(FIRST_ROW, col.total + 1, rows, 4).protect();
  calc.setDescription('OBG Marks calculated columns');
  calc.setWarningOnly(true);
  sh.hideColumns(col.id + 1);
  sh.hideColumns(col.ts + 1);
}

/* ------------------------------------------------------------------ rows */

function applyRows_(ss, sh, cfg, rows, device) {
  var tz = ss.getSpreadsheetTimeZone(), keys = keys_(sh), col = index_(keys), W = keys.length;
  var lastRow = sh.getLastRow(), n = Math.max(0, lastRow - FIRST_ROW + 1);
  var data = n ? sh.getRange(FIRST_ROW, 1, n, W).getValues() : [];
  var idx = {}, i;
  for (i = 0; i < data.length; i++) { var id0 = String(data[i][col.id] || ''); if (id0 && idx[id0] === undefined) idx[id0] = i; }
  var tombs = tombs_(), tombsChanged = false, updates = {}, appends = [], appendIdx = {}, deletes = [], applied = [], stale = [];
  rows.forEach(function (row) {
    if (!row || !row.id) return;
    var id = String(row.id).slice(0, 40), ts = Number(row.updatedAt) || 0;
    if (tombs[id] && tombs[id] >= ts) { stale.push(id); return; }
    var at = idx[id];
    if (at !== undefined && (Number(data[at][col.ts]) || 0) > ts) { stale.push(id); return; }
    if (row.deleted) {
      tombs[id] = ts; tombsChanged = true;
      if (at !== undefined) deletes.push(at);
      if (appendIdx[id] !== undefined) appends[appendIdx[id]] = null;
      applied.push(id);
      return;
    }
    var o = cleanRow_(row);
    o.id = id; o.updatedAt = ts; o.by = device;
    if (at !== undefined) { data[at] = valuesFromRow_(o, cfg, col, W, data[at]); updates[at] = true; }
    else if (appendIdx[id] !== undefined) appends[appendIdx[id]] = valuesFromRow_(o, cfg, col, W, null);
    else { appendIdx[id] = appends.length; appends.push(valuesFromRow_(o, cfg, col, W, null)); }
    applied.push(id);
  });
  Object.keys(updates).forEach(function (k) { var at = Number(k); if (deletes.indexOf(at) < 0) sh.getRange(FIRST_ROW + at, 1, 1, W).setValues([data[at]]); });
  var adds = appends.filter(function (a) { return a; });
  if (adds.length) {
    var start = Math.max(lastRow, HEAD_ROW) + 1;
    if (sh.getMaxRows() < start + adds.length - 1) sh.insertRowsAfter(sh.getMaxRows(), start + adds.length - 1 - sh.getMaxRows());
    sh.getRange(start, 1, adds.length, W).setValues(adds);
  }
  deletes.sort(function (a, b) { return b - a; }).forEach(function (at) { sh.deleteRow(FIRST_ROW + at); });
  if (deletes.length && sh.getMaxRows() < MIN_ROWS) sh.insertRowsAfter(sh.getMaxRows(), MIN_ROWS - sh.getMaxRows());
  if (tombsChanged) saveTombs_(tombs);
  return { applied: applied, stale: stale };
}

function readState_(ss, sh, cfg) {
  var tz = ss.getSpreadsheetTimeZone(), keys = keys_(sh), col = index_(keys), W = keys.length, lastRow = sh.getLastRow();
  if (lastRow < FIRST_ROW || col.id === undefined) return [];
  var range = sh.getRange(FIRST_ROW, 1, lastRow - FIRST_ROW + 1, W), data = range.getValues(), out = [], fix = false, taken = {}, now = Date.now(), seen = {};
  data.forEach(function (v) { var x = str_(v[col.id], tz); if (x) taken[x] = true; });
  for (var i = 0; i < data.length; i++) {
    var v = data[i];
    if (!str_(v[col.reg], tz) && !str_(v[col.name], tz)) continue;
    var o = rowFromValues_(v, col, tz);
    if (!o.id || seen[o.id]) {
      o.id = newId_(o.reg, o.name, taken);
      if (!o.status && Object.keys(o.marks).length) o.status = 'present';
      o.updatedAt = now; o.by = 'Added in sheet';
      data[i] = valuesFromRow_(o, cfg, col, W, v);
      fix = true;
    }
    seen[o.id] = true; taken[o.id] = true;
    out.push({ id: o.id, order: o.order, reg: o.reg, name: o.name, status: o.status, date: o.date, topic: o.topic, marks: o.marks, remarks: o.remarks, evaluator: o.evaluator, updatedAt: o.updatedAt });
  }
  if (fix) range.setValues(data);
  return out;
}

function recalcSheet_(sh, cfg) {
  var ss = sh.getParent(), tz = ss.getSpreadsheetTimeZone(), keys = keys_(sh), col = index_(keys), W = keys.length, lastRow = sh.getLastRow();
  if (lastRow < FIRST_ROW) return;
  var range = sh.getRange(FIRST_ROW, 1, lastRow - FIRST_ROW + 1, W), data = range.getValues();
  var out = data.map(function (v) {
    if (!str_(v[col.reg], tz) && !str_(v[col.name], tz)) return v;
    var o = rowFromValues_(v, col, tz);
    return valuesFromRow_(o, cfg, col, W, v);
  });
  range.setValues(out);
}

function cleanRow_(r) {
  var marks = {};
  if (r.marks && typeof r.marks === 'object') Object.keys(r.marks).forEach(function (k) { var n = num_(r.marks[k]); if (n !== null) marks[k] = n; });
  var status = r.status === 'absent' ? 'absent' : r.status === 'present' ? 'present' : '';
  return {
    order: num_(r.order) || 0, reg: String(r.reg == null ? '' : r.reg).trim().slice(0, 40), name: String(r.name == null ? '' : r.name).trim().slice(0, 120),
    status: status, date: /^\d{4}-\d{2}-\d{2}$/.test(r.date || '') ? r.date : '', topic: String(r.topic == null ? '' : r.topic).slice(0, 200),
    marks: status === 'absent' ? {} : marks, remarks: String(r.remarks == null ? '' : r.remarks).slice(0, 1000), evaluator: String(r.evaluator == null ? '' : r.evaluator).slice(0, 80)
  };
}

function rowFromValues_(v, col, tz) {
  function g(k) { return col[k] === undefined ? '' : v[col[k]]; }
  var marks = {};
  Object.keys(col).forEach(function (k) { if (k.indexOf('c:') === 0) { var m = num_(v[col[k]]); if (m !== null) marks[k.slice(2)] = m; } });
  var st = str_(g('status'), tz).toLowerCase();
  return {
    id: str_(g('id'), tz), order: num_(g('order')) || 0, reg: str_(g('reg'), tz), name: str_(g('name'), tz),
    status: st === 'absent' ? 'absent' : st === 'present' ? 'present' : '', date: iso_(g('date'), tz), topic: str_(g('topic'), tz),
    marks: marks, remarks: str_(g('remarks'), tz), evaluator: str_(g('evaluator'), tz), by: str_(g('by'), tz), updatedAt: num_(g('ts')) || 0
  };
}

function valuesFromRow_(o, cfg, col, W, base) {
  var v = base ? base.slice(0, W) : blankRow_(W);
  while (v.length < W) v.push('');
  function put(k, x) { if (col[k] !== undefined) v[col[k]] = x; }
  var hasMarks = Object.keys(o.marks || {}).length > 0, ab = o.status === 'absent';
  put('order', o.order || '');
  put('reg', o.reg); put('name', o.name);
  put('status', ab ? 'Absent' : (o.status === 'present' || hasMarks) ? 'Present' : '');
  put('date', o.date ? serial_(o.date) : '');
  put('topic', o.topic || '');
  cfg.criteria.forEach(function (c) { var m = ab ? null : num_(o.marks[c.id]); put('c:' + c.id, m === null ? '' : m); });
  var r = calc_(o, cfg);
  put('total', r.state === 'absent' ? 'AB' : r.total === null ? '' : r.total);
  put('pct', r.pct === null ? '' : Math.round(r.pct * 100) / 10000);
  put('grade', cfg.showGrade === false ? '' : r.grade);
  put('result', r.state === 'pending' ? '' : r.result);
  put('remarks', o.remarks || ''); put('evaluator', o.evaluator || '');
  put('updated', o.updatedAt ? new Date(o.updatedAt) : '');
  put('by', o.by || ''); put('id', o.id || ''); put('ts', o.updatedAt || 0);
  return v;
}

function calc_(o, cfg) {
  var max = maxOf_(cfg), n = cfg.criteria.length, res = { state: 'pending', total: null, pct: null, grade: '', result: 'Pending' };
  if (o.status === 'absent') { res.state = 'absent'; res.grade = 'Ab'; res.result = 'Absent'; return res; }
  var total = 0, filled = 0;
  cfg.criteria.forEach(function (c) { var m = num_(o.marks[c.id]); if (m !== null) { total += m; filled++; } });
  if (!filled) return res;
  total = Math.round(total * 100) / 100;
  var pct = max ? total / max * 100 : 0;
  res.total = total; res.pct = pct;
  if (filled < n) { res.state = 'partial'; res.result = 'Incomplete'; return res; }
  res.state = 'done';
  for (var i = 0; i < cfg.grades.length; i++) if (pct + 1e-9 >= cfg.grades[i].min) { res.grade = cfg.grades[i].g; break; }
  res.result = pct + 1e-9 >= cfg.pass ? 'Pass' : 'Fail';
  return res;
}

function maxOf_(cfg) { return Math.round(cfg.criteria.reduce(function (a, c) { return a + (Number(c.max) || 0); }, 0) * 100) / 100; }
function fmt_(n) { return String(Math.round(Number(n) * 100) / 100); }
function num_(x) { if (x === '' || x === null || x === undefined || x instanceof Date) return null; var s = String(x).trim().replace(',', '.'); if (!/^-?(\d+\.?\d*|\.\d+)$/.test(s)) return null; return Math.round(parseFloat(s) * 100) / 100; }
function str_(x, tz) { if (x instanceof Date) return Utilities.formatDate(x, tz || 'Asia/Kolkata', 'dd-MM-yyyy'); return String(x === null || x === undefined ? '' : x).trim(); }
function serial_(iso) { var p = iso.split('-'); return Date.UTC(Number(p[0]), Number(p[1]) - 1, Number(p[2])) / 86400000 + 25569; }
function iso_(x, tz) {
  if (x instanceof Date) return Utilities.formatDate(x, tz || 'Asia/Kolkata', 'yyyy-MM-dd');
  if (typeof x === 'number' && x > 20000 && x < 80000) { var d = new Date(Math.round((x - 25569) * 86400000)); return d.getUTCFullYear() + '-' + ('0' + (d.getUTCMonth() + 1)).slice(-2) + '-' + ('0' + d.getUTCDate()).slice(-2); }
  var s = String(x || '').trim(), m;
  if ((m = s.match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/))) return m[1] + '-' + ('0' + m[2]).slice(-2) + '-' + ('0' + m[3]).slice(-2);
  if ((m = s.match(/^(\d{1,2})[-/.](\d{1,2})[-/.](\d{4})$/))) return m[3] + '-' + ('0' + m[2]).slice(-2) + '-' + ('0' + m[1]).slice(-2);
  return '';
}

function newId_(reg, name, taken) {
  var s = String(reg).trim() + '|' + String(name).trim().replace(/\s+/g, ' ').toUpperCase(), h = 0x811c9dc5;
  for (var i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 16777619); }
  var base = 'S' + ('0000000' + (h >>> 0).toString(36).toUpperCase()).slice(-7), id = base, k = 1;
  while (taken[id]) id = base + '-' + (++k);
  taken[id] = true;
  return id;
}

/* ------------------------------------------------------------------ summary + info tabs */

function summary_(ss, sh, cfg) {
  var s = ss.getSheetByName(SUMMARY) || ss.insertSheet(SUMMARY);
  s.clear();
  s.setTabColor('#006A65');
  var keys = keys_(sh), col = index_(keys);
  function rg(k) { var L = letter_(col[k] + 1); return "'" + MARKS + "'!$" + L + '$' + FIRST_ROW + ':$' + L; }
  var st = rg('status'), tot = rg('total'), res = rg('result'), grd = rg('grade'), nm = rg('name'), max = maxOf_(cfg);
  var done = '(' + res + '="Pass")+(' + res + '="Fail")';
  var rows = [
    [(cfg.assessment + ' - Class Summary').toUpperCase(), ''],
    ['', ''],
    ['Total students', '=COUNTA(' + nm + ')'],
    ['Present', '=COUNTIF(' + st + ',"Present")'],
    ['Absent', '=COUNTIF(' + st + ',"Absent")'],
    ['Fully evaluated', '=COUNTIF(' + res + ',"Pass")+COUNTIF(' + res + ',"Fail")'],
    ['Class average (out of ' + fmt_(max) + ')', '=IFERROR(ROUND(AVERAGE(FILTER(' + tot + ',' + done + ')),2),"-")'],
    ['Class average %', '=IFERROR(B7/' + max + ',"-")'],
    ['Highest', '=IFERROR(MAX(FILTER(' + tot + ',' + done + ')),"-")'],
    ['Lowest', '=IFERROR(MIN(FILTER(' + tot + ',' + done + ')),"-")'],
    ['Passed', '=COUNTIF(' + res + ',"Pass")'],
    ['Failed', '=COUNTIF(' + res + ',"Fail")'],
    ['Pass rate', '=IFERROR(B11/(B11+B12),"-")']
  ];
  s.getRange(1, 1, rows.length, 2).setValues(rows);
  s.getRange(8, 2).setNumberFormat('0.0%');
  s.getRange(13, 2).setNumberFormat('0.0%');
  var r = rows.length + 2;
  if (cfg.showGrade !== false) {
    s.getRange(r, 1, 1, 3).setValues([['Grade', 'Students', 'Share']]).setFontWeight('bold').setBackground(BRAND).setFontColor('#FFFFFF');
    var g0 = r + 1;
    cfg.grades.forEach(function (g, i) {
      s.getRange(g0 + i, 1, 1, 3).setValues([[g.g + (g.label ? ' (' + g.label + ')' : ''), '=COUNTIF(' + grd + ',"' + g.g.replace(/"/g, '') + '")', '=IFERROR(B' + (g0 + i) + '/SUM($B$' + g0 + ':$B$' + (g0 + cfg.grades.length - 1) + '),"-")']]);
    });
    s.getRange(g0, 3, cfg.grades.length, 1).setNumberFormat('0.0%');
    r = g0 + cfg.grades.length + 1;
  }
  s.getRange(r, 1, 1, 4).setValues([['Criterion', 'Maximum', 'Class average', 'Average %']]).setFontWeight('bold').setBackground(BRAND).setFontColor('#FFFFFF');
  cfg.criteria.forEach(function (c, i) {
    var R = r + 1 + i;
    s.getRange(R, 1, 1, 4).setValues([[c.label, c.max, '=IFERROR(ROUND(AVERAGEIF(' + st + ',"Present",' + rg('c:' + c.id) + '),2),"-")', '=IFERROR(C' + R + '/B' + R + ',"-")']]);
  });
  s.getRange(r + 1, 4, cfg.criteria.length, 1).setNumberFormat('0.0%');
  s.getRange(1, 1).setFontSize(13).setFontWeight('bold').setFontColor(BRAND);
  s.getRange(3, 1, 11, 1).setFontColor('#66565C');
  s.getRange(3, 2, 11, 1).setFontWeight('bold').setHorizontalAlignment('center');
  s.setColumnWidth(1, 260); s.setColumnWidths(2, 3, 120);
}

function info_(ss, cfg, pin) {
  var s = ss.getSheetByName(INFO) || ss.insertSheet(INFO);
  s.clear();
  s.setTabColor('#857277');
  var rows = [
    ['OBG Mark Register: Google Sheets sync', ''],
    ['', ''],
    ['Sync PIN', pin],
    ['Backend version', BACKEND_VERSION],
    ['Updated', new Date()],
    ['', ''],
    ['How to connect the app', ''],
    ['1', 'Deploy > New deployment > Select type: Web app. Execute as: Me. Who has access: Anyone. Press Deploy.'],
    ['2', 'Copy the Web app URL (it ends with /exec).'],
    ['3', 'In the app open Settings > Google Sheets live sync, paste the URL and the Sync PIN above, then press Connect.'],
    ['4', 'To add another phone or laptop, use "Copy link for another device" in the app.'],
    ['', ''],
    ['Good to know', ''],
    ['-', 'Edit marks in the app or directly in the Marks tab; both stay in sync.'],
    ['-', 'Keep the Marks table as it is: add your own columns only to the right of "Sync stamp", and do not type in the hidden first row.'],
    ['-', 'The Sync PIN works like a password. Use the OBG Marks menu > Create a new sync PIN if it was shared by mistake.'],
    ['', ''],
    ['Report header', '']
  ];
  var head = [['Institution', cfg.institute], ['College / faculty', cfg.faculty], ['Department', cfg.department], ['Course', [cfg.course, cfg.semester].filter(String).join(', ')], ['Academic year', cfg.year], ['Subject', cfg.subject], ['Assessment', cfg.assessment], ['Clinical area', [cfg.area, cfg.hospital].filter(String).join(', ')], ['Pass mark', cfg.pass + '%']];
  rows = rows.concat(head, [['', ''], ['Evaluation criteria', 'Maximum marks']], cfg.criteria.map(function (c) { return [c.label + (c.desc ? ': ' + c.desc : ''), c.max]; }), [['Total', maxOf_(cfg)]]);
  s.getRange(1, 1, rows.length, 2).setValues(rows);
  s.getRange(1, 1).setFontSize(14).setFontWeight('bold').setFontColor(BRAND);
  s.getRange(3, 2).setFontSize(16).setFontWeight('bold').setFontColor(BRAND).setHorizontalAlignment('left');
  s.getRange(5, 2).setNumberFormat('dd-mm-yyyy hh:mm').setHorizontalAlignment('left');
  [7, 13, 18, 18 + head.length + 2].forEach(function (r) { s.getRange(r, 1, 1, 2).setFontWeight('bold').setFontColor(BRAND); });
  s.getRange(1, 1, rows.length, 2).setWrap(true).setVerticalAlignment('top');
  s.setColumnWidth(1, 300); s.setColumnWidth(2, 520);
}
