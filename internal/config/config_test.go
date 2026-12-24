package config

import (
	"os"
	"path/filepath"
	"reflect"
	"testing"

	"goreanclock/internal/geo"
)

func TestRoundTrip(t *testing.T) {
	p := filepath.Join(t.TempDir(), "a", "config.json")
	if c, err := Load(p); err != nil || !reflect.DeepEqual(c, Default()) {
		t.Fatalf("missing file: %+v %v", c, err)
	}
	c := Default()
	c.Language, c.SunTime, c.YearOffset = "fr", true, 8151
	c.Cached = &geo.Location{Name: "Québec", Longitude: -71.2, Zone: "America/Toronto"}
	for range 2 { // the second save replaces an existing file
		if err := Save(p, c); err != nil {
			t.Fatal(err)
		}
	}
	if got, err := Load(p); err != nil || !reflect.DeepEqual(got, c) {
		t.Fatalf("%+v %v", got, err)
	}
	os.WriteFile(p, []byte("{broken"), 0o600)
	if got, err := Load(p); err == nil || !reflect.DeepEqual(got, Default()) {
		t.Fatalf("broken file: %+v %v", got, err)
	}
}
