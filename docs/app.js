// Connects the clock to the page.

import { Clock, measure } from "./clock.js";

const $ = (id) => document.getElementById(id);
const steady = () => performance.timeOrigin + performance.now();

function timed(url, options) {
  const stop = new AbortController();
  const timer = setTimeout(() => stop.abort(), 8000);
  return fetch(url, { ...options, cache: "no-store", signal: stop.signal }).finally(() => clearTimeout(timer));
}

/** The server's time in whole seconds, from its answer's Date header. */
async function askServer() {
  const r = await timed(`./?time=${Math.random()}`, { method: "HEAD" });
  const time = Date.parse(r.headers.get("Date") ?? "");
  if (!r.ok || Number.isNaN(time)) throw new Error("no time");
  return time;
}

async function lookup(url) {
  const r = await timed(url, { credentials: "omit", referrerPolicy: "no-referrer" });
  if (!r.ok) throw new Error(String(r.status));
  return r.json();
}

const locate = () => new Promise((resolve, reject) => {
  navigator.geolocation.getCurrentPosition((p) => resolve(p.coords.longitude), reject,
    { enableHighAccuracy: false, timeout: 15000, maximumAge: 3600000 });
});

let storage;
try {
  storage = window.localStorage;
} catch {
  storage = null; // blocked by the browser; Clock then uses the defaults
}

const clock = new Clock({
  storage, device: Date.now, steady, locate, lookup,
  measure: () => measure({ now: steady, wait: (ms) => new Promise((f) => setTimeout(f, ms)), ask: askServer }),
}, navigator.language.toLowerCase().startsWith("fr"));

function set(element, text) {
  if (element.textContent !== text) element.textContent = text;
}

function update() {
  const v = clock.view();
  for (const side of ["local", "universal"]) {
    for (const [key, text] of Object.entries(v[side])) set(document.querySelector(`#${side} .${key}`), text);
  }
  set($("place"), v.place);
  set($("clock"), v.clock);
}

/** Sets the texts that only change with a button. */
function relabel() {
  const { french, sun } = clock.settings;
  document.documentElement.lang = french ? "fr" : "en";
  document.title = clock.text("title");
  for (const e of document.querySelectorAll("[data-text]")) set(e, clock.text(e.dataset.text));
  set($("mode"), clock.text(sun ? "showZone" : "showSun"));
  $("language").lang = french ? "en" : "fr";
  update();
}

async function work(promise) {
  update();
  await promise;
  update();
}

$("mode").onclick = () => {
  clock.change({ sun: !clock.settings.sun });
  relabel();
  work(clock.poll());
};
$("language").onclick = () => {
  clock.change({ french: !clock.settings.french });
  relabel();
};
$("refresh").onclick = () => work(clock.refresh());

const form = $("form").elements;
const enable = () => {
  for (const k of ["name", "longitude", "zone"]) form[k].disabled = form.auto.checked;
};
form.auto.onchange = enable;
$("open").onclick = () => {
  const p = clock.place(); // starts from the detected place
  form.auto.checked = !clock.settings.manual;
  form.name.value = p?.name ?? "";
  form.longitude.value = p ? clock.decimal(p.longitude) : "";
  form.zone.value = p?.zone ?? "";
  form.offset.value = clock.settings.yearOffset;
  set($("problem"), "");
  enable();
  $("settings").showModal();
};
$("cancel").onclick = () => $("settings").close();
$("form").onsubmit = (e) => {
  e.preventDefault();
  const problem = clock.apply({ auto: form.auto.checked, name: form.name.value, longitude: form.longitude.value,
    zone: form.zone.value, offset: form.offset.value });
  if (problem) {
    set($("problem"), problem[1]);
    form[problem[0]].focus();
    return;
  }
  $("settings").close();
  work(clock.poll());
};

// Safari on iPhone has no install button of its own.
$("install").hidden = navigator.standalone !== false;

relabel();
setInterval(() => {
  clock.poll();
  update();
}, 150);
navigator.serviceWorker?.register("sw.js");
