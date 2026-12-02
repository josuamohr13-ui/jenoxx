package main

import (
	"archive/zip"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strings"
	"time"
)

// Export eines Profils als Modrinth-Modpack (.mrpack): Mods, Ressourcenpakete und Shader von Modrinth stehen als
// Download-Link drin, alles andere (eigene Mods, Konfiguration) liegt unter overrides/. Eingehaengte Unterpacks
// werden mit exportiert. Die Datei kann JenoXx selbst wieder importieren - und auch Modrinth, Prism und Co.

var reFileName = regexp.MustCompile(`[^A-Za-z0-9._+()\[\] \-]+`)

// exportDir: Downloads-Ordner des Benutzers (sonst der Launcher-Ordner).
func exportDir() (string, error) {
	if home, err := os.UserHomeDir(); err == nil {
		d := filepath.Join(home, "Downloads")
		if st, err := os.Stat(d); err == nil && st.IsDir() {
			return d, nil
		}
	}
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	d := filepath.Join(wd, "exports")
	return d, os.MkdirAll(d, 0o755)
}

type exportItem struct {
	rel  string // Pfad im Spiel (mit "/")
	full string // Datei auf der Platte
	sha  string
	size int64
}

// exportPack baut die .mrpack-Datei. withConfig: auch options.txt, servers.dat und config/ mitnehmen.
func exportPack(p Profile, withConfig bool) (string, int, error) {
	if p.isVanilla() || p.isSub() {
		return "", 0, errors.New("Exportieren geht nur mit Fabric-Profilen")
	}
	mcDir, err := minecraftDir()
	if err != nil {
		return "", 0, err
	}
	var items []exportItem
	seen := map[string]bool{}
	addFrom := func(q Profile, onlyContent bool) error {
		files, err := cloud.cloudFiles(q)
		if err != nil {
			return err
		}
		game := profileGameDir(mcDir, q)
		for _, f := range files {
			if f.Path == cloudPackPath || strings.HasSuffix(f.Path, ".jar.disabled") {
				continue
			}
			isConfig := !strings.HasPrefix(f.Path, "mods/") && !strings.HasPrefix(f.Path, "resourcepacks/") && !strings.HasPrefix(f.Path, "shaderpacks/")
			if isConfig && (onlyContent || !withConfig) {
				continue
			}
			if seen[f.Path] {
				continue
			}
			seen[f.Path] = true
			items = append(items, exportItem{rel: f.Path, full: filepath.Join(game, filepath.FromSlash(f.Path)), sha: f.SHA1, size: f.Size})
		}
		return nil
	}
	if err := addFrom(p, false); err != nil {
		return "", 0, err
	}
	// Basis-Mods (Fabric API, JenoXx-Mod) gehoeren dazu, damit das Pack auch woanders laeuft
	game := profileGameDir(mcDir, p)
	for _, m := range listMods(filepath.Join(game, "mods")) {
		if m.Core && m.Enabled {
			full := filepath.Join(game, "mods", m.File)
			if sum, err := fileSHA1(full); err == nil {
				items = append(items, exportItem{rel: "mods/" + m.File, full: full, sha: sum, size: m.Size})
			}
		}
	}
	for _, id := range p.Subs {
		if sp, err := profileByID(id); err == nil && sp.isSub() && sp.MC == p.MC {
			if err := addFrom(sp, true); err != nil {
				return "", 0, err
			}
		}
	}
	var shas []string
	for _, it := range items {
		shas = append(shas, it.sha)
	}
	hits := cloud.resolveModrinth(shas)

	loader := p.Loader
	if loader == "" {
		if l, err := latestLoader(p.MC); err == nil {
			loader = l
		}
	}
	if loader == "" {
		return "", 0, errors.New("Fabric-Version unbekannt - Profil einmal installieren und erneut versuchen")
	}
	idx := mrpackIndex{FormatVersion: 1, Game: "minecraft", Name: p.Name, VersionID: time.Now().Format("2006.01.02"),
		Dependencies: map[string]string{"minecraft": p.MC, "fabric-loader": loader}}
	var overrides []exportItem
	for _, it := range items {
		h := hits[it.sha]
		if h.URL != "" && h.SHA512 != "" {
			f := mrpackFile{Path: it.rel, Hashes: map[string]string{"sha1": it.sha, "sha512": h.SHA512}, Downloads: []string{h.URL}, FileSize: it.size}
			f.Env.Client, f.Env.Server = "required", "required"
			if !strings.HasPrefix(it.rel, "mods/") {
				f.Env.Server = "unsupported"
			}
			idx.Files = append(idx.Files, f)
		} else {
			overrides = append(overrides, it)
		}
	}

	dir, err := exportDir()
	if err != nil {
		return "", 0, err
	}
	base := strings.TrimSpace(reFileName.ReplaceAllString(p.Name, "_"))
	if base == "" {
		base = "JenoXx-Pack"
	}
	out := filepath.Join(dir, base+".mrpack")
	for i := 2; exists(out) && i < 100; i++ {
		out = filepath.Join(dir, fmt.Sprintf("%s (%d).mrpack", base, i))
	}
	tmp := out + ".part"
	f, err := os.Create(tmp)
	if err != nil {
		return "", 0, err
	}
	zw := zip.NewWriter(f)
	fail := func(err error) (string, int, error) {
		zw.Close()
		f.Close()
		os.Remove(tmp)
		return "", 0, err
	}
	now := time.Now()
	create := func(name string) (io.Writer, error) {
		return zw.CreateHeader(&zip.FileHeader{Name: name, Method: zip.Deflate, Modified: now})
	}
	w, err := create("modrinth.index.json")
	if err != nil {
		return fail(err)
	}
	enc := json.NewEncoder(w)
	enc.SetIndent("", "  ")
	if err := enc.Encode(idx); err != nil {
		return fail(err)
	}
	for _, it := range overrides {
		src, err := os.Open(it.full)
		if err != nil {
			return fail(err)
		}
		w, err := create("overrides/" + it.rel)
		if err == nil {
			_, err = io.Copy(w, src)
		}
		src.Close()
		if err != nil {
			return fail(err)
		}
	}
	if err := zw.Close(); err != nil {
		return fail(err)
	}
	if err := f.Close(); err != nil {
		os.Remove(tmp)
		return "", 0, err
	}
	if err := os.Rename(tmp, out); err != nil {
		return "", 0, err
	}
	return out, len(items), nil
}

func (s *server) profileExport(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID     string `json:"id"`
		Config bool   `json:"config"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	p, err := profileByID(b.ID)
	if err != nil {
		fail(w, 404, err)
		return
	}
	path, n, err := exportPack(p, b.Config)
	if err != nil {
		fail(w, 400, err)
		return
	}
	logln(fmt.Sprintf("Modpack exportiert: %s (%d Dateien)", path, n))
	if runtime.GOOS == "windows" {
		_ = exec.Command("explorer.exe", "/select,", path).Start()
	}
	writeJSON(w, 200, map[string]any{"path": path, "files": n})
}
