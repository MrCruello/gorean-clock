package main

import (
	"context"
	"fmt"
	"math"
	"strings"
	"time"

	"goreanclock/internal/config"
	"goreanclock/internal/geo"
	"goreanclock/internal/gorean"
	"goreanclock/internal/ntp"
)

const (
	syncEvery   = time.Hour
	locateEvery = 6 * time.Hour
	retryEvery  = time.Minute
)

// job tracks a background request that repeats.
type job struct {
	running, failed bool
	last            time.Time
}

func (j *job) due(every time.Duration) bool {
	if j.failed {
		every = retryEvery
	}
	return !j.running && (j.last.IsZero() || time.Since(j.last) >= every)
}

func (j *job) start() { j.running, j.last = true, time.Now() }

func (j *job) done(err error) { j.running, j.failed = false, err != nil }

// state is used only on the window's thread; post runs a function there.
type state struct {
	cfg     config.Config
	cfgPath string
	post    func(func())
	onError func(string, error)

	sync    ntp.Sync
	syncJob job
	loc     geo.Location
	located bool // loc was found during this run
	locJob  job
}

func (s *state) t() *texts { return allTexts[s.cfg.Language] }

func (s *state) save() {
	if s.cfgPath == "" {
		return
	}
	if err := config.Save(s.cfgPath, s.cfg); err != nil {
		s.onError(s.t().saveFailed, err)
	}
}

// poll starts the background requests that are due.
func (s *state) poll() {
	if s.syncJob.due(syncEvery) {
		s.syncJob.start()
		servers := ntp.DefaultServers
		if s.cfg.NTPServer != "" {
			servers = append([]string{s.cfg.NTPServer}, servers...)
		}
		go func() {
			r, err := ntp.QueryAny(context.Background(), servers)
			s.post(func() {
				if err == nil {
					s.sync = r
				}
				s.syncJob.done(err)
			})
		}()
	}
	if !s.cfg.ManualLocation && s.locJob.due(locateEvery) {
		s.locJob.start()
		providers := geo.DefaultProviders
		if s.cfg.LocationURL != "" {
			providers = []geo.Provider{{URL: s.cfg.LocationURL, Parse: geo.ParseIPWhois}}
		}
		go func() {
			r, err := geo.Lookup(context.Background(), providers)
			s.post(func() {
				s.locJob.done(err)
				if err != nil {
					return
				}
				changed := s.cfg.Cached == nil || *s.cfg.Cached != r
				s.loc, s.located = r, true
				if changed {
					s.cfg.Cached = &r
					s.save()
				}
			})
		}()
	}
}

func (s *state) refresh() {
	s.syncJob.last, s.locJob.last = time.Time{}, time.Time{}
	s.poll()
}

// place returns the location in use, if any.
func (s *state) place() (geo.Location, bool) {
	switch {
	case s.cfg.ManualLocation:
		return s.cfg.Manual, true
	case s.located:
		return s.loc, true
	case s.cfg.Cached != nil:
		return *s.cfg.Cached, true
	}
	return geo.Location{}, false
}

type panel struct {
	title, source, ahn, ehn, ihn, day, period, year, earth string
}

type view struct {
	local, universal panel
	status           [2]string
	canSun, sun      bool
}

func (s *state) panel(now time.Time, title, source string, f gorean.Frame) panel {
	m, l := gorean.Convert(now, f, s.cfg.YearOffset), s.cfg.Language
	return panel{
		title: title, source: source,
		ahn: fmt.Sprint(m.Ahn), ehn: fmt.Sprintf("%02d", m.Ehn), ihn: fmt.Sprintf("%02d", m.Ihn),
		day: m.DayText(l), period: m.PeriodText(l), year: m.YearText(l),
		earth: s.t().earth + "  " + f(now).Format("2006-01-02  15:04:05"),
	}
}

func (s *state) view() view {
	t, now := s.t(), s.sync.Now()
	loc, ok := s.place()
	v := view{canSun: ok}
	v.sun = s.cfg.SunTime && ok

	frame, source := gorean.Zone(time.Local), t.winZone
	if v.sun {
		frame, source = gorean.Sun(loc.Longitude), fmt.Sprintf(t.sun, s.degrees(loc.Longitude))
	} else if ok && loc.Zone != "" {
		if z, err := time.LoadLocation(loc.Zone); err == nil {
			frame, source = gorean.Zone(z), strings.ReplaceAll(loc.Zone, "_", " ")
		}
	}
	v.local = s.panel(now, t.local, source, frame)
	v.universal = s.panel(now, t.universal, t.utc, gorean.Universal)
	v.status = [2]string{t.place + s.placeStatus(loc, ok), t.ntp + s.clockStatus()}
	return v
}

func (s *state) decimal(f string, v float64) string {
	r := fmt.Sprintf(f, v)
	if s.cfg.Language == gorean.French {
		r = strings.Replace(r, ".", ",", 1)
	}
	return r
}

func (s *state) degrees(lon float64) string {
	side := "E"
	if lon < 0 {
		side = "W"
		if s.cfg.Language == gorean.French {
			side = "O"
		}
	}
	return s.decimal("%.2f°", math.Abs(lon)) + " " + side
}

func (s *state) placeStatus(loc geo.Location, ok bool) string {
	t := s.t()
	name := loc.Name
	if name == "" {
		name = s.degrees(loc.Longitude)
	}
	switch {
	case s.cfg.ManualLocation:
		return fmt.Sprintf(t.manual, name)
	case s.located:
		return fmt.Sprintf(t.auto, name)
	case ok:
		return fmt.Sprintf(t.cached, name)
	case s.locJob.failed:
		return t.noPlace + t.retry
	}
	return t.searching
}

func (s *state) clockStatus() string {
	t := s.t()
	switch {
	case s.sync.Valid():
		side := t.behind // the PC is behind when true time is later
		if s.sync.Offset < 0 {
			side = t.ahead
		}
		r := fmt.Sprintf(t.synced, s.sync.Server, s.sync.Time().Local().Format("15:04"),
			s.decimal("%.2f", s.sync.Offset.Abs().Seconds()), side)
		if s.syncJob.failed {
			r += t.stale
		}
		return r
	case s.syncJob.failed:
		return t.noNTP
	}
	return t.syncing
}
