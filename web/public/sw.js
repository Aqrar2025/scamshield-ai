// Keeps the checker, the scam guide and the practice working without internet. It never touches accounts, payments or anything sent.
const NAME = "scamshield-1", PAGES = ["/", "/scams", "/practice"], FILES = ["/engine.js", "/icon.svg"];
self.addEventListener("install", (e) => { e.waitUntil(caches.open(NAME).then((c) => Promise.allSettled([...PAGES, ...FILES].map((u) => c.add(u)))).then(() => self.skipWaiting())); });
self.addEventListener("activate", (e) => { e.waitUntil(caches.keys().then((k) => Promise.all(k.filter((n) => n !== NAME && n !== "scamshield-model").map((n) => caches.delete(n)))).then(() => self.clients.claim())); });
const keep = async (req, res) => { if (res.ok && res.type === "basic") { const copy = res.clone(); (await caches.open(NAME)).put(req, copy); } return res; };
self.addEventListener("fetch", (e) => {
  const r = e.request, u = new URL(r.url);
  if (r.method !== "GET" || u.origin !== location.origin) return;
  // Files with a fingerprint in their name never change, so the kept copy is always right.
  if (u.pathname.startsWith("/_next/static/")) { e.respondWith(caches.match(r).then((hit) => hit ?? fetch(r).then((x) => keep(r, x)))); return; }
  const page = r.mode === "navigate" && PAGES.includes(u.pathname), file = FILES.includes(u.pathname) || u.pathname.startsWith("/_next/image") || u.pathname.startsWith("/art/") || u.pathname.startsWith("/mm/");
  // The newest version when there is internet, the kept one when there is not.
  if (page || file) { const key = page ? u.pathname : r; e.respondWith(fetch(r).then((x) => keep(key, x)).catch(async () => (await caches.match(key)) ?? Response.error())); return; }
  if (r.mode === "navigate") e.respondWith(fetch(r).catch(async () => (await caches.match("/")) ?? Response.error()));
});
