//go:build !windows

package main

import (
	"archive/tar"
	"compress/gzip"
	"net/http"
	"net/http/httptest"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"testing"
	"time"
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

// TestAppImageUpdate: ein laufendes AppImage ersetzt sich selbst und fragt nach der AppImage-Datei.
func TestAppImageUpdate(t *testing.T) {
	if runtime.GOOS != "linux" {
		t.Skip("nur Linux")
	}
	exe, _ := os.Executable()
	img, ran := filepath.Join(t.TempDir(), "JenoXx.AppImage"), filepath.Join(t.TempDir(), "lief")
	_ = os.WriteFile(img, []byte("alt"), 0o755)
	if appImage() != "" {
		t.Fatal("ohne AppImage")
	}
	t.Setenv("APPDIR", filepath.Dir(exe))
	t.Setenv("APPIMAGE", img)
	if appImage() != img {
		t.Fatal(appImage())
	}
	neu := []byte("#!/bin/sh\necho \"$1\" > '" + ran + "'\n")
	srv := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { _, _ = w.Write(neu) }))
	defer srv.Close()
	old := bigClient
	bigClient = srv.Client()
	defer func() { bigClient = old }()
	if _, err := replaceUnix(exe, srv.URL, strings.Repeat("0", 64)); err == nil {
		t.Fatal("falsche Pruefsumme angenommen")
	}
	if b, _ := os.ReadFile(img); string(b) != "alt" {
		t.Fatal("Datei trotz Fehler ersetzt")
	}
	restart, err := replaceUnix(exe, srv.URL, sha256Hex(neu))
	if err != nil {
		t.Fatal(err)
	}
	if err := restart(); err != nil {
		t.Fatal(err)
	}
	for i := 0; i < 50 && !exists(ran); i++ {
		time.Sleep(50 * time.Millisecond)
	}
	if b, _ := os.ReadFile(ran); strings.TrimSpace(string(b)) != "-updated" {
		t.Fatalf("Neustart: %q", b)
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
