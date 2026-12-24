// Package config stores the user's settings as JSON.
package config

import (
	"encoding/json"
	"errors"
	"io/fs"
	"os"
	"path/filepath"

	"goreanclock/internal/geo"
	"goreanclock/internal/gorean"
)

// Config holds the settings.
type Config struct {
	Language       gorean.Lang   `json:"language"` // empty until first chosen
	SunTime        bool          `json:"sunTime"`
	ManualLocation bool          `json:"manualLocation"`
	Manual         geo.Location  `json:"manual"`
	Cached         *geo.Location `json:"cached,omitempty"` // last automatic result
	NTPServer      string        `json:"ntpServer"`        // empty uses the defaults
	YearOffset     int           `json:"yearOffset"`
	// LocationURL replaces the lookup services with one that answers in the
	// ipwho.is format. It has no control in the window.
	LocationURL string `json:"locationUrl,omitempty"`
}

// Default returns the initial settings.
func Default() Config { return Config{YearOffset: gorean.DefaultYearOffset} }

// Path returns the settings file, %APPDATA%\GoreanClock\config.json.
func Path() (string, error) {
	dir, err := os.UserConfigDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(dir, "GoreanClock", "config.json"), nil
}

// Load reads the settings. A missing file gives the defaults without error;
// an unreadable one gives the defaults and the error.
func Load(path string) (Config, error) {
	c := Default()
	b, err := os.ReadFile(path)
	if errors.Is(err, fs.ErrNotExist) {
		return c, nil
	}
	if err == nil {
		err = json.Unmarshal(b, &c)
	}
	if err != nil {
		return Default(), err
	}
	return c, nil
}

// Save writes the settings through a temporary file, so that an interrupted
// write cannot damage them.
func Save(path string, c Config) error {
	b, err := json.MarshalIndent(c, "", "  ")
	if err != nil {
		return err
	}
	if err := os.MkdirAll(filepath.Dir(path), 0o700); err != nil {
		return err
	}
	tmp := path + ".tmp"
	if err := os.WriteFile(tmp, b, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}
