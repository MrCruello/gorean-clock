package gorean

import (
	"fmt"
	"os"
	"strings"
	"testing"
	"time"
)

// goldenPath is also read by the Android tests, so that both programs must
// give the same answers. Set UPDATE_GOLDEN=1 to regenerate it.
const goldenPath = "../../testdata/golden.tsv"

func golden() string {
	var b strings.Builder
	b.WriteString("# unix milliseconds, frame, clock, English date, French date\n")
	row := func(t time.Time, name string, f Frame) {
		m := Convert(t, f, DefaultYearOffset)
		fmt.Fprintf(&b, "%d\t%s\t%s\t%s\t%s\n", t.UnixMilli(), name, m.Clock(), m.DateText(English), m.DateText(French))
	}
	zone := func(id string) Frame {
		l, err := time.LoadLocation(id)
		if err != nil {
			panic(err)
		}
		return Zone(l)
	}
	// One full year, hitting every day at a drifting time of day.
	t := at("2026-03-19T00:00:00Z")
	for i := range 370 {
		row(t.Add(time.Duration(i)*(24*time.Hour+3*time.Minute+917*time.Millisecond)), "utc", Universal)
	}
	// Both sides of the new year, in several frames.
	for y := 2020; y < 2045; y++ {
		e := MarchEquinox(y)
		for _, h := range []int{-30, -13, 0, 13, 30} {
			t := e.Add(time.Duration(h) * time.Hour)
			row(t, "utc", Universal)
			row(t, "zone:Asia/Tokyo", zone("Asia/Tokyo"))
			row(t, "zone:America/Toronto", zone("America/Toronto"))
			row(t, "sun:-73.56", Sun(-73.56))
			row(t, "sun:151.2", Sun(151.2))
		}
	}
	return b.String()
}

func TestGolden(t *testing.T) {
	got := golden()
	if os.Getenv("UPDATE_GOLDEN") != "" {
		if err := os.WriteFile(goldenPath, []byte(got), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	want, err := os.ReadFile(goldenPath)
	if err != nil {
		t.Fatal(err)
	}
	if got != string(want) {
		t.Error("results differ from testdata/golden.tsv")
	}
}
