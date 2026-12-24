// Package gorean converts instants to the calendar and clock of Ar, as
// described in John Norman's Gor novels. See README.md for which rules come
// from the books, from fan chronologies, or from this program.
package gorean

import "time"

const (
	// DefaultYearOffset turns the Earth year of the latest March equinox into
	// a Contasta Ar year. Fan chronologies pair 1969 with 10,119 C.A.
	DefaultYearOffset = 8150

	ihnPerEhn = 80
	ehnPerAhn = 40
	ihnLength = 1350 * time.Millisecond // 24 h / (20 * 40 * 80)

	monthDays = 25
	handDays  = 5
	cycleDays = monthDays + handDays // a month and its Passage Hand
)

// Frame maps an instant to a wall clock. The result carries the wall-clock
// reading in its UTC fields and is not itself a real instant.
type Frame func(time.Time) time.Time

// Universal is the frame of Coordinated Universal Time.
func Universal(t time.Time) time.Time { return t.UTC() }

// Zone is the frame of a time zone, including daylight saving time.
func Zone(loc *time.Location) Frame {
	return func(t time.Time) time.Time {
		_, off := t.In(loc).Zone()
		return t.UTC().Add(time.Duration(off) * time.Second)
	}
}

// Sun is the frame of apparent solar time at an east-positive longitude:
// noon is when the sun crosses the meridian.
func Sun(longitude float64) Frame {
	return func(t time.Time) time.Time {
		return t.UTC().Add(time.Duration(longitude*240*float64(time.Second)) + EquationOfTime(t))
	}
}

// Period is the part of the year a day belongs to.
type Period int

const (
	Month       Period = iota // one of the twelve 25-day months
	PassageHand               // the five days after each month
	WaitingHand               // the days before the vernal equinox
)

// Moment is a Gorean date and time.
type Moment struct {
	Year   int // Contasta Ar
	Period Period
	Month  int // 1-12: the month, or the number of the Passage Hand; else 0
	Hand   int // 1-5 within a month; else 0
	Day    int // 1-5 within the hand (6 at the end of a long Waiting Hand)

	Ahn int // 1-20; the 10th is noon, the 20th midnight
	Ehn int // 0-39
	Ihn int // 0-79
}

func midnight(wall time.Time) time.Time {
	y, m, d := wall.Date()
	return time.Date(y, m, d, 0, 0, 0, 0, time.UTC)
}

// Convert expresses t in the given frame.
func Convert(t time.Time, frame Frame, yearOffset int) Moment {
	wall := frame(t)
	today := midnight(wall)

	earthYear := wall.Year()
	newYear := midnight(frame(MarchEquinox(earthYear)))
	if today.Before(newYear) {
		earthYear--
		newYear = midnight(frame(MarchEquinox(earthYear)))
	}
	day := int(today.Sub(newYear) / (24 * time.Hour))

	m := Moment{Year: earthYear + yearOffset}
	cycle, rest := day/cycleDays, day%cycleDays
	switch {
	case cycle >= 12:
		m.Period, m.Day = WaitingHand, day-12*cycleDays+1
	case rest >= monthDays:
		m.Period, m.Month, m.Day = PassageHand, cycle+1, rest-monthDays+1
	default:
		m.Month, m.Hand, m.Day = cycle+1, rest/handDays+1, rest%handDays+1
	}

	ihn := int(wall.Sub(today) / ihnLength)
	m.Ihn = ihn % ihnPerEhn
	ihn /= ihnPerEhn
	m.Ehn = ihn % ehnPerAhn
	m.Ahn = ihn / ehnPerAhn
	if m.Ahn == 0 {
		m.Ahn = 20 // the Ahn that begins at midnight
	}
	return m
}
