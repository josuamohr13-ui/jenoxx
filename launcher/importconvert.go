package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"net/url"
	"path/filepath"
	"strings"
)

// Forge/NeoForge -> Fabric: Jede Mod-Datei wird ueber ihren SHA-1 auf Modrinth gesucht. Kennt Modrinth das Projekt,
// kommt dessen neueste Fabric-Version fuer dieselbe Minecraft-Version ins neue Profil - samt Pflicht-Abhaengigkeiten
// und Fabric API. Was es nicht fuer Fabric gibt, fehlt danach (die Anzahl steht im Protokoll).

const fabricAPIProject = "P7dR8mSH"

type mrFile struct {
	URL      string `json:"url"`
	Filename string `json:"filename"`
	Primary  bool   `json:"primary"`
	Size     int64  `json:"size"`
	Hashes   struct {
		SHA1 string `json:"sha1"`
	} `json:"hashes"`
}

type mrVersion struct {
	ProjectID    string   `json:"project_id"`
	Loaders      []string `json:"loaders"`
	Files        []mrFile `json:"files"`
	Dependencies []struct {
		ProjectID      string `json:"project_id"`
		DependencyType string `json:"dependency_type"`
	} `json:"dependencies"`
}

func (v mrVersion) file() (mrFile, bool) {
	for _, f := range v.Files {
		if f.Primary {
			return f, true
		}
	}
	if len(v.Files) > 0 {
		return v.Files[0], true
	}
	return mrFile{}, false
}

// convertToFabric laedt fuer die Jars die Fabric-Versionen nach dst. Rueckgabe: geladene Mods, fehlende Mods.
func convertToFabric(jars []string, mc, dst string) (int, int, error) {
	if len(jars) == 0 {
		return 0, 0, nil
	}
	var hashes []string
	for _, j := range jars {
		if h, err := fileSHA1(j); err == nil {
			hashes = append(hashes, h)
		}
	}
	body, _ := json.Marshal(map[string]any{"hashes": hashes, "algorithm": "sha1", "loaders": []string{"fabric"}, "game_versions": []string{mc}})
	code, data, err := modrinthRequest("POST", "/version_files/update", body)
	if err != nil {
		return 0, 0, err
	}
	if code != 200 {
		return 0, 0, fmt.Errorf("Modrinth antwortet mit HTTP %d", code)
	}
	var found map[string]mrVersion
	if err := json.Unmarshal(data, &found); err != nil {
		return 0, 0, errors.New("Modrinth-Antwort unlesbar")
	}

	want := map[string]mrVersion{} // Projekt -> Fabric-Version
	for _, v := range found {
		if v.ProjectID != "" && hasFabric(v.Loaders) {
			want[v.ProjectID] = v
		}
	}
	missing := len(jars) - len(want)
	if missing < 0 {
		missing = 0
	}
	if len(want) > 0 {
		if _, ok := want[fabricAPIProject]; !ok {
			if v, ok := latestFabric(fabricAPIProject, mc); ok {
				want[fabricAPIProject] = v
			}
		}
	}
	// Pflicht-Abhaengigkeiten (zwei Ebenen reichen fuer praktisch alle Mods)
	for round := 0; round < 2; round++ {
		for _, v := range snapshot(want) {
			for _, d := range v.Dependencies {
				if d.DependencyType != "required" || d.ProjectID == "" {
					continue
				}
				if _, ok := want[d.ProjectID]; ok {
					continue
				}
				if dv, ok := latestFabric(d.ProjectID, mc); ok {
					want[d.ProjectID] = dv
				}
			}
		}
	}

	n := 0
	for _, v := range want {
		f, ok := v.file()
		if !ok {
			continue
		}
		u, err := url.Parse(f.URL)
		name := filepath.Base(f.Filename)
		if err != nil || u.Scheme != "https" || u.Hostname() != "cdn.modrinth.com" || !strings.HasSuffix(strings.ToLower(name), ".jar") ||
			name != f.Filename || strings.ContainsAny(name, `/\:*?"<>|`) {
			continue
		}
		if err := fetchVerified(f.URL, filepath.Join(dst, name), f.Hashes.SHA1, f.Size); err != nil {
			return n, missing, err
		}
		n++
	}
	return n, missing, nil
}

func snapshot(m map[string]mrVersion) []mrVersion {
	out := make([]mrVersion, 0, len(m))
	for _, v := range m {
		out = append(out, v)
	}
	return out
}

func hasFabric(loaders []string) bool {
	for _, l := range loaders {
		if l == "fabric" {
			return true
		}
	}
	return false
}

// latestFabric: neueste Fabric-Version eines Projekts fuer mc.
func latestFabric(project, mc string) (mrVersion, bool) {
	if strings.ContainsAny(project, "/?&#. ") {
		return mrVersion{}, false
	}
	q := "?loaders=" + url.QueryEscape(`["fabric"]`) + "&game_versions=" + url.QueryEscape(`["`+mc+`"]`)
	code, data, err := modrinthRequest("GET", "/project/"+project+"/version"+q, nil)
	if err != nil || code != 200 {
		return mrVersion{}, false
	}
	var list []mrVersion
	if json.Unmarshal(data, &list) != nil || len(list) == 0 {
		return mrVersion{}, false
	}
	return list[0], true
}
