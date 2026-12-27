import Foundation

/// A minimal SNTP client (RFC 4330) that only reads the time.
enum Ntp {
    static let servers = ["pool.ntp.org", "time.apple.com", "time.cloudflare.com"]
    static var timeout = 4 // seconds

    struct Failure: Error { let reason: String }

    /// A successful measurement.
    struct Sync {
        let server: String
        let time: Int // true time of the measurement, in nanoseconds since 1970
        let offset: Int // true time minus the Mac's clock
        let ticks: Int

        /// Not affected by later changes to the Mac's clock.
        var now: Int { time + Ntp.ticks() - ticks }
    }

    /// A clock that nobody can set and that continues during sleep.
    static func ticks() -> Int { Int(clock_gettime_nsec_np(CLOCK_MONOTONIC_RAW)) }

    static func macTime() -> Int { Int(clock_gettime_nsec_np(CLOCK_REALTIME)) }

    static func queryAny(_ servers: [String]) throws -> Sync {
        var last: Error = Failure(reason: "no server")
        for s in servers {
            do { return try query(s) } catch { last = error }
        }
        throw last
    }

    /// Asks one server, given as host or host:port.
    static func query(_ server: String) throws -> Sync {
        let parts = server.split(separator: ":", omittingEmptySubsequences: false).map(String.init)
        let (host, port) = parts.count == 2 ? (parts[0], parts[1]) : (server, "123")
        var hints = addrinfo()
        hints.ai_socktype = SOCK_DGRAM
        var list: UnsafeMutablePointer<addrinfo>?
        guard getaddrinfo(host, port, &hints, &list) == 0, let address = list else { throw Failure(reason: "unknown host") }
        defer { freeaddrinfo(list) }

        let fd = socket(address.pointee.ai_family, SOCK_DGRAM, 0)
        guard fd >= 0 else { throw Failure(reason: "no socket") }
        defer { close(fd) }
        var limit = timeval(tv_sec: timeout, tv_usec: 0)
        setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &limit, socklen_t(MemoryLayout<timeval>.size))
        guard connect(fd, address.pointee.ai_addr, address.pointee.ai_addrlen) == 0 else { throw Failure(reason: "no route") }

        var req = [UInt8](repeating: 0, count: 48)
        req[0] = 4 << 3 | 3 // version 4, client
        for i in 40..<48 { req[i] = .random(in: 0...255) } // identifies our reply
        let sent = ticks()
        guard send(fd, req, 48, 0) == 48 else { throw Failure(reason: "not sent") }
        var reply = [UInt8](repeating: 0, count: 512)
        let n = recv(fd, &reply, 512, 0)
        let received = ticks(), mac = macTime()
        guard n >= 48,
              reply[0] & 7 == 4, // a server reply
              reply[24..<32] == req[40..<48], // to our request
              reply[0] >> 6 != 3, // from a synchronized clock
              (1...15).contains(reply[1]), // stratum
              reply[32..<40].contains(where: { $0 != 0 }), reply[40..<48].contains(where: { $0 != 0 })
        else { throw Failure(reason: "no valid reply") }
        let t2 = nanoseconds(reply, 32), t3 = nanoseconds(reply, 40)
        // The reply left at t3 and travelled for half of the time not spent in the server.
        let time = t3 + max(0, received - sent - (t3 - t2)) / 2
        return Sync(server: server, time: time, offset: time - mac, ticks: received)
    }

    private static func nanoseconds(_ b: [UInt8], _ at: Int) -> Int {
        func word(_ i: Int) -> Int { b[i..<i + 4].reduce(0) { $0 << 8 | Int($1) } }
        var sec = word(at)
        if sec < 1 << 31 { sec += 1 << 32 } // era 1, from 2036
        return (sec - 2_208_988_800) * Gorean.second + (word(at + 4) * Gorean.second) >> 32
    }
}
