package ntp

import (
	"context"
	"encoding/binary"
	"net"
	"testing"
	"time"
)

func put(b []byte, t time.Time) {
	binary.BigEndian.PutUint32(b, uint32(t.Unix()+unixToNTP))
	binary.BigEndian.PutUint32(b[4:], uint32(uint64(t.Nanosecond())<<32/1e9))
}

// fake starts a server whose clock is ahead by skew; alter edits the reply,
// and returning nil drops it.
func fake(t *testing.T, skew time.Duration, alter func([]byte) []byte) string {
	pc, err := net.ListenPacket("udp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { pc.Close() })
	go func() {
		buf := make([]byte, 100)
		for {
			_, addr, err := pc.ReadFrom(buf)
			if err != nil {
				return
			}
			r := make([]byte, 48)
			r[0], r[1] = 4<<3|4, 2
			copy(r[24:32], buf[40:48])
			put(r[32:], time.Now().Add(skew))
			put(r[40:], time.Now().Add(skew))
			if alter != nil {
				r = alter(r)
			}
			if r != nil {
				pc.WriteTo(r, addr)
			}
		}
	}()
	return pc.LocalAddr().String()
}

func TestQuery(t *testing.T) {
	for _, skew := range []time.Duration{0, 90 * time.Second, -48 * time.Hour, 12 * 365 * 24 * time.Hour} {
		s, err := Query(context.Background(), fake(t, skew, nil))
		if err != nil {
			t.Fatal(err)
		}
		if d := (s.Offset - skew).Abs(); d > 100*time.Millisecond {
			t.Errorf("skew %v: offset %v", skew, s.Offset)
		}
		if d := s.Now().Sub(time.Now().Add(skew)).Abs(); d > 100*time.Millisecond {
			t.Errorf("skew %v: Now is off by %v", skew, d)
		}
	}
}

func TestRejects(t *testing.T) {
	for name, alter := range map[string]func([]byte) []byte{
		"short":         func(b []byte) []byte { return b[:20] },
		"unsynced":      func(b []byte) []byte { b[0] |= 3 << 6; return b },
		"kiss of death": func(b []byte) []byte { b[1] = 0; return b },
		"spoofed":       func(b []byte) []byte { b[24] ^= 1; return b },
		"client mode":   func(b []byte) []byte { b[0] = 4<<3 | 3; return b },
		"no timestamp":  func(b []byte) []byte { clear(b[40:]); return b },
	} {
		if _, err := Query(context.Background(), fake(t, 0, alter)); err == nil {
			t.Errorf("%s: accepted", name)
		}
	}
}

func TestFallbackAfterTimeout(t *testing.T) {
	timeout = 300 * time.Millisecond
	silent := fake(t, 0, func([]byte) []byte { return nil })
	good := fake(t, time.Hour, nil)
	s, err := QueryAny(context.Background(), []string{silent, good})
	if err != nil || s.Server != good {
		t.Fatalf("%+v %v", s, err)
	}
	if _, err := QueryAny(context.Background(), []string{silent}); err == nil {
		t.Fatal("expected an error")
	}
}
