/* गट-क सराव: offline service worker.
   App files: network first (so updates arrive), cache fallback when offline.
   Fonts: cache first after the first online visit. */
const CACHE = "gc2-v31";
// Figures for past-paper questions (Q images). Cached one by one so a missing file never blocks install.
const IMGS = ["./img/pyq/2017-ct-67.png", "./img/pyq/2017-ct-73.png", "./img/pyq/2017-es-65.png", "./img/pyq/2017-es-73.png", "./img/pyq/2017-gb-87.png", "./img/pyq/2017-gb-89.png", "./img/pyq/2017-gb-92.png", "./img/pyq/2018-69.png", "./img/pyq/2018-gb-86.png", "./img/pyq/2018-gb-93.png", "./img/pyq/2018-gb-95.png", "./img/pyq/2019-74.png", "./img/pyq/2019-94.png", "./img/pyq/2019-gb-100.png", "./img/pyq/2019-gb-52.png", "./img/pyq/2019-gb-87.png", "./img/pyq/2020-gb-61.png", "./img/pyq/2020-gb-63.png", "./img/pyq/2020-gb-64.png", "./img/pyq/2020-gb-65.png", "./img/pyq/2020-gb-70.png", "./img/pyq/2021-gb-77.png", "./img/pyq/2022-gb-87.png", "./img/pyq/2022-gb-93.png", "./img/pyq/2023-bc-100.png", "./img/pyq/2024-83.png", "./img/pyq/2024-91.png", "./img/pyq/2024-93.png", "./img/pyq/2024-96.png", "./img/pyq/2024-gb-85.png", "./img/pyq/2024-gb-96.png", "./img/pyq/2026-83.png", "./img/pyq/2026-93.png"];
const CORE = ["./", "./index.html", "./questions.js", "./current-affairs.js", "./ref.js", "./sheets.js", "./notes.js", "./manifest.json", "./icon.svg"];

self.addEventListener("install", e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(CORE).then(() => Promise.all(IMGS.map(u => c.add(u).catch(() => null))))).then(() => self.skipWaiting()));
});

self.addEventListener("activate", e => {
  e.waitUntil(
    caches.keys()
      .then(ks => Promise.all(ks.filter(k => k.startsWith("gc2-") && k !== CACHE).map(k => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

const timeout = (p, ms) => Promise.race([p, new Promise((_, r) => setTimeout(() => r(new Error("timeout")), ms))]);

self.addEventListener("fetch", e => {
  const req = e.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);

  if (url.hostname === "fonts.googleapis.com" || url.hostname === "fonts.gstatic.com") {
    e.respondWith(caches.open(CACHE).then(async c => {
      const hit = await c.match(req);
      if (hit) return hit;
      const res = await fetch(req);
      if (res.ok || res.type === "opaque") c.put(req, res.clone());
      return res;
    }).catch(() => new Response("", { status: 504 })));
    return;
  }

  if (url.origin !== location.origin) return;

  const isPage = req.mode === "navigate";
  e.respondWith((async () => {
    const c = await caches.open(CACHE);
    try {
      const res = await timeout(fetch(req, { cache: "no-cache" }), isPage ? 4000 : 8000);
      if (res.ok) c.put(isPage ? "./index.html" : req, res.clone());
      return res;
    } catch (err) {
      const hit = await c.match(isPage ? "./index.html" : req, { ignoreSearch: true });
      if (hit) return hit;
      if (isPage) { const p = await c.match("./"); if (p) return p; }
      throw err;
    }
  })());
});
