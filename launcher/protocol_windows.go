//go:build windows

package main

import (
	"runtime"
	"sync/atomic"
	"syscall"
	"unsafe"
)

// Links "jenoxx://..." von der Website oeffnen den Launcher. Eingetragen wird das nur fuer den angemeldeten
// Windows-Benutzer (HKCU\Software\Classes), wie es jedes Programm mit eigenen Links macht.

var (
	advapi32                     = syscall.NewLazyDLL("advapi32.dll")
	procRegCreateKeyEx           = advapi32.NewProc("RegCreateKeyExW")
	procRegSetValueEx            = advapi32.NewProc("RegSetValueExW")
	procAllowSetForegroundWindow = syscall.NewLazyDLL("user32.dll").NewProc("AllowSetForegroundWindow")

	mainWindow atomic.Uintptr // zuletzt geoeffnetes Launcher-Fenster
)

func setRegString(path, name, value string) bool {
	const keyWrite = 0x20006
	var k syscall.Handle
	if r, _, _ := procRegCreateKeyEx.Call(uintptr(syscall.HKEY_CURRENT_USER), uintptr(unsafe.Pointer(wstr(path))), 0, 0, 0, keyWrite, 0, uintptr(unsafe.Pointer(&k)), 0); r != 0 {
		return false
	}
	defer syscall.RegCloseKey(k)
	v, err := syscall.UTF16FromString(value)
	if err != nil {
		return false
	}
	r, _, _ := procRegSetValueEx.Call(uintptr(k), uintptr(unsafe.Pointer(wstr(name))), 0, 1, uintptr(unsafe.Pointer(&v[0])), uintptr(len(v)*2))
	runtime.KeepAlive(v)
	return r == 0
}

func registerLinks(exe string) {
	const root = `Software\Classes\jenoxx`
	cmd := `"` + exe + `" --web "%1"`
	if regString(syscall.HKEY_CURRENT_USER, root+`\shell\open\command`, "") == cmd {
		return
	}
	_ = setRegString(root, "", "URL:JenoXx Client") && setRegString(root, "URL Protocol", "") &&
		setRegString(root+`\DefaultIcon`, "", `"`+exe+`",0`) && setRegString(root+`\shell\open\command`, "", cmd)
}

// allowForeground erlaubt dem laufenden Launcher, sein Fenster nach vorne zu holen (das darf sonst nur dieses Programm).
func allowForeground() { procAllowSetForegroundWindow.Call(uintptr(0xFFFFFFFF)) }

func frontWindow() {
	h := mainWindow.Load()
	if h == 0 {
		return
	}
	if r, _, _ := procIsIconic.Call(h); r != 0 {
		procShowWindow.Call(h, swRestore)
	}
	procSetForegroundWindow.Call(h)
}
