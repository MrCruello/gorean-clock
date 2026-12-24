// Package geo finds the approximate location of this PC from its public IP
// address, using free HTTPS services that need no key.
package geo

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"time"
)

// Location is a place. Zone may be empty when the service gives no usable one.
type Location struct {
	Name      string  `json:"name"`
	Latitude  float64 `json:"latitude"`
	Longitude float64 `json:"longitude"`
	Zone      string  `json:"zone"`
}

// Provider is a lookup service.
type Provider struct {
	URL   string
	Parse func([]byte) (Location, error)
}

// DefaultProviders are tried in order.
var DefaultProviders = []Provider{
	{"https://ipwho.is/", ParseIPWhois},
	{"https://free.freeipapi.com/api/v1/json", parseFreeIPAPI},
}

func place(city, country string) string {
	if city == "" || country == "" {
		return city + country
	}
	return city + ", " + country
}

// ParseIPWhois reads the ipwho.is response format.
func ParseIPWhois(b []byte) (Location, error) {
	var r struct {
		Success             bool
		Message             string
		City, Country       string
		Latitude, Longitude *float64
		Timezone            struct{ ID string }
	}
	if err := json.Unmarshal(b, &r); err != nil {
		return Location{}, err
	}
	if !r.Success {
		return Location{}, fmt.Errorf("lookup refused: %s", r.Message)
	}
	return build(place(r.City, r.Country), r.Latitude, r.Longitude, r.Timezone.ID)
}

func parseFreeIPAPI(b []byte) (Location, error) {
	var r struct {
		CityName, CountryName string
		Latitude, Longitude   *float64
		TimeZones             []string
	}
	if err := json.Unmarshal(b, &r); err != nil {
		return Location{}, err
	}
	// The list covers the whole country, so it only helps when it has one entry.
	zone := ""
	if len(r.TimeZones) == 1 {
		zone = r.TimeZones[0]
	}
	return build(place(r.CityName, r.CountryName), r.Latitude, r.Longitude, zone)
}

func build(name string, lat, lon *float64, zone string) (Location, error) {
	if lat == nil || lon == nil || (*lat == 0 && *lon == 0) ||
		*lat < -90 || *lat > 90 || *lon < -180 || *lon > 180 {
		return Location{}, errors.New("no usable coordinates")
	}
	if !ValidZone(zone) {
		zone = ""
	}
	return Location{name, *lat, *lon, zone}, nil
}

// ValidZone reports whether name is a known IANA time zone.
func ValidZone(name string) bool {
	if name == "" || name == "Local" {
		return false
	}
	_, err := time.LoadLocation(name)
	return err == nil
}

// Lookup returns the first usable answer.
func Lookup(ctx context.Context, providers []Provider) (Location, error) {
	var errs []error
	for _, p := range providers {
		loc, err := fetch(ctx, p)
		if err == nil {
			return loc, nil
		}
		errs = append(errs, err)
	}
	return Location{}, errors.Join(errs...)
}

func fetch(ctx context.Context, p Provider) (Location, error) {
	ctx, cancel := context.WithTimeout(ctx, 8*time.Second)
	defer cancel()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, p.URL, nil)
	if err != nil {
		return Location{}, err
	}
	req.Header.Set("Accept", "application/json")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		return Location{}, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return Location{}, fmt.Errorf("%s: %s", p.URL, resp.Status)
	}
	b, err := io.ReadAll(io.LimitReader(resp.Body, 64<<10))
	if err != nil {
		return Location{}, err
	}
	return p.Parse(b)
}
