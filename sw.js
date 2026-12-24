// Keeps the app's own files for use offline. It takes the network first, so an update shows at once, and it never touches GitHub's API.
const NAME = 'memo-cards-1', FILES = ['./', 'app.js', 'manifest.webmanifest', 'icon-192.png', 'fonts/gabarito-latin-700-normal.woff2', 'fonts/figtree-latin-400-normal.woff2', 'fonts/figtree-latin-600-normal.woff2'];
addEventListener('install', e => e.waitUntil(caches.open(NAME).then(c => c.addAll(FILES)).then(() => skipWaiting())));
addEventListener('activate', e => e.waitUntil(clients.claim()));
addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || new URL(e.request.url).origin !== location.origin) return;
  e.respondWith(fetch(e.request).then(r => { if (r.ok) { const copy = r.clone(); e.waitUntil(caches.open(NAME).then(c => c.put(e.request, copy))); } return r; }).catch(() => caches.match(e.request, { ignoreSearch: true }).then(r => r ?? Response.error())));
});
