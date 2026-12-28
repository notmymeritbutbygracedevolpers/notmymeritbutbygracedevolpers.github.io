/* The scripts that the hub runs in the page of a portal, in a real browser: the login is found and filled in, and files are caught in every way
   in which a page can give them out. The portal is invented. Usage: node ci/desk/pages_check.js FOLDER, where the test of core/hub has put pages.json */
const { chromium } = require(process.env.PLAYWRIGHT || 'playwright-core');
const fs = require('fs'), os = require('os'), https = require('https'), path = require('path'), assert = require('assert'), { execFileSync } = require('child_process');
const scripts = JSON.parse(fs.readFileSync(path.join(process.argv[2], 'pages.json'), 'utf8'));
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'pages')), at = (n) => path.join(tmp, n);
execFileSync('openssl', ['req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '2', '-subj', '/CN=localhost', '-keyout', at('k.pem'), '-out', at('c.pem')], { stdio: 'ignore' });

const login = `<!doctype html><meta charset="utf-8"><title>Login</title><form onsubmit="return false"><input type="hidden" name="h" value="secret"><input type="search" value="find">
<input type="text" id="userName" placeholder="User ID"><input type="text" name="captchaCode" placeholder="Captcha"><input type="password" id="pw"><input type="password" id="again" style="display:none"></form>
<script>window.said=[];pw.addEventListener('input',(e)=>said.push('input '+e.target.value.length));userName.addEventListener('change',()=>said.push('change'));</script>`;
const blob = `new Blob(['%PDF-made'],{type:'application/pdf'})`;
const files = `<!doctype html><meta charset="utf-8"><title>Files</title><body>
<form id="f" method="post" action="/download"><input name="policy" value="AB 12"><button name="what" value="pdf" id="form">Form</button></form>
<button id="inside" onclick="inside()">Link in the page</button><button id="loose" onclick="loose()">Loose link, thrown away at once</button><button id="saver" onclick="saver()">As a well-known library does it</button>
<a id="words" download="list.csv" href="data:text/csv;charset=utf-8,Name%2CPolicy%0AAsha,1"><b>A list as text</b></a>
<a id="plain" href="/plain.pdf" download>An ordinary file</a>
<iframe src="/frame"></iframe><script>const make=(name)=>{const a=document.createElement('a');a.href=URL.createObjectURL(${blob});a.download=name;return a};
const inside=()=>{const a=make('inside.pdf');document.body.append(a);a.click()},loose=()=>{const a=make('loose.pdf');a.click();URL.revokeObjectURL(a.href)},saver=()=>{const a=make('saver.pdf');setTimeout(()=>{a.dispatchEvent(new MouseEvent('click'))},0)};
f.addEventListener('submit',(e)=>e.preventDefault());</script>`;
const frame = `<!doctype html><button id="framed" onclick="framed()">In a frame</button><script>const framed=()=>{const a=document.createElement('a');a.href=URL.createObjectURL(${blob});a.download='framed.pdf';document.body.append(a);a.click()};</script>`;

const server = https.createServer({ key: fs.readFileSync(at('k.pem')), cert: fs.readFileSync(at('c.pem')) }, (q, r) => {
  let body = ''; q.on('data', (d) => (body += d)); q.on('end', () => {
    const send = (code, type, text) => { r.writeHead(code, { 'content-type': type, 'set-cookie': 'cookie=1; Secure; HttpOnly' }); r.end(text); }, known = /cookie=1/.test(q.headers.cookie || '');
    if (q.url === '/login') return send(200, 'text/html', login);
    if (q.url === '/files') { r.setHeader('content-security-policy', "connect-src 'self'"); return send(200, 'text/html', files); }
    if (q.url === '/frame') return send(200, 'text/html', frame);
    if (q.url === '/download') return q.method === 'POST' && known ? send(200, 'application/pdf', '%PDF ' + body) : send(200, 'text/html', '<p>Your session is over</p>');
    if (q.url === '/plain.pdf') return send(200, 'application/pdf', '%PDF plain ' + known);
    return send(404, 'text/plain', 'no');
  });
});

(async () => {
  await new Promise((done) => server.listen(8444, done));
  const b = await chromium.launch({ executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox'] });
  const c = await b.newContext({ ignoreHTTPSErrors: true, acceptDownloads: true }), p = await c.newPage(), errors = [], downloads = [];
  p.on('pageerror', (e) => errors.push(e.message)); p.on('download', (d) => downloads.push(d.suggestedFilename()));
  // Android runs a script in the page itself, just as the console does.
  const run = (name, address) => p.evaluate((s) => (0, eval)(s), address === undefined ? scripts[name] : scripts[name].replace(JSON.stringify('ADDRESS'), JSON.stringify(address)));
  const pause = (ms) => new Promise((r) => setTimeout(r, ms));
  const hold = async (address) => { const how = await run('hold', address); let n = 0; for (let i = 0; i < 60 && !n; i++) { await pause(50); n = await run('length'); } const text = n > 0 ? await run('piece') : ''; await run('drop'); assert.equal(await run('length'), 0); return { how, n, text: text && Buffer.from(text.split(',')[1], 'base64').toString() }; };

  await p.goto('https://localhost:8444/login');
  let form = JSON.parse(await run('look')); assert.deepEqual([form.there, form.user, form.password], [true, '', '']);
  assert.equal(await run('elsewhere'), 'elsewhere'); assert.equal(await run('fill'), 'filled');
  form = JSON.parse(await run('look')); assert.deepEqual([form.user, form.password], ['agent "7" <b>', 'p\\a\'s"s</script>\u20b9']);
  assert.equal(await run('fill'), 'no'); assert.deepEqual(await p.evaluate(() => window.said), ['change', 'input ' + form.password.length]);
  assert.equal(await p.inputValue('[name=captchaCode]'), ''); await p.evaluate(() => document.getElementById('pw').remove()); assert.equal(JSON.parse(await run('look')).there, false);
  console.log('ok    the login is found, filled in once, and only at its own computer');

  await p.goto('https://localhost:8444/files');
  assert.equal(await run('watch'), ''); assert.equal(await run('watch'), '');
  for (const name of ['inside', 'loose', 'saver']) {
    await p.click('#' + name); await pause(100);
    const given = JSON.parse(await run('watch')); assert.equal(given.name, name + '.pdf'); assert.ok(given.address.startsWith('blob:https://localhost:8444/'));
    assert.equal(await run('watch'), '', 'it is given only once'); assert.deepEqual(await hold(given.address), { how: 'made', n: 40, text: '%PDF-made' });
  }
  console.log('ok    files that a script makes are caught, even when the page throws them away at once');
  await p.frameLocator('iframe').locator('#framed').click(); await pause(100);
  let given = JSON.parse(await run('watch')); assert.equal(given.name, 'framed.pdf'); assert.equal((await hold(given.address)).text, '%PDF-made'); console.log('ok    a file out of a frame of the same portal');
  await p.click('#words b'); given = JSON.parse(await run('watch')); assert.deepEqual(given, { address: 'data:text/csv;charset=utf-8,Name%2CPolicy%0AAsha,1', name: 'list.csv' }); console.log('ok    a list that is written into the link itself');
  assert.deepEqual(downloads, [], 'the browser gets none of them a second time');
  await p.click('#form'); let file = await hold('https://localhost:8444/download#x'); assert.deepEqual([file.how, file.text], ['form', '%PDF policy=AB+12&what=pdf']); console.log('ok    a policy that is the answer to a form');
  file = await hold('https://localhost:8444/plain.pdf'); assert.deepEqual([file.how, file.text], ['link', '%PDF plain true']);
  assert.equal((await hold('https://localhost:8444/missing')).n, -1); console.log('ok    an ordinary file with the session of the page, and an honest answer when there is none');
  await p.click('#plain'); await pause(300); assert.equal(await run('watch'), '', 'an ordinary link is left to the browser'); assert.equal(downloads.length, 1); console.log('ok    ordinary links work as before');
  // Before 2020 no web engine said which button had sent a form. Phones with Android 8 can still have such a one.
  const old = await b.newContext({ ignoreHTTPSErrors: true }), q = await old.newPage(); await old.addInitScript(() => Object.defineProperty(SubmitEvent.prototype, 'submitter', { get: () => undefined }));
  await q.goto('https://localhost:8444/login'); await q.goto('https://localhost:8444/files'); await q.evaluate((s) => (0, eval)(s), scripts.watch); await q.click('#form');
  assert.equal(await q.evaluate(() => [...window.__sent.data].map((x) => x.join('=')).join('&')), 'policy=AB 12&what=pdf'); console.log('ok    the button of a form is known to old web engines too');
  assert.deepEqual(errors, []); await b.close(); server.close(); fs.rmSync(tmp, { recursive: true }); console.log('PAGES CHECK PASSED');
})().catch((e) => { console.log('PAGES CHECK FAILED', e.stack); process.exit(1); });
