//go:build windows

package main

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"syscall"
	"unsafe"
)

// Eigenes Fenster ohne die schwarze Windows-Titelleiste: ein normales Win32-Fenster, dessen Inhalt WebView2 zeichnet
// (gehoert zu Windows, dieselbe Technik wie Edge). Verschieben, Groesse aendern, Minimieren, Maximieren und
// Schliessen steuert die Oberflaeche ueber kurze Nachrichten (siehe "Eigenes Fenster" in ui/index.html).
//
// Klappt irgendetwas nicht (kein WebView2, zu alt, abgestuerzt), oeffnet openWindow das bisherige App-Fenster.

var (
	user32w                                   = syscall.NewLazyDLL("user32.dll")
	procRegisterClassEx                       = user32w.NewProc("RegisterClassExW")
	procCreateWindowEx                        = user32w.NewProc("CreateWindowExW")
	procDefWindowProc                         = user32w.NewProc("DefWindowProcW")
	procGetMessage                            = user32w.NewProc("GetMessageW")
	procTranslateMessage                      = user32w.NewProc("TranslateMessage")
	procDispatchMessage                       = user32w.NewProc("DispatchMessageW")
	procPostQuitMessage                       = user32w.NewProc("PostQuitMessage")
	procDestroyWindow                         = user32w.NewProc("DestroyWindow")
	procShowWindow                            = user32w.NewProc("ShowWindow")
	procSetWindowPos                          = user32w.NewProc("SetWindowPos")
	procGetClientRect                         = user32w.NewProc("GetClientRect")
	procGetWindowPlacement                    = user32w.NewProc("GetWindowPlacement")
	procSetWindowPlacement                    = user32w.NewProc("SetWindowPlacement")
	procIsZoomed                              = user32w.NewProc("IsZoomed")
	procGetCursorPos = user32w.NewProc("GetCursorPos")
	procReleaseCapture                        = user32w.NewProc("ReleaseCapture")
	procPostMessage                           = user32w.NewProc("PostMessageW")
	procGetDpiForWindow                       = user32w.NewProc("GetDpiForWindow")
	procGetDpiForSystem                       = user32w.NewProc("GetDpiForSystem")
	procGetSystemMetricsForDpi                = user32w.NewProc("GetSystemMetricsForDpi")
	procGetSystemMetricsW                     = user32w.NewProc("GetSystemMetrics")
	procSetDpiAwarenessContext                = user32w.NewProc("SetProcessDpiAwarenessContext")
	procMonitorFromRect                       = user32w.NewProc("MonitorFromRect")
	procMonitorFromWindow                     = user32w.NewProc("MonitorFromWindow")
	procGetMonitorInfo                        = user32w.NewProc("GetMonitorInfoW")
	procSetWindowLongPtr                      = user32w.NewProc("SetWindowLongPtrW")
	procGetWindowLongPtr                      = user32w.NewProc("GetWindowLongPtrW")
	procLoadImage                             = user32w.NewProc("LoadImageW")
	procLoadCursor                            = user32w.NewProc("LoadCursorW")
	procSendMessage                           = user32w.NewProc("SendMessageW")
	procSetTimer                              = user32w.NewProc("SetTimer")
	procKillTimer                             = user32w.NewProc("KillTimer")
	procSetForegroundWindow                   = user32w.NewProc("SetForegroundWindow")
	procDwmSetWindowAttribute                 = syscall.NewLazyDLL("dwmapi.dll").NewProc("DwmSetWindowAttribute")
	procIsIconic                              = user32w.NewProc("IsIconic")
	procCreateSolidBrush                      = syscall.NewLazyDLL("gdi32.dll").NewProc("CreateSolidBrush")
	procGetModuleHandle                       = syscall.NewLazyDLL("kernel32.dll").NewProc("GetModuleHandleW")
	procCoTaskMemAlloc                        = ole32.NewProc("CoTaskMemAlloc")
	procCoTaskMemFree                         = ole32.NewProc("CoTaskMemFree")
	iidIUnknown                               = comGUID{0, 0, 0, [8]byte{0xC0, 0, 0, 0, 0, 0, 0, 0x46}}
	iidIAgileObject                           = comGUID{0x94ea2b94, 0xe9cc, 0x49e0, [8]byte{0xc0, 0xff, 0xee, 0x64, 0xca, 0x8f, 0x5b, 0x90}}
	iidICoreWebView2EnvironmentOptions        = comGUID{0x2fde08a8, 0x1e9a, 0x4766, [8]byte{0x8c, 0x05, 0x95, 0xa9, 0xce, 0xb9, 0xd1, 0xc5}}
	iidICoreWebView2Controller2               = comGUID{0xc979903e, 0xd4ca, 0x4228, [8]byte{0x92, 0xeb, 0x47, 0xee, 0x3f, 0xa9, 0x6e, 0xab}}
	webviewClientState                        = `Microsoft\EdgeUpdate\ClientState\{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}`
	ownWindowBackground                uint32 = 0x0b0b0c
)

type winRect struct{ l, t, r, b int32 }

func (r winRect) w() int32 { return r.r - r.l }
func (r winRect) h() int32 { return r.b - r.t }

type winPoint struct{ x, y int32 }

type winPlacement struct {
	length, flags, show uint32
	min, max            winPoint
	normal              winRect
}

type winMonitor struct {
	size         uint32
	monitor, wrk winRect
	flags        uint32
}

type winMinMax struct{ reserved, maxSize, maxPos, minTrack, maxTrack winPoint }

type winMsg struct {
	hwnd    uintptr
	message uint32
	wParam  uintptr
	lParam  uintptr
	time    uint32
	pt      winPoint
	private uint32
}

type winClass struct {
	size, style                        uint32
	proc                               uintptr
	clsExtra, wndExtra                 int32
	instance, icon, cursor, background uintptr
	menu, name                         *uint16
	iconSm                             uintptr
}

const (
	wmDestroy       = 0x0002
	wmMove          = 0x0003
	wmSize          = 0x0005
	wmSetFocus      = 0x0007
	wmClose         = 0x0010
	wmGetMinMaxInfo = 0x0024
	wmSetIcon       = 0x0080
	wmNcCalcSize    = 0x0083
	wmNcLButtonDown = 0x00A1
	wmTimer         = 0x0113
	wmDpiChanged    = 0x02E0

	wsOverlapped = 0x00CF0000 // WS_OVERLAPPEDWINDOW: Schatten, Einrasten und Animationen wie bei jedem Fenster
	wsClipChild  = 0x02000000

	swShow, swMaximize, swMinimize, swRestore = 5, 3, 6, 9
	swpFrame                                  = 0x0020 | 0x0004 // FRAMECHANGED, NOZORDER
	createTimer                               = 1
)

// ---------- COM-Rueckrufe ----------

// comHandler ist ein kleines COM-Objekt mit einer Methode (Invoke), wie es WebView2 fuer Ereignisse braucht.
type comHandler struct {
	vtbl *[4]uintptr
	fn   func(a, b uintptr)
	iid  comGUID
}

var (
	comKeep     []*comHandler // solange Windows die Zeiger kennt, darf Go sie nicht aufraeumen
	comKeepMu   sync.Mutex
	handlerVtbl = [4]uintptr{
		syscall.NewCallback(func(this unsafe.Pointer, iid *comGUID, out *unsafe.Pointer) uintptr {
			h := (*comHandler)(this)
			if h.iid == (comGUID{}) && iid.d4 != iidIUnknown.d4 && *iid != iidIAgileObject {
				h.iid = *iid // die eigene Rueckruf-Schnittstelle; Windows-eigene (IMarshal ...) gibt es hier nicht
			}
			if *iid == iidIUnknown || *iid == h.iid {
				*out = this
				return 0
			}
			*out = nil
			return 0x80004002 // E_NOINTERFACE
		}),
		syscall.NewCallback(func(this unsafe.Pointer) uintptr { return 2 }),
		syscall.NewCallback(func(this unsafe.Pointer) uintptr { return 1 }),
		syscall.NewCallback(func(this unsafe.Pointer, a, b uintptr) uintptr {
			(*comHandler)(this).fn(a, b)
			return 0
		}),
	}
)

func newHandler(fn func(a, b uintptr)) uintptr {
	h := &comHandler{vtbl: &handlerVtbl, fn: fn}
	comKeepMu.Lock()
	comKeep = append(comKeep, h)
	comKeepMu.Unlock()
	return uintptr(unsafe.Pointer(h))
}

// envOptions: Einstellungen fuer WebView2 - nur die Mindestversion, alles andere bleibt Standard.
type envOptions struct{ vtbl *[11]uintptr }

func coString(s string) *uint16 {
	u, _ := syscall.UTF16FromString(s)
	p, _, _ := procCoTaskMemAlloc.Call(uintptr(len(u) * 2))
	if p == 0 {
		return nil
	}
	dst := *(**uint16)(unsafe.Pointer(&p))
	copy(unsafe.Slice(dst, len(u)), u)
	return dst
}

var (
	optGetEmpty = syscall.NewCallback(func(this unsafe.Pointer, out **uint16) uintptr { *out = nil; return 0 })
	optPut      = syscall.NewCallback(func(this unsafe.Pointer, v uintptr) uintptr { return 0 })
	optVtbl     = [11]uintptr{syscall.NewCallback(func(this unsafe.Pointer, iid *comGUID, out *unsafe.Pointer) uintptr {
		if *iid == iidIUnknown || *iid == iidICoreWebView2EnvironmentOptions {
			*out = this
			return 0
		}
		*out = nil // neuere Einstellungen (Options2 ...) gibt es hier nicht
		return 0x80004002
	}), handlerVtbl[1], handlerVtbl[2],
		optGetEmpty, optPut, // AdditionalBrowserArguments
		optGetEmpty, optPut, // Language
		syscall.NewCallback(func(this unsafe.Pointer, out **uint16) uintptr { *out = coString("100.0.1185.0"); return 0 }), optPut,
		syscall.NewCallback(func(this unsafe.Pointer, out *int32) uintptr { *out = 0; return 0 }), optPut, // Windows-Konto nicht benutzen
	}
	theEnvOptions = &envOptions{vtbl: &optVtbl}
)

// takeString liest einen von WebView2 gelieferten Text (Funktion idx von obj) und gibt den Speicher frei.
func takeString(obj unsafe.Pointer, idx int) string {
	var p *uint16
	if hr := comCall(obj, idx, uintptr(unsafe.Pointer(&p))); hr != 0 || p == nil {
		return ""
	}
	n := 0
	for *(*uint16)(unsafe.Add(unsafe.Pointer(p), n*2)) != 0 {
		n++
	}
	s := syscall.UTF16ToString(unsafe.Slice(p, n))
	procCoTaskMemFree.Call(uintptr(unsafe.Pointer(p)))
	return s
}

func ptr(a uintptr) unsafe.Pointer { return *(*unsafe.Pointer)(unsafe.Pointer(&a)) }

// ---------- WebView2 finden ----------

func regString(root syscall.Handle, path, name string) string {
	var k syscall.Handle
	if syscall.RegOpenKeyEx(root, wstr(path), 0, syscall.KEY_READ, &k) != nil {
		return ""
	}
	defer syscall.RegCloseKey(k)
	buf := make([]uint16, 512)
	n := uint32(len(buf) * 2)
	if syscall.RegQueryValueEx(k, wstr(name), nil, nil, (*byte)(unsafe.Pointer(&buf[0])), &n) != nil {
		return ""
	}
	return syscall.UTF16ToString(buf)
}

// webviewDLL: die von Windows/Edge installierte Laufzeit ("" = keine da).
func webviewDLL() string {
	var dirs []string
	for _, k := range []struct {
		root syscall.Handle
		path string
	}{{syscall.HKEY_LOCAL_MACHINE, `SOFTWARE\WOW6432Node\`}, {syscall.HKEY_LOCAL_MACHINE, `SOFTWARE\`}, {syscall.HKEY_CURRENT_USER, `SOFTWARE\`}} {
		if d := regString(k.root, k.path+webviewClientState, "EBWebView"); d != "" {
			dirs = append(dirs, d)
		}
	}
	for _, d := range dirs {
		p := filepath.Join(d, "EBWebView", "x64", "EmbeddedBrowserWebView.dll")
		if filepath.IsAbs(p) && exists(p) {
			return p
		}
	}
	return ""
}

// ---------- Fenster ----------

type ownWindow struct {
	hwnd       uintptr
	url        string // Adresse der Oberflaeche (nur die darf das Fenster steuern)
	base       string
	controller unsafe.Pointer
	view       unsafe.Pointer
	ready      chan bool
	once       sync.Once
	full       bool
	before     winPlacement
	fallback   bool
}

var theWindow *ownWindow

type windowState struct {
	L, T, R, B int32
	Max        bool
}

func windowFile(name string) string {
	wd, err := workDir()
	if err != nil {
		return ""
	}
	return filepath.Join(wd, name)
}

// startGuard merkt sich, dass das eigene Fenster gerade startet. Bleibt der Vermerk zweimal hintereinander stehen
// (Programm dabei abgestuerzt), nimmt diese Version das alte Fenster - sonst kaeme man nie wieder an ein Update.
func startGuard() bool {
	f := windowFile("window-start.txt")
	tries := 0
	if b, err := os.ReadFile(f); err == nil {
		var v string
		if n, _ := fmt.Sscanf(string(b), "%s %d", &v, &tries); n != 2 || v != launcherVersion() {
			tries = 0
		}
	}
	if tries >= 2 {
		return false
	}
	_ = os.WriteFile(f, []byte(fmt.Sprintf("%s %d", launcherVersion(), tries+1)), 0o644)
	return true
}

func startOK() { _ = os.Remove(windowFile("window-start.txt")) }

// openOwnWindow oeffnet u im eigenen Fenster; false = geht hier nicht, bitte das App-Fenster nehmen.
func openOwnWindow(u string, width, height int) bool {
	if os.Getenv("JENOXX_WINDOW") == "browser" {
		return false
	}
	dll := webviewDLL()
	if dll == "" || !startGuard() {
		return false
	}
	w := &ownWindow{url: u, base: u, ready: make(chan bool, 1)}
	go func() {
		runtime.LockOSThread() // Fenster und WebView2 gehoeren zu genau einem Thread
		w.run(dll, int32(width), int32(height))
		w.done(false)
	}()
	return <-w.ready
}

func (w *ownWindow) done(ok bool) { w.once.Do(func() { w.ready <- ok }) }

func (w *ownWindow) fail(why string) {
	logln("Eigenes Fenster nicht moeglich (" + why + ") - nehme das Browser-Fenster.")
	w.fallback = true
	startOK()
	w.done(false)
	procDestroyWindow.Call(w.hwnd)
}

func (w *ownWindow) run(dllPath string, width, height int32) {
	const coinitApartment = 0x2
	procCoInitializeEx.Call(0, coinitApartment)
	if procSetDpiAwarenessContext.Find() == nil {
		procSetDpiAwarenessContext.Call(^uintptr(3)) // PER_MONITOR_AWARE_V2 (-4)
	}
	dll, err := syscall.LoadDLL(dllPath)
	if err != nil {
		return
	}
	create, err := dll.FindProc("CreateWebViewEnvironmentWithOptionsInternal")
	if err != nil {
		return
	}
	theWindow = w
	if !w.createWindow(width, height) {
		return
	}
	data := wstr(windowFile("webview"))
	procSetTimer.Call(w.hwnd, createTimer, 12000, 0)
	hr, _, _ := create.Call(1, 0, uintptr(unsafe.Pointer(data)), uintptr(unsafe.Pointer(theEnvOptions)), newHandler(w.environment))
	runtime.KeepAlive(data)
	if hr != 0 {
		w.fail(fmt.Sprintf("Start 0x%X", hr))
	}
	var m winMsg
	for {
		r, _, _ := procGetMessage.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			return
		}
		procTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
		procDispatchMessage.Call(uintptr(unsafe.Pointer(&m)))
	}
}

func dpiOf(hwnd uintptr) int32 {
	if hwnd != 0 && procGetDpiForWindow.Find() == nil {
		if d, _, _ := procGetDpiForWindow.Call(hwnd); d != 0 {
			return int32(d)
		}
	}
	if procGetDpiForSystem.Find() == nil {
		if d, _, _ := procGetDpiForSystem.Call(); d != 0 {
			return int32(d)
		}
	}
	return 96
}

func metric(i uintptr, dpi int32) int32 {
	if procGetSystemMetricsForDpi.Find() == nil {
		r, _, _ := procGetSystemMetricsForDpi.Call(i, uintptr(dpi))
		return int32(r)
	}
	r, _, _ := procGetSystemMetricsW.Call(i)
	return int32(r)
}

func (w *ownWindow) createWindow(width, height int32) bool {
	inst, _, _ := procGetModuleHandle.Call(0)
	cls, title := wstr("JenoXxClientWindow"), wstr(appName)
	bg := ownWindowBackground
	brush, _, _ := procCreateSolidBrush.Call(uintptr(bg>>16&255 | bg&0xFF00 | bg&255<<16))
	cursor, _, _ := procLoadCursor.Call(0, 32512)
	wc := winClass{proc: syscall.NewCallback(windowProc), instance: inst, cursor: cursor, background: brush, name: cls}
	wc.size = uint32(unsafe.Sizeof(wc))
	if r, _, err := procRegisterClassEx.Call(uintptr(unsafe.Pointer(&wc))); r == 0 && err != syscall.Errno(1410) { // 1410: gibt es schon (Fenster zum zweiten Mal)
		return false
	}
	dpi := dpiOf(0)
	width, height = width*dpi/96, height*dpi/96
	sw, sh := metric(0, dpi), metric(1, dpi)
	r := winRect{(sw - width) / 2, (sh - height) / 2, 0, 0}
	r.l, r.t = max(r.l, 0), max(r.t, 0)
	r.r, r.b = r.l+width, r.t+height
	var st windowState
	if b, err := os.ReadFile(windowFile("window.json")); err == nil && json.Unmarshal(b, &st) == nil {
		s := winRect{st.L, st.T, st.R, st.B}
		// nur, wenn der Bildschirm von damals noch da ist
		if m, _, _ := procMonitorFromRect.Call(uintptr(unsafe.Pointer(&s)), 0); m != 0 && s.w() >= 400 && s.h() >= 300 {
			r = s
		}
	}
	w.hwnd, _, _ = procCreateWindowEx.Call(0, uintptr(unsafe.Pointer(cls)), uintptr(unsafe.Pointer(title)), wsOverlapped|wsClipChild,
		uintptr(r.l), uintptr(r.t), uintptr(r.w()), uintptr(r.h()), 0, 0, inst, 0)
	runtime.KeepAlive(cls)
	runtime.KeepAlive(title)
	if w.hwnd == 0 {
		return false
	}
	dark := int32(1)
	procDwmSetWindowAttribute.Call(w.hwnd, 20, uintptr(unsafe.Pointer(&dark)), 4)
	if wd, err := workDir(); err == nil {
		if ico := shortcutIcon(wd); ico != "" {
			p := wstr(ico)
			for i, size := range []uintptr{16, 32} { // klein (Fenster), gross (Taskleiste)
				h, _, _ := procLoadImage.Call(0, uintptr(unsafe.Pointer(p)), 1, size*uintptr(dpi)/96, size*uintptr(dpi)/96, 0x10)
				if h != 0 {
					procSendMessage.Call(w.hwnd, wmSetIcon, uintptr(i), h)
				}
			}
		}
	}
	procSetWindowPos.Call(w.hwnd, 0, 0, 0, 0, 0, swpFrame|0x0001|0x0002) // Rahmen neu berechnen (ohne Titelleiste)
	show := uintptr(swShow)
	if st.Max {
		show = swMaximize
	}
	procShowWindow.Call(w.hwnd, show)
	procSetForegroundWindow.Call(w.hwnd)
	mainWindow.Store(w.hwnd)
	return true
}

func windowProc(hwnd uintptr, msg uint32, wp, lp uintptr) uintptr {
	w := theWindow
	def := func() uintptr {
		r, _, _ := procDefWindowProc.Call(hwnd, uintptr(msg), wp, lp)
		return r
	}
	switch msg {
	case wmNcCalcSize:
		if wp == 0 {
			break
		}
		// Titelleiste weglassen; links, rechts und unten bleibt der unsichtbare Rand zum Ziehen
		rc := (*winRect)(ptr(lp))
		if w != nil && w.full {
			return 0
		}
		top := rc.t
		r := def()
		rc.t = top
		if z, _, _ := procIsZoomed.Call(hwnd); z != 0 {
			dpi := dpiOf(hwnd)
			rc.t += metric(33, dpi) + metric(92, dpi) // maximiert ragt das Fenster um den Rand ueber den Bildschirm
		}
		return r
	case wmGetMinMaxInfo:
		dpi := dpiOf(hwnd)
		mm := (*winMinMax)(ptr(lp))
		mm.minTrack = winPoint{900 * dpi / 96, 560 * dpi / 96}
		return 0
	case wmDpiChanged:
		rc := (*winRect)(ptr(lp))
		procSetWindowPos.Call(hwnd, 0, uintptr(rc.l), uintptr(rc.t), uintptr(rc.w()), uintptr(rc.h()), swpFrame)
		return 0
	}
	if w == nil {
		return def()
	}
	switch msg {
	case wmSize:
		if w.controller != nil {
			visible := uintptr(1)
			if wp == 1 { // minimiert: nichts mehr zeichnen, das spart FPS im Spiel
				visible = 0
			}
			comCall(w.controller, 4, visible)
		}
		if wp == 1 {
			break
		}
		w.resize()
		w.tellState()
	case wmMove:
		if w.controller != nil {
			comCall(w.controller, 23) // NotifyParentWindowPositionChanged
		}
	case wmSetFocus:
		if w.controller != nil {
			comCall(w.controller, 12, 0) // MoveFocus
		}
		return 0
	case wmTimer:
		if wp == createTimer {
			procKillTimer.Call(hwnd, createTimer)
			if w.controller == nil {
				w.fail("dauert zu lange")
			}
			return 0
		}
	case wmClose:
		w.save()
		procDestroyWindow.Call(hwnd)
		return 0
	case wmDestroy:
		if c := w.controller; c != nil {
			w.controller, w.view = nil, nil
			comCall(c, 24) // Close
		}
		theWindow = nil
		procPostQuitMessage.Call(0)
		return 0
	}
	return def()
}

func (w *ownWindow) resize() {
	if w.controller == nil {
		return
	}
	var rc winRect
	procGetClientRect.Call(w.hwnd, uintptr(unsafe.Pointer(&rc)))
	if rc.w() > 0 && rc.h() > 0 {
		comCall(w.controller, 6, uintptr(unsafe.Pointer(&rc))) // put_Bounds
	}
}

// save merkt sich Groesse, Platz und "maximiert" fuer den naechsten Start.
func (w *ownWindow) save() {
	pl := winPlacement{}
	pl.length = uint32(unsafe.Sizeof(pl))
	if w.full {
		pl = w.before
	} else if r, _, _ := procGetWindowPlacement.Call(w.hwnd, uintptr(unsafe.Pointer(&pl))); r == 0 {
		return
	}
	n := pl.normal
	b, _ := json.Marshal(windowState{n.l, n.t, n.r, n.b, pl.show == swMaximize || pl.show == 2 && pl.flags&2 != 0})
	_ = os.WriteFile(windowFile("window.json"), b, 0o644)
}

// ---------- WebView2 ----------

func (w *ownWindow) environment(hr, env uintptr) {
	if hr != 0 || env == 0 {
		w.fail(fmt.Sprintf("Umgebung 0x%X", hr))
		return
	}
	if theWindow != w {
		return // inzwischen geschlossen
	}
	if r := comCall(ptr(env), 3, w.hwnd, newHandler(w.created)); r != 0 { // CreateCoreWebView2Controller
		w.fail(fmt.Sprintf("Ansicht 0x%X", r))
	}
}

func (w *ownWindow) created(hr, ctl uintptr) {
	if hr != 0 || ctl == 0 {
		w.fail(fmt.Sprintf("Ansicht 0x%X", hr))
		return
	}
	c := ptr(ctl)
	if theWindow != w {
		comCall(c, 24)
		return
	}
	comCall(c, 1) // AddRef
	var view unsafe.Pointer
	if r := comCall(c, 25, uintptr(unsafe.Pointer(&view))); r != 0 || view == nil {
		w.fail(fmt.Sprintf("Inhalt 0x%X", r))
		return
	}
	w.controller, w.view = c, view
	procKillTimer.Call(w.hwnd, createTimer)

	var c2 unsafe.Pointer
	if comCall(c, vtQueryInterface, uintptr(unsafe.Pointer(&iidICoreWebView2Controller2)), uintptr(unsafe.Pointer(&c2))) == 0 && c2 != nil {
		bg := ownWindowBackground // COREWEBVIEW2_COLOR: A, R, G, B als vier Bytes
		comCall(c2, 27, uintptr(0xFF|bg>>16&255<<8|bg>>8&255<<16|bg&255<<24))
		comCall(c2, vtRelease)
	}
	var set unsafe.Pointer
	if comCall(view, 3, uintptr(unsafe.Pointer(&set))) == 0 && set != nil {
		comCall(set, 10, 0) // keine Statusleiste mit Adressen
		comCall(set, 12, 0) // keine Entwicklerwerkzeuge
		comCall(set, 16, 0) // keine Host-Objekte
		comCall(set, vtRelease)
	}
	var tok int64
	t := uintptr(unsafe.Pointer(&tok))
	comCall(view, 34, newHandler(w.message), t)
	comCall(view, 7, newHandler(func(_, args uintptr) { // NavigationStarting: nur unsere Seite
		u := takeString(ptr(args), 3)
		if !strings.HasPrefix(u, w.base) {
			comCall(ptr(args), 8, 1)
			openExternal(u)
		}
	}), t)
	comCall(view, 15, newHandler(func(_, args uintptr) { // NavigationCompleted
		var ok int32
		comCall(ptr(args), 3, uintptr(unsafe.Pointer(&ok)))
		if ok != 0 {
			startOK()
			w.tellState()
		}
	}), t)
	comCall(view, 44, newHandler(func(_, args uintptr) { // neue Fenster in den normalen Browser
		openExternal(takeString(ptr(args), 3))
		comCall(ptr(args), 6, 1)
	}), t)
	comCall(view, 52, newHandler(func(_, _ uintptr) { // Vollbild (z. B. Clips)
		var on int32
		if w.view != nil && comCall(w.view, 54, uintptr(unsafe.Pointer(&on))) == 0 {
			w.fullscreen(on != 0)
		}
	}), t)
	comCall(view, 59, newHandler(func(_, _ uintptr) { procPostMessage.Call(w.hwnd, wmClose, 0, 0) }), t)
	comCall(view, 25, newHandler(func(_, args uintptr) { // ProcessFailed
		var kind int32
		comCall(ptr(args), 3, uintptr(unsafe.Pointer(&kind)))
		if kind == 0 { // WebView2 ganz weg: mit dem alten Fenster weitermachen
			procPostMessage.Call(w.hwnd, wmClose, 0, 0)
			go openAppWindow(w.url, 1280, 800, "window-profile", false)
		} else if kind == 1 && w.view != nil {
			comCall(w.view, 31)
		}
	}), t)
	w.resize()
	p := wstr(w.url)
	hrNav := comCall(view, 5, uintptr(unsafe.Pointer(p)))
	runtime.KeepAlive(p)
	if hrNav != 0 {
		w.fail(fmt.Sprintf("Seite 0x%X", hrNav))
		return
	}
	comCall(c, 12, 0)
	w.done(true)
}

func openExternal(u string) {
	if strings.HasPrefix(u, "https://") || strings.HasPrefix(u, "jenoxx://login?") { // Anmeldung im Launcher bestaetigen (Dev JenoXx)
		openLink(u)
	}
}

// tellState sagt der Oberflaeche, ob das Fenster maximiert ist (fuer das Symbol).
func (w *ownWindow) tellState() {
	if w.view == nil {
		return
	}
	s := "normal"
	if z, _, _ := procIsZoomed.Call(w.hwnd); z != 0 {
		s = "max"
	}
	p := wstr(s)
	comCall(w.view, 33, uintptr(unsafe.Pointer(p)))
	runtime.KeepAlive(p)
}

// message: Befehle der Oberflaeche (Fensterknoepfe, Ziehen).
func (w *ownWindow) message(_, args uintptr) {
	if w.view == nil || !strings.HasPrefix(takeString(ptr(args), 3), w.base) {
		return
	}
	zoomed, _, _ := procIsZoomed.Call(w.hwnd)
	press := func(where uintptr) {
		var p winPoint
		procGetCursorPos.Call(uintptr(unsafe.Pointer(&p)))
		procReleaseCapture.Call()
		procPostMessage.Call(w.hwnd, wmNcLButtonDown, where, uintptr(uint32(uint16(p.x))|uint32(uint16(p.y))<<16))
	}
	switch takeString(ptr(args), 5) {
	case "drag":
		press(2) // HTCAPTION: Windows verschiebt das Fenster (mit Einrasten am Rand)
	case "size-top":
		press(12)
	case "size-topleft":
		press(13)
	case "size-topright":
		press(14)
	case "min":
		procShowWindow.Call(w.hwnd, swMinimize)
	case "max":
		if zoomed != 0 {
			procShowWindow.Call(w.hwnd, swRestore)
		} else {
			procShowWindow.Call(w.hwnd, swMaximize)
		}
	case "close":
		procPostMessage.Call(w.hwnd, wmClose, 0, 0)
	}
}

func (w *ownWindow) fullscreen(on bool) {
	if on == w.full {
		return
	}
	gwlStyle := ^uintptr(15) // -16
	style, _, _ := procGetWindowLongPtr.Call(w.hwnd, gwlStyle)
	if on {
		w.before.length = uint32(unsafe.Sizeof(w.before))
		procGetWindowPlacement.Call(w.hwnd, uintptr(unsafe.Pointer(&w.before)))
		m, _, _ := procMonitorFromWindow.Call(w.hwnd, 2)
		mi := winMonitor{}
		mi.size = uint32(unsafe.Sizeof(mi))
		if r, _, _ := procGetMonitorInfo.Call(m, uintptr(unsafe.Pointer(&mi))); r == 0 {
			return
		}
		w.full = true
		procSetWindowLongPtr.Call(w.hwnd, gwlStyle, style&^uintptr(wsOverlapped))
		procSetWindowPos.Call(w.hwnd, 0, uintptr(mi.monitor.l), uintptr(mi.monitor.t), uintptr(mi.monitor.w()), uintptr(mi.monitor.h()), swpFrame)
		return
	}
	w.full = false
	procSetWindowLongPtr.Call(w.hwnd, gwlStyle, style|wsOverlapped)
	procSetWindowPlacement.Call(w.hwnd, uintptr(unsafe.Pointer(&w.before)))
	procSetWindowPos.Call(w.hwnd, 0, 0, 0, 0, 0, swpFrame|0x0001|0x0002)
}
