import Foundation

/// Converts instants to the calendar and clock of Ar. This is a port of internal/gorean in the
/// Windows program; testdata/golden.tsv keeps the versions identical. The README lists where
/// each rule comes from. Instants are nanoseconds since 1970 in UTC.
struct Gorean {
    static let defaultYearOffset = 8150
    static let second = 1_000_000_000
    private static let day = 86400 * second

    /// What a wall clock shows, given as if it were UTC.
    enum Frame {
        case universal
        case zone(TimeZone)
        case sun(longitude: Double) // apparent solar time, east positive

        func wall(_ t: Int) -> Int {
            switch self {
            case .universal: return t
            case .zone(let z):
                return t + z.secondsFromGMT(for: Date(timeIntervalSince1970: Double(floorDiv(t, second)))) * second
            case .sun(let longitude): return t + Int(longitude * 240 * 1e9) + equationOfTime(t)
            }
        }
    }

    enum Period { case month, passageHand, waitingHand }

    let year: Int
    let period: Period
    let month: Int // 1-12: the month, or the number of the Passage Hand; else 0
    let hand: Int // 1-5 within a month; else 0
    let day: Int // 1-5 within the hand, 6 at the end of a long Waiting Hand
    let ahn: Int // 1-20; the 10th is noon, the 20th midnight
    let ehn: Int // 0-39
    let ihn: Int // 0-79

    init(_ t: Int, _ frame: Frame, yearOffset: Int) {
        let wall = frame.wall(t)
        let today = floorDiv(wall, Self.day)
        func newYear(_ y: Int) -> Int { floorDiv(frame.wall(Self.marchEquinox(y)), Self.day) }
        var earthYear = Self.civil(today).year
        if today < newYear(earthYear) { earthYear -= 1 }
        year = earthYear + yearOffset

        let d = today - newYear(earthYear)
        let (cycle, rest) = (d / 30, d % 30) // a month and its Passage Hand
        if cycle >= 12 {
            (period, month, hand, day) = (.waitingHand, 0, 0, d - 360 + 1)
        } else if rest >= 25 {
            (period, month, hand, day) = (.passageHand, cycle + 1, 0, rest - 25 + 1)
        } else {
            (period, month, hand, day) = (.month, cycle + 1, rest / 5 + 1, rest % 5 + 1)
        }

        let n = (wall - today * Self.day) / 1_350_000_000 // 1 Ihn = 1.35 s
        ihn = n % 80
        ehn = n / 80 % 40
        ahn = n / 3200 == 0 ? 20 : n / 3200
    }

    /// The Gregorian date of a day counted from 1970-01-01.
    static func civil(_ days: Int) -> (year: Int, month: Int, day: Int) {
        let z = days + 719468
        let era = floorDiv(z, 146097)
        let doe = z - era * 146097
        let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        let doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        let mp = (5 * doy + 2) / 153
        let month = mp < 10 ? mp + 3 : mp - 9
        return (yoe + era * 400 + (month <= 2 ? 1 : 0), month, doy - (153 * mp + 2) / 5 + 1)
    }

    /// For example "2026-12-24  17:44:00".
    static func earthText(_ wall: Int) -> String {
        let days = floorDiv(wall, day), s = (wall - days * day) / second
        let c = civil(days)
        return "\(c.year)-\(two(c.month))-\(two(c.day))  \(two(s / 3600)):\(two(s / 60 % 60)):\(two(s % 60))"
    }

    // Astronomy: Meeus, "Astronomical Algorithms", ch. 27 and 28.

    private static let unixEpochJD = 2440587.5

    private static let equinoxTerms: [(Double, Double, Double)] = [
        (485, 324.96, 1934.136), (203, 337.23, 32964.467), (199, 342.08, 20.186),
        (182, 27.85, 445267.112), (156, 73.14, 45036.886), (136, 171.52, 22518.443),
        (77, 222.54, 65928.934), (74, 296.72, 3034.906), (70, 243.58, 9037.513),
        (58, 119.81, 33718.147), (52, 297.17, 150.678), (50, 21.02, 2281.226),
        (45, 247.54, 29929.562), (44, 325.15, 31555.956), (29, 60.93, 4443.417),
        (18, 155.12, 67555.328), (17, 288.79, 4562.452), (16, 198.04, 62894.029),
        (14, 199.76, 31436.921), (12, 95.39, 14577.848), (12, 287.11, 31931.756),
        (12, 320.81, 34777.259), (9, 227.73, 1222.114), (8, 15.45, 16859.074),
    ]

    private static func radians(_ degrees: Double) -> Double { degrees * .pi / 180 }

    static func marchEquinox(_ year: Int) -> Int {
        let y = Double(year - 2000) / 1000
        let inner: Double = 0.05169 + y * (-0.00411 - y * 0.00057)
        let jde0: Double = 2451623.80984 + y * (365242.37404 + y * inner)
        let t = (jde0 - 2451545.0) / 36525
        let w = radians(35999.373 * t - 2.47)
        let lambda = 1 + 0.0334 * cos(w) + 0.0007 * cos(2 * w)
        var s = 0.0
        for (a, b, c) in equinoxTerms { s += a * cos(radians(b + c * t)) }
        let jde = jde0 + 0.00001 * s / lambda
        // Terrestrial Time runs about 69 s ahead of UTC in the 2020s.
        return Int(((jde - unixEpochJD) * 86400 - 69).rounded()) * second
    }

    /// Apparent minus mean solar time.
    static func equationOfTime(_ t: Int) -> Int {
        let jd = Double(floorDiv(t, second)) / 86400 + unixEpochJD
        let c = (jd - 2451545.0) / 36525
        let l0 = radians((280.46646 + c * (36000.76983 + c * 0.0003032)).truncatingRemainder(dividingBy: 360))
        let m = radians((357.52911 + c * (35999.05029 - c * 0.0001537)).truncatingRemainder(dividingBy: 360))
        let e = 0.016708634 - c * (0.000042037 + c * 0.0000001267)
        let y = pow(tan(radians(23.4392911 - 0.0130042 * c) / 2), 2)
        var eot = y * sin(2 * l0) - 2 * e * sin(m)
        eot += 4 * e * y * sin(m) * cos(2 * l0)
        eot -= 0.5 * y * y * sin(4 * l0)
        eot -= 1.25 * e * e * sin(2 * m)
        return Int(eot * 86400 / (2 * .pi) * 1e9)
    }

    // Text

    private static let months = ["", "En'Kara", "Hesius", "Camerius", "En'Var", "", "", "Se'Kara", "", "", "Se'Var", "", ""]
    private static let english = ["", "First", "Second", "Third", "Fourth", "Fifth", "Sixth", "Seventh", "Eighth",
                                  "Ninth", "Tenth", "Eleventh", "Twelfth"]
    private static let french = ["", "Premier", "Deuxième", "Troisième", "Quatrième", "Cinquième", "Sixième",
                                 "Septième", "Huitième", "Neuvième", "Dixième", "Onzième", "Douzième"]

    private static func feminine(_ n: Int) -> String { n == 1 ? "Première" : french[n] }

    /// For example "Fifth Day of the Second Hand".
    func dayText(french: Bool) -> String {
        if french {
            return Self.french[day] + " jour" + (period == .month ? " de la \(Self.feminine(hand)) Main" : "")
        }
        return Self.english[day] + " Day" + (period == .month ? " of the \(Self.english[hand]) Hand" : "")
    }

    /// For example "of Se'Var".
    func periodText(french: Bool) -> String {
        let name = Self.months[month]
        switch (period, french) {
        case (.waitingHand, true): return "de la Main d'Attente"
        case (.waitingHand, false): return "of the Waiting Hand"
        case (.passageHand, true): return "de la \(Self.feminine(month)) Main de Passage"
        case (.passageHand, false): return "of the \(Self.english[month]) Passage Hand"
        case (.month, true):
            if name.isEmpty { return "du \(Self.french[month]) Mois" }
            return (name.hasPrefix("E") ? "d'" : "de ") + name
        case (.month, false): return name.isEmpty ? "of the \(Self.english[month]) Month" : "of " + name
        }
    }

    /// For example "10,176 Contasta Ar".
    func yearText(french: Bool) -> String {
        var s = String(year)
        if s.count > 3 { s.insert(contentsOf: french ? "\u{a0}" : ",", at: s.index(s.endIndex, offsetBy: -3)) }
        return s + " Contasta Ar"
    }
}

func floorDiv(_ a: Int, _ b: Int) -> Int { a >= 0 ? a / b : -((b - 1 - a) / b) }

func two(_ n: Int) -> String { n < 10 ? "0\(n)" : "\(n)" }
