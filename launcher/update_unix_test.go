//go:build !windows

package main

import (
	"archive/tar"
	"compress/gzip"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"testing"
)

func TestUntarProgram(t *testing.T) {
	dir := t.TempDir()
	pack, exe := filepath.Join(dir, "p.tar.gz"), filepath.Join(dir, "JenoXxClient")
	f, _ := os.Create(pack)
	z := gzip.NewWriter(f)
	w := tar.NewWriter(z)
	neu := []byte("#!/bin/sh\necho neu\n")
	_ = w.WriteHeader(&tar.Header{Name: "JenoXxClient", Mode: 0o755, Size: int64(len(neu)), Typeflag: tar.TypeReg})
	_, _ = w.Write(neu)
	w.Close()
	z.Close()
	f.Close()
	if err := os.WriteFile(exe, []byte("#!/bin/sh\necho alt\n"), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := untarProgram(pack, exe); err != nil {
		t.Fatal(err)
	}
	if out, err := exec.Command(exe).Output(); err != nil || string(out) != "neu\n" {
		t.Fatalf("%q %v", out, err)
	}
}

// TestSwapApp: braucht die gepackte App (JENOXX_APP_ZIP, setzt der Test auf GitHub).
func TestSwapApp(t *testing.T) {
	zip := os.Getenv("JENOXX_APP_ZIP")
	if runtime.GOOS != "darwin" || zip == "" {
		t.Skip("nur auf dem Mac")
	}
	app := filepath.Join(t.TempDir(), "JenoXx Client.app")
	exe := filepath.Join(app, "Contents", "MacOS", "JenoXxClient")
	_ = os.MkdirAll(filepath.Dir(exe), 0o755)
	_ = os.WriteFile(exe, []byte("alt"), 0o755)
	got, err := swapApp(exe, zip)
	if err != nil || got != app {
		t.Fatal(got, err)
	}
	if out, err := exec.Command("/usr/bin/codesign", "--verify", "--strict", app).CombinedOutput(); err != nil {
		t.Fatalf("Signatur nach dem Update: %s", out)
	}
	left, _ := filepath.Glob(filepath.Join(filepath.Dir(app), ".jenoxx-update-*"))
	if len(left) != 0 {
		t.Fatal("Reste: ", left)
	}
}
