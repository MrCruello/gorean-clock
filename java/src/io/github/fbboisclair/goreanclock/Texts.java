package io.github.fbboisclair.goreanclock;

/** The program's texts. The calendar's own texts are in Gorean. */
enum Texts {
    TITLE("Gorean Clock", "Horloge goréenne"),
    LOCAL("LOCAL TIME", "HEURE LOCALE"),
    UNIVERSAL("UNIVERSAL TIME", "HEURE UNIVERSELLE"),
    SUN("True sun time at %s", "Heure solaire vraie à %s"),
    OWN_ZONE("Time zone of this computer", "Fuseau horaire de l'ordinateur"),
    UTC("Coordinated Universal Time", "Temps universel coordonné"),
    EARTH("Earth", "Terre"),
    SHOW_SUN("Show sun time", "Heure solaire"),
    SHOW_ZONE("Show zone time", "Heure du fuseau"),
    OTHER_LANGUAGE("Français", "English"),
    REFRESH("Refresh", "Actualiser"),
    SETTINGS("Settings...", "Paramètres..."),
    PLACE("Location: ", "Lieu : "),
    AUTO("%s (from IP address)", "%s (d'après l'adresse IP)"),
    MANUAL("%s (set by you)", "%s (choisi par vous)"),
    CACHED("%s (last known)", "%s (dernier lieu connu)"),
    SEARCHING("searching...", "recherche..."),
    NO_PLACE("not found, will retry", "introuvable, nouvel essai prévu"),
    CLOCK("Clock: ", "Horloge : "),
    SYNCED("%s at %s, computer clock is %s s %s", "%s à %s, l'ordinateur a %s s %s"),
    AHEAD("ahead", "d'avance"),
    BEHIND("behind", "de retard"),
    NO_NTP("no NTP server reachable, using the computer clock", "aucun serveur NTP joignable, horloge de l'ordinateur utilisée"),
    SYNCING("contacting NTP server...", "contact du serveur NTP..."),
    STALE(" (last refresh failed)", " (dernière actualisation échouée)"),
    OPEN("Open", "Ouvrir"),
    QUIT("Quit", "Quitter"),
    AUTO_PLACE("Find my location from my IP address", "Trouver mon lieu d'après mon adresse IP"),
    HINT("Automatic location sends your IP address to ipwho.is, or to freeipapi.com if that fails.",
            "Le lieu automatique envoie votre adresse IP à ipwho.is, ou à freeipapi.com en cas d'échec."),
    NAME("Place name", "Nom du lieu"),
    LONGITUDE("Longitude in degrees (west is negative)", "Longitude en degrés (ouest négatif)"),
    ZONE("Time zone, e.g. Europe/Paris (empty: computer)", "Fuseau, p. ex. Europe/Paris (vide : ordinateur)"),
    SERVER("NTP server (empty: automatic)", "Serveur NTP (vide : automatique)"),
    OFFSET("Year offset (Earth year + offset)", "Décalage d'année (année terrestre + décalage)"),
    CANCEL("Cancel", "Annuler"),
    BAD_LONGITUDE("Enter a longitude between -180 and 180.", "Entrez une longitude entre -180 et 180."),
    BAD_ZONE("Unknown time zone. Use a name such as Europe/Paris or America/Toronto.",
            "Fuseau horaire inconnu. Utilisez un nom comme Europe/Paris ou America/Toronto."),
    BAD_OFFSET("Enter a whole number between 0 and 99999 for the year offset.",
            "Entrez un nombre entier entre 0 et 99999 pour le décalage d'année."),
    SAVE_FAILED("The settings could not be saved:\n", "Impossible d'enregistrer les paramètres :\n"),
    LOAD_FAILED("The settings could not be read, so the defaults are used:\n",
            "Paramètres illisibles, valeurs par défaut utilisées :\n");

    private final String english, french;

    Texts(String english, String french) {
        this.english = english;
        this.french = french;
    }

    String in(boolean inFrench) {
        return inFrench ? french : english;
    }
}
