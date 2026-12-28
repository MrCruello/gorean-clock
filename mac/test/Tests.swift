import Foundation

func equal<T: Equatable>(_ want: T, _ got: T, line: Int = #line) {
    if want != got { fail("wanted <\(want)> but got <\(got)>", line) }
}

func fail(_ s: String, _ line: Int = #line) -> Never {
    print("line \(line): \(s)")
    exit(1)
}

func fails(line: Int = #line, _ f: () throws -> Void) {
    do { try f() } catch { return }
    fail("no error", line)
}

@main
struct Tests {
    @MainActor
    static func main() throws {
        try golden(CommandLine.arguments[1])
        try ntp()
        try places()
        settingsAndModel()
        print("all Mac tests passed")
    }

    static func golden(_ path: String) throws {
        let lines = try String(contentsOfFile: path, encoding: .utf8).split(separator: "\n")
        equal(996, lines.count)
        for line in lines.dropFirst() {
            let f = line.split(separator: "\t").map(String.init)
            let arg = f[1].split(separator: ":").last.map(String.init) ?? ""
            let frame: Gorean.Frame = f[1] == "utc" ? .universal
                : f[1].hasPrefix("sun:") ? .sun(longitude: Double(arg)!) : .zone(TimeZone(identifier: arg)!)
            let g = Gorean(Int(f[0])! * 1_000_000, frame, yearOffset: 8150)
            func date(_ fr: Bool) -> String { "\(g.dayText(french: fr)) \(g.periodText(french: fr)), \(g.yearText(french: fr))" }
            equal(f[2...4].joined(separator: "|"),
                  "\(g.ahn) Ahn  \(two(g.ehn)) Ehn  \(two(g.ihn)) Ihn|\(date(false))|\(date(true))")
        }
        equal("2026-12-24  17:44:00", Gorean.earthText(1_798_134_240 * Gorean.second))
        equal("1969-12-31  23:59:59", Gorean.earthText(-1))
        equal("2028-02-29  00:00:00", Gorean.earthText(1_835_395_200 * Gorean.second))
    }

    /// Answers one request with a time that is ahead by the given seconds.
    static func fakeServer(ahead: Double, change: @escaping (inout [UInt8]) -> Void = { _ in }) -> String {
        let fd = socket(AF_INET, SOCK_DGRAM, 0)
        var a = sockaddr_in()
        a.sin_family = sa_family_t(AF_INET)
        a.sin_addr.s_addr = inet_addr("127.0.0.1")
        var size = socklen_t(MemoryLayout<sockaddr_in>.size)
        withUnsafeMutablePointer(to: &a) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                equal(0, bind(fd, $0, size))
                equal(0, getsockname(fd, $0, &size))
            }
        }
        Thread.detachNewThread {
            var req = [UInt8](repeating: 0, count: 48), from = sockaddr_storage()
            var length = socklen_t(MemoryLayout<sockaddr_storage>.size)
            withUnsafeMutablePointer(to: &from) {
                $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                    _ = recvfrom(fd, &req, 48, 0, $0, &length)
                    var r = answer(req, ahead)
                    change(&r)
                    sendto(fd, r, r.count, 0, $0, length)
                }
            }
            close(fd)
        }
        return "127.0.0.1:\(UInt16(bigEndian: a.sin_port))"
    }

    private static func answer(_ request: [UInt8], _ ahead: Double) -> [UInt8] {
        let t: Double = Date().timeIntervalSince1970 + ahead + 2_208_988_800
        let fraction: Double = (t - t.rounded(.down)) * 4_294_967_296
        let stamp: UInt64 = (UInt64(t) << 32) + UInt64(fraction)
        var r = [UInt8](repeating: 0, count: 48)
        r[0] = 4 << 3 | 4 // version 4, server
        r[1] = 2 // stratum
        for i in 0..<8 {
            let byte = UInt8(truncatingIfNeeded: stamp >> UInt64(56 - 8 * i))
            r[24 + i] = request[40 + i]
            r[32 + i] = byte
            r[40 + i] = byte
        }
        return r
    }

    static func near(_ want: Double, _ got: Int, line: Int = #line) {
        if abs(want - Double(got) / 1e9) > 0.1 { fail("wanted about \(want) but got \(got)", line) }
    }

    static func ntp() throws {
        Ntp.timeout = 1
        let s = try Ntp.query(fakeServer(ahead: 90))
        near(90, s.offset)
        near(90, s.now - Ntp.macTime())
        fails { _ = try Ntp.query(fakeServer(ahead: 0) { $0[24] ^= 1 }) }
        fails { _ = try Ntp.query(fakeServer(ahead: 0) { $0[0] |= 0xc0 }) }
        fails { _ = try Ntp.query(fakeServer(ahead: 0) { $0[1] = 0 }) }
        fails { _ = try Ntp.query(fakeServer(ahead: 0) { $0.removeLast() }) }
        near(-5, try Ntp.queryAny(["127.0.0.1:x", "127.0.0.1:1", fakeServer(ahead: -5)]).offset)
    }

    static func places() throws {
        func parse(_ s: String) throws -> Place { try Place.parse(Data(s.utf8)) }
        equal(Place(name: "Québec, Canada", longitude: -71.21, zone: "America/Toronto"), try parse(#"""
            {"success":true,"city":"Qu\u00e9bec","country":"Canada","latitude":46.8,"longitude":-71.21,"timezone":{"id":"America\/Toronto"}}
            """#))
        equal(Place(name: "Paris, France", longitude: 2.35, zone: "Europe/Paris"), try parse(
            #"{"cityName":"Paris","countryName":"France","latitude":48.85,"longitude":2.35,"timeZones":["Europe/Paris"]}"#))
        equal(Place(name: "Canada", longitude: -71), try parse(
            #"{"cityName":"","countryName":"Canada","latitude":46,"longitude":-71,"timeZones":["a","b"]}"#))
        for bad in ["", "[]", "{", #"{"success":false,"latitude":1,"longitude":1}"#, #"{"latitude":0,"longitude":0}"#,
                    #"{"latitude":1,"longitude":181}"#, #"{"latitude":1}"#] {
            fails { _ = try parse(bad) }
        }
    }

    @MainActor
    static func settingsAndModel() {
        let suite = "goreanclock-tests"
        let d = UserDefaults(suiteName: suite)!
        d.removePersistentDomain(forName: suite)
        defer { d.removePersistentDomain(forName: suite) }
        let s = Store(d)
        equal(8150, s.yearOffset)
        equal(nil, s.cached)
        s.french = false
        let m = ClockModel(s)
        equal("Location: searching…", m.shown.place)
        equal(false, m.shown.canSun)
        m.use(place: nil)
        equal("Location: not found, will retry", m.shown.place)
        m.use(sync: nil)
        equal("Clock: no NTP server reachable, using the Mac's clock", m.shown.clock)

        let quebec = Place(name: "Québec, Canada", longitude: -71.21, zone: "America/Toronto")
        m.use(place: quebec)
        equal("Location: Québec, Canada (from IP address)", m.shown.place)
        equal("America/Toronto", m.shown.local.source)
        // 2026-12-24 17:44 UTC, with a Mac clock that is 3 s ahead.
        m.use(sync: Ntp.Sync(server: "test", time: 1_798_134_240 * Gorean.second, offset: -3 * Gorean.second, ticks: Ntp.ticks()))
        equal("14", m.shown.universal.ahn)
        equal("31", m.shown.universal.ehn)
        equal(true, m.shown.clock.hasSuffix("the Mac's clock is 3.00 s ahead"))
        equal("10 Ahn 24", m.menuTitle) // 12:44 in Toronto
        m.toggleSun()
        m.toggleLanguage()
        equal("Heure solaire vraie à 71,21° O", m.shown.local.source)

        s.own = Place(name: "Port Kar", longitude: 12, zone: "")
        s.manual = true
        s.yearOffset = 8151
        m.update()
        equal("Lieu : Port Kar (choisi par vous)", m.shown.place)
        equal("10\u{a0}177 Contasta Ar", m.shown.universal.year)

        // The saved place is used at the next start.
        s.manual = false
        equal("Lieu : Québec, Canada (dernier lieu connu)", ClockModel(Store(d)).shown.place)
    }
}
