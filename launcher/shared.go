package main

import (
	"errors"
	"net/http"
	"os"
	"path/filepath"
	"sort"
	"strings"
)

// Packs, die ein anderer Spieler im Spiel geteilt hat (Mod: SharePack.java). Sie liegen als .mrpack in
// <Launcher-Ordner>/shared; der Launcher fragt, ob daraus ein eigenes Profil werden soll.

type sharedPack struct {
	File string `json:"file"`
	Name string `json:"name"`
	MC   string `json:"mc"`
	Mods int    `json:"mods"`
	Size int64  `json:"size"`
	when int64
}

func sharedDir() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(wd, "shared"), nil
}

// sharedFile prueft den Namen: nur eine .mrpack-Datei direkt in diesem Ordner.
func sharedFile(name string) (string, error) {
	d, err := sharedDir()
	if err != nil {
		return "", err
	}
	if name == "" || name != filepath.Base(name) || strings.ContainsAny(name, `/\:`) || !strings.HasSuffix(strings.ToLower(name), ".mrpack") {
		return "", errors.New("unbekannte Datei")
	}
	p := filepath.Join(d, name)
	if st, err := os.Lstat(p); err != nil || !st.Mode().IsRegular() {
		return "", errors.New("das Pack ist nicht mehr da")
	}
	return p, nil
}

func sharedPacks() []sharedPack {
	out := []sharedPack{}
	d, err := sharedDir()
	if err != nil {
		return out
	}
	es, _ := os.ReadDir(d)
	for _, e := range es {
		p, err := sharedFile(e.Name())
		if err != nil {
			continue
		}
		idx, err := readMrpackIndex(p)
		if err != nil {
			continue // kaputt oder nicht erlaubt
		}
		s := sharedPack{File: e.Name(), Name: idx.Name, MC: idx.Dependencies["minecraft"], Mods: len(idx.Files)}
		if st, err := e.Info(); err == nil {
			s.Size, s.when = st.Size(), st.ModTime().Unix()
		}
		out = append(out, s)
	}
	sort.Slice(out, func(i, j int) bool { return out[i].when > out[j].when })
	return out
}

func (s *server) sharedList(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, map[string]any{"packs": sharedPacks()})
}

func (s *server) sharedImport(w http.ResponseWriter, r *http.Request) {
	var b struct {
		File string `json:"file"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	f, err := sharedFile(b.File)
	if err != nil {
		fail(w, 404, err)
		return
	}
	p, err := importPackFile(f)
	if err != nil {
		fail(w, 400, err)
		return
	}
	_ = os.Remove(f) // das Profil hat seine eigene Kopie
	logln("Geteiltes Pack uebernommen: " + p.Name + " (Minecraft " + p.MC + ")")
	mcDir, _ := minecraftDir()
	writeJSON(w, 200, viewOf(mcDir, p))
}

func (s *server) sharedRemove(w http.ResponseWriter, r *http.Request) {
	var b struct {
		File string `json:"file"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	f, err := sharedFile(b.File)
	if err == nil {
		err = os.Remove(f)
	}
	if err != nil {
		fail(w, 404, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}
