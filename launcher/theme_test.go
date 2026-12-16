package main

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestSyncThemeToGame(t *testing.T) {
	dir := t.TempDir()
	cfg := filepath.Join(dir, "config", "jenoxxclient.properties")
	_ = os.MkdirAll(filepath.Dir(cfg), 0o755)
	_ = os.WriteFile(cfg, []byte("#JenoXx Client\nzoom=true\ndesign.mode=0\n"), 0o644)
	st := defaultSettings()
	st.ThemeMode, st.ThemePreset, st.Corners = "light", "lavendel", "square"
	if err := syncThemeToGame(dir, st); err != nil {
		t.Fatal(err)
	}
	b, _ := os.ReadFile(cfg)
	s := string(b)
	for _, want := range []string{"zoom=true", "design.mode=1", "design.preset=4", "design.corners=1", "design.accent=16777215"} {
		if !strings.Contains(s, want) {
			t.Errorf("%q fehlt in:\n%s", want, s)
		}
	}
	if strings.Count(s, "design.mode=") != 1 {
		t.Errorf("Schluessel doppelt:\n%s", s)
	}
	st.ThemeSync = false
	st.ThemeMode = "dark"
	_ = syncThemeToGame(dir, st)
	if b2, _ := os.ReadFile(cfg); string(b2) != s {
		t.Error("ohne Sync darf nichts geschrieben werden")
	}
}
