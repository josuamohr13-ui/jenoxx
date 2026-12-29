package main

import (
	"syscall"
	"unsafe"
)

var procShellExecute = shell32.NewProc("ShellExecuteW")

// openLink oeffnet eine Adresse im Standard-Browser. Direkt ueber Windows statt ueber rundll32:
// Den Umweg benutzen auch Schadprogramme, deshalb achten Virenscanner darauf.
func openLink(u string) {
	verb, err1 := syscall.UTF16PtrFromString("open")
	p, err2 := syscall.UTF16PtrFromString(u)
	if err1 != nil || err2 != nil {
		return
	}
	go procShellExecute.Call(0, uintptr(unsafe.Pointer(verb)), uintptr(unsafe.Pointer(p)), 0, 0, 1)
}
