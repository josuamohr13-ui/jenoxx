package main

import (
	"bytes"
	"os"
	"path/filepath"
	"runtime"
	"testing"
)

func TestInstalledExePathAndCopy(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	target, err := installedExePath()
	if err != nil {
		t.Fatal(err)
	}
	if filepath.Base(target) != installExeName || filepath.Base(filepath.Dir(target)) != toolsSubdir {
		t.Fatalf("unerwarteter Installationspfad %s", target)
	}
	src := filepath.Join(t.TempDir(), "download.exe")
	if err := os.WriteFile(src, []byte("v1"), 0o644); err != nil {
		t.Fatal(err)
	}
	if sameFile(src, target) {
		t.Fatal("noch nicht installiert, aber sameFile = true")
	}
	if err := copyExe(src, target); err != nil {
		t.Fatal(err)
	}
	if !sameFile(src, target) {
		t.Fatal("Kopie stimmt nicht")
	}
	// neuere Download-Datei ersetzt die installierte; die alte wird als .old beiseitegelegt
	if err := os.WriteFile(src, []byte("v2"), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := copyExe(src, target); err != nil {
		t.Fatal(err)
	}
	if b, _ := os.ReadFile(target); string(b) != "v2" {
		t.Fatalf("nicht ersetzt: %q", b)
	}
	if exists(target + ".new") {
		t.Fatal(".new blieb liegen")
	}
}

func TestSelfInstallPortable(t *testing.T) {
	t.Setenv("JENOXX_PORTABLE", "1")
	t.Setenv("LOCALAPPDATA", t.TempDir())
	selfInstall()
	if target, _ := installedExePath(); exists(target) {
		t.Fatal("JENOXX_PORTABLE=1 muss die Installation ueberspringen")
	}
}

func TestCreateShortcut(t *testing.T) {
	if runtime.GOOS != "windows" {
		t.Skip()
	}
	dir := t.TempDir()
	lnk := filepath.Join(dir, "Test Link.lnk")
	target := `C:\Windows\System32\notepad.exe`
	if err := createShortcut(lnk, target, `C:\Windows\System32`, target, "JenoXx Client"); err != nil {
		t.Fatal(err)
	}
	b, err := os.ReadFile(lnk)
	if err != nil {
		t.Fatal(err)
	}
	if len(b) < 76 || b[0] != 0x4C || !bytes.Contains(bytes.ToLower(b), bytes.ToLower(utf16le(`notepad.exe`))) {
		t.Fatalf("Verknuepfung ungueltig (%d Bytes)", len(b))
	}
}

func utf16le(s string) []byte {
	var out []byte
	for _, r := range s {
		out = append(out, byte(r), byte(r>>8))
	}
	return out
}
func TestShortcutIconFile(t *testing.T) {
	dir := t.TempDir()
	_ = os.WriteFile(filepath.Join(dir, "icon-deadbeef.ico"), []byte("alt"), 0o644)
	p := shortcutIcon(dir)
	b, err := os.ReadFile(p)
	if err != nil || !bytes.Equal(b, iconICO) {
		t.Fatal("Symbol-Datei fehlt oder ist falsch")
	}
	if exists(filepath.Join(dir, "icon-deadbeef.ico")) {
		t.Fatal("altes Symbol nicht entfernt")
	}
	if shortcutIcon(dir) != p {
		t.Fatal("Name muss gleich bleiben")
	}
}
