package main

import "github.com/lxn/win"

func (u *window) paint() {
	var ps win.PAINTSTRUCT
	screen := win.BeginPaint(u.hwnd, &ps)
	defer win.EndPaint(u.hwnd, &ps)
	var r win.RECT
	win.GetClientRect(u.hwnd, &r)

	// Drawing off screen avoids flicker.
	dc := win.CreateCompatibleDC(screen)
	bmp := win.CreateCompatibleBitmap(screen, r.Right, r.Bottom)
	oldBmp := win.SelectObject(dc, win.HGDIOBJ(bmp))
	oldFont := win.SelectObject(dc, win.HGDIOBJ(u.fonts.label))
	oldBrush := win.SelectObject(dc, win.HGDIOBJ(u.back))
	oldPen := win.SelectObject(dc, win.GetStockObject(win.NULL_PEN))
	win.SetBkMode(dc, win.TRANSPARENT)

	win.Rectangle_(dc, 0, 0, r.Right+1, r.Bottom+1)
	u.paintPanel(dc, 20, u.shown.local)
	u.paintPanel(dc, 396, u.shown.universal)
	for i, s := range u.shown.status {
		text(dc, u.fonts.label, colMuted, s, 24, 308+int32(i)*24, 736, 22, win.DT_LEFT)
	}

	win.BitBlt(screen, 0, 0, r.Right, r.Bottom, dc, 0, 0, win.SRCCOPY)
	win.SelectObject(dc, oldPen)
	win.SelectObject(dc, oldBrush)
	win.SelectObject(dc, oldFont)
	win.SelectObject(dc, oldBmp)
	win.DeleteObject(win.HGDIOBJ(bmp))
	win.DeleteDC(dc)
}

func (u *window) paintPanel(dc win.HDC, x int32, p panel) {
	const w = 364
	win.SelectObject(dc, win.HGDIOBJ(u.card))
	win.RoundRect(dc, px(x), px(20), px(x+w), px(294), px(12), px(12))
	text(dc, u.fonts.title, colAccent, p.title, x, 34, w, 20, win.DT_CENTER)
	text(dc, u.fonts.label, colMuted, p.source, x, 54, w, 20, win.DT_CENTER)
	for i, c := range [][2]string{{p.ahn, "Ahn"}, {p.ehn, "Ehn"}, {p.ihn, "Ihn"}} {
		cx := x + 32 + int32(i)*100
		text(dc, u.fonts.number, colText, c[0], cx, 78, 100, 70, win.DT_CENTER)
		text(dc, u.fonts.label, colAccent, c[1], cx, 148, 100, 20, win.DT_CENTER)
	}
	for i, s := range []string{p.day, p.period, p.year} {
		text(dc, u.fonts.date, colText, s, x, 178+int32(i)*27, w, 27, win.DT_CENTER)
	}
	text(dc, u.fonts.label, colMuted, p.earth, x, 266, w, 20, win.DT_CENTER)
}

func text(dc win.HDC, f win.HFONT, c win.COLORREF, s string, x, y, w, h int32, align uint32) {
	win.SelectObject(dc, win.HGDIOBJ(f))
	win.SetTextColor(dc, c)
	r := win.RECT{Left: px(x), Top: px(y), Right: px(x + w), Bottom: px(y + h)}
	win.DrawTextEx(dc, u16(s), -1, &r, align|win.DT_SINGLELINE|win.DT_VCENTER|win.DT_NOPREFIX|win.DT_END_ELLIPSIS, nil)
}
