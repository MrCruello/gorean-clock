package main

import (
	"syscall"
	"unsafe"

	"github.com/lxn/win"
	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

func u16(s string) *uint16 {
	p, err := syscall.UTF16PtrFromString(s)
	if err != nil { // the string contains NUL
		p, _ = syscall.UTF16PtrFromString("?")
	}
	return p
}

var dpi int32 = 96

func px(n int32) int32 { return n * dpi / 96 }

func font(face string, size, weight int32) win.HFONT {
	lf := win.LOGFONT{LfHeight: -px(size), LfWeight: weight, LfCharSet: win.DEFAULT_CHARSET, LfQuality: win.CLEARTYPE_QUALITY}
	copy(lf.LfFaceName[:], windows.StringToUTF16(face))
	return win.CreateFontIndirect(&lf)
}

func setText(h win.HWND, s string) {
	win.SendMessage(h, win.WM_SETTEXT, 0, uintptr(unsafe.Pointer(u16(s))))
}

func getText(h win.HWND) string {
	buf := make([]uint16, 512)
	win.SendMessage(h, win.WM_GETTEXT, uintptr(len(buf)), uintptr(unsafe.Pointer(&buf[0])))
	return windows.UTF16ToString(buf)
}

func control(parent win.HWND, class, text string, style uint32, ex uint32, id int32, x, y, w, h int32, f win.HFONT) win.HWND {
	c := win.CreateWindowEx(ex, u16(class), u16(text), win.WS_CHILD|win.WS_VISIBLE|style,
		px(x), px(y), px(w), px(h), parent, win.HMENU(id), win.GetModuleHandle(nil), nil)
	win.SendMessage(c, win.WM_SETFONT, uintptr(f), 1)
	return c
}

func registerClass(name string, proc uintptr, icon win.HICON, brush win.HBRUSH) {
	wc := win.WNDCLASSEX{
		LpfnWndProc: proc, HInstance: win.GetModuleHandle(nil), HIcon: icon, HIconSm: icon,
		HCursor: win.LoadCursor(0, win.MAKEINTRESOURCE(win.IDC_ARROW)), HbrBackground: brush, LpszClassName: u16(name),
	}
	wc.CbSize = uint32(unsafe.Sizeof(wc))
	win.RegisterClassEx(&wc)
}

// centered creates a hidden, fixed-size window in the middle of the screen.
func centered(class, title string, style uint32, w, h int32, owner win.HWND) win.HWND {
	r := win.RECT{Right: px(w), Bottom: px(h)}
	win.AdjustWindowRect(&r, style, false)
	w, h = r.Right-r.Left, r.Bottom-r.Top
	return win.CreateWindowEx(win.WS_EX_CONTROLPARENT, u16(class), u16(title), style,
		(win.GetSystemMetrics(win.SM_CXSCREEN)-w)/2, (win.GetSystemMetrics(win.SM_CYSCREEN)-h)/2,
		w, h, owner, 0, win.GetModuleHandle(nil), nil)
}

const (
	runKey  = `Software\Microsoft\Windows\CurrentVersion\Run`
	runName = "GoreanClock"
	trayArg = "--tray"
)

func startupCommand() (string, error) {
	exe, err := windowsExe()
	return `"` + exe + `" ` + trayArg, err
}

// startsWithWindows reports whether this copy of the program is registered.
func startsWithWindows() bool {
	k, err := registry.OpenKey(registry.CURRENT_USER, runKey, registry.QUERY_VALUE)
	if err != nil {
		return false
	}
	defer k.Close()
	v, _, err := k.GetStringValue(runName)
	cmd, exeErr := startupCommand()
	return err == nil && exeErr == nil && v == cmd
}

func setStartsWithWindows(on bool) error {
	k, _, err := registry.CreateKey(registry.CURRENT_USER, runKey, registry.SET_VALUE)
	if err != nil {
		return err
	}
	defer k.Close()
	if !on {
		return k.DeleteValue(runName)
	}
	cmd, err := startupCommand()
	if err != nil {
		return err
	}
	return k.SetStringValue(runName, cmd)
}
