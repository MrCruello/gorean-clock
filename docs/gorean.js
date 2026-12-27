// Converts times to the calendar and clock of Ar. This is a port of internal/gorean in the
// Windows program; testdata/golden.tsv keeps the versions identical. The README lists where
// each rule comes from. Times are milliseconds since 1970 in UTC.

export const DEFAULT_YEAR_OFFSET = 8150;
const DAY = 86400000;

// A frame maps a time to what a wall clock shows, given as if it were UTC.

export const universal = (t) => t;

/** Apparent solar time at an east-positive longitude. */
export const sun = (longitude) => (t) => t + longitude * 240000 + equationOfTime(t);

/** Throws a RangeError for an unknown zone. Without a name it is the device's zone. */
export function zone(name) {
  const format = new Intl.DateTimeFormat("en-US", {
    timeZone: name, calendar: "gregory", numberingSystem: "latn", hourCycle: "h23",
    year: "numeric", month: "numeric", day: "numeric", hour: "numeric", minute: "numeric", second: "numeric",
  });
  return (t) => {
    const p = {};
    for (const { type, value } of format.formatToParts(t)) p[type] = Number(value);
    const second = Math.floor(t / 1000) * 1000;
    return Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second) + (t - second);
  };
}

export function convert(t, frame, yearOffset = DEFAULT_YEAR_OFFSET) {
  const wall = frame(t);
  const today = Math.floor(wall / DAY);
  const newYear = (y) => Math.floor(frame(marchEquinox(y)) / DAY);
  let earthYear = new Date(wall).getUTCFullYear();
  if (today < newYear(earthYear)) earthYear--;

  const d = today - newYear(earthYear);
  const cycle = Math.floor(d / 30), rest = d % 30; // a month and its Passage Hand
  const g = { year: earthYear + yearOffset, period: "month", month: cycle + 1, hand: 0 };
  if (cycle >= 12) {
    Object.assign(g, { period: "waiting", month: 0, day: d - 360 + 1 });
  } else if (rest >= 25) {
    Object.assign(g, { period: "passage", day: rest - 25 + 1 });
  } else {
    Object.assign(g, { hand: Math.floor(rest / 5) + 1, day: (rest % 5) + 1 });
  }

  const n = Math.floor((wall - today * DAY) / 1350); // 1 Ihn = 1.35 s
  g.ihn = n % 80;
  g.ehn = Math.floor(n / 80) % 40;
  g.ahn = Math.floor(n / 3200) || 20; // the 10th is noon, the 20th midnight
  return g;
}

// Astronomy: Meeus, "Astronomical Algorithms", ch. 27 and 28.

const UNIX_EPOCH_JD = 2440587.5;
const EQUINOX_TERMS = [
  [485, 324.96, 1934.136], [203, 337.23, 32964.467], [199, 342.08, 20.186],
  [182, 27.85, 445267.112], [156, 73.14, 45036.886], [136, 171.52, 22518.443],
  [77, 222.54, 65928.934], [74, 296.72, 3034.906], [70, 243.58, 9037.513],
  [58, 119.81, 33718.147], [52, 297.17, 150.678], [50, 21.02, 2281.226],
  [45, 247.54, 29929.562], [44, 325.15, 31555.956], [29, 60.93, 4443.417],
  [18, 155.12, 67555.328], [17, 288.79, 4562.452], [16, 198.04, 62894.029],
  [14, 199.76, 31436.921], [12, 95.39, 14577.848], [12, 287.11, 31931.756],
  [12, 320.81, 34777.259], [9, 227.73, 1222.114], [8, 15.45, 16859.074],
];
const radians = (degrees) => (degrees * Math.PI) / 180;

function marchEquinox(year) {
  const y = (year - 2000) / 1000;
  const jde0 = 2451623.80984 + y * (365242.37404 + y * (0.05169 + y * (-0.00411 - y * 0.00057)));
  const t = (jde0 - 2451545.0) / 36525;
  const w = radians(35999.373 * t - 2.47);
  const lambda = 1 + 0.0334 * Math.cos(w) + 0.0007 * Math.cos(2 * w);
  let s = 0;
  for (const [a, b, c] of EQUINOX_TERMS) s += a * Math.cos(radians(b + c * t));
  const jde = jde0 + (0.00001 * s) / lambda;
  // Terrestrial Time runs about 69 s ahead of UTC in the 2020s.
  return Math.round((jde - UNIX_EPOCH_JD) * 86400 - 69) * 1000;
}

/** Apparent minus mean solar time, in milliseconds. */
function equationOfTime(t) {
  const c = (Math.floor(t / 1000) / 86400 + UNIX_EPOCH_JD - 2451545.0) / 36525;
  const l0 = radians((280.46646 + c * (36000.76983 + c * 0.0003032)) % 360);
  const m = radians((357.52911 + c * (35999.05029 - c * 0.0001537)) % 360);
  const e = 0.016708634 - c * (0.000042037 + c * 0.0000001267);
  const y = Math.tan(radians(23.4392911 - 0.0130042 * c) / 2) ** 2;
  const eot = y * Math.sin(2 * l0) - 2 * e * Math.sin(m) + 4 * e * y * Math.sin(m) * Math.cos(2 * l0)
    - 0.5 * y * y * Math.sin(4 * l0) - 1.25 * e * e * Math.sin(2 * m);
  return (eot * DAY) / (2 * Math.PI);
}

// Text

const MONTHS = ["", "En'Kara", "Hesius", "Camerius", "En'Var", "", "", "Se'Kara", "", "", "Se'Var", "", ""];
const ENGLISH = ["", "First", "Second", "Third", "Fourth", "Fifth", "Sixth", "Seventh", "Eighth", "Ninth",
  "Tenth", "Eleventh", "Twelfth"];
const FRENCH = ["", "Premier", "Deuxième", "Troisième", "Quatrième", "Cinquième", "Sixième", "Septième",
  "Huitième", "Neuvième", "Dixième", "Onzième", "Douzième"];
const feminine = (n) => (n === 1 ? "Première" : FRENCH[n]);

/** For example "Fifth Day of the Second Hand". */
export function dayText(g, french) {
  const hand = g.period === "month";
  return french
    ? `${FRENCH[g.day]} jour${hand ? ` de la ${feminine(g.hand)} Main` : ""}`
    : `${ENGLISH[g.day]} Day${hand ? ` of the ${ENGLISH[g.hand]} Hand` : ""}`;
}

/** For example "of Se'Var". */
export function periodText(g, french) {
  const name = MONTHS[g.month];
  if (french) {
    if (g.period === "waiting") return "de la Main d'Attente";
    if (g.period === "passage") return `de la ${feminine(g.month)} Main de Passage`;
    if (!name) return `du ${FRENCH[g.month]} Mois`;
    return (name.startsWith("E") ? "d'" : "de ") + name;
  }
  if (g.period === "waiting") return "of the Waiting Hand";
  if (g.period === "passage") return `of the ${ENGLISH[g.month]} Passage Hand`;
  return name ? `of ${name}` : `of the ${ENGLISH[g.month]} Month`;
}

/** For example "10,176 Contasta Ar". */
export function yearText(g, french) {
  return `${String(g.year).replace(/(\d)(\d{3})$/, french ? "$1\u00a0$2" : "$1,$2")} Contasta Ar`;
}
