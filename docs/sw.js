// Service worker di Quarto!: tiene l'app in memoria per usarla senza connessione.
// Generato da web/build-sw.py: non modificarlo a mano.
const VERSION = "1015f39f8288";
const CACHE = "quarto-" + VERSION;
const FILES = [
  "./",
  "index.html",
  "manifest.webmanifest",
  "css/app.css",
  "icons/apple-touch-icon.png",
  "icons/favicon.png",
  "icons/icon-192.png",
  "icons/icon-512.png",
  "icons/logo.png",
  "icons/maskable-512.png",
  "js/ai-worker.js",
  "js/ai.js",
  "js/app.js",
  "js/config.js",
  "js/contact.js",
  "js/core.js",
  "js/game.js",
  "js/gamescreen.js",
  "js/online.js",
  "js/render.js",
  "js/strings.js",
  "js/widgets.js",
  "vendor/firebase.js"
];

self.addEventListener("install", (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(FILES)));
});

self.addEventListener("activate", (e) => {
  e.waitUntil((async () => {
    for (const k of await caches.keys()) if (k !== CACHE) await caches.delete(k);
    await self.clients.claim();
  })());
});

self.addEventListener("message", (e) => {
  if (e.data === "skipWaiting") self.skipWaiting();
});

self.addEventListener("fetch", (e) => {
  const req = e.request;
  const url = new URL(req.url);
  if (req.method !== "GET" || url.origin !== location.origin) return; // Firebase e Google: sempre in rete
  e.respondWith((async () => {
    const cache = await caches.open(CACHE);
    // le pagine si cercano senza i parametri (?join=CODICE)
    const key = req.mode === "navigate" ? "./" : req;
    const hit = await cache.match(key, { ignoreSearch: req.mode === "navigate" });
    if (hit) return hit;
    try {
      return await fetch(req);
    } catch (err) {
      if (req.mode === "navigate") return (await cache.match("./")) || Response.error();
      throw err;
    }
  })());
});
