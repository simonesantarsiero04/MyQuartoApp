// Service worker di Quarto!: tiene l'app in memoria per usarla senza connessione.
// Generato da web/build-sw.py: non modificarlo a mano.
const VERSION = "__VERSION__";
const CACHE = "quarto-" + VERSION;
const FILES = __FILES__;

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
