// Tests of the web app's logic. Run with: node --test web-test/test.mjs

import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { Clock, measure, parsePlace } from "../docs/clock.js";
import { convert, dayText, periodText, sun, universal, yearText, zone } from "../docs/gorean.js";

test("agrees with the Windows program", () => {
  const lines = readFileSync(new URL("../testdata/golden.tsv", import.meta.url), "utf8").trimEnd().split("\n");
  assert.equal(lines.length, 996);
  const frames = {};
  for (const line of lines.slice(1)) {
    const [t, name, ...want] = line.split("\t");
    const arg = name.slice(name.indexOf(":") + 1);
    const frame = (frames[name] ??= name === "utc" ? universal : name.startsWith("sun:") ? sun(Number(arg)) : zone(arg));
    const g = convert(Number(t), frame);
    const two = (n) => String(n).padStart(2, "0");
    const date = (f) => `${dayText(g, f)} ${periodText(g, f)}, ${yearText(g, f)}`;
    assert.deepEqual([`${g.ahn} Ahn  ${two(g.ehn)} Ehn  ${two(g.ihn)} Ihn`, date(false), date(true)], want, line);
  }
});

/** A server whose clock is ahead by `ahead` ms, behind a connection with changing delays. */
function world(ahead, delay, change = (s) => s) {
  let t = 1798134240123.4;
  return {
    now: () => t,
    wait: async (ms) => { t += ms + 3; },
    ask: async () => {
      t += delay();
      const second = Math.floor((t + ahead) / 1000) * 1000;
      t += delay();
      return change(second);
    },
  };
}

test("finds the time from whole seconds", async () => {
  let seed = 1;
  const random = () => (seed = (seed * 48271) % 2147483647) / 2147483647;
  for (let i = 0; i < 500; i++) {
    const ahead = (random() - 0.5) * 20000;
    const slow = i % 2 ? 30 : 250; // ms each way, at most
    const r = await measure(world(ahead, () => 5 + random() * slow));
    assert.ok(Math.abs(r.offset - ahead) <= r.error + 1e-6, `${r.offset} is not ${ahead}`);
    assert.ok(r.error < (slow === 30 ? 80 : 300), `error ${r.error}`);
  }
});

test("refuses old copies of an answer", async () => {
  for (const delay of [5, 60, 300]) {
    let first;
    await assert.rejects(measure(world(0, () => delay, (s) => (first ??= s))));
  }
});

const WHOIS = { success: true, city: "Québec", country: "Canada", latitude: 46.8, longitude: -71.21 };

test("reads both lookup formats", () => {
  assert.deepEqual(parsePlace(WHOIS), { name: "Québec, Canada", longitude: -71.21, source: "ip" });
  assert.equal(parsePlace({ cityName: "", countryName: "Canada", latitude: 46, longitude: -71 }).name, "Canada");
  for (const bad of [null, [], {}, { ...WHOIS, success: false }, { latitude: 0, longitude: 0 },
    { latitude: 1, longitude: 181 }, { latitude: "1", longitude: 1 }]) {
    assert.throws(() => parsePlace(bad));
  }
});

function environment(changes = {}) {
  const data = {};
  const env = {
    t: 1798134240000, // 2026-12-24 17:44 UTC
    slept: 0,
    asked: [],
    storage: { getItem: (k) => data[k] ?? null, setItem: (k, v) => { data[k] = v; } },
    device: () => env.t,
    steady: () => env.t - env.slept,
    measure: async () => ({ offset: 3000, error: 60 }),
    locate: async () => { env.asked.push("device"); return 2.35; },
    lookup: async (url) => { env.asked.push(url); return WHOIS; },
    ...changes,
  };
  return env;
}

test("shows time and place", async () => {
  const env = environment();
  const c = new Clock(env, false);
  assert.equal(c.view().clock, "Clock: contacting the web server…");
  await c.poll();
  let v = c.view();
  assert.equal(`${v.universal.ahn} ${v.universal.ehn} ${v.universal.day}`, "14 31 Fifth Day of the Second Hand");
  assert.equal(v.universal.earth, "Earth  2026-12-24  17:44:03");
  assert.match(v.clock, /device clock is 3\.0 s behind$/);
  assert.equal(v.place, "");
  assert.deepEqual(env.asked, []); // no location without sun time

  c.change({ sun: true, french: true });
  assert.equal(c.view().place, "Lieu : recherche…");
  await c.poll();
  v = c.view();
  assert.equal(v.local.source, "Heure solaire vraie à 2,35° E");
  assert.equal(v.place, "Lieu : 2,35° E (d'après l'appareil)");
  assert.match(new Clock(env, false).view().place, /dernier lieu connu/); // remembered at the next start
});

test("uses the IP address when the location is refused, and does not ask again", async () => {
  const env = environment({ locate: async () => { env.asked.push("device"); throw { code: 1 }; } });
  const c = new Clock(env, false);
  c.change({ sun: true });
  await c.poll();
  assert.equal(c.view().place, "Location: Québec, Canada (from IP address)");
  const again = new Clock(env, false);
  await again.poll();
  assert.deepEqual(env.asked, ["device", "https://ipwho.is/", "https://ipwho.is/"]);
  await again.refresh(); // the user's own wish asks again
  assert.equal(env.asked[3], "device");
});

test("works without a connection and tries again", async () => {
  const no = async () => { throw new Error(); };
  const env = environment({ measure: no, locate: no, lookup: no });
  const c = new Clock(env, false);
  c.change({ sun: true });
  await c.poll();
  assert.match(c.view().clock, /using the device clock/);
  assert.match(c.view().place, /not found/);
  assert.equal(c.view().local.source, Intl.DateTimeFormat().resolvedOptions().timeZone.replaceAll("_", " "));
  env.measure = async () => ({ offset: 0, error: 60 });
  await c.poll();
  assert.match(c.view().clock, /using the device clock/); // not at once
  env.t += 60000;
  await c.poll();
  assert.match(c.view().clock, /right to within 0\.1 s/);
});

test("asks again after the device slept", async () => {
  const env = environment();
  const c = new Clock(env, false);
  await c.poll();
  env.t += 600000;
  env.slept = 600000;
  const asking = c.poll();
  assert.equal(c.view().clock, "Clock: contacting the web server…");
  assert.equal(c.view().universal.earth, "Earth  2026-12-24  17:54:00");
  await asking;
});

test("checks and keeps the settings", () => {
  const env = environment();
  const c = new Clock(env, false);
  const good = { auto: false, name: " Port Kar ", longitude: "-73,56", zone: "America/Toronto", offset: "8151" };
  assert.equal(c.apply({ ...good, longitude: "" })[0], "longitude");
  assert.equal(c.apply({ ...good, longitude: "181" })[0], "longitude");
  assert.equal(c.apply({ ...good, zone: "Not/AZone" })[0], "zone");
  assert.equal(c.apply({ ...good, offset: "-1" })[0], "offset");
  assert.equal(c.settings.manual, false);
  assert.equal(c.apply(good), null);
  const v = new Clock(env, true).view();
  assert.equal(v.place, "Location: Port Kar (set by you)");
  assert.equal(v.local.source, "America/Toronto");
  assert.equal(v.universal.year, "10,177 Contasta Ar");
  for (const bad of ["{", "null", "5", '{"yearOffset":"x","own":{"longitude":999},"manual":true}']) {
    env.storage.getItem = () => bad;
    assert.equal(new Clock(env, false).view().universal.year, "10,176 Contasta Ar");
  }
  env.storage = null; // blocked by the browser
  new Clock(env, false).change({ sun: true });
});
