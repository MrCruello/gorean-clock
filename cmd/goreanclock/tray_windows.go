package main

import (
	"unsafe"

	"github.com/lxn/win"
	"golang.org/x/sys/windows"
)

func (u *window) notify(op uint32) bool {
	n := win.NOTIFYICONDATA{HWnd: u.hwnd, UID: 1, UFlags: win.NIF_ICON | win.NIF_MESSAGE | win.NIF_TIP,
		UCallbackMessage: msgTray, HIcon: u.icon}
	n.CbSize = uint32(unsafe.Sizeof(n))
	tip := windows.StringToUTF16(u.tip)
	copy(n.SzTip[:len(n.SzTip)-1], tip)
	return win.Shell_NotifyIcon(op, &n)
}

func (u *window) addTray() { u.tray = u.notify(win.NIM_ADD) }

func (u *window) removeTray() {
	if u.tray {
		u.notify(win.NIM_DELETE)
	}
}

func (u *window) updateTip() {
	l := u.shown.local
	tip := l.ahn + " Ahn " + l.ehn + " Ehn\n" + l.day + " " + l.period
	if tip == u.tip {
		return
	}
	u.tip = tip
	if u.tray {
		u.notify(win.NIM_MODIFY)
	} else {
		u.addTray() // Explorer may not have been ready at startup
	}
}

func (u *window) trayMenu() {
	t := u.t()
	menu := win.CreatePopupMenu()
	defer win.DestroyMenu(menu)
	for i, it := range []struct {
		id      uint32
		text    string
		checked bool
	}{{idOpen, t.open, false}, {idStartup, t.startup, startsWithWindows()}, {idQuit, t.quit, false}} {
		mi := win.MENUITEMINFO{FMask: win.MIIM_ID | win.MIIM_STRING | win.MIIM_STATE, WID: it.id, DwTypeData: u16(it.text)}
		if it.checked {
			mi.FState = win.MFS_CHECKED
		}
		mi.CbSize = uint32(unsafe.Sizeof(mi))
		win.InsertMenuItem(menu, uint32(i), true, &mi)
	}
	var p win.POINT
	win.GetCursorPos(&p)
	win.SetForegroundWindow(u.hwnd) // otherwise the menu stays open on outside clicks
	win.TrackPopupMenu(menu, win.TPM_RIGHTBUTTON, p.X, p.Y, 0, u.hwnd, nil)
	win.PostMessage(u.hwnd, win.WM_NULL, 0, 0)
}
