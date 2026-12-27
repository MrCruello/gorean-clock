// Time, place, settings and texts. Nothing here touches the page, so that it can be tested alone.

import { DEFAULT_YEAR_OFFSET, convert, dayText, periodText, sun, universal, yearText, zone } from "./gorean.js";

const MINUTE = 60000;
const TEXTS = {
  title: ["Gorean Clock", "Horloge goréenne"],
  local: ["LOCAL TIME", "HEURE LOCALE"],
  universal: ["UNIVERSAL TIME", "HEURE UNIVERSELLE"],
  sun: ["True sun time at %s", "Heure solaire vraie à %s"],
  utc: ["Coordinated Universal Time", "Temps universel coordonné"],
  earth: ["Earth", "Terre"],
  showSun: ["Show sun time", "Heure solaire"],
  showZone: ["Show zone time", "Heure du fuseau"],
  otherLanguage: ["Français", "English"],
  refresh: ["Refresh", "Actualiser"],
  settings: ["Settings", "Réglages"],
  place: ["Location: ", "Lieu : "],
  device: ["%s (from this device)", "%s (d'après l'appareil)"],
  ip: ["%s (from IP address)", "%s (d'après l'adresse IP)"],
  manual: ["%s (set by you)", "%s (choisi par vous)"],
  cached: ["%s (last known)", "%s (dernier lieu connu)"],
  searching: ["searching…", "recherche…"],
  noPlace: ["not found, will retry; showing zone time", "introuvable, nouvel essai prévu ; heure du fuseau affichée"],
  clock: ["Clock: ", "Horloge : "],
  right: ["web server at %s, device clock is right to within %s s", "serveur web à %s, appareil à l'heure à %s s près"],
  behind: ["web server at %s, device clock is %s s behind", "serveur web à %s, l'appareil a %s s de retard"],
  ahead: ["web server at %s, device clock is %s s ahead", "serveur web à %s, l'appareil a %s s d'avance"],
  noServer: ["no connection, using the device clock", "pas de connexion, horloge de l'appareil utilisée"],
  syncing: ["contacting the web server…", "contact du serveur web…"],
  stale: [" (last refresh failed)", " (dernière actualisation échouée)"],
  install: ["To install: tap Share, then Add to Home Screen.", "Pour installer : touchez Partager, puis Sur l'écran d'accueil."],
  autoPlace: ["Find my location for sun time", "Trouver mon lieu pour l'heure solaire"],
  hint: ["If this device gives no location, its IP address is sent to ipwho.is, or to freeipapi.com if that fails.",
    "Si l'appareil ne donne aucun lieu, son adresse IP est envoyée à ipwho.is, ou à freeipapi.com en cas d'échec."],
  name: ["Place name", "Nom du lieu"],
  longitude: ["Longitude in degrees (west is negative)", "Longitude en degrés (ouest négatif)"],
  zone: ["Time zone, e.g. Europe/Paris (empty: device)", "Fuseau, p. ex. Europe/Paris (vide : appareil)"],
  offset: ["Year offset (Earth year + offset)", "Décalage d'année (année terrestre + décalage)"],
  cancel: ["Cancel", "Annuler"],
  badLongitude: ["Enter a longitude between -180 and 180.", "Entrez une longitude entre -180 et 180."],
  badZone: ["Unknown time zone. Use a name such as Europe/Paris or America/Toronto.",
    "Fuseau horaire inconnu. Utilisez un nom comme Europe/Paris ou America/Toronto."],
  badOffset: ["Enter a whole number between 0 and 99999 for the year offset.",
    "Entrez un nombre entier entre 0 et 99999 pour le décalage d'année."],
};

const validLongitude = (x) => typeof x === "number" && x >= -180 && x <= 180; // false for NaN

function validZone(name) {
  try {
    zone(name);
    return typeof name === "string" && name !== "";
  } catch {
    return false;
  }
}

/** Reads the ipwho.is and freeipapi.com formats. */
export function parsePlace(o) {
  if (!o || o.success === false || !validLongitude(o.longitude) || typeof o.latitude !== "number"
    || Math.abs(o.latitude) > 90 || (o.latitude === 0 && o.longitude === 0)) {
    throw new Error("no usable coordinates");
  }
  const parts = [o.city ?? o.cityName, o.country ?? o.countryName];
  return { name: parts.filter((s) => typeof s === "string" && s).join(", "), longitude: o.longitude, source: "ip" };
}

/**
 * Measures the true time from a server whose answers only give whole seconds. An answer that says
 * second D, asked at `sent` and received at `received`, puts the offset of our clock between
 * D - received and D + 1 s - sent. Each request is timed so that the change of second falls in
 * the middle of what is still possible, which halves it. Returns the offset and its error.
 */
export async function measure({ now, wait, ask }) {
  const start = now();
  let low = -Infinity, high = Infinity;
  for (let i = 0; i < 12; i++) {
    if (i > 0) {
      const middle = (low + high) / 2;
      await wait(1000 - ((((now() + middle) % 1000) + 1000) % 1000));
    }
    const sent = now();
    const second = await ask();
    const received = now();
    low = Math.max(low, second - received);
    high = Math.min(high, second + 1000 - sent);
    if (!(low <= high)) throw new Error("the answers contradict each other"); // also when they are copies
    // An old copy of an answer would only be noticed after more than a second.
    if (high - low < 150 && received - start > 2500) break;
  }
  return { offset: (low + high) / 2, error: (high - low) / 2 };
}

/** A background request that repeats. */
class Job {
  running = false;
  failed = false;
  last = null;

  due(now, every) {
    return !this.running && (this.last === null || Math.abs(now - this.last) >= (this.failed ? MINUTE : every));
  }
}

const DEFAULTS = { french: false, sun: false, manual: false, own: null, cached: null, denied: false,
  yearOffset: DEFAULT_YEAR_OFFSET };

/**
 * env: storage; device() the device's clock; steady() a clock that nobody sets;
 * measure() -> {offset, error} of the steady clock; locate() -> longitude; lookup(url) -> JSON.
 */
export class Clock {
  #env;
  #sync = null; // {offset, error, at} once the server has answered
  #found = null; // this run's automatic place
  #syncJob = new Job();
  #placeJob = new Job();
  #difference; // between the two clocks

  constructor(env, french) {
    this.#env = env;
    this.settings = { ...DEFAULTS, french };
    try {
      const s = JSON.parse(env.storage.getItem("settings")) ?? {};
      for (const k of ["french", "sun", "manual", "denied"]) if (typeof s[k] === "boolean") this.settings[k] = s[k];
      for (const k of ["own", "cached"]) {
        if (validLongitude(s[k]?.longitude)) {
          this.settings[k] = { name: String(s[k].name ?? ""), longitude: s[k].longitude,
            zone: validZone(s[k].zone) ? s[k].zone : "" };
        }
      }
      if (Number.isInteger(s.yearOffset) && s.yearOffset >= 0 && s.yearOffset <= 99999) this.settings.yearOffset = s.yearOffset;
    } catch {
      // Without readable settings the defaults are used.
    }
    if (!this.settings.own) this.settings.manual = false;
    this.#difference = env.device() - env.steady();
  }

  text(key, ...values) {
    return values.reduce((s, v) => s.replace("%s", () => v), TEXTS[key][this.settings.french ? 1 : 0]);
  }

  change(settings) {
    Object.assign(this.settings, settings);
    try {
      this.#env.storage.setItem("settings", JSON.stringify(this.settings));
    } catch {
      // Private browsing may refuse; the settings then last until the page closes.
    }
  }

  /** Asks again for the time and the place, and for the location even if it was refused before. */
  refresh() {
    this.change({ denied: false });
    this.#syncJob.last = this.#placeJob.last = null;
    return this.poll();
  }

  /** Starts the background requests that are due. A place is only looked up for sun time. */
  poll() {
    const { device, steady } = this.#env;
    // The steady clock may stop while the device sleeps. The two then disagree, so ask again.
    const difference = device() - steady();
    if (Math.abs(difference - this.#difference) > 1000) {
      this.#sync = null;
      this.#syncJob.last = null;
    }
    this.#difference = difference;

    const jobs = [];
    if (this.#syncJob.due(device(), 60 * MINUTE)) {
      jobs.push(this.#run(this.#syncJob, () => this.#env.measure(), (r) => {
        // Discard a measurement during which the device slept.
        if (Math.abs(device() - steady() - difference) > 1000) throw new Error("interrupted");
        this.#sync = { ...r, at: steady() + r.offset };
      }));
    }
    if (this.settings.sun && !this.settings.manual && this.#placeJob.due(device(), 360 * MINUTE)) {
      jobs.push(this.#run(this.#placeJob, () => this.#findPlace(), (p) => {
        this.#found = p;
        this.change({ cached: { name: p.name, longitude: p.longitude, zone: "" } });
      }));
    }
    return Promise.all(jobs);
  }

  async #run(job, work, use) {
    job.running = true;
    job.last = this.#env.device();
    try {
      use(await work());
      job.failed = false;
    } catch {
      job.failed = true; // shown in the status lines
    }
    job.running = false;
  }

  async #findPlace() {
    if (!this.settings.denied) {
      try {
        const longitude = await this.#env.locate();
        if (validLongitude(longitude)) return { name: "", longitude, source: "device" };
      } catch (e) {
        if (e?.code === 1) this.change({ denied: true }); // PERMISSION_DENIED
      }
    }
    try {
      return parsePlace(await this.#env.lookup("https://ipwho.is/"));
    } catch {
      return parsePlace(await this.#env.lookup("https://free.freeipapi.com/api/v1/json"));
    }
  }

  /** The place in use, or null. */
  place() {
    return this.settings.manual ? this.settings.own : this.#found ?? this.settings.cached;
  }

  view() {
    const { settings } = this;
    const now = this.#sync ? this.#env.steady() + this.#sync.offset : this.#env.device();
    const p = this.place(), useSun = settings.sun && p !== null;
    const name = (settings.manual && p.zone) || Intl.DateTimeFormat().resolvedOptions().timeZone;
    const frame = useSun ? sun(p.longitude) : this.#zone(name);
    const source = useSun ? this.text("sun", this.#degrees(p.longitude)) : name.replaceAll("_", " ");
    return {
      local: this.#panel(now, "local", source, frame),
      universal: this.#panel(now, "universal", this.text("utc"), universal),
      place: settings.sun || settings.manual ? this.text("place") + this.#placeStatus(p) : "",
      clock: this.text("clock") + this.#clockStatus(),
    };
  }

  #zones = new Map(); // making a zone is slow

  #zone(name) {
    if (!this.#zones.has(name)) this.#zones.set(name, zone(name));
    return this.#zones.get(name);
  }

  #panel(now, title, source, frame) {
    const { french, yearOffset } = this.settings;
    const g = convert(now, frame, yearOffset);
    const two = (n) => String(n).padStart(2, "0");
    return {
      title: this.text(title), source, ahn: String(g.ahn), ehn: two(g.ehn), ihn: two(g.ihn),
      day: dayText(g, french), period: periodText(g, french), year: yearText(g, french),
      earth: `${this.text("earth")}  ${new Date(frame(now)).toISOString().slice(0, 19).replace("T", "  ")}`,
    };
  }

  decimal(x, digits) {
    const s = digits === undefined ? String(x) : x.toFixed(digits);
    return this.settings.french ? s.replace(".", ",") : s;
  }

  #degrees(longitude) {
    return `${this.decimal(Math.abs(longitude), 2)}° ${longitude >= 0 ? "E" : this.settings.french ? "O" : "W"}`;
  }

  #placeStatus(p) {
    if (!p) return this.text(this.#placeJob.failed ? "noPlace" : "searching");
    const key = this.settings.manual ? "manual" : this.#found ? this.#found.source : "cached";
    return this.text(key, p.name || this.#degrees(p.longitude));
  }

  #clockStatus() {
    if (!this.#sync) return this.text(this.#syncJob.failed ? "noServer" : "syncing");
    const { offset, error, at } = this.#sync;
    const zoneName = Intl.DateTimeFormat().resolvedOptions().timeZone;
    const time = new Date(this.#zone(zoneName)(at)).toISOString().slice(11, 16);
    const behind = offset - this.#difference; // true time minus the device's clock
    const status = Math.abs(behind) <= error
      ? this.text("right", time, this.decimal(Math.ceil(error / 100) / 10, 1))
      : this.text(behind > 0 ? "behind" : "ahead", time, this.decimal(Math.abs(behind) / 1000, 1));
    return status + (this.#syncJob.failed ? this.text("stale") : "");
  }

  /** Checks the settings form. Returns the name of the wrong field and its message, or null when saved. */
  apply({ auto, name, longitude, zone: zoneName, offset }) {
    let { own } = this.settings;
    if (!auto) {
      const text = longitude.trim().replace(",", ".");
      const x = text === "" ? NaN : Number(text);
      if (!validLongitude(x)) return ["longitude", this.text("badLongitude")];
      if (zoneName.trim() && !validZone(zoneName.trim())) return ["zone", this.text("badZone")];
      own = { name: name.trim(), longitude: x, zone: zoneName.trim() };
    }
    if (!/^\d{1,5}$/.test(offset.trim())) return ["offset", this.text("badOffset")];
    this.change({ manual: !auto, own, yearOffset: Number(offset) });
    return null;
  }
}
