/* Stand-ins for the world outside, for the tests on the phones in the cloud: the portal of an insurer, the script in the user's Google Sheet,
   and the print desk of Campus Print. All people and policies in here are invented.
   Usage: node ci/world.js PORT FOLDER, where FOLDER holds world.pem (key and certificate) and script.gs, and TEST_FILES the PDFs */
const https = require('https'), fs = require('fs'), path = require('path'), { URLSearchParams } = require('url');
const { make } = require('./desk/fake.js');
const [port, folder] = [Number(process.argv[2] || 9443), process.argv[3] || 'apks'];
const files = path.join(__dirname, '../app/src/androidTest/assets');
const pem = fs.readFileSync(path.join(folder, 'world.pem'));
const google = make(fs.readFileSync(path.join(folder, 'script.gs'), 'utf8'));
const KEY = 'abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJ';
const seen = { logins: 0, lists: 0, policies: 0, sheet: 0, orders: [] };
const echoes = new Map();
let turn = 0;

const day = (ahead) => { const d = new Date(Date.now() + ahead * 864e5); return [d.getDate(), d.getMonth() + 1, d.getFullYear()].map((n) => String(n).padStart(2, '0')).join('/'); };
const page = (title, body) => `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${title}</title><style>
body{font:16px sans-serif;margin:0;background:#eef3f8;color:#12283a}header{background:#0b5d8f;color:#fff;padding:18px 16px;font-size:20px;font-weight:bold}main{padding:16px}
form,table{background:#fff;border-radius:12px;padding:16px;width:100%;box-sizing:border-box}label{display:block;margin:10px 0 4px}input{font-size:17px;padding:12px;width:100%;box-sizing:border-box;border:1px solid #9bb3c6;border-radius:8px}
button,.link{display:inline-block;margin:14px 8px 0 0;font-size:17px;padding:12px 20px;border:0;border-radius:8px;background:#0b5d8f;color:#fff;text-decoration:none}td,th{text-align:left;padding:8px 6px;border-bottom:1px solid #dde7ef;font-size:14px}</style></head><body><header>Example Insurance</header><main>${body}</main></body></html>`;
const form = (wrong) => page('Agent login', `<form method="post" action="/login"><h3>Agent login</h3>${wrong ? '<p>User name or password is wrong</p>' : ''}<label>User ID</label><input name="user" id="user" type="text" autocomplete="username"><label>Password</label><input name="pass" id="pass" type="password"><button type="submit">Sign in</button></form>`);
const PEOPLE = [['Mathew Varghese', 'KL-35-K-5512', '57040031260100000111', 12, '7,845.00'], ['Leela Nair', 'KL-05-AB-2207', '57040031260100000222', 19, '1,632.00'], ['Thomas Kurian', 'KL-07-CD-9034', '57040031260100000333', 27, '14,210.00']];
const list = () => page('Renewals', `<h3>Renewals, next 30 days</h3><table><tr><th>Insured name</th><th>Vehicle no.</th><th>Policy no.</th><th>Expiry date</th><th>Premium</th></tr>${PEOPLE.map(([n, v, p, d, a]) => `<tr><td>${n}</td><td>${v}</td><td>${p}</td><td>${day(d)}</td><td>${a}</td></tr>`).join('')}</table>
<a class="link" href="/policy.pdf">Download policy</a><button onclick="again()">Download again</button><a class="link" href="/logout">Sign out</a><script>
// Made in the page, given out by a link that is not in the page, and thrown away at once. Android 8 sends no session with fetch by itself.
const again = () => fetch('/policy.pdf', { credentials: 'include' }).then((r) => r.blob()).then((b) => { const a = document.createElement('a'); a.href = URL.createObjectURL(b); a.download = 'policy.pdf'; a.click(); URL.revokeObjectURL(a.href); });</script>`);

/** The print desk, as its own page talks to it. */
const orders = [
  { id: 'j1', token: '14', code: 'A14', name: 'Asha', note: 'Please staple', status: 'pending', color: 'bw', sides: 'double', copies: 2, paper: 'A4', price: 12, paid: false, files: [{ id: 'f1', name: 'Ward report.pdf', ext: 'pdf', pages: 10, size: 24000 }], type: 'print' },
  { id: 'j2', token: '15', code: 'A15', name: 'Benny', note: '', status: 'pending', color: 'colour', sides: 'single', copies: 1, paper: 'A4', price: 10, paid: true, files: [{ id: 'f2', name: 'Poster.pdf', ext: 'pdf', pages: 1, size: 9000 }], type: 'print' },
];
let rev = 1;
const trouble = (error, status) => ({ ok: false, error, status });
function desk({ path: what, body, session }) {
  if (what === '/api/login') return body.pin === '4321' ? { ok: true, data: { session: 'pass-7' } } : trouble('The password is wrong', 403);
  if (session !== 'pass-7') return trouble('Sign in first', 401);
  if (what === '/api/desk/jobs') return { ok: true, data: String(body.rev) === String(rev) ? { same: true } : { rev, jobs: orders.map((o, i) => ({ ...o, created: Math.floor(Date.now() / 1000) - 600 + i * 60 })) } };
  if (what === '/api/desk/data') return { ok: true, data: { mime: 'application/pdf', data: fs.readFileSync(path.join(files, body.file === 'f1' ? 'ten.pdf' : 'policy.pdf')).toString('base64') } };
  if (what === '/api/desk/job') {
    const o = orders.find((x) => x.id === body.id);
    if (body.action === 'status') o.status = body.value; else if (body.action === 'paid') o.paid = true; else return trouble('Unknown', 400);
    rev++; seen.orders.push(`${body.id} ${body.action} ${body.value}${body.method ? ' ' + body.method : ''}`);
    return { ok: true, data: {} };
  }
  return trouble('Unknown', 404);
}

https.createServer({ key: pem, cert: pem }, (request, answer) => {
  const url = new URL(request.url, 'https://world'), parts = [];
  request.on('data', (d) => parts.push(d));
  request.on('end', () => {
    const body = Buffer.concat(parts).toString(), inside = /(^|; )pass=ok/.test(request.headers.cookie || '');
    const send = (code, type, text, more = {}) => { answer.writeHead(code, { 'Content-Type': type, 'Cache-Control': 'no-store', ...more }); answer.end(text); };
    const html = (text, more) => send(200, 'text/html; charset=utf-8', text, more);
    const json = (value) => send(200, 'application/json', JSON.stringify(value));
    // A web app of Google answers a question from another address, to which it sends the caller on.
    const google302 = (value) => { const id = String(++turn); echoes.set(id, JSON.stringify(value)); answer.writeHead(302, { Location: `https://${request.headers.host}/echo?id=${id}` }); answer.end(); };
    console.log(new Date().toISOString().slice(11, 19), request.method, url.pathname, body.length, inside ? 'signed in' : '');
    try {
      if (url.pathname === '/login' && request.method === 'GET') return html(form(false));
      if (url.pathname === '/login') {
        const typed = new URLSearchParams(body);
        if (typed.get('user') !== 'agent7' || typed.get('pass') !== 'Example-7!') return html(form(true));
        seen.logins++;
        answer.writeHead(303, { Location: '/list', 'Set-Cookie': 'pass=ok; Path=/; HttpOnly; Secure' }); return answer.end();
      }
      if (url.pathname === '/logout') { answer.writeHead(303, { Location: '/login', 'Set-Cookie': 'pass=; Path=/; Max-Age=0' }); return answer.end(); }
      if (url.pathname === '/list') { if (!inside) { answer.writeHead(303, { Location: '/login' }); return answer.end(); } seen.lists++; return html(list()); }
      if (url.pathname === '/policy.pdf') {
        if (!inside) return send(403, 'text/html', page('Not signed in', 'Not signed in'));
        seen.policies++;
        return send(200, 'application/pdf', fs.readFileSync(path.join(files, 'policy.pdf')), { 'Content-Disposition': 'attachment; filename="policy.pdf"' });
      }
      if (url.pathname === '/exec' && request.method === 'POST') { seen.sheet++; return google302(google.post(JSON.parse(body))); }
      if (url.pathname === '/campus') return google302(desk(JSON.parse(body)));
      if (url.pathname === '/echo') { const kept = echoes.get(url.searchParams.get('id')); echoes.delete(url.searchParams.get('id')); return kept ? send(200, 'application/json', kept) : send(404, 'text/plain', 'gone'); }
      // Only for the tests: what has arrived here, and a job that somebody writes at the computer.
      if (url.pathname === '/state') return json({ ...seen, sheets: Object.fromEntries(Object.entries(google.sheets).map(([n, s]) => [n, Math.max(0, s.rows.length - 1)])), drive: google.files.length });
      if (url.pathname === '/computer') { const now = Date.now(); return json(google.post({ key: KEY, action: 'sync', since: now + 1e9, rows: { Jobs: [{ id: 'from-computer', title: url.searchParams.get('job'), note: '', day: '', time: '', done: '', client: '', every: 'once', changed: String(now), gone: '' }] } })); }
      send(404, 'text/plain', 'nothing here');
    } catch (e) { console.log('TROUBLE', e.stack); send(500, 'text/plain', String(e)); }
  });
}).listen(port, () => console.log('The world stands at port ' + port));
