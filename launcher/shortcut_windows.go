//go:build windows

package main

import (
	"fmt"
	"runtime"
	"syscall"
	"unsafe"
)

// Verknuepfungen ueber die Windows-Schnittstelle IShellLink (wie jedes normale Installationsprogramm) -
// ohne PowerShell oder Skripte, die bei Virenscannern Fehlalarme ausloesen.

type comGUID struct {
	d1     uint32
	d2, d3 uint16
	d4     [8]byte
}

var (
	ole32                = syscall.NewLazyDLL("ole32.dll")
	procCoInitializeEx   = ole32.NewProc("CoInitializeEx")
	procCoUninitialize   = ole32.NewProc("CoUninitialize")
	procCoCreateInstance = ole32.NewProc("CoCreateInstance")
	shell32              = syscall.NewLazyDLL("shell32.dll")
	procSHChangeNotify   = shell32.NewProc("SHChangeNotify")

	clsidShellLink  = comGUID{0x00021401, 0, 0, [8]byte{0xC0, 0, 0, 0, 0, 0, 0, 0x46}}
	iidIShellLinkW  = comGUID{0x000214F9, 0, 0, [8]byte{0xC0, 0, 0, 0, 0, 0, 0, 0x46}}
	iidIPersistFile = comGUID{0x0000010B, 0, 0, [8]byte{0xC0, 0, 0, 0, 0, 0, 0, 0x46}}
)

// Positionen in den Funktionstabellen (vtable) der Schnittstellen.
const (
	vtQueryInterface      = 0
	vtRelease             = 2
	slSetDescription      = 7
	slSetWorkingDirectory = 9
	slSetIconLocation     = 17
	slSetPath             = 20
	pfSave                = 6
)

// comCall ruft Funktion index von obj auf. uintptrescapes: uebergebene Zeiger bleiben waehrend des Aufrufs gueltig.
//
//go:uintptrescapes
func comCall(obj unsafe.Pointer, index int, args ...uintptr) uintptr {
	vtbl := *(*unsafe.Pointer)(obj)
	fn := *(*uintptr)(unsafe.Add(vtbl, uintptr(index)*unsafe.Sizeof(uintptr(0))))
	r, _, _ := syscall.SyscallN(fn, append([]uintptr{uintptr(obj)}, args...)...)
	return r
}

func wstr(s string) *uint16 {
	p, _ := syscall.UTF16PtrFromString(s)
	return p
}

// createShortcut legt lnkPath an, das auf target zeigt.
func createShortcut(lnkPath, target, workDir, iconPath, description string) error {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	// Texte vorher anlegen und bis zum Ende festhalten (die Speicherbereiche gehen an Windows)
	pTarget, pDir, pIcon, pDesc, pLnk := wstr(target), wstr(workDir), wstr(iconPath), wstr(description), wstr(lnkPath)
	defer runtime.KeepAlive([]*uint16{pTarget, pDir, pIcon, pDesc, pLnk})
	const coinitApartmentThreaded = 0x2
	if r, _, _ := procCoInitializeEx.Call(0, coinitApartmentThreaded); r == 0 || r == 1 { // S_OK / S_FALSE
		defer procCoUninitialize.Call()
	}
	var link unsafe.Pointer
	const clsctxInprocServer = 0x1
	if hr, _, _ := procCoCreateInstance.Call(uintptr(unsafe.Pointer(&clsidShellLink)), 0, clsctxInprocServer,
		uintptr(unsafe.Pointer(&iidIShellLinkW)), uintptr(unsafe.Pointer(&link))); hr != 0 || link == nil {
		return fmt.Errorf("IShellLink nicht verfuegbar (0x%X)", hr)
	}
	defer comCall(link, vtRelease)
	for _, step := range []struct {
		idx int
		arg []uintptr
	}{
		{slSetPath, []uintptr{uintptr(unsafe.Pointer(pTarget))}},
		{slSetWorkingDirectory, []uintptr{uintptr(unsafe.Pointer(pDir))}},
		{slSetIconLocation, []uintptr{uintptr(unsafe.Pointer(pIcon)), 0}},
		{slSetDescription, []uintptr{uintptr(unsafe.Pointer(pDesc))}},
	} {
		if hr := comCall(link, step.idx, step.arg...); hr != 0 {
			return fmt.Errorf("Verknuepfung: Fehler 0x%X", hr)
		}
	}
	var file unsafe.Pointer
	if hr := comCall(link, vtQueryInterface, uintptr(unsafe.Pointer(&iidIPersistFile)), uintptr(unsafe.Pointer(&file))); hr != 0 || file == nil {
		return fmt.Errorf("IPersistFile nicht verfuegbar (0x%X)", hr)
	}
	defer comCall(file, vtRelease)
	if hr := comCall(file, pfSave, uintptr(unsafe.Pointer(pLnk)), 1); hr != 0 {
		return fmt.Errorf("Verknuepfung nicht gespeichert (0x%X)", hr)
	}
	return nil
}

// refreshShellIcons sagt dem Explorer, dass sich Verknuepfungen/Symbole geaendert haben (wie es Installer tun).
func refreshShellIcons(paths []string) {
	const shcneUpdateItem, shcneAssocChanged = 0x00002000, 0x08000000
	const shcnfPathW, shcnfIDList = 0x0005, 0x0000
	for _, p := range paths {
		pp := wstr(p)
		procSHChangeNotify.Call(shcneUpdateItem, shcnfPathW, uintptr(unsafe.Pointer(pp)), 0)
		runtime.KeepAlive(pp)
	}
	procSHChangeNotify.Call(shcneAssocChanged, shcnfIDList, 0, 0)
}
