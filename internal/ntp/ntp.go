// Package ntp is a minimal SNTP client (RFC 4330) that only reads the time.
package ntp

import (
	"context"
	"crypto/rand"
	"encoding/binary"
	"errors"
	"fmt"
	"net"
	"time"
)

// timeout bounds each query.
var timeout = 4 * time.Second

// DefaultServers are tried in order.
var DefaultServers = []string{"pool.ntp.org", "time.windows.com", "time.cloudflare.com"}

// Sync is a successful measurement. The zero value follows the PC clock.
type Sync struct {
	Server string
	Offset time.Duration // true time minus PC clock when measured
	at     time.Time     // PC time of the measurement, with monotonic reading
}

// Valid reports whether s holds a measurement.
func (s Sync) Valid() bool { return !s.at.IsZero() }

// Now returns the current true time. It advances with the monotonic clock, so
// later changes to the PC clock do not affect it.
func (s Sync) Now() time.Time {
	if !s.Valid() {
		return time.Now()
	}
	return s.at.Add(s.Offset).Add(time.Since(s.at))
}

// Time returns the true time of the measurement.
func (s Sync) Time() time.Time { return s.at.Add(s.Offset) }

const unixToNTP = 2208988800

func toTime(b []byte) time.Time {
	sec := int64(binary.BigEndian.Uint32(b))
	if sec < 1<<31 { // era 1, from 2036
		sec += 1 << 32
	}
	frac := int64(binary.BigEndian.Uint32(b[4:]))
	return time.Unix(sec-unixToNTP, frac*1e9>>32)
}

// Query measures the offset from one server, given as host or host:port.
func Query(ctx context.Context, server string) (Sync, error) {
	addr := server
	if _, _, err := net.SplitHostPort(server); err != nil {
		addr = net.JoinHostPort(server, "123")
	}
	ctx, cancel := context.WithTimeout(ctx, timeout)
	defer cancel()
	var d net.Dialer
	conn, err := d.DialContext(ctx, "udp", addr)
	if err != nil {
		return Sync{}, err
	}
	defer conn.Close()
	deadline, _ := ctx.Deadline()
	conn.SetDeadline(deadline)

	req := make([]byte, 48)
	req[0] = 4<<3 | 3 // version 4, client
	// A random transmit timestamp identifies our reply and hides the PC clock.
	if _, err := rand.Read(req[40:]); err != nil {
		return Sync{}, err
	}
	sent := time.Now()
	if _, err := conn.Write(req); err != nil {
		return Sync{}, err
	}
	resp := make([]byte, 512)
	n, err := conn.Read(resp)
	received := time.Now()
	if err != nil {
		return Sync{}, err
	}
	resp = resp[:n]
	if err := validate(req, resp); err != nil {
		return Sync{}, fmt.Errorf("%s: %w", server, err)
	}
	t2, t3 := toTime(resp[32:]), toTime(resp[40:])
	offset := (t2.Sub(sent) + t3.Sub(received)) / 2
	return Sync{Server: server, Offset: offset, at: received}, nil
}

func validate(req, resp []byte) error {
	switch {
	case len(resp) < 48:
		return errors.New("short reply")
	case resp[0]&7 != 4:
		return errors.New("not a server reply")
	case string(resp[24:32]) != string(req[40:48]):
		return errors.New("reply does not match request")
	case resp[0]>>6 == 3:
		return errors.New("server clock not synchronized")
	case resp[1] == 0 || resp[1] > 15:
		return errors.New("invalid stratum")
	case binary.BigEndian.Uint64(resp[32:]) == 0 || binary.BigEndian.Uint64(resp[40:]) == 0:
		return errors.New("missing timestamp")
	}
	return nil
}

// QueryAny returns the first successful measurement.
func QueryAny(ctx context.Context, servers []string) (Sync, error) {
	var errs []error
	for _, s := range servers {
		r, err := Query(ctx, s)
		if err == nil {
			return r, nil
		}
		errs = append(errs, err)
	}
	return Sync{}, errors.Join(errs...)
}
