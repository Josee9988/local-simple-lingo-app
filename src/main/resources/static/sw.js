/*
 * Service worker: makes SimpleLingo installable and gives it an offline face.
 *  - The app shell (the bundle, its styles, icons and a small "you're offline" page) is cached when the worker installs.
 *  - The bundle is network-first, so a new build is visible at once, and falls back to the cache offline.
 *  - Pages and the API are never cached: your data lives on this machine and must always be fresh. If a page cannot
 *    be reached, the offline page is shown instead of the browser's error. Answers given in a review are kept by the
 *    app itself (a local outbox) and sent when the connection returns.
 */
const CACHE = 'simplelingo-shell-v5';
const OFFLINE = '/offline';
const SHELL = [OFFLINE, '/app/app.js', '/app/app.css', '/icons/icon.svg', '/icons/icon-192.png'];
/** The offline page carries its language and texts inside, so a fresh copy replaces the cached one as we go. */
const refreshOffline = () => fetch(OFFLINE, {cache: 'no-store'})
    .then((response) => (response.ok ? caches.open(CACHE).then((cache) => cache.put(OFFLINE, response)) : null))
    .catch(() => null);
const STATIC = /^\/(app|icons|screenshots)\/|^\/manifest\.webmanifest$/;

self.addEventListener('install', (event) => {
    // addAll is all-or-nothing: if the server is unreachable the worker simply installs next time
    event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', (event) => {
    event.waitUntil(
        caches.keys()
            .then((keys) => Promise.all(keys.filter((key) => key !== CACHE).map((key) => caches.delete(key))))
            .then(() => self.clients.claim()),
    );
});

self.addEventListener('fetch', (event) => {
    const {request} = event;
    const url = new URL(request.url);
    if (request.method !== 'GET' || url.origin !== self.location.origin) {
        return;
    }
    if (request.mode === 'navigate') {
        // The app is one document: if it cannot be fetched, send the browser to the offline page (which is cached)
        const answer = fetch(request);
        event.respondWith(answer.catch(() => (url.pathname === OFFLINE ? caches.match(OFFLINE) : Response.redirect(OFFLINE, 302))));
        event.waitUntil(answer.then((response) => (response.ok ? refreshOffline() : null), () => null));
        return;
    }
    if (STATIC.test(url.pathname)) {
        event.respondWith(
            fetch(request)
                .then((response) => {
                    if (response.ok) {
                        const copy = response.clone();
                        caches.open(CACHE).then((cache) => cache.put(request, copy));
                    }
                    return response;
                })
                .catch(() => caches.match(request)),
        );
    }
});
