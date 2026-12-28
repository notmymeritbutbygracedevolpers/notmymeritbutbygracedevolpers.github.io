/* The phone, the script in the user's Google Sheet and the page for the computer work together: as a file, served by the script,
   and inside Claude. Google and Claude are stand-ins. Usage: node ci/desk/check.js FOLDER, where the test of core/hub has put script.gs and first.json */
const { chromium } = require(process.env.PLAYWRIGHT || 'playwright-core');
const { make } = require('./fake.js'), fs = require('fs'), http = require('http'), path = require('path'), assert = require('assert');
const folder = process.argv[2], page = 'file://' + path.resolve(__dirname, '../../hub/data/src/main/assets/desk.html');
const key = 'abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJ';
const g = make(fs.readFileSync(path.join(folder, 'script.gs'), 'utf8'));
const phone = (o) => g.post({ key, action: 'sync', since: 0, ...o });
// A picture of one dot is enough for the way to Drive and back.
const card = Buffer.from('/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wAALCAABAAEBAREA/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AKp//2Q==', 'base64');
(async () => {
  let a = g.post(fs.readFileSync(path.join(folder, 'first.json'), 'utf8')); assert.equal(a.ok, true); let since = a.stamp;
  const server = http.createServer((q, r) => { let b = ''; q.on('data', (d) => (b += d)); q.on('end', () => { r.setHeader('access-control-allow-origin', '*'); if (q.method === 'POST') { r.end(g.ctx.doPost({ postData: { contents: b } }).text); } else { r.setHeader('content-type', 'text/html;charset=utf-8'); r.end(g.ctx.doGet().html); } }); }).listen(8099);
  const b = await chromium.launch({ executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox'] });
  const errors = [], open = async (url, init) => { const c = await b.newContext({ viewport: { width: 1360, height: 860 } }); const p = await c.newPage(); p.on('pageerror', (e) => errors.push(e.message)); if (init) await init(p); await p.goto(url); return p; };
  const until = async (f, what) => { for (let i = 0; i < 60; i++) { const x = await f(); if (x) return x; await new Promise((r) => setTimeout(r, 100)); } throw new Error('never: ' + what); };

  // 1. The page as a file: address and key are typed.
  let p = await open(page);
  await p.fill('#web-address', 'http://localhost:8099/exec'); await p.fill('#web-key', 'wrong'); await p.click('text=Open my desk');
  await p.waitForSelector('text=The key does not fit this sheet'); console.log('ok    a wrong key is explained');
  await p.fill('#web-key', key); await p.click('text=Open my desk'); await p.waitForSelector('text=Anna Paul'); console.log('ok    the data of the phone is there');
  await p.fill('#quick-job', 'Call Anna'); await p.press('#quick-job', 'Enter');
  let got = await until(() => { const r = phone({ since }); return r.rows.Jobs && r; }, 'job on the phone'); assert.equal(got.rows.Jobs[0].title, 'Call Anna'); since = got.stamp; console.log('ok    a job from the computer reaches the phone');
  await p.locator('nav .nav', { hasText: 'Renewals' }).click(); await p.locator('tbody select').first().selectOption('told');
  got = await until(() => { const r = phone({ since }); return r.rows.Policies && r; }, 'stage'); assert.equal(got.rows.Policies[0].stage, 'told'); assert.equal(got.rows.Policies[0].amount, '8450'); since = got.stamp; console.log('ok    the state of a renewal reaches the phone, the rest stays');
  // The phone changes the client, the computer fetches it.
  phone({ since, rows: { Clients: [{ id: 'c-1', name: 'Anna P. Joseph', house: 'Rose Villa', place: 'Pala', pin: '686575', phones: '9000000201 / 9000000202', changed: String(Date.now()), gone: '' }] } });
  await p.locator('nav .nav', { hasText: 'Settings' }).click(); await p.click('text=Compare now'); await p.locator('nav .nav', { hasText: 'Clients' }).click(); await p.waitForSelector('text=Anna P. Joseph'); console.log('ok    a change of the phone reaches the computer');
  // Papers: upload a picture, see it, print it with another on one page.
  await p.locator('.folder').first().click();
  await p.setInputFiles('input[type=file]', [{ name: 'rc front.jpg', mimeType: 'image/jpeg', buffer: card }, { name: 'aadhaar.jpg', mimeType: 'image/jpeg', buffer: card }]);
  await until(() => g.files.length === 2, 'two files in Drive'); assert.equal(g.files[0].getName(), 'Anna P. Joseph - RC book, front - rc front.jpg'); assert.equal(g.files[0].up.name, 'Anna P. Joseph, Rose Villa'); await p.waitForSelector('.paper img'); console.log('ok    papers go into the folder of the client in Drive');
  got = await until(() => { const r = phone({ since }); return r.rows.Papers?.length === 2 && r; }, 'papers on the phone'); assert.equal(got.rows.Papers[0].kind, 'rc_front'); assert.ok(got.rows.Papers[0].drive); since = got.stamp;
  // Two changes at once: the newer one wins on both sides.
  await p.locator('nav .nav', { hasText: 'Books' }).click(); await p.locator('.book', { hasText: 'NIC' }).click(); await p.locator('td.wide', { hasText: 'Anna' }).first().click(); await p.fill('#f-income', '9000'); assert.equal(await p.inputValue('#f-spent'), '8450'); await p.click('dialog >> text=Save');
  got = await until(() => { const r = phone({ since }); return r.rows.Ledger && r; }, 'line'); assert.equal(got.rows.Ledger[0].income, '9000'); since = got.stamp; console.log('ok    a line of the register is changed on both sides');
  await p.click('text=Write a line'); await p.fill('#f-name', 'New man'); await p.fill('#f-income', '1650'); assert.equal(await p.inputValue('#f-spent'), '1650'); await p.click('dialog >> text=Save');
  got = await until(() => { const r = phone({ since }); return r.rows.Ledger && r; }, 'new line'); assert.equal(got.rows.Ledger[0].spent, '1650'); assert.equal(got.rows.Ledger[0].place, '2'); since = got.stamp; console.log('ok    a new line gets the next number');

  // 2. The page as the script serves it, with the key behind the #.
  p = await open('http://localhost:8099/exec', async (p) => { await p.addInitScript((key) => { window.google = { script: { url: { getLocation: (f) => f({ hash: 'key=' + key }) }, run: { withSuccessHandler(ok) { return { withFailureHandler: () => ({ call: (t) => fetch('/exec', { method: 'POST', body: t }).then((r) => r.text()).then(ok) }) }; } } } }; }, key); });
  await p.waitForSelector('text=Call Anna'); console.log('ok    the page out of the Google script opens with the link from the phone');
  await p.locator('.item', { hasText: 'Call Anna' }).locator('.tick').click();
  got = await until(() => { const r = phone({ since }); return r.rows.Jobs && r; }, 'tick'); assert.equal(got.rows.Jobs[0].done, 'yes'); since = got.stamp; console.log('ok    a job is ticked off there');

  // 3. Inside Claude: the connectors of the user, here a stand-in that works on the same sheet.
  const calls = [];
  p = await open(page, async (p) => {
    await p.exposeFunction('tool', (server, tool, input) => {
      calls.push(tool); if (server !== 'Google Sheets' && server !== 'Google Drive') throw new Error('no such server');
      if (server === 'Google Drive') { if (tool === 'search_files') return { files: [{ id: 'S'.repeat(30), title: 'My desk' }] }; if (tool === 'download_file_content') return { base64Content: g.files.find((f) => f.id === input.fileId).blob.data.toString('base64'), mimeType: 'image/jpeg' }; throw new Error(tool); }
      const [name, range] = input.range.split('!'), sheet = g.sheets[name]; if (input.spreadsheetId !== 'S'.repeat(30) || !sheet) throw Object.assign(new Error('not found'), { code: 'tool_error' });
      if (tool === 'get_values') return { range: input.range, values: sheet.rows.map((r) => { const x = [...r]; while (x.length && x.at(-1) === '') x.pop(); return x; }) };
      if (tool === 'update_values') { const line = +/^A(\d+):/.exec(range)[1]; sheet.rows[line - 1] = input.values[0].map(String); return {}; }
      if (tool === 'append_values') { sheet.rows.push(...input.values.map((r) => r.map(String))); return {}; }
      throw new Error(tool);
    });
    await p.addInitScript(() => {
      // The installed app has an icon beside the clock and messages, once the computer has been asked.
      const may = { 'menu-bar': 'prompt', notifications: 'prompt' }, bar = (window.bar = { shown: [], rung: [] });
      const desktop = {
        install: { state: async () => 'installed' }, app: { dock: { setIcon: async (d) => { bar.icon = d.length; return { written: true }; } } }, window: { show: async () => { bar.up = true; } },
        permissions: { state: async () => ({ ...may }), request: async (names) => { for (const n of names) may[n] = 'granted'; return { ...may }; }, manage: async () => {} },
        tray: { set: async (o) => { bar.shown.push(o); return true; } }, notification: { show: async ({ body }) => { bar.rung.push(body); } },
      };
      window.claude = { use: async (n) => (n === 'mcp' ? { callTool: async (s, t, i) => ({ payload: await window.tool(s, t, i) }) } : n === 'desktop' ? desktop : null) };
    });
  });
  await p.click('text=Find it in my Drive'); await p.click('text=My desk'); await p.waitForSelector('text=Anna P'); console.log('ok    inside Claude the page finds the sheet through the connectors');
  await p.fill('#quick-job', 'Written in Claude'); await p.press('#quick-job', 'Enter');
  await until(() => g.sheets.Jobs.rows.some((r) => r.includes('Written in Claude')), 'line in the sheet');
  got = phone({ since }); assert.equal(got.rows.Jobs?.[0].title, 'Written in Claude'); since = got.stamp; assert.deepEqual(phone({ since }).rows, {}); console.log('ok    what is written there reaches the phone once');
  await p.locator('nav .nav', { hasText: 'Renewals' }).click(); await p.locator('tbody select').first().selectOption('done');
  got = await until(() => { const r = phone({ since }); return r.rows.Policies && r; }, 'stage from Claude'); assert.equal(got.rows.Policies[0].stage, 'done'); assert.equal(got.rows.Policies[0].vehicle, 'KL-05-AB-0001'); console.log('ok    a change there keeps all other cells');
  await p.locator('nav .nav', { hasText: 'Clients' }).click(); await p.locator('.folder').first().click(); await p.waitForSelector('.paper img'); console.log('ok    papers come out of Drive');
  assert.equal(await p.evaluate(() => window.bar.shown.length + window.bar.rung.length), 0, 'nothing before the computer was asked');
  await p.locator('nav .nav', { hasText: 'Settings' }).click(); await p.click('text=Turn it on'); await p.waitForSelector('text=It is on.');
  const bar = await until(() => p.evaluate(() => window.bar.shown.length && window.bar.rung.length && { title: window.bar.shown[0].title, names: window.bar.shown[0].menu.map((m) => m.label || '-'), picture: window.bar.shown[0].icon.slice(0, 22), rung: window.bar.rung, icon: window.bar.icon }), 'icon beside the clock');
  assert.equal(bar.title, String(bar.names.indexOf('-'))); assert.ok(bar.names.includes('Written in Claude') && bar.rung[0].includes('Written in Claude') && bar.icon > 1000 && bar.picture === 'data:image/png;base64,', JSON.stringify(bar));
  await p.evaluate(() => window.bar.shown[0].menu.find((m) => m.label === 'Written in Claude').click()); await p.waitForSelector('h1:has-text("To do")'); assert.ok(await p.evaluate(() => window.bar.up));
  await p.waitForTimeout(400); assert.equal(await p.evaluate(() => window.bar.rung.length), 1, 'nothing is told twice'); console.log('ok    the installed app has an icon beside the clock and tells what is due');
  assert.deepEqual(errors, [], 'errors in the page'); assert.deepEqual([...new Set(calls)].sort(), ['append_values', 'download_file_content', 'get_values', 'search_files', 'update_values']);
  console.log('DESK CHECK PASSED');
  await b.close(); server.close();
})().catch((e) => { console.error('FAILED', e); process.exit(1); });
