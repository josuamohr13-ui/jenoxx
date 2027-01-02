package main

import (
	"bytes"
	"crypto/sha1"
	"encoding/hex"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"sync/atomic"
	"testing"
	"time"
)

func TestModParts(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("XDG_CONFIG_HOME", t.TempDir())
	data := append([]byte("PK"), bytes.Repeat([]byte("0123456789abcdef!"), 100_000)...)
	sum := sha1.Sum(data)
	want := hex.EncodeToString(sum[:])
	var asked atomic.Int32
	srv := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		n := asked.Add(1)
		if r.URL.Path == "/broken" && n == 3 { // ein Teil geht einmal schief
			w.WriteHeader(500)
			return
		}
		if r.URL.Path == "/plain" {
			w.Write(data)
			return
		}
		http.ServeContent(w, r, "", time.Time{}, bytes.NewReader(data))
	}))
	defer srv.Close()
	old := cdnClient
	cdnClient = srv.Client()
	defer func() { cdnClient = old }()
	for _, path := range []string{"/a", "/plain", "/broken"} {
		asked.Store(0)
		dest := filepath.Join(t.TempDir(), "m.jar")
		if err := fetchMod(srv.URL+path, dest, want); err != nil {
			t.Fatal(path, err)
		}
		got, _ := os.ReadFile(dest)
		if !bytes.Equal(got, data) {
			t.Fatal(path, "anderer Inhalt", len(got))
		}
		before := asked.Load()
		if err := fetchMod(srv.URL+path, dest, want); err != nil || asked.Load() != before {
			t.Fatal(path, "zweites Mal nicht aus dem Zwischenspeicher", err)
		}
	}
	dest, errs := filepath.Join(t.TempDir(), "m.jar"), make(chan error, 8) // dieselbe Abhaengigkeit von mehreren Mods
	for range 8 {
		go func() { errs <- fetchMod(srv.URL+"/a", dest, want) }()
	}
	for range 8 {
		if err := <-errs; err != nil {
			t.Fatal(err)
		}
	}
	if err := fetchMod(srv.URL+"/other", filepath.Join(t.TempDir(), "m.jar"), "00"); err == nil {
		t.Fatal("falsche Pruefsumme angenommen")
	}
}

func TestModrinthFile(t *testing.T) {
	for u, ok := range map[string]bool{"https://cdn.modrinth.com/data/a.jar": true, "http://cdn.modrinth.com/a": false, "https://cdn.modrinth.com.evil.de/a": false, "https://evil.de/cdn.modrinth.com": false} {
		if modrinthFile(u) != ok {
			t.Error(u)
		}
	}
}
