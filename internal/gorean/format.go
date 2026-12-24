package gorean

import (
	"fmt"
	"strings"
)

// Lang is a display language.
type Lang string

const (
	English Lang = "en"
	French  Lang = "fr"
)

// monthNames holds the months of Ar that have a known name.
var monthNames = map[int]string{
	1: "En'Kara", 2: "Hesius", 3: "Camerius", 4: "En'Var", 7: "Se'Kara", 10: "Se'Var",
}

var ordinals = map[Lang][]string{
	English: {"", "First", "Second", "Third", "Fourth", "Fifth", "Sixth", "Seventh",
		"Eighth", "Ninth", "Tenth", "Eleventh", "Twelfth"},
	French: {"", "Premier", "Deuxième", "Troisième", "Quatrième", "Cinquième", "Sixième",
		"Septième", "Huitième", "Neuvième", "Dixième", "Onzième", "Douzième"},
}

func feminine(n int) string {
	if n == 1 {
		return "Première"
	}
	return ordinals[French][n]
}

// Clock formats the time of day, for example "14 Ahn 31 Ehn 08 Ihn".
func (m Moment) Clock() string {
	return fmt.Sprintf("%d Ahn  %02d Ehn  %02d Ihn", m.Ahn, m.Ehn, m.Ihn)
}

// DayText formats the day, for example "Fifth Day of the Second Hand".
func (m Moment) DayText(l Lang) string {
	day := ordinals[l][m.Day]
	if l == French {
		day += " jour"
		if m.Period == Month {
			return day + " de la " + feminine(m.Hand) + " Main"
		}
		return day
	}
	day += " Day"
	if m.Period == Month {
		return day + " of the " + ordinals[l][m.Hand] + " Hand"
	}
	return day
}

// PeriodText formats what the day belongs to, for example "of Se'Var".
func (m Moment) PeriodText(l Lang) string {
	name := monthNames[m.Month]
	if l == French {
		switch {
		case m.Period == WaitingHand:
			return "de la Main d'Attente"
		case m.Period == PassageHand:
			return "de la " + feminine(m.Month) + " Main de Passage"
		case name == "":
			return "du " + ordinals[l][m.Month] + " Mois"
		case strings.HasPrefix(name, "E"):
			return "d'" + name
		}
		return "de " + name
	}
	switch {
	case m.Period == WaitingHand:
		return "of the Waiting Hand"
	case m.Period == PassageHand:
		return "of the " + ordinals[l][m.Month] + " Passage Hand"
	case name == "":
		return "of the " + ordinals[l][m.Month] + " Month"
	}
	return "of " + name
}

// YearText formats the year, for example "10,176 Contasta Ar".
func (m Moment) YearText(l Lang) string {
	sep := ","
	if l == French {
		sep = "\u00a0"
	}
	s := fmt.Sprint(m.Year)
	if len(s) > 3 {
		s = s[:len(s)-3] + sep + s[len(s)-3:]
	}
	return s + " Contasta Ar"
}

// DateText is the whole date on one line.
func (m Moment) DateText(l Lang) string {
	return m.DayText(l) + " " + m.PeriodText(l) + ", " + m.YearText(l)
}
