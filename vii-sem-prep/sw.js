// Offline-first shell with network refresh: content updates pushed to GitHub reach the app automatically.
const CACHE = 'vii-prep-v11.0';
const KEEP = 'vii-prep-books-v11';
const FILES = ['./', './index.html', './styles.css', './app.js', './data/core.js', './data/answers.js', './data/archive.js', './data/diagrams.js', './data/diagrams2.js', './data/diagrams3.js', './data/maps.js', './data/abbrevs.js', './data/pdfmap.js', './data/books.js', './data/chapters.js', './data/chnfacts.js', './data/updates.js', './data/sessional2.js', './data/model.js', './data/planner.js', './data/analysis.js', './data/illus.js', './data/syllabus.js', './data/mcqbank.js', './data/fullmarks.js', './data/modelpapers.js', './assets/fonts/bricolage.woff2', './assets/fonts/atkinson.woff2', './assets/fonts/atkinson-x.woff2', './manifest.webmanifest', './icon.svg', './icon-192.png', './icon-512.png'];
self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES)).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => { e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE && k !== KEEP).map(k => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || new URL(e.request.url).origin !== location.origin) return;
  if (/\/(pdf|assets\/maps|vendor)\//.test(e.request.url)) { // large files: saved once opened, refreshed when online
    e.respondWith(caches.open(KEEP).then(c => fetch(e.request).then(r => { if (r.status === 200) c.put(e.request.url.split('#')[0], r.clone()); return r; }).catch(() => c.match(e.request.url.split('#')[0]).then(r => r || Response.error())))); return;
  }
  e.respondWith(fetch(e.request).then(r => { if (r.ok) { const copy = r.clone(); caches.open(CACHE).then(c => c.put(e.request, copy)); } return r; })
    .catch(() => caches.match(e.request, { ignoreSearch: true }).then(r => r || caches.match('./index.html'))));
});
self.addEventListener('notificationclick', e => { e.notification.close(); e.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(cs => { for (const c of cs) { if ('focus' in c) return c.focus(); } return self.clients.openWindow ? self.clients.openWindow('./#/home') : null; })); });
