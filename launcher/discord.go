package main

import (
	"errors"
	"net/http"
	"os"
	"path/filepath"
	"strings"
)

// Discord-Status: ob Freunde auf Discord sehen, dass man mit dem JenoXx Client spielt. Der Schalter steht in der
// Datei "discord.txt" im Launcher-Ordner (on oder off), denn der Mod im Spiel hat denselben (DiscordStatus.java,
// er bekommt den Ordner per -Djenoxx.home). Fehlt die Datei, ist er an.
func discordPath() string {
	wd, err := workDir()
	if err != nil {
		return ""
	}
	return filepath.Join(wd, "discord.txt")
}

func discordShown() bool {
	b, err := os.ReadFile(discordPath())
	return err != nil || strings.TrimSpace(string(b)) != "off"
}

func setDiscordShown(on bool) error {
	p := discordPath()
	if p == "" {
		return errors.New("Launcher-Ordner nicht gefunden")
	}
	s := "off"
	if on {
		s = "on"
	}
	return os.WriteFile(p, []byte(s), 0o644)
}

func (s *server) discordGet(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, map[string]bool{"on": discordShown()})
}

func (s *server) discordSet(w http.ResponseWriter, r *http.Request) {
	var b struct {
		On bool `json:"on"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if err := setDiscordShown(b.On); err != nil {
		fail(w, 500, err)
		return
	}
	s.discordGet(w, r)
}
