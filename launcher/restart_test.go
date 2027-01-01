package main

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestRestartWish(t *testing.T) {
	d := t.TempDir()
	_ = os.MkdirAll(filepath.Join(d, "saves", "Meine Welt"), 0o755)
	start := time.Now().Add(-time.Minute)
	ask := func(s string) (restartTarget, bool) {
		_ = os.WriteFile(restartFile(d), []byte(s), 0o600)
		r, ok := restartWish(d, start)
		if _, err := os.Stat(restartFile(d)); err == nil {
			t.Fatal("Zettel liegt noch da")
		}
		return r, ok
	}
	if _, ok := restartWish(d, start); ok {
		t.Fatal("ohne Zettel kein Neustart")
	}
	if r, ok := ask(`{"world":"Meine Welt"}`); !ok || r.World != "Meine Welt" {
		t.Fatal(r, ok)
	}
	if r, ok := ask(`{"server":"mc.example.net:25570"}`); !ok || r.Server != "mc.example.net:25570" {
		t.Fatal(r, ok)
	}
	for _, bad := range []string{`{"world":"..\\saves"}`, `{"world":"../saves"}`, `{"world":"--demo"}`, `{"world":"gibtsnicht"}`, `{"server":"--demo x"}`} {
		if r, ok := ask(bad); !ok || r.World != "" || r.Server != "" {
			t.Fatal(bad, r, ok)
		}
	}
	if _, ok := ask(`kaputt`); ok {
		t.Fatal("kaputter Zettel zaehlt nicht")
	}
	old := start.Add(-time.Hour)
	_ = os.WriteFile(restartFile(d), []byte(`{}`), 0o600)
	_ = os.Chtimes(restartFile(d), old, old)
	if _, ok := restartWish(d, start); ok {
		t.Fatal("alter Zettel zaehlt nicht")
	}
	a := strings.Join(extraGameArgs(Profile{MC: "1.21.11", Server: "a.b", world: "Meine Welt"}), "|")
	if a != "--quickPlaySingleplayer|Meine Welt" {
		t.Fatal(a)
	}
}
