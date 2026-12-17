/* SNA – Student Nurses App service worker: offline app shell, network-first page so updates arrive quickly */
const VERSION = 'sna-v2.0.0';
const SHELL = ['./', './index.html', './data.js', './manifest.webmanifest', './icons/icon.svg', './icons/icon-192.png', './icons/icon-512.png', './icons/maskable-512.png', './icons/apple-touch-icon.png'];
self.addEventListener('install', e => {
  e.waitUntil(caches.open(VERSION).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k.startsWith('sna-') && k !== VERSION && k !== 'sna-thumbs').map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (req.mode === 'navigate' && url.origin === location.origin) {
    e.respondWith(fetch(req).then(res => { const copy = res.clone(); caches.open(VERSION).then(c => c.put('./index.html', copy)); return res; }).catch(() => caches.match('./index.html')));
    return;
  }
  if (url.origin === location.origin) {
    // network-first for data.js so new links appear at once; cache-first for the rest
    if (url.pathname.endsWith('/data.js')) {
      e.respondWith(fetch(req).then(res => { const copy = res.clone(); caches.open(VERSION).then(c => c.put(req, copy)); return res; }).catch(() => caches.match(req)));
      return;
    }
    e.respondWith(caches.match(req).then(hit => hit || fetch(req).then(res => { if (res.ok) { const copy = res.clone(); caches.open(VERSION).then(c => c.put(req, copy)); } return res; })));
    return;
  }
  if (/fonts\.(googleapis|gstatic)\.com$/.test(url.hostname) || (url.hostname === 'drive.google.com' && url.pathname === '/thumbnail') || /googleusercontent\.com$/.test(url.hostname) && req.destination === 'image') {
    // stale-while-revalidate for fonts and book covers so the library looks right offline
    const bucket = url.hostname.includes('font') ? VERSION + '-fonts' : 'sna-thumbs';
    e.respondWith(caches.open(bucket).then(c => c.match(req).then(hit => { const net = fetch(req).then(res => { if (res.ok || res.type === 'opaque') c.put(req, res.clone()); return res; }).catch(() => hit); return hit || net; })));
  }
});
