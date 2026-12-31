//go:build windows

package main

import (
	"fmt"
	"strconv"
	"strings"
	"syscall"
	"unsafe"
)

func regText(root syscall.Handle, path, name string) string {
	var k syscall.Handle
	if syscall.RegOpenKeyEx(root, wstr(path), 0, syscall.KEY_READ, &k) != nil {
		return ""
	}
	defer syscall.RegCloseKey(k)
	var buf [256]uint16
	n, typ := uint32(len(buf)*2), uint32(0)
	if syscall.RegQueryValueEx(k, wstr(name), nil, &typ, (*byte)(unsafe.Pointer(&buf[0])), &n) != nil || typ != syscall.REG_SZ {
		return ""
	}
	return strings.TrimSpace(syscall.UTF16ToString(buf[:]))
}

func cpuName() string {
	return regText(syscall.HKEY_LOCAL_MACHINE, `HARDWARE\DESCRIPTION\System\CentralProcessor\0`, "ProcessorNameString")
}

func osName() string {
	if b, _ := strconv.Atoi(regText(syscall.HKEY_LOCAL_MACHINE, `SOFTWARE\Microsoft\Windows NT\CurrentVersion`, "CurrentBuildNumber")); b >= 22000 {
		return "Windows 11"
	}
	return "Windows 10"
}

// gpuName: die staerkste Grafikkarte (eine eigene vor der im Prozessor).
func gpuName() string {
	best, rank := "", 0
	for i := 0; i < 10; i++ {
		n := regText(syscall.HKEY_LOCAL_MACHINE, displayClass+fmt.Sprintf("%04d", i), "DriverDesc")
		l := strings.ToLower(n)
		r := 3
		switch {
		case n == "" || strings.Contains(l, "basic") || strings.Contains(l, "virtual") || strings.Contains(l, "remote") || strings.Contains(l, "display adapter"):
			r = 0
		case strings.Contains(l, "intel") && !strings.Contains(l, "arc"):
			r = 1
		case strings.HasSuffix(l, "radeon(tm) graphics") || strings.HasSuffix(l, "radeon graphics"):
			r = 2
		}
		if r > rank {
			best, rank = n, r
		}
	}
	return best
}
