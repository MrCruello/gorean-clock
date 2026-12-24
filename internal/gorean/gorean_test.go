package gorean

import (
	"testing"
	"time"
	_ "time/tzdata"
)

func at(s string) time.Time {
	t, err := time.Parse(time.RFC3339, s)
	if err != nil {
		panic(err)
	}
	return t
}

func conv(s string) Moment { return Convert(at(s), Universal, DefaultYearOffset) }

func TestReference(t *testing.T) {
	m := conv("2026-12-24T17:44:00Z")
	if got := m.Clock(); got != "14 Ahn  31 Ehn  08 Ihn" {
		t.Error(got)
	}
	if got := m.DateText(English); got != "Fifth Day of the Second Hand of Se'Var, 10,176 Contasta Ar" {
		t.Error(got)
	}
	if got := m.DateText(French); got != "Cinquième jour de la Deuxième Main de Se'Var, 10\u00a0176 Contasta Ar" {
		t.Error(got)
	}
}

func TestClock(t *testing.T) {
	for in, want := range map[string][3]int{
		"00:00:00":     {20, 0, 0},
		"00:36:00":     {20, 20, 0},
		"01:11:59":     {20, 39, 79},
		"01:12:00":     {1, 0, 0},
		"11:59:59":     {9, 39, 79},
		"12:00:00":     {10, 0, 0},
		"12:01:48":     {10, 1, 0},
		"12:00:01.349": {10, 0, 0},
		"12:00:01.350": {10, 0, 1},
		"23:59:59.999": {19, 39, 79},
	} {
		m := conv("2026-06-01T" + in + "Z")
		if got := [3]int{m.Ahn, m.Ehn, m.Ihn}; got != want {
			t.Errorf("%s: got %v want %v", in, got, want)
		}
	}
}

// Published equinox times (USNO / IMCCE), to the minute.
func TestEquinox(t *testing.T) {
	for _, s := range []string{"2000-03-20T07:35:00Z", "2020-03-20T03:50:00Z", "2023-03-20T21:24:00Z",
		"2024-03-20T03:06:00Z", "2025-03-20T09:01:00Z", "2026-03-20T14:46:00Z"} {
		want := at(s)
		if d := MarchEquinox(want.Year()).Sub(want).Abs(); d > 2*time.Minute {
			t.Errorf("%s: got %v", s, MarchEquinox(want.Year()))
		}
	}
}

func TestEquationOfTime(t *testing.T) {
	for s, want := range map[string]float64{ // minutes
		"2026-02-11T12:00:00Z": -14.2, "2026-05-14T12:00:00Z": 3.7,
		"2026-07-26T12:00:00Z": -6.5, "2026-11-03T12:00:00Z": 16.4, "2026-04-15T12:00:00Z": 0,
	} {
		if got := EquationOfTime(at(s)).Minutes(); got < want-0.25 || got > want+0.25 {
			t.Errorf("%s: got %.2f want %.2f", s, got, want)
		}
	}
}

// Walks 60 years day by day: every day must follow the previous one, and each
// year must have twelve full months and Passage Hands plus 5 or 6 more days.
func TestEveryDayInSequence(t *testing.T) {
	d := at("2000-03-20T12:00:00Z")
	year, idx, long := 10150, 0, 0
	for i := 0; i < 60*365; i++ {
		m := Convert(d.AddDate(0, 0, i), Universal, DefaultYearOffset)
		if m.Year != year {
			if m.Year != year+1 || (idx != 365 && idx != 366) {
				t.Fatalf("day %d: year %d after %d days of %d", i, m.Year, idx, year)
			}
			if idx == 366 {
				long++
			}
			year, idx = m.Year, 0
		}
		var got int
		switch m.Period {
		case Month:
			got = (m.Month-1)*30 + (m.Hand-1)*5 + m.Day - 1
			if m.Hand < 1 || m.Hand > 5 || m.Day > 5 {
				t.Fatalf("%+v", m)
			}
		case PassageHand:
			got = (m.Month-1)*30 + 25 + m.Day - 1
			if m.Day > 5 {
				t.Fatalf("%+v", m)
			}
		case WaitingHand:
			got = 360 + m.Day - 1
			if m.Day > 6 {
				t.Fatalf("%+v", m)
			}
		}
		if got != idx {
			t.Fatalf("day %d: %+v is index %d, want %d", i, m, got, idx)
		}
		_, _ = m.DateText(English), m.DateText(French)
		idx++
	}
	if long < 13 || long > 16 {
		t.Errorf("%d long years in 60", long)
	}
}

func TestDates(t *testing.T) {
	for s, want := range map[string][2]string{
		"2026-03-19T23:59:59Z": {"Fifth Day of the Waiting Hand, 10,175 Contasta Ar", "Cinquième jour de la Main d'Attente, 10\u00a0175 Contasta Ar"},
		"2026-03-20T00:00:00Z": {"First Day of the First Hand of En'Kara, 10,176 Contasta Ar", "Premier jour de la Première Main d'En'Kara, 10\u00a0176 Contasta Ar"},
		"2026-04-14T00:00:00Z": {"First Day of the First Passage Hand, 10,176 Contasta Ar", "Premier jour de la Première Main de Passage, 10\u00a0176 Contasta Ar"},
		"2026-04-19T00:00:00Z": {"First Day of the First Hand of Hesius, 10,176 Contasta Ar", "Premier jour de la Première Main de Hesius, 10\u00a0176 Contasta Ar"},
		"2026-07-18T00:00:00Z": {"First Day of the First Hand of the Fifth Month, 10,176 Contasta Ar", "Premier jour de la Première Main du Cinquième Mois, 10\u00a0176 Contasta Ar"},
	} {
		m := conv(s)
		if m.DateText(English) != want[0] || m.DateText(French) != want[1] {
			t.Errorf("%s: %s / %s", s, m.DateText(English), m.DateText(French))
		}
	}
}

func TestFrames(t *testing.T) {
	paris, _ := time.LoadLocation("Europe/Paris")
	tokyo, _ := time.LoadLocation("Asia/Tokyo")
	hm := func(f Frame, s string) string { return f(at(s)).Format("01-02 15:04") }
	for _, c := range [][3]string{
		{hm(Zone(paris), "2026-03-29T00:59:00Z"), "03-29 01:59", "before spring change"},
		{hm(Zone(paris), "2026-03-29T01:00:00Z"), "03-29 03:00", "after spring change"},
		{hm(Zone(paris), "2026-10-25T01:00:00Z"), "10-25 02:00", "after autumn change"},
		// Longitude 90 W is 6 h behind; equation of time +16.4 min.
		{hm(Sun(-90), "2026-11-03T18:00:00Z"), "11-03 12:16", "sun time"},
	} {
		if c[0] != c[1] {
			t.Errorf("%s: got %s want %s", c[2], c[0], c[1])
		}
	}
	// The 2023 equinox (21:24 UTC) fell on March 21 in Tokyo.
	m := Convert(at("2023-03-20T21:30:00Z"), Zone(tokyo), DefaultYearOffset)
	if m.Period != Month || m.Month != 1 || m.Day != 1 || m.Hand != 1 {
		t.Errorf("Tokyo new year: %+v", m)
	}
}
