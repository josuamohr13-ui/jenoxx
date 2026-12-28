package main

import (
	"errors"
	"net/http"
	"os/exec"
)

func (s *server) fpsCapGet(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, map[string]any{"cap": driverFpsCap(), "amd": amdSoftware() != ""})
}

// fpsCapOpen oeffnet die Einstellungen des Treibers; geaendert wird dort nur, was der Nutzer selbst umstellt.
func (s *server) fpsCapOpen(w http.ResponseWriter, r *http.Request) {
	p := amdSoftware()
	if p == "" {
		fail(w, 404, errors.New("AMD Software wurde nicht gefunden"))
		return
	}
	if err := exec.Command(p).Start(); err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]any{"ok": true})
}
