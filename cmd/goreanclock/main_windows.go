// Command goreanclock shows local and universal time in the Gorean calendar.
package main

import (
	"os"
	"runtime"
	"slices"
	"sync"
	"syscall"
	_ "time/tzdata" // Windows has no IANA time zone database
	"unsafe"

	"github.com/lxn/win"
	"golang.org/x/sys/windows"

	"goreanclock/internal/config"
	"goreanclock/internal/gorean"
)

const (
	className = "GoreanClockMain"
	iconID    = 1

	msgPost = win.WM_APP + iota
	msgTray
	msgShow

	idMode = 100 + iota
	idLang
	idRefresh
	idSettings
	idOpen
	idStartup
	idQuit
)

const (
	colBack   = win.COLORREF(0x2A231D) // colours are 0xBBGGRR
	colPanel  = win.COLORREF(0x3A3128)
	colText   = win.COLORREF(0xDCE8F0)
	colMuted  = win.COLORREF(0xB4AA9C)
	colAccent = win.COLORREF(0x5CA0E6)
)

type window struct {
	state
	hwnd    win.HWND
	icon    win.HICON
	buttons [4]win.HWND
	fonts   struct{ title, label, number, date win.HFONT }
	back    win.HBRUSH
	card    win.HBRUSH
	shown   view
	tray    bool
	tip     string

	mu    sync.Mutex
	queue []func()
}

var ui window

const sizeMinimized = 1 // SIZE_MINIMIZED, missing from lxn/win

var taskbarCreated uint32

func windowsExe() (string, error) { return os.Executable() }

func warn(prefix string, err error) {
	win.MessageBox(ui.hwnd, u16(prefix+err.Error()), u16(ui.t().title), win.MB_OK|win.MB_ICONWARNING)
}

func main() {
	runtime.LockOSThread()

	// One instance only: a second start shows the first one.
	if _, err := windows.CreateMutex(nil, false, u16("GoreanClock.Instance")); err == windows.ERROR_ALREADY_EXISTS {
		if h := win.FindWindow(u16(className), nil); h != 0 {
			win.SetForegroundWindow(h)
			win.PostMessage(h, msgShow, 0, 0)
		}
		return
	}
	hidden := slices.Contains(os.Args[1:], trayArg)

	icc := win.INITCOMMONCONTROLSEX{DwICC: win.ICC_STANDARD_CLASSES}
	icc.DwSize = uint32(unsafe.Sizeof(icc))
	win.InitCommonControlsEx(&icc)
	dc := win.GetDC(0)
	dpi = win.GetDeviceCaps(dc, win.LOGPIXELSX)
	win.ReleaseDC(0, dc)

	path, loadErr := config.Path()
	cfg := config.Default()
	if loadErr == nil {
		cfg, loadErr = config.Load(path)
	}
	if allTexts[cfg.Language] == nil {
		cfg.Language = systemLanguage()
	}
	ui.cfg, ui.cfgPath, ui.onError = cfg, path, warn
	ui.post = func(f func()) {
		ui.mu.Lock()
		ui.queue = append(ui.queue, f)
		ui.mu.Unlock()
		win.PostMessage(ui.hwnd, msgPost, 0, 0)
	}

	ui.fonts.title = font("Segoe UI", 13, win.FW_BOLD)
	ui.fonts.label = font("Segoe UI", 14, win.FW_NORMAL)
	ui.fonts.number = font("Georgia", 58, win.FW_NORMAL)
	ui.fonts.date = font("Georgia", 20, win.FW_NORMAL)
	ui.back = brush(colBack)
	ui.card = brush(colPanel)
	ui.icon = win.LoadIcon(win.GetModuleHandle(nil), win.MAKEINTRESOURCE(iconID))

	taskbarCreated = win.RegisterWindowMessage(u16("TaskbarCreated"))
	registerClass(className, mainProc, ui.icon, 0)
	registerClass("GoreanClockSettings", settingsProc, ui.icon, win.HBRUSH(win.COLOR_BTNFACE+1))
	ui.hwnd = centered(className, ui.t().title, win.WS_CAPTION|win.WS_SYSMENU|win.WS_MINIMIZEBOX|win.WS_CLIPCHILDREN, 780, 416, 0)
	for i := range ui.buttons {
		ui.buttons[i] = control(ui.hwnd, "BUTTON", "", win.WS_TABSTOP, 0, idMode+int32(i), 20+int32(i)*188, 368, 176, 32, ui.fonts.label)
	}
	if loadErr != nil {
		warn(ui.t().loadFailed, loadErr)
	}
	ui.relabel()
	ui.poll()
	ui.addTray()
	ui.update()
	// Without a tray icon a hidden window could not be reached.
	if !hidden || !ui.tray {
		win.ShowWindow(ui.hwnd, win.SW_SHOW)
	}
	win.SetTimer(ui.hwnd, 1, 150, 0)

	var m win.MSG
	for win.GetMessage(&m, 0, 0, 0) > 0 {
		if settings != 0 && win.IsDialogMessage(settings, &m) || win.IsDialogMessage(ui.hwnd, &m) {
			continue
		}
		win.TranslateMessage(&m)
		win.DispatchMessage(&m)
	}
}

func systemLanguage() gorean.Lang {
	const langFrench = 0x0c
	id, _, _ := windows.NewLazySystemDLL("kernel32.dll").NewProc("GetUserDefaultUILanguage").Call()
	if id&0x3ff == langFrench {
		return gorean.French
	}
	return gorean.English
}

func brush(c win.COLORREF) win.HBRUSH {
	return win.CreateBrushIndirect(&win.LOGBRUSH{LbStyle: win.BS_SOLID, LbColor: c})
}

var mainProc = syscall.NewCallback(func(h win.HWND, msg uint32, wp, lp uintptr) uintptr {
	switch msg {
	case msgPost:
		ui.mu.Lock()
		q := ui.queue
		ui.queue = nil
		ui.mu.Unlock()
		for _, f := range q {
			f()
		}
		ui.update()
		return 0
	case msgShow:
		ui.show()
		return 0
	case msgTray:
		switch uint32(lp) {
		case win.WM_LBUTTONUP:
			ui.show()
		case win.WM_RBUTTONUP:
			ui.trayMenu()
		}
		return 0
	case win.WM_TIMER:
		ui.poll()
		ui.update()
		return 0
	case win.WM_COMMAND:
		ui.command(int32(wp & 0xffff))
		return 0
	case win.WM_SIZE:
		if wp == sizeMinimized && ui.tray {
			win.ShowWindow(h, win.SW_HIDE)
		}
		return 0
	case win.WM_SETFOCUS:
		win.SetFocus(ui.buttons[0])
		return 0
	case win.WM_ERASEBKGND:
		return 1
	case win.WM_CTLCOLORBTN:
		return uintptr(ui.back)
	case win.WM_PAINT:
		ui.paint()
		return 0
	case win.WM_CLOSE:
		win.DestroyWindow(h)
		return 0
	case win.WM_DESTROY:
		ui.removeTray()
		win.PostQuitMessage(0)
		return 0
	case taskbarCreated: // Explorer restarted and lost our icon
		if taskbarCreated != 0 {
			ui.addTray()
		}
		return 0
	}
	return win.DefWindowProc(h, msg, wp, lp)
})

func (u *window) show() {
	win.ShowWindow(u.hwnd, win.SW_RESTORE)
	win.SetForegroundWindow(u.hwnd)
	if settings != 0 {
		win.SetForegroundWindow(settings)
	}
}

func (u *window) command(id int32) {
	switch id {
	case idMode:
		u.cfg.SunTime = !u.cfg.SunTime
		u.save()
	case idLang:
		if u.cfg.Language == gorean.French {
			u.cfg.Language = gorean.English
		} else {
			u.cfg.Language = gorean.French
		}
		u.save()
		u.relabel()
	case idRefresh:
		u.refresh()
	case idSettings:
		openSettings()
	case idOpen:
		u.show()
	case idStartup:
		if err := setStartsWithWindows(!startsWithWindows()); err != nil {
			warn(u.t().startupFailed, err)
		}
	case idQuit:
		win.DestroyWindow(u.hwnd)
		return
	}
	u.update()
}

// relabel sets the texts that only change with the language or the mode.
func (u *window) relabel() {
	t := u.t()
	setText(u.hwnd, t.title)
	mode := t.showSun
	if u.shown.sun {
		mode = t.showZone
	}
	for i, s := range []string{mode, t.otherLang, t.refresh, t.settings} {
		setText(u.buttons[i], s)
	}
}

// update recomputes the display and redraws what changed.
func (u *window) update() {
	old := u.shown
	u.shown = u.view()
	if u.shown == old {
		return
	}
	if u.shown.sun != old.sun {
		u.relabel()
	}
	if u.shown.canSun != old.canSun || old == (view{}) {
		win.EnableWindow(u.buttons[0], u.shown.canSun)
	}
	win.InvalidateRect(u.hwnd, nil, false)
	u.updateTip()
}
