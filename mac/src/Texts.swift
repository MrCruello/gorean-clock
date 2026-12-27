/// The app's texts in English and French. The calendar's own texts are in Gorean.
struct Texts {
    let french: Bool

    private func pick(_ english: String, _ french: String) -> String { self.french ? french : english }

    var title: String { pick("Gorean Clock", "Horloge goréenne") }
    var local: String { pick("LOCAL TIME", "HEURE LOCALE") }
    var universal: String { pick("UNIVERSAL TIME", "HEURE UNIVERSELLE") }
    func sun(_ degrees: String) -> String { pick("True sun time at ", "Heure solaire vraie à ") + degrees }
    var macZone: String { pick("Time zone of this Mac", "Fuseau horaire du Mac") }
    var utc: String { pick("Coordinated Universal Time", "Temps universel coordonné") }
    var earth: String { pick("Earth", "Terre") }
    var showSun: String { pick("Show sun time", "Heure solaire") }
    var showZone: String { pick("Show zone time", "Heure du fuseau") }
    var otherLanguage: String { pick("Français", "English") }
    var refresh: String { pick("Refresh", "Actualiser") }
    var settings: String { pick("Settings…", "Réglages…") }
    var place: String { pick("Location: ", "Lieu : ") }
    func auto(_ p: String) -> String { p + pick(" (from IP address)", " (d'après l'adresse IP)") }
    func manual(_ p: String) -> String { p + pick(" (set by you)", " (choisi par vous)") }
    func cached(_ p: String) -> String { p + pick(" (last known)", " (dernier lieu connu)") }
    var searching: String { pick("searching…", "recherche…") }
    var noPlace: String { pick("not found, will retry", "introuvable, nouvel essai prévu") }
    var clock: String { pick("Clock: ", "Horloge : ") }
    func synced(_ server: String, _ time: String, _ seconds: String, ahead: Bool) -> String {
        pick("\(server) at \(time), the Mac's clock is \(seconds) s \(ahead ? "ahead" : "behind")",
             "\(server) à \(time), le Mac a \(seconds) s \(ahead ? "d'avance" : "de retard")")
    }
    var noNTP: String { pick("no NTP server reachable, using the Mac's clock", "aucun serveur NTP joignable, horloge du Mac utilisée") }
    var syncing: String { pick("contacting NTP server…", "contact du serveur NTP…") }
    var stale: String { pick(" (last refresh failed)", " (dernière actualisation échouée)") }
    var open: String { pick("Open Gorean Clock", "Ouvrir l'horloge goréenne") }
    var login: String { pick("Open at Login", "Ouvrir avec la session") }
    var loginFailed: String { pick("The login setting could not be changed.", "Impossible de modifier l'ouverture automatique.") }
    var quit: String { pick("Quit", "Quitter") }
    var autoPlace: String { pick("Find my location from my IP address", "Trouver mon lieu d'après mon adresse IP") }
    var hint: String {
        pick("Automatic location sends your IP address to ipwho.is, or to freeipapi.com if that fails.",
             "Le lieu automatique envoie votre adresse IP à ipwho.is, ou à freeipapi.com en cas d'échec.")
    }
    var name: String { pick("Place name", "Nom du lieu") }
    var longitude: String { pick("Longitude in degrees (west is negative)", "Longitude en degrés (ouest négatif)") }
    var zone: String { pick("Time zone, e.g. Europe/Paris (empty: Mac)", "Fuseau, p. ex. Europe/Paris (vide : Mac)") }
    var server: String { pick("NTP server (empty: automatic)", "Serveur NTP (vide : automatique)") }
    var offset: String { pick("Year offset (Earth year + offset)", "Décalage d'année (année terrestre + décalage)") }
    var cancel: String { pick("Cancel", "Annuler") }
    var badLongitude: String { pick("Enter a longitude between -180 and 180.", "Entrez une longitude entre -180 et 180.") }
    var badZone: String {
        pick("Unknown time zone. Use a name such as Europe/Paris or America/Toronto.",
             "Fuseau horaire inconnu. Utilisez un nom comme Europe/Paris ou America/Toronto.")
    }
    var badOffset: String {
        pick("Enter a whole number between 0 and 99999 for the year offset.",
             "Entrez un nombre entier entre 0 et 99999 pour le décalage d'année.")
    }
}
