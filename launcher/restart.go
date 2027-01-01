package main

import (
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"time"
)

// Schnell-Neustart aus dem Spiel: Die Mod "Hotwire" legt vor dem Schliessen einen Zettel in den Profilordner. Nach dem
// Ende oeffnet der Launcher dasselbe Profil wieder und geht auf denselben Server oder in dieselbe Welt zurueck.

type restartTarget struct {
	Server string `json:"server"`
	World  string `json:"world"`
}

func restartFile(gameDir string) string { return filepath.Join(gameDir, ".jenoxx-restart.json") }

// restartWish liest den Zettel und raeumt ihn weg; er zaehlt nur, wenn er aus diesem Start stammt.
func restartWish(gameDir string, started time.Time) (restartTarget, bool) {
	var t restartTarget
	f := restartFile(gameDir)
	st, err := os.Stat(f)
	if err != nil {
		return t, false
	}
	b := readHead(f, 4<<10)
	_ = os.Remove(f)
	if st.ModTime().Before(started.Add(-2*time.Second)) || json.Unmarshal([]byte(b), &t) != nil {
		return restartTarget{}, false
	}
	if t.Server != "" {
		if t.Server, err = validateServer(t.Server); err != nil {
			t.Server = ""
		}
	}
	if t.World != "" { // nur ein echter Ordner in saves
		w := t.World
		if w != filepath.Base(w) || strings.HasPrefix(w, ".") || strings.HasPrefix(w, "-") || strings.ContainsAny(w, `/\:`) {
			w = ""
		} else if d, err := os.Stat(filepath.Join(gameDir, "saves", w)); err != nil || !d.IsDir() {
			w = ""
		}
		t.World = w
	}
	return t, true
}

func restartGame(id, account string, t restartTarget) {
	p, ok := profiles.get(id)
	if !ok {
		return
	}
	p.world = t.World
	if t.World == "" && t.Server != "" {
		p.Server = t.Server
	}
	logln("Minecraft wird nach Hotwire neu gestartet.")
	if err := launchGame(p, account); err != nil {
		logln("FEHLER: " + err.Error())
		cloud.srv.afterGame(true) // Fenster zurueckholen, damit man es sieht
	}
}
