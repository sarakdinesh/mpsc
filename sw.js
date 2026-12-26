/* गट-क सराव: offline service worker.
   App files: network first (so updates arrive), cache fallback when offline.
   Fonts: cache first after the first online visit. */
const CACHE = "gc2-v54";
// Figures for past-paper questions (Q images). Cached one by one so a missing file never blocks install.
const IMGS = ["./img/gn/bar1.svg", "./img/gn/bar2.svg", "./img/gn/bar3.svg", "./img/gn/bar4.svg", "./img/gn/bar5.svg", "./img/gn/bar6.svg", "./img/gn/bar7.svg", "./img/gn/ci1.svg", "./img/gn/ci2.svg", "./img/gn/ci3.svg", "./img/gn/ci4.svg", "./img/gn/cl1.svg", "./img/gn/cl2.svg", "./img/gn/cl3.svg", "./img/gn/ct1.svg", "./img/gn/ct2.svg", "./img/gn/ct3.svg", "./img/gn/ct4.svg", "./img/gn/ct5.svg", "./img/gn/ct6.svg", "./img/gn/di1.svg", "./img/gn/di2.svg", "./img/gn/di3.svg", "./img/gn/di4.svg", "./img/gn/di5.svg", "./img/gn/ls1.svg", "./img/gn/ls2.svg", "./img/gn/ls3.svg", "./img/gn/ls4.svg", "./img/gn/ls5.svg", "./img/gn/ls6.svg", "./img/gn/ne1.svg", "./img/gn/ne2.svg", "./img/gn/ne3.svg", "./img/gn/ne4.svg", "./img/gn/pe1.svg", "./img/gn/pe2.svg", "./img/gn/pe3.svg", "./img/gn/pe4.svg", "./img/gn/pie1.svg", "./img/gn/pie2.svg", "./img/gn/pie3.svg", "./img/gn/pie4.svg", "./img/gn/pie5.svg", "./img/gn/pie6.svg", "./img/gn/pie7.svg", "./img/gn/rc1.svg", "./img/gn/rc2.svg", "./img/gn/rc3.svg", "./img/gn/rc4.svg", "./img/gn/se1.svg", "./img/gn/se2.svg", "./img/gn/se3.svg", "./img/gn/se4.svg", "./img/gn/se5.svg", "./img/gn/sh1.svg", "./img/gn/sh2.svg", "./img/gn/sh3.svg", "./img/gn/sh4.svg", "./img/gn/sh5.svg", "./img/gn/tr1.svg", "./img/gn/tr2.svg", "./img/gn/tr3.svg", "./img/gn/tr4.svg", "./img/gn/tr5.svg", "./img/gn/tr6.svg", "./img/gn/tr7.svg", "./img/gn/ve1.svg", "./img/gn/ve2.svg", "./img/gn/ve3.svg", "./img/gn/ve4.svg", "./img/gn/ve5.svg", "./img/gn/vn1.svg", "./img/gn/vn2.svg", "./img/gn/vn3.svg", "./img/pyq/2011-ct-103.png", "./img/pyq/2011-ct-107.png", "./img/pyq/2011-ct-124.png", "./img/pyq/2011-ct-126.png", "./img/pyq/2013-ct-106.png", "./img/pyq/2013-ct-107.png", "./img/pyq/2013-ct-113.png", "./img/pyq/2013-ct-114.png", "./img/pyq/2013-ct-119.png", "./img/pyq/2013-ct-123.png", "./img/pyq/2013-ct-125.png", "./img/pyq/2013-ct-126.png", "./img/pyq/2013-ct-94.png", "./img/pyq/2014-ct-103.png", "./img/pyq/2014-ct-109.png", "./img/pyq/2014-ct-117.png", "./img/pyq/2014-ct-124.png", "./img/pyq/2014-ct-125.png", "./img/pyq/2014-ct-93.png", "./img/pyq/2014-ct-95.png", "./img/pyq/2014-ct-97.png", "./img/pyq/2014-ta-141.png", "./img/pyq/2014-ta-148.png", "./img/pyq/2014-ta-151.png", "./img/pyq/2014-ta-152.png", "./img/pyq/2014-ta-154.png", "./img/pyq/2014-ta-155.png", "./img/pyq/2014-ta-159.png", "./img/pyq/2014-ta-161.png", "./img/pyq/2014-ta-165.png", "./img/pyq/2015-ct-100.png", "./img/pyq/2015-ct-104.png", "./img/pyq/2015-ct-105.png", "./img/pyq/2015-ct-106.png", "./img/pyq/2015-ct-107.png", "./img/pyq/2015-ct-108.png", "./img/pyq/2015-ct-109.png", "./img/pyq/2015-ct-99.png", "./img/pyq/2015-ta-141.png", "./img/pyq/2015-ta-143.png", "./img/pyq/2015-ta-144.png", "./img/pyq/2015-ta-145.png", "./img/pyq/2015-ta-146.png", "./img/pyq/2015-ta-148.png", "./img/pyq/2015-ta-153.png", "./img/pyq/2016-ta-143.png", "./img/pyq/2016-ta-155.png", "./img/pyq/2017-ct-67.png", "./img/pyq/2017-ct-73.png", "./img/pyq/2017-es-65.png", "./img/pyq/2017-es-73.png", "./img/pyq/2017-gb-87.png", "./img/pyq/2017-gb-89.png", "./img/pyq/2017-gb-92.png", "./img/pyq/2018-69.png", "./img/pyq/2018-gb-86.png", "./img/pyq/2018-gb-93.png", "./img/pyq/2018-gb-95.png", "./img/pyq/2019-74.png", "./img/pyq/2019-94.png", "./img/pyq/2019-gb-100.png", "./img/pyq/2019-gb-52.png", "./img/pyq/2019-gb-87.png", "./img/pyq/2020-gb-61.png", "./img/pyq/2020-gb-63.png", "./img/pyq/2020-gb-64.png", "./img/pyq/2020-gb-65.png", "./img/pyq/2020-gb-70.png", "./img/pyq/2021-gb-77.png", "./img/pyq/2022-gb-87.png", "./img/pyq/2022-gb-93.png", "./img/pyq/2023-bc-100.png", "./img/pyq/2024-83.png", "./img/pyq/2024-91.png", "./img/pyq/2024-93.png", "./img/pyq/2024-96.png", "./img/pyq/2024-gb-85.png", "./img/pyq/2024-gb-96.png", "./img/pyq/2026-83.png", "./img/pyq/2026-93.png"];
const CORE = ["./", "./index.html", "./questions.js", "./current-affairs.js", "./guess.js", "./academy.js", "./ref.js", "./sheets.js", "./notes.js", "./detail.js", "./schemes.js", "./manifest.json", "./icon.svg"];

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
