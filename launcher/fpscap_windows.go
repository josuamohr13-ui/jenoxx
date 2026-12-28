//go:build windows

package main

import (
	"encoding/binary"
	"fmt"
	"os"
	"path/filepath"
	"syscall"
	"unsafe"
)

// Der AMD-Treiber kann alle Spiele auf eine feste Bildrate begrenzen ("Frame Rate Target Control"). Dann hilft im Spiel
// keine Einstellung und keine Mod. Hier wird die Grenze nur gelesen, damit der Launcher darauf hinweisen kann.
const displayClass = `SYSTEM\CurrentControlSet\Control\Class\{4d36e968-e325-11ce-bfc1-08002be10318}\`

func regDword(root syscall.Handle, path, name string) uint32 {
	var k syscall.Handle
	if syscall.RegOpenKeyEx(root, wstr(path), 0, syscall.KEY_READ, &k) != nil {
		return 0
	}
	defer syscall.RegCloseKey(k)
	var buf [4]byte
	n, typ := uint32(4), uint32(0)
	if syscall.RegQueryValueEx(k, wstr(name), nil, &typ, (*byte)(unsafe.Pointer(&buf[0])), &n) != nil || typ != syscall.REG_DWORD || n != 4 {
		return 0
	}
	return binary.LittleEndian.Uint32(buf[:])
}

// driverFpsCap: Grenze des Grafiktreibers in FPS (0 = keine bekannt).
func driverFpsCap() int {
	for i := 0; i < 8; i++ {
		p := displayClass + fmt.Sprintf("%04d", i)
		if regDword(syscall.HKEY_LOCAL_MACHINE, p, "KMD_FRTEnabled") == 1 {
			if v := regDword(syscall.HKEY_LOCAL_MACHINE, p, "KMD_MaxFrameRateRequested"); v >= 15 && v < 1000 {
				return int(v)
			}
		}
	}
	return 0
}

func amdSoftware() string {
	p := filepath.Join(os.Getenv("ProgramFiles"), `AMD\CNext\CNext\RadeonSoftware.exe`)
	if _, err := os.Stat(p); err != nil {
		return ""
	}
	return p
}
