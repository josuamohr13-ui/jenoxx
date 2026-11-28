package main

import (
	"errors"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"time"
)

// supportedMC: Versionen, die der Launcher anbietet: 1.8.9 (nur Vanilla) und ab 1.17,
// inklusive der neuen Jahres-Versionen (26.1, 26.2, ...).
func supportedMC(v string) bool {
	if v == "1.8.9" {
		return true
	}
	parts := strings.Split(v, ".")
	if len(parts) < 2 {
		return false
	}
	major, err := strconv.Atoi(parts[0])
	if err != nil {
		return false
	}
	for _, p := range parts[1:] {
		if _, err := strconv.Atoi(p); err != nil {
			return false // Snapshots / Pre-Releases
		}
	}
	if major == 1 {
		minor, _ := strconv.Atoi(parts[1])
		return minor >= 17
	}
	return major >= 25 && major < 100
}

// fabricSupported: Fabric gibt es erst ab 1.14 - hier ab 1.17 (1.8.9 nur Vanilla).
func fabricSupported(v string) bool { return v != "1.8.9" && supportedMC(v) }

var (
	vanMu    sync.Mutex
	vanCache []string
	vanTime  time.Time
)

// vanillaVersions: Release-Versionen aus der Mojang-Liste (neueste zuerst).
func vanillaVersions() ([]string, error) {
	vanMu.Lock()
	defer vanMu.Unlock()
	if len(vanCache) > 0 && time.Since(vanTime) < 10*time.Minute {
		return vanCache, nil
	}
	var man struct {
		Versions []struct {
			ID   string `json:"id"`
			Type string `json:"type"`
		} `json:"versions"`
	}
	if err := getJSON(manifestURL, &man); err != nil {
		return nil, err
	}
	var out []string
	for _, v := range man.Versions {
		if v.Type == "release" && supportedMC(v.ID) {
			out = append(out, v.ID)
		}
	}
	if len(out) == 0 {
		return nil, errors.New("keine Versionen erhalten")
	}
	vanCache, vanTime = out, time.Now()
	return out, nil
}

type versionEntry struct {
	ID      string `json:"id"`
	Fabric  bool   `json:"fabric"`
	JenoXx  bool   `json:"jenoxx"`
	Vanilla bool   `json:"vanilla"`
}

// versionTable verbindet Mojang- und Fabric-Liste zu einer Tabelle fuer die Oberflaeche.
func versionTable() ([]versionEntry, error) {
	van, verr := vanillaVersions()
	fab, ferr := fabricGameVersions()
	if verr != nil && ferr != nil {
		return nil, verr
	}
	fset := map[string]bool{}
	for _, v := range fab {
		if fabricSupported(v) {
			fset[v] = true
		}
	}
	seen := map[string]bool{}
	var out []versionEntry
	add := func(v string, vanilla bool) {
		if seen[v] || !supportedMC(v) {
			return
		}
		seen[v] = true
		out = append(out, versionEntry{ID: v, Fabric: fset[v], JenoXx: fset[v] && ownModSupported(v), Vanilla: vanilla})
	}
	for _, v := range van {
		add(v, true)
	}
	for _, v := range fab {
		add(v, verr != nil) // nur wenn Mojang-Liste fehlt
	}
	return out, nil
}

func (s *server) versionsAll(w http.ResponseWriter, r *http.Request) {
	t, err := versionTable()
	if err != nil {
		fail(w, 502, errors.New("Versionsliste nicht abrufbar (Internet?): "+err.Error()))
		return
	}
	writeJSON(w, 200, map[string]any{"versions": t, "jenoxxMC": mcVersion})
}

// runInstallVanilla: Minecraft ohne Mods (Schritte 1-3, 4+5 entfallen).
func runInstallVanilla(p Profile, mcDir string) error {
	ui.step(1, "run", "Minecraft "+p.MC+" laden...")
	if err := installMinecraft(mcDir, p.MC); err != nil {
		return stepFail(1, err)
	}
	p, _ = profiles.update(p.ID, func(q *Profile) { q.VersionID = p.MC; q.Loader = "" })
	ui.step(1, "done", "Minecraft "+p.MC)

	ui.step(2, "run", "Bibliotheken und Assets laden...")
	v, _, err := loadMerged(mcDir, p.MC)
	if err != nil {
		return stepFail(2, err)
	}
	if deepVerify {
		_ = removeAll(mcDir, "versions", p.MC, "natives")
	}
	if err := installLibraries(mcDir, v, p.MC); err != nil {
		return stepFail(2, err)
	}
	ui.progress(-2, "")
	ui.step(2, "done", "Bibliotheken und Assets bereit")

	ui.step(3, "run", "Java-Laufzeit pruefen...")
	if strings.TrimSpace(p.JavaPath) == "" {
		if _, err := ensureRuntime(mcDir, v.JavaVersion.Component); err != nil {
			return stepFail(3, err)
		}
	}
	ui.progress(-2, "")
	ui.step(3, "done", orDefault(v.JavaVersion.Component, "Java bereit"))
	ui.step(4, "done", "Vanilla - keine Mods")
	ui.step(5, "done", "Vanilla - kein JenoXx-Mod")
	profiles.update(p.ID, func(q *Profile) { q.Ready = true })
	return nil
}

func removeAll(base string, parts ...string) error {
	return os.RemoveAll(filepath.Join(append([]string{base}, parts...)...))
}
