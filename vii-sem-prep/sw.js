// Offline-first shell with network refresh: content updates pushed to GitHub reach the app automatically.
const CACHE = 'vii-prep-v5.0';
const FILES = ['./', './index.html', './styles.css', './app.js', './data/core.js', './data/answers.js', './data/archive.js', './data/diagrams.js', './data/updates.js', './data/sessional2.js', './data/model.js', './data/planner.js', './data/analysis.js', './data/illus.js', './manifest.webmanifest', './icon.svg', './icon-192.png', './icon-512.png'];
self.addEventListener('install', e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES)).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => { e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || new URL(e.request.url).origin !== location.origin) return;
  e.respondWith(fetch(e.request).then(r => { if (r.ok) { const copy = r.clone(); caches.open(CACHE).then(c => c.put(e.request, copy)); } return r; })
    .catch(() => caches.match(e.request, { ignoreSearch: true }).then(r => r || caches.match('./index.html'))));
});
