import Foundation

/// The user's settings, kept by macOS in the app's preferences.
struct Store {
    let defaults: UserDefaults

    init(_ defaults: UserDefaults = .standard) { self.defaults = defaults }

    var french: Bool {
        get {
            let l = defaults.string(forKey: "language") ?? Locale.preferredLanguages.first ?? "en"
            return l.hasPrefix("fr")
        }
        nonmutating set { defaults.set(newValue ? "fr" : "en", forKey: "language") }
    }

    var sun: Bool {
        get { defaults.bool(forKey: "sun") }
        nonmutating set { defaults.set(newValue, forKey: "sun") }
    }

    /// True when the user has set the place.
    var manual: Bool {
        get { defaults.bool(forKey: "manual") && own != nil }
        nonmutating set { defaults.set(newValue, forKey: "manual") }
    }

    var own: Place? {
        get { place("own") }
        nonmutating set { set("own", newValue) }
    }

    /// The last automatic place.
    var cached: Place? {
        get { place("cached") }
        nonmutating set { set("cached", newValue) }
    }

    /// Empty uses the default servers.
    var server: String {
        get { defaults.string(forKey: "server") ?? "" }
        nonmutating set { defaults.set(newValue, forKey: "server") }
    }

    var yearOffset: Int {
        get { defaults.object(forKey: "yearOffset") == nil ? Gorean.defaultYearOffset : defaults.integer(forKey: "yearOffset") }
        nonmutating set { defaults.set(newValue, forKey: "yearOffset") }
    }

    private func place(_ key: String) -> Place? {
        guard let d = defaults.dictionary(forKey: key), let lon = d["longitude"] as? Double, Place.valid(lon) else { return nil }
        let zone = d["zone"] as? String ?? ""
        return Place(name: d["name"] as? String ?? "", longitude: lon, zone: Place.validZone(zone) ? zone : "")
    }

    private func set(_ key: String, _ p: Place?) {
        defaults.set(p.map { ["name": $0.name, "longitude": $0.longitude, "zone": $0.zone] as [String: Any] }, forKey: key)
    }
}
