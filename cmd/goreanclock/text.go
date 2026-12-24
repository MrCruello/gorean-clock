package main

import "goreanclock/internal/gorean"

type texts struct {
	title, local, universal, sun, winZone, utc, earth      string
	showSun, showZone, otherLang, refresh, settings        string
	place, auto, manual, cached, searching, noPlace, retry string
	ntp, synced, ahead, behind, noNTP, syncing, stale      string
	open, startup, quit                                    string
	autoLoc, city, longitude, zone, server, offset, hint   string
	ok, cancel, badLongitude, badZone, badOffset           string
	saveFailed, loadFailed, startupFailed                  string
}

var allTexts = map[gorean.Lang]*texts{
	gorean.English: {
		title: "Gorean Clock", local: "LOCAL TIME", universal: "UNIVERSAL TIME",
		sun: "True sun time at %s", winZone: "Windows time zone", utc: "Coordinated Universal Time",
		earth:   "Earth",
		showSun: "Show &sun time", showZone: "Show &zone time", otherLang: "&Français",
		refresh: "&Refresh", settings: "S&ettings...",
		place: "Location: ", auto: "%s (from IP address)", manual: "%s (set by you)",
		cached: "%s (last known)", searching: "searching...", noPlace: "not found", retry: ", will retry",
		ntp: "Clock: ", synced: "%s at %s, PC clock is %s s %s", ahead: "ahead", behind: "behind",
		noNTP: "no NTP server reachable, using the PC clock", syncing: "contacting NTP server...",
		stale: " (last refresh failed)",
		open:  "&Open", startup: "&Start with Windows", quit: "&Quit",
		autoLoc: "&Find my location from my IP address", city: "&Place name",
		longitude: "&Longitude in degrees (west is negative)",
		zone:      "&Time zone, e.g. Europe/Paris (empty: Windows)",
		server:    "&NTP server (empty: automatic)", offset: "&Year offset (Earth year + offset)",
		hint: "Automatic location sends your IP address to ipwho.is, or to freeipapi.com if that fails.",
		ok:   "OK", cancel: "Cancel",
		badLongitude: "Enter a longitude between -180 and 180.",
		badZone:      "Unknown time zone. Use a name such as Europe/Paris or America/Toronto.",
		badOffset:    "Enter a whole number between 0 and 99999 for the year offset.",
		saveFailed:   "The settings could not be saved:\n", loadFailed: "The settings could not be read, so the defaults are used:\n",
		startupFailed: "The startup setting could not be changed:\n",
	},
	gorean.French: {
		title: "Horloge goréenne", local: "HEURE LOCALE", universal: "HEURE UNIVERSELLE",
		sun: "Heure solaire vraie à %s", winZone: "Fuseau horaire de Windows", utc: "Temps universel coordonné",
		earth:   "Terre",
		showSun: "Heure &solaire", showZone: "Heure du &fuseau", otherLang: "&English",
		refresh: "&Actualiser", settings: "&Paramètres...",
		place: "Lieu : ", auto: "%s (d'après l'adresse IP)", manual: "%s (choisi par vous)",
		cached: "%s (dernier lieu connu)", searching: "recherche...", noPlace: "introuvable", retry: ", nouvel essai prévu",
		ntp: "Horloge : ", synced: "%s à %s, le PC a %s s %s", ahead: "d'avance", behind: "de retard",
		noNTP: "aucun serveur NTP joignable, horloge du PC utilisée", syncing: "contact du serveur NTP...",
		stale: " (dernière actualisation échouée)",
		open:  "&Ouvrir", startup: "&Démarrer avec Windows", quit: "&Quitter",
		autoLoc: "&Trouver mon lieu d'après mon adresse IP", city: "&Nom du lieu",
		longitude: "&Longitude en degrés (ouest négatif)",
		zone:      "&Fuseau, p. ex. Europe/Paris (vide : Windows)",
		server:    "&Serveur NTP (vide : automatique)", offset: "&Décalage d'année (année terrestre + décalage)",
		hint: "Le lieu automatique envoie votre adresse IP à ipwho.is, ou à freeipapi.com en cas d'échec.",
		ok:   "OK", cancel: "Annuler",
		badLongitude: "Entrez une longitude entre -180 et 180.",
		badZone:      "Fuseau horaire inconnu. Utilisez un nom comme Europe/Paris ou America/Toronto.",
		badOffset:    "Entrez un nombre entier entre 0 et 99999 pour le décalage d'année.",
		saveFailed:   "Impossible d'enregistrer les paramètres :\n", loadFailed: "Paramètres illisibles, valeurs par défaut utilisées :\n",
		startupFailed: "Impossible de modifier le démarrage automatique :\n",
	},
}
