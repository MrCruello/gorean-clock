// Keeps a copy of the app, so that it opens at once and without a connection. Each start also
// fetches the current files together, for the next start.

const CACHE = "gorean-clock";
const FILES = ["./", "app.js", "clock.js", "gorean.js", "style.css", "manifest.webmanifest", "icon-180.png", "icon-512.png"];

const save = async () => (await caches.open(CACHE)).addAll(FILES.map((f) => new Request(f, { cache: "reload" })));

self.addEventListener("install", (e) => e.waitUntil(save()));
self.addEventListener("activate", (e) => e.waitUntil(self.clients.claim()));

self.addEventListener("fetch", (e) => {
  // Requests for the time are HEAD, and lookups go elsewhere: neither may come from the copy.
  if (e.request.method !== "GET" || new URL(e.request.url).origin !== location.origin) return;
  if (e.request.mode === "navigate") e.waitUntil(save().catch(() => {})); // no connection: keep the old copy
  e.respondWith(caches.match(e.request, { ignoreSearch: true }).then((r) => r ?? fetch(e.request)));
});
