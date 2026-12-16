package main

import (
	"os"
	"path/filepath"
	"strconv"
	"strings"
)

// Reihenfolge der Design-Vorlagen wie in der Mod (Look.PRESET_NAMES).
var themePresetOrder = []string{"mono", "zitrone", "smaragd", "minze", "lavendel", "pink", "kirsche", "mandarine", "sand", "rose", "custom"}

// syncThemeToGame schreibt das Launcher-Design (Hell/Dunkel, Farbe, Ecken) in die Einstellungen der JenoXx-Mod
// des Profils, damit Launcher und Spiel gleich aussehen. Andere Einstellungen bleiben unveraendert.
func syncThemeToGame(gameDir string, st launcherSettings) error {
	if !st.ThemeSync {
		return nil
	}
	normalizeTheme(&st)
	preset := 0
	for i, id := range themePresetOrder {
		if id == st.ThemePreset {
			preset = i
		}
	}
	mode := "0"
	if st.ThemeMode == "light" || (st.ThemeMode == "system" && st.ThemeResolved == "light") {
		mode = "1"
	}
	corners := "0"
	if st.Corners == "square" {
		corners = "1"
	}
	vals := map[string]string{
		"design.mode":       mode,
		"design.preset":     strconv.Itoa(preset),
		"design.accent":     hexToInt(st.ThemeAccent),
		"design.background": hexToInt(st.ThemeBg),
		"design.corners":    corners,
	}
	return updateProperties(filepath.Join(gameDir, "config", "jenoxxclient.properties"), vals)
}

func hexToInt(h string) string {
	n, err := strconv.ParseInt(strings.TrimPrefix(h, "#"), 16, 32)
	if err != nil {
		return "16777215"
	}
	return strconv.FormatInt(n, 10)
}

// updateProperties setzt Schluessel in einer Java-.properties-Datei (legt sie bei Bedarf an).
func updateProperties(path string, vals map[string]string) error {
	var lines []string
	if b, err := os.ReadFile(path); err == nil {
		lines = strings.Split(strings.ReplaceAll(string(b), "\r\n", "\n"), "\n")
	} else if !os.IsNotExist(err) {
		return err
	}
	done := map[string]bool{}
	for i, l := range lines {
		t := strings.TrimSpace(l)
		if t == "" || strings.HasPrefix(t, "#") || strings.HasPrefix(t, "!") {
			continue
		}
		k := t
		if j := strings.IndexAny(t, "=:"); j >= 0 {
			k = strings.TrimSpace(t[:j])
		}
		if v, ok := vals[k]; ok {
			lines[i] = k + "=" + v
			done[k] = true
		}
	}
	for len(lines) > 0 && strings.TrimSpace(lines[len(lines)-1]) == "" {
		lines = lines[:len(lines)-1]
	}
	for _, k := range []string{"design.mode", "design.preset", "design.accent", "design.background", "design.corners"} {
		if !done[k] {
			lines = append(lines, k+"="+vals[k])
		}
	}
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return err
	}
	return os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o644)
}
