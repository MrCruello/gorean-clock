import Foundation

/// A place. The zone is empty when it is not known.
struct Place: Equatable {
    var name = ""
    var longitude = 0.0
    var zone = ""

    struct Unusable: Error {}

    /// Lookup services, tried in order.
    static let services = ["https://ipwho.is/", "https://free.freeipapi.com/api/v1/json"]

    /// Finds the approximate place of this Mac's public IP address.
    static func fromIP(_ services: [String]) async throws -> Place {
        var last: Error = Unusable()
        for s in services {
            do {
                guard let url = URL(string: s) else { throw Unusable() }
                var r = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 8)
                r.setValue("application/json", forHTTPHeaderField: "Accept")
                r.setValue("GoreanClock", forHTTPHeaderField: "User-Agent")
                let (data, response) = try await URLSession.shared.data(for: r)
                guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw Unusable() }
                return try parse(data)
            } catch { last = error }
        }
        throw last
    }

    /// Reads the ipwho.is and freeipapi.com formats.
    static func parse(_ data: Data) throws -> Place {
        guard let o = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              o["success"] as? Bool != false,
              let lat = o["latitude"] as? Double, let lon = o["longitude"] as? Double,
              valid(lon), abs(lat) <= 90, lat != 0 || lon != 0
        else { throw Unusable() }
        func text(_ keys: String...) -> String { keys.lazy.compactMap { o[$0] as? String }.first ?? "" }
        let parts = [text("city", "cityName"), text("country", "countryName")].filter { !$0.isEmpty }
        var zone = (o["timezone"] as? [String: Any])?["id"] as? String ?? ""
        // The list covers the whole country, so it only helps when it has one entry.
        if let zones = o["timeZones"] as? [String], zones.count == 1 { zone = zones[0] }
        return Place(name: parts.joined(separator: ", "), longitude: lon, zone: validZone(zone) ? zone : "")
    }

    static func valid(_ longitude: Double) -> Bool { (-180...180).contains(longitude) } // false for NaN

    static func validZone(_ zone: String) -> Bool { !zone.isEmpty && TimeZone(identifier: zone) != nil }
}
