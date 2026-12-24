package geo

import (
	"context"
	"net/http"
	"net/http/httptest"
	"testing"
	_ "time/tzdata"
)

func serve(t *testing.T, status int, body string) string {
	s := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(status)
		w.Write([]byte(body))
	}))
	t.Cleanup(s.Close)
	return s.URL
}

const montreal = `{"success":true,"city":"Montreal","country":"Canada","latitude":45.5,"longitude":-73.56,"timezone":{"id":"America/Toronto"}}`

func TestLookup(t *testing.T) {
	want := Location{"Montreal, Canada", 45.5, -73.56, "America/Toronto"}
	bad := map[string]Provider{
		"http error":  {serve(t, 429, montreal), ParseIPWhois},
		"malformed":   {serve(t, 200, `<html>`), ParseIPWhois},
		"refused":     {serve(t, 200, `{"success":false,"message":"limit"}`), ParseIPWhois},
		"no position": {serve(t, 200, `{"success":true,"city":"X"}`), ParseIPWhois},
		"off the map": {serve(t, 200, `{"success":true,"latitude":45,"longitude":999}`), ParseIPWhois},
	}
	good := Provider{serve(t, 200, montreal), ParseIPWhois}
	for name, p := range bad {
		if _, err := Lookup(context.Background(), []Provider{p}); err == nil {
			t.Errorf("%s: accepted", name)
		}
		if got, err := Lookup(context.Background(), []Provider{p, good}); err != nil || got != want {
			t.Errorf("%s: fallback gave %+v %v", name, got, err)
		}
	}
}

func TestFreeIPAPIZones(t *testing.T) {
	for body, zone := range map[string]string{
		`{"cityName":"Paris","countryName":"France","latitude":48.8,"longitude":2.3,"timeZones":["Europe/Paris"]}`:                      "Europe/Paris",
		`{"cityName":"Denver","countryName":"US","latitude":39.7,"longitude":-104.9,"timeZones":["America/New_York","America/Denver"]}`: "",
		`{"cityName":"Paris","countryName":"France","latitude":48.8,"longitude":2.3,"timeZones":["Nowhere/City"]}`:                      "",
	} {
		got, err := parseFreeIPAPI([]byte(body))
		if err != nil || got.Zone != zone {
			t.Errorf("%s: %+v %v", body, got, err)
		}
	}
}
