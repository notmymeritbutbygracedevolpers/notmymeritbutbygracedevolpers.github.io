/**
 * PrintNest Hub: keeps clients, policies, papers, jobs and the ledger in this Google Sheet, for your phone and your computer.
 *
 * Do this once:
 *  1. Make a new Google Sheet. Open Extensions > Apps Script.
 *  2. Delete what is there, paste all of this, and press Save.
 *  3. Press Deploy > New deployment. Choose "Web app". Execute as: Me. Who has access: Anyone.
 *  4. Press Deploy, allow the access for your own account, and copy the web app address into the app.
 *
 * Nobody can read anything without the key below. Do not show this text to others.
 */
var KEY = '@KEY@';
var TABLES = @TABLES@;
var FOLDER = 'PrintNest Hub';
var DESK = '@DESK@';

/** The page for the computer. */
function doGet() {
  var page = DESK.length > 40 ? Utilities.ungzip(Utilities.newBlob(Utilities.base64Decode(DESK), 'application/x-gzip')).getDataAsString('UTF-8') : '<p>PrintNest Hub is connected.</p>';
  return HtmlService.createHtmlOutput(page).setTitle('PrintNest Hub').addMetaTag('viewport', 'width=device-width, initial-scale=1');
}

/** The phone, and the page when it is opened from a file. */
function doPost(e) {
  return ContentService.createTextOutput(call(e && e.postData ? e.postData.contents : '')).setMimeType(ContentService.MimeType.JSON);
}

/** Every request comes through here, and every one needs the key. */
function call(text) {
  var ask;
  try { ask = JSON.parse(text); } catch (x) { return JSON.stringify({ ok: false, error: 'unreadable' }); }
  if (!ask || ask.key !== KEY) return JSON.stringify({ ok: false, error: 'key' });
  var lock = LockService.getScriptLock();
  if (!lock.tryLock(25000)) return JSON.stringify({ ok: false, error: 'busy' });
  try {
    var work = { hello: hello, sync: sync, put: put, get: get, bin: bin }[ask.action];
    return JSON.stringify(work ? work(ask) : { ok: false, error: 'action' });
  } catch (x) {
    return JSON.stringify({ ok: false, error: String(x) });
  } finally {
    lock.releaseLock();
  }
}

function hello() {
  Object.keys(TABLES).forEach(table);
  return { ok: true, name: SpreadsheetApp.getActiveSpreadsheet().getName(), address: SpreadsheetApp.getActiveSpreadsheet().getUrl() };
}

/** The sheet with this name. It is made when it is missing, and a column that is missing is added at the end. */
function table(name) {
  var book = SpreadsheetApp.getActiveSpreadsheet(), sheet = book.getSheetByName(name) || book.insertSheet(name);
  var wanted = ['id'].concat(TABLES[name], ['changed', 'gone', 'stamp']);
  var last = sheet.getLastColumn(), head = last ? sheet.getRange(1, 1, 1, last).getDisplayValues()[0] : [];
  var more = wanted.filter(function (c) { return head.indexOf(c) < 0; });
  if (more.length) {
    // Everything is text, so that Google never turns a date or a number plate into something else.
    sheet.getRange(1, head.length + 1, sheet.getMaxRows(), more.length).setNumberFormat('@');
    sheet.getRange(1, head.length + 1, 1, more.length).setValues([more]).setFontWeight('bold');
    sheet.setFrozenRows(1);
  }
  return sheet;
}

/** The time here, but never the same one twice. */
function tick() {
  var store = PropertiesService.getScriptProperties(), now = Math.max(Date.now(), Number(store.getProperty('stamp') || 0) + 1);
  store.setProperty('stamp', String(now));
  return now;
}

/** Takes the changed rows of the phone and gives back everything that has changed here since the last time. */
function sync(ask) {
  var since = Number(ask.since) || 0, now = tick(), out = {}, rows = ask.rows || {};
  Object.keys(TABLES).forEach(function (name) {
    var sheet = table(name), data = sheet.getDataRange().getDisplayValues(), head = data[0];
    var id = head.indexOf('id'), changed = head.indexOf('changed'), stamp = head.indexOf('stamp'), at = {}, fresh = [], give = [], touched = {};
    for (var r = 1; r < data.length; r++) {
      var filled = data[r].some(function (c, i) { return c !== '' && i !== changed && i !== stamp; });
      if (!data[r][id] && filled) {
        // Somebody has typed this line into the sheet by hand.
        data[r][id] = Utilities.getUuid(); data[r][changed] = String(now); data[r][stamp] = String(now); touched[r] = true;
      }
      if (data[r][id] && !data[r][stamp]) {
        // The page in Claude writes without a stamp. This line is new for everybody else.
        data[r][stamp] = String(now); data[r][changed] = data[r][changed] || String(now); touched[r] = true;
      }
      if (data[r][id]) at[data[r][id]] = r;
    }
    var sent = {};
    (rows[name] || []).forEach(function (row) {
      if (!row.id) return;
      var line = at[row.id], old = line === undefined ? null : data[line];
      if (old && Number(old[changed]) > Number(row.changed)) { give.push(line); return; }
      var next = head.map(function (c, i) { return c === 'stamp' ? String(now) : row[c] === undefined ? (old ? old[i] : '') : String(row[c]); });
      if (old) { data[line] = next; touched[line] = true; } else { at[row.id] = data.length + fresh.length; fresh.push(next); }
      sent[row.id] = true;
    });
    Object.keys(touched).forEach(function (r) { sheet.getRange(Number(r) + 1, 1, 1, head.length).setNumberFormat('@').setValues([data[r]]); });
    if (fresh.length) sheet.getRange(data.length + 1, 1, fresh.length, head.length).setNumberFormat('@').setValues(fresh);
    for (var k = 1; k < data.length; k++) if (data[k][id] && Number(data[k][stamp]) > since && !sent[data[k][id]] && give.indexOf(k) < 0) give.push(k);
    if (give.length) out[name] = give.map(function (k) { var o = {}; head.forEach(function (c, i) { if (c !== 'stamp') o[c] = data[k][i]; }); return o; });
  });
  return { ok: true, stamp: now, rows: out };
}

/** A line that is changed by hand in the sheet is newer than the one on the phone. */
function onEdit(e) {
  var sheet = e.range.getSheet(), name = sheet.getName();
  if (!TABLES[name]) return;
  var head = sheet.getRange(1, 1, 1, sheet.getLastColumn()).getDisplayValues()[0], changed = head.indexOf('changed') + 1, stamp = head.indexOf('stamp') + 1;
  if (!changed || !stamp) return;
  var now = Date.now();
  try { now = tick(); } catch (x) { /* Without the right to count on, the clock is good enough. */ }
  for (var r = Math.max(2, e.range.getRow()); r <= e.range.getLastRow(); r++) {
    sheet.getRange(r, changed).setNumberFormat('@').setValue(String(now));
    sheet.getRange(r, stamp).setNumberFormat('@').setValue(String(now));
  }
}

/** The folder in Drive, with one folder inside for each client. */
function folder(client) {
  var roots = DriveApp.getFoldersByName(FOLDER), root = roots.hasNext() ? roots.next() : DriveApp.createFolder(FOLDER);
  var name = String(client || 'Others').replace(/[\\\/:*?"<>|]/g, ' ').trim().slice(0, 80) || 'Others', inside = root.getFoldersByName(name);
  return inside.hasNext() ? inside.next() : root.createFolder(name);
}

function put(ask) {
  var file = folder(ask.client).createFile(Utilities.newBlob(Utilities.base64Decode(ask.data), ask.mime || 'application/octet-stream', String(ask.name || 'file').slice(0, 120)));
  return { ok: true, id: file.getId(), address: file.getUrl() };
}

/** Only files inside the folder of this app are given out. */
function mine(id) {
  var file = DriveApp.getFileById(String(id)), above = file.getParents();
  while (above.hasNext()) { var up = above.next().getParents(); while (up.hasNext()) if (up.next().getName() === FOLDER) return file; }
  throw new Error('not here');
}

function get(ask) {
  var file = mine(ask.id), blob = file.getBlob();
  return { ok: true, name: file.getName(), mime: blob.getContentType(), data: Utilities.base64Encode(blob.getBytes()) };
}

function bin(ask) {
  mine(ask.id).setTrashed(true);
  return { ok: true };
}
