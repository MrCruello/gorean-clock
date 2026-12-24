package io.github.fbboisclair.goreanclock;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * Converts instants to the calendar and clock of Ar. This is a port of
 * internal/gorean in the Windows program; testdata/golden.tsv keeps the two
 * identical. The README lists where each rule comes from.
 */
final class Gorean {
    static final int DEFAULT_YEAR_OFFSET = 8150;

    /** Maps an instant to the reading of a wall clock. */
    interface Frame {
        LocalDateTime wall(Instant t);
    }

    static final Frame UNIVERSAL = t -> LocalDateTime.ofInstant(t, ZoneOffset.UTC);

    static Frame zone(ZoneId id) {
        return t -> LocalDateTime.ofInstant(t, id);
    }

    /** Apparent solar time at an east-positive longitude. */
    static Frame sun(double longitude) {
        return t -> LocalDateTime.ofInstant(
                t.plusNanos((long) (longitude * 240 * 1e9) + equationOfTimeNanos(t)), ZoneOffset.UTC);
    }

    enum Period { MONTH, PASSAGE_HAND, WAITING_HAND }

    final int year;
    final Period period;
    final int month; // 1-12: the month, or the number of the Passage Hand; else 0
    final int hand; // 1-5 within a month; else 0
    final int day; // 1-5 within the hand, 6 at the end of a long Waiting Hand
    final int ahn; // 1-20; the 10th is noon, the 20th midnight
    final int ehn; // 0-39
    final int ihn; // 0-79

    Gorean(Instant t, Frame frame, int yearOffset) {
        LocalDateTime wall = frame.wall(t);
        LocalDate today = wall.toLocalDate();
        int earthYear = wall.getYear();
        LocalDate newYear = frame.wall(marchEquinox(earthYear)).toLocalDate();
        if (today.isBefore(newYear)) {
            earthYear--;
            newYear = frame.wall(marchEquinox(earthYear)).toLocalDate();
        }
        year = earthYear + yearOffset;

        int d = (int) ChronoUnit.DAYS.between(newYear, today);
        int cycle = d / 30, rest = d % 30; // a month and its Passage Hand
        if (cycle >= 12) {
            period = Period.WAITING_HAND;
            month = 0;
            hand = 0;
            day = d - 360 + 1;
        } else if (rest >= 25) {
            period = Period.PASSAGE_HAND;
            month = cycle + 1;
            hand = 0;
            day = rest - 25 + 1;
        } else {
            period = Period.MONTH;
            month = cycle + 1;
            hand = rest / 5 + 1;
            day = rest % 5 + 1;
        }

        int n = (int) (wall.toLocalTime().toNanoOfDay() / 1_350_000_000L); // 1 Ihn = 1.35 s
        ihn = n % 80;
        ehn = n / 80 % 40;
        ahn = n / 3200 == 0 ? 20 : n / 3200;
    }

    // Astronomy: Meeus, "Astronomical Algorithms", ch. 27 and 28.

    private static final double UNIX_EPOCH_JD = 2440587.5;

    private static final double[][] EQUINOX_TERMS = {
        {485, 324.96, 1934.136}, {203, 337.23, 32964.467}, {199, 342.08, 20.186},
        {182, 27.85, 445267.112}, {156, 73.14, 45036.886}, {136, 171.52, 22518.443},
        {77, 222.54, 65928.934}, {74, 296.72, 3034.906}, {70, 243.58, 9037.513},
        {58, 119.81, 33718.147}, {52, 297.17, 150.678}, {50, 21.02, 2281.226},
        {45, 247.54, 29929.562}, {44, 325.15, 31555.956}, {29, 60.93, 4443.417},
        {18, 155.12, 67555.328}, {17, 288.79, 4562.452}, {16, 198.04, 62894.029},
        {14, 199.76, 31436.921}, {12, 95.39, 14577.848}, {12, 287.11, 31931.756},
        {12, 320.81, 34777.259}, {9, 227.73, 1222.114}, {8, 15.45, 16859.074},
    };

    static Instant marchEquinox(int year) {
        double y = (year - 2000) / 1000.0;
        double jde0 = 2451623.80984 + y * (365242.37404 + y * (0.05169 + y * (-0.00411 - y * 0.00057)));
        double t = (jde0 - 2451545.0) / 36525;
        double w = Math.toRadians(35999.373 * t - 2.47);
        double lambda = 1 + 0.0334 * Math.cos(w) + 0.0007 * Math.cos(2 * w);
        double s = 0;
        for (double[] c : EQUINOX_TERMS) s += c[0] * Math.cos(Math.toRadians(c[1] + c[2] * t));
        double jde = jde0 + 0.00001 * s / lambda;
        // Terrestrial Time runs about 69 s ahead of UTC in the 2020s.
        return Instant.ofEpochSecond(Math.round((jde - UNIX_EPOCH_JD) * 86400 - 69));
    }

    /** Apparent minus mean solar time. */
    static long equationOfTimeNanos(Instant t) {
        double c = (t.getEpochSecond() / 86400.0 + UNIX_EPOCH_JD - 2451545.0) / 36525;
        double l0 = Math.toRadians((280.46646 + c * (36000.76983 + c * 0.0003032)) % 360);
        double m = Math.toRadians((357.52911 + c * (35999.05029 - c * 0.0001537)) % 360);
        double e = 0.016708634 - c * (0.000042037 + c * 0.0000001267);
        double y = Math.pow(Math.tan(Math.toRadians(23.4392911 - 0.0130042 * c) / 2), 2);
        double eot = y * Math.sin(2 * l0) - 2 * e * Math.sin(m) + 4 * e * y * Math.sin(m) * Math.cos(2 * l0)
                - 0.5 * y * y * Math.sin(4 * l0) - 1.25 * e * e * Math.sin(2 * m);
        return (long) (eot * 86400 / (2 * Math.PI) * 1e9);
    }

    // Text

    private static final String[] MONTHS = {
        "", "En'Kara", "Hesius", "Camerius", "En'Var", "", "", "Se'Kara", "", "", "Se'Var", "", "",
    };
    private static final String[] ENGLISH = {
        "", "First", "Second", "Third", "Fourth", "Fifth", "Sixth", "Seventh", "Eighth", "Ninth",
        "Tenth", "Eleventh", "Twelfth",
    };
    private static final String[] FRENCH = {
        "", "Premier", "Deuxième", "Troisième", "Quatrième", "Cinquième", "Sixième", "Septième",
        "Huitième", "Neuvième", "Dixième", "Onzième", "Douzième",
    };

    private static String feminine(int n) {
        return n == 1 ? "Première" : FRENCH[n];
    }

    String clock() {
        return String.format(Locale.ROOT, "%d Ahn  %02d Ehn  %02d Ihn", ahn, ehn, ihn);
    }

    /** For example "Fifth Day of the Second Hand". */
    String dayText(boolean french) {
        if (french) {
            return FRENCH[day] + " jour" + (period == Period.MONTH ? " de la " + feminine(hand) + " Main" : "");
        }
        return ENGLISH[day] + " Day" + (period == Period.MONTH ? " of the " + ENGLISH[hand] + " Hand" : "");
    }

    /** For example "of Se'Var". */
    String periodText(boolean french) {
        String name = MONTHS[month];
        if (french) {
            if (period == Period.WAITING_HAND) return "de la Main d'Attente";
            if (period == Period.PASSAGE_HAND) return "de la " + feminine(month) + " Main de Passage";
            if (name.isEmpty()) return "du " + FRENCH[month] + " Mois";
            return (name.startsWith("E") ? "d'" : "de ") + name;
        }
        if (period == Period.WAITING_HAND) return "of the Waiting Hand";
        if (period == Period.PASSAGE_HAND) return "of the " + ENGLISH[month] + " Passage Hand";
        return name.isEmpty() ? "of the " + ENGLISH[month] + " Month" : "of " + name;
    }

    /** For example "10,176 Contasta Ar". */
    String yearText(boolean french) {
        String s = Integer.toString(year);
        if (s.length() > 3) {
            int i = s.length() - 3;
            s = s.substring(0, i) + (french ? "\u00a0" : ",") + s.substring(i);
        }
        return s + " Contasta Ar";
    }

    String dateText(boolean french) {
        return dayText(french) + " " + periodText(french) + ", " + yearText(french);
    }
}
