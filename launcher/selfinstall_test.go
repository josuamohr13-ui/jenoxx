package main

import (
	"os"
	"path/filepath"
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
	if selfInstall(nil) {
		t.Fatal("JENOXX_PORTABLE=1 muss die Installation ueberspringen")
	}
}
