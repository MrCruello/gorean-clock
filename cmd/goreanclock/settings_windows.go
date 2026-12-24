package main

import (
	"strconv"
	"strings"
	"syscall"

	"github.com/lxn/win"

	"goreanclock/internal/geo"
)

const (
	idAuto = 200 + iota
	idCity
	idLongitude
	idZone
	idServer
	idOffset
)

// settings is the open settings window, or zero.
var settings win.HWND

var settingsProc = syscall.NewCallback(func(h win.HWND, msg uint32, wp, lp uintptr) uintptr {
	switch msg {
	case win.WM_COMMAND:
		switch int32(wp & 0xffff) {
		case win.IDOK:
			if applySettings(h) {
				closeSettings(h)
			}
			return 0
		case win.IDCANCEL:
			closeSettings(h)
			return 0
		case idAuto:
			enableManual(h)
			return 0
		}
	case win.WM_CLOSE:
		closeSettings(h)
		return 0
	}
	return win.DefWindowProc(h, msg, wp, lp)
})

func closeSettings(h win.HWND) {
	// The main window must be enabled first, or Windows activates another program.
	win.EnableWindow(ui.hwnd, true)
	win.DestroyWindow(h)
	settings = 0
	win.SetForegroundWindow(ui.hwnd)
}

func isAuto(h win.HWND) bool {
	return win.SendMessage(win.GetDlgItem(h, idAuto), win.BM_GETCHECK, 0, 0) == win.BST_CHECKED
}

func enableManual(h win.HWND) {
	for _, id := range []int32{idCity, idLongitude, idZone} {
		win.EnableWindow(win.GetDlgItem(h, id), !isAuto(h))
	}
}

func openSettings() {
	if settings != 0 {
		win.SetForegroundWindow(settings)
		return
	}
	t, cfg := ui.t(), ui.cfg
	h := centered("GoreanClockSettings", t.title, win.WS_POPUP|win.WS_CAPTION|win.WS_SYSMENU, 560, 330, ui.hwnd)
	settings = h
	f := ui.fonts.label
	auto := control(h, "BUTTON", t.autoLoc, win.WS_TABSTOP|win.BS_AUTOCHECKBOX, 0, idAuto, 20, 16, 520, 24, f)
	if !cfg.ManualLocation {
		win.SendMessage(auto, win.BM_SETCHECK, win.BST_CHECKED, 0)
	}
	control(h, "STATIC", t.hint, 0, 0, 0, 20, 42, 520, 36, f)

	loc, ok := ui.place() // starts from the detected place
	lon := ""
	if ok {
		lon = ui.decimal("%g", loc.Longitude)
	}
	for i, row := range []struct {
		id          int32
		label, text string
	}{
		{idCity, t.city, loc.Name}, {idLongitude, t.longitude, lon}, {idZone, t.zone, loc.Zone},
		{idServer, t.server, cfg.NTPServer}, {idOffset, t.offset, strconv.Itoa(cfg.YearOffset)},
	} {
		y := 88 + int32(i)*36
		control(h, "STATIC", row.label, 0, 0, 0, 20, y+4, 330, 22, f)
		control(h, "EDIT", row.text, win.WS_TABSTOP|win.ES_AUTOHSCROLL, win.WS_EX_CLIENTEDGE, row.id, 355, y, 185, 26, f)
	}
	control(h, "BUTTON", t.ok, win.WS_TABSTOP|win.BS_DEFPUSHBUTTON, 0, win.IDOK, 330, 284, 100, 30, f)
	control(h, "BUTTON", t.cancel, win.WS_TABSTOP, 0, win.IDCANCEL, 440, 284, 100, 30, f)
	enableManual(h)
	win.EnableWindow(ui.hwnd, false)
	win.ShowWindow(h, win.SW_SHOW)
	win.SetFocus(auto)
}

// applySettings validates and stores the form; it reports success.
func applySettings(h win.HWND) bool {
	t, cfg := ui.t(), ui.cfg
	field := func(id int32) string { return strings.TrimSpace(getText(win.GetDlgItem(h, id))) }
	reject := func(id int32, msg string) bool {
		win.MessageBox(h, u16(msg), u16(t.title), win.MB_OK|win.MB_ICONWARNING)
		win.SetFocus(win.GetDlgItem(h, id))
		return false
	}
	cfg.ManualLocation = !isAuto(h)
	if cfg.ManualLocation {
		lon, err := strconv.ParseFloat(strings.Replace(field(idLongitude), ",", ".", 1), 64)
		if err != nil || !(lon >= -180 && lon <= 180) {
			return reject(idLongitude, t.badLongitude)
		}
		zone := field(idZone)
		if zone != "" && !geo.ValidZone(zone) {
			return reject(idZone, t.badZone)
		}
		cfg.Manual = geo.Location{Name: field(idCity), Longitude: lon, Zone: zone}
	}
	offset, err := strconv.Atoi(field(idOffset))
	if err != nil || offset < 0 || offset > 99999 {
		return reject(idOffset, t.badOffset)
	}
	cfg.YearOffset, cfg.NTPServer = offset, field(idServer)
	ui.cfg = cfg
	ui.save()
	ui.refresh()
	ui.update()
	return true
}
