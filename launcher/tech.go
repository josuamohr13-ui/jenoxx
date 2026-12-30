package main

import (
	"encoding/json"
	"net/http"
	"path/filepath"
)

// techInfo: was in Dev JenoXx unter "Computer und Mods" gezaehlt wird. Geht nur raus, wenn der Spieler Ja gesagt hat (ShareTech).
type techInfo struct {
	OS   string      `json:"os"`
	RAM  int         `json:"ram,omitempty"`  // GB im PC
	PRAM int         `json:"pram,omitempty"` // GB fuer Minecraft
	GPU  string      `json:"gpu,omitempty"`
	LV   string      `json:"lv"`
	Mods [][2]string `json:"mods"`
}

// lastProfile: das zuletzt gespielte Profil mit Mods.
func lastProfile() (Profile, bool) {
	var best Profile
	for _, p := range profiles.all() {
		if !p.isVanilla() && !p.isSub() && p.LastPlayed > best.LastPlayed {
			best = p
		}
	}
	return best, best.ID != ""
}

func buildTech(p Profile, modsDir string) techInfo {
	t := techInfo{OS: osName(), RAM: (totalRAMMB() + 512) / 1024, PRAM: (p.RAM + 512) / 1024, GPU: gpuName(), LV: launcherVersion(), Mods: [][2]string{}}
	mods := listMods(modsDir)
	fillModMeta(modsDir, mods)
	size := 0
	for _, m := range mods {
		if !m.Enabled || m.Core || m.ID == "" { // eigene Mods hat ohnehin jeder
			continue
		}
		name := shorten(orDefault(m.Title, m.ID), 30)
		if size += len(m.ID) + len(name) + 8; size > 5000 { // eine Nachricht an den Server darf hoechstens 8 KB haben
			break
		}
		t.Mods = append(t.Mods, [2]string{m.ID, name})
	}
	return t
}

func (s *server) techHandler(w http.ResponseWriter, r *http.Request) {
	p, ok := lastProfile()
	if !ok {
		writeJSON(w, 200, map[string]string{"text": ""})
		return
	}
	mcDir, _ := minecraftDir()
	b, _ := json.Marshal(buildTech(p, filepath.Join(profileGameDir(mcDir, p), "mods")))
	writeJSON(w, 200, map[string]string{"text": string(b)})
}
