import Foundation

/// Time, place and the texts shown.
@MainActor
final class ClockModel: ObservableObject {
    /// A background request that repeats.
    private struct Job {
        var running = false, failed = false
        var last: Int? // ticks

        func due(minutes: Int) -> Bool {
            guard !running, let last else { return !running }
            return Ntp.ticks() - last >= (failed ? 1 : minutes) * 60 * Gorean.second
        }

        mutating func start() { (running, last) = (true, Ntp.ticks()) }
        mutating func done(_ ok: Bool) { (running, failed) = (false, !ok) }
    }

    struct Panel: Equatable {
        var title = "", source = "", ahn = "", ehn = "", ihn = "", day = "", period = "", year = "", earth = ""
    }

    struct View: Equatable {
        var local = Panel(), universal = Panel()
        var place = "", clock = ""
        var canSun = false, sun = false, french = false
    }

    @Published private(set) var shown = View()
    @Published private(set) var menuTitle = "" // apart, so that the menu bar only redraws at each new Ehn
    @Published var editing = false // the settings sheet is open

    let store: Store
    private var syncJob = Job(), placeJob = Job()
    private var sync: Ntp.Sync? // nil until a server has answered
    private var found: Place? // this run's automatic place
    private var timer: Timer?

    var t: Texts { Texts(french: store.french) }

    init(_ store: Store = Store()) {
        self.store = store
        update()
    }

    func start() {
        guard timer == nil else { return }
        let timer = Timer(timeInterval: 0.15, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated {
                self?.poll()
                self?.update()
            }
        }
        RunLoop.main.add(timer, forMode: .common) // also while a menu is open
        self.timer = timer
    }

    func toggleSun() {
        store.sun.toggle()
        update()
    }

    func toggleLanguage() {
        store.french.toggle()
        update()
    }

    func refresh() {
        (syncJob.last, placeJob.last) = (nil, nil)
        poll()
        update()
    }

    /// Starts the background requests that are due.
    private func poll() {
        if syncJob.due(minutes: 60) {
            syncJob.start()
            let own = store.server
            Task {
                let r = await Task.detached { try? Ntp.queryAny((own.isEmpty ? [] : [own]) + Ntp.servers) }.value
                use(sync: r)
            }
        }
        if !store.manual, placeJob.due(minutes: 360) {
            placeJob.start()
            Task { use(place: try? await Place.fromIP(Place.services)) }
        }
    }

    func use(sync r: Ntp.Sync?) {
        if let r { sync = r }
        syncJob.done(r != nil)
        update()
    }

    func use(place r: Place?) {
        if let r {
            found = r
            if store.cached != r { store.cached = r }
        }
        placeJob.done(r != nil)
        update()
    }

    /// The place in use.
    var place: Place? { store.manual ? store.own : found ?? store.cached }

    /// Recomputes the display. Only changes redraw the window.
    func update() {
        let now = sync?.now ?? Ntp.macTime()
        var v = View()
        v.french = store.french
        v.canSun = place != nil
        v.sun = store.sun && v.canSun
        var frame = Gorean.Frame.zone(.autoupdatingCurrent), source = t.macZone
        if let p = place {
            if v.sun {
                (frame, source) = (.sun(longitude: p.longitude), t.sun(degrees(p.longitude)))
            } else if let z = TimeZone(identifier: p.zone), !p.zone.isEmpty {
                (frame, source) = (.zone(z), p.zone.replacingOccurrences(of: "_", with: " "))
            }
        }
        v.local = panel(now, t.local, source, frame)
        v.universal = panel(now, t.universal, t.utc, .universal)
        v.place = t.place + placeStatus
        v.clock = t.clock + clockStatus
        if v != shown { shown = v }
        let title = "\(v.local.ahn) Ahn \(v.local.ehn)"
        if title != menuTitle { menuTitle = title }
    }

    private func panel(_ now: Int, _ title: String, _ source: String, _ frame: Gorean.Frame) -> Panel {
        let g = Gorean(now, frame, yearOffset: store.yearOffset), f = store.french
        return Panel(title: title, source: source, ahn: String(g.ahn), ehn: two(g.ehn), ihn: two(g.ihn),
                     day: g.dayText(french: f), period: g.periodText(french: f), year: g.yearText(french: f),
                     earth: t.earth + "  " + Gorean.earthText(frame.wall(now)))
    }

    private func decimal(_ v: Double) -> String {
        let s = String(format: "%.2f", v)
        return store.french ? s.replacingOccurrences(of: ".", with: ",") : s
    }

    private func degrees(_ longitude: Double) -> String {
        decimal(abs(longitude)) + "° " + (longitude >= 0 ? "E" : store.french ? "O" : "W")
    }

    private var placeStatus: String {
        guard let p = place else { return placeJob.failed ? t.noPlace : t.searching }
        let name = p.name.isEmpty ? degrees(p.longitude) : p.name
        return store.manual ? t.manual(name) : found != nil ? t.auto(name) : t.cached(name)
    }

    private var clockStatus: String {
        guard let s = sync else { return syncJob.failed ? t.noNTP : t.syncing }
        let at = Gorean.earthText(Gorean.Frame.zone(.autoupdatingCurrent).wall(s.time)).suffix(8).prefix(5)
        return t.synced(s.server, String(at), decimal(Double(abs(s.offset)) / 1e9), ahead: s.offset < 0)
            + (syncJob.failed ? t.stale : "")
    }
}
