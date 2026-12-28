import ServiceManagement
import SwiftUI

@main
struct GoreanClockApp: App {
    @StateObject private var model = ClockModel()

    var body: some Scene {
        Window(model.t.title, id: "main") {
            ClockView(model: model)
        }
        .windowResizability(.contentSize)
        .commands {
            CommandGroup(replacing: .appSettings) { SettingsCommand(model: model) }
        }
        MenuBarExtra {
            MenuContent(model: model)
        } label: {
            Text(model.menuTitle).onAppear { model.start() }
        }
    }
}

private func color(_ rgb: Int) -> Color {
    func part(_ shift: Int) -> Double { Double((rgb >> shift) & 255) / 255 }
    return Color(red: part(16), green: part(8), blue: part(0))
}

private let back = color(0x1D232A), card = color(0x28313A), ink = color(0xF0E8DC), muted = color(0x9CAAB4), accent = color(0xE6A05C)

private struct SettingsCommand: View {
    @ObservedObject var model: ClockModel
    @Environment(\.openWindow) private var openWindow

    var body: some View {
        Button(model.t.settings) {
            openWindow(id: "main")
            model.editing = true
        }
        .keyboardShortcut(",")
    }
}

private struct MenuContent: View {
    @ObservedObject var model: ClockModel
    @Environment(\.openWindow) private var openWindow
    @State private var login = SMAppService.mainApp.status == .enabled

    var body: some View {
        let p = model.shown.local
        Text("\(p.day) \(p.period)")
        Text(p.year)
        Divider()
        Button(model.t.open) {
            openWindow(id: "main")
            NSApp.activate(ignoringOtherApps: true)
        }
        Toggle(model.t.login, isOn: Binding(get: { login }, set: setLogin))
        Divider()
        Button(model.t.quit) { NSApp.terminate(nil) }
    }

    private func setLogin(_ on: Bool) {
        do {
            if on { try SMAppService.mainApp.register() } else { try SMAppService.mainApp.unregister() }
        } catch {
            let alert = NSAlert()
            alert.messageText = model.t.loginFailed
            alert.informativeText = error.localizedDescription
            NSApp.activate(ignoringOtherApps: true)
            alert.runModal()
        }
        login = SMAppService.mainApp.status == .enabled
    }
}

private struct ClockView: View {
    @ObservedObject var model: ClockModel

    var body: some View {
        let v = model.shown, t = model.t
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                PanelView(panel: v.local)
                PanelView(panel: v.universal)
            }
            VStack(alignment: .leading, spacing: 6) {
                Text(v.place)
                Text(v.clock)
            }
            .foregroundColor(muted)
            .lineLimit(1)
            .textSelection(.enabled)
            .padding(.horizontal, 4)
            HStack(spacing: 12) {
                button(v.sun ? t.showZone : t.showSun) { model.toggleSun() }.disabled(!v.canSun)
                button(t.otherLanguage) { model.toggleLanguage() }
                button(t.refresh) { model.refresh() }
                button(t.settings) { model.editing = true }
            }
        }
        .padding(20)
        .frame(width: 780)
        .background(back)
        .preferredColorScheme(.dark)
        .sheet(isPresented: $model.editing) { SettingsView(model: model) }
    }

    private func button(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { Text(title).frame(maxWidth: .infinity) }.controlSize(.large)
    }
}

private struct PanelView: View {
    let panel: ClockModel.Panel

    var body: some View {
        VStack(spacing: 4) {
            Text(panel.title).font(.system(size: 13, weight: .bold)).foregroundColor(accent)
            Text(panel.source).foregroundColor(muted)
            HStack(spacing: 0) {
                unit(panel.ahn, "Ahn")
                unit(panel.ehn, "Ehn")
                unit(panel.ihn, "Ihn")
            }
            .padding(.vertical, 6)
            Group {
                Text(panel.day)
                Text(panel.period)
                Text(panel.year)
            }
            .font(.custom("Georgia", size: 18))
            .foregroundColor(ink)
            .minimumScaleFactor(0.6)
            Text(panel.earth).monospacedDigit().foregroundColor(muted).padding(.top, 6)
        }
        .lineLimit(1)
        .padding(14)
        .frame(maxWidth: .infinity)
        .background(card, in: RoundedRectangle(cornerRadius: 10))
        .accessibilityElement(children: .combine)
    }

    private func unit(_ number: String, _ name: String) -> some View {
        VStack(spacing: 0) {
            Text(number).font(.system(size: 52, design: .serif).monospacedDigit()).foregroundColor(ink)
            Text(name).foregroundColor(accent)
        }
        .frame(width: 100)
    }
}

private struct SettingsView: View {
    @ObservedObject var model: ClockModel
    @State private var auto = true
    @State private var name = ""
    @State private var longitude = ""
    @State private var zone = ""
    @State private var server = ""
    @State private var offset = ""
    @State private var problem: String?

    init(model: ClockModel) { self.model = model }

    var body: some View {
        let t = model.t
        VStack(alignment: .leading, spacing: 12) {
            Toggle(t.autoPlace, isOn: $auto)
            Text(t.hint).font(.callout).foregroundColor(.secondary).fixedSize(horizontal: false, vertical: true)
            Grid(alignment: .leading, verticalSpacing: 8) {
                row(t.name, $name).disabled(auto)
                row(t.longitude, $longitude).disabled(auto)
                row(t.zone, $zone).disabled(auto)
                row(t.server, $server)
                row(t.offset, $offset)
            }
            HStack {
                Text(problem ?? "").foregroundColor(.red).fixedSize(horizontal: false, vertical: true)
                Spacer()
                Button(t.cancel) { model.editing = false }.keyboardShortcut(.cancelAction)
                Button("OK", action: apply).keyboardShortcut(.defaultAction)
            }
        }
        .padding(20)
        .frame(width: 560)
        .onAppear(perform: load)
    }

    private func row(_ label: String, _ text: Binding<String>) -> some View {
        GridRow {
            Text(label)
            TextField("", text: text).textFieldStyle(.roundedBorder).accessibilityLabel(label)
        }
    }

    /// Starts from the detected place.
    private func load() {
        let s = model.store
        auto = !s.manual
        if let p = model.place {
            (name, zone) = (p.name, p.zone)
            longitude = s.french ? "\(p.longitude)".replacingOccurrences(of: ".", with: ",") : "\(p.longitude)"
        }
        server = s.server
        offset = String(s.yearOffset)
    }

    private func apply() {
        let s = model.store, t = model.t
        func trim(_ x: String) -> String { x.trimmingCharacters(in: .whitespaces) }
        var own: Place?
        if !auto {
            guard let lon = Double(trim(longitude).replacingOccurrences(of: ",", with: ".")), Place.valid(lon) else {
                problem = t.badLongitude
                return
            }
            guard trim(zone).isEmpty || Place.validZone(trim(zone)) else {
                problem = t.badZone
                return
            }
            own = Place(name: trim(name), longitude: lon, zone: trim(zone))
        }
        guard let years = Int(trim(offset)), (0...99999).contains(years) else {
            problem = t.badOffset
            return
        }
        if let own { s.own = own }
        s.manual = !auto
        s.yearOffset = years
        s.server = trim(server)
        model.editing = false
        model.refresh()
    }
}
