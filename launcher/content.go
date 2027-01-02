package main

// Ressourcenpakete, Shader, Screenshots und Welten eines Profils.

import (
	"bufio"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"time"
)

var contentKinds = map[string]string{"resourcepacks": "resourcepacks", "shaderpacks": "shaderpacks"}

var reContentName = regexp.MustCompile(`^[A-Za-z0-9._+()\[\]!&,' \-]{1,180}$`)

// safeChild prueft einen Datei-/Ordnernamen direkt in einem Ordner.
func safeChild(name string) (string, error) {
	if name == "" || name != filepath.Base(name) || strings.ContainsAny(name, `/\:`) || name == "." || name == ".." || strings.Contains(name, "..") {
		return "", errors.New("ungueltiger Name")
	}
	if !reContentName.MatchString(name) {
		return "", errors.New("Name enthaelt unerlaubte Zeichen")
	}
	return name, nil
}

func contentDir(id, kind string) (Profile, string, error) {
	p, err := profileByID(id)
	if err != nil {
		return p, "", err
	}
	sub, ok := contentKinds[kind]
	if !ok {
		return p, "", errors.New("unbekannte Art")
	}
	mcDir, err := minecraftDir()
	if err != nil {
		return p, "", err
	}
	return p, filepath.Join(profileGameDir(mcDir, p), sub), nil
}

type contentItem struct {
	File    string `json:"file"`
	Size    int64  `json:"size"`
	Folder  bool   `json:"folder"`
	Enabled bool   `json:"enabled"`
}

// ---------- options.txt (aktive Ressourcenpakete) ----------

func readOptionLines(path string) []string {
	f, err := os.Open(path)
	if err != nil {
		return nil
	}
	defer f.Close()
	var lines []string
	sc := bufio.NewScanner(io.LimitReader(f, 4<<20))
	sc.Buffer(make([]byte, 64<<10), 1<<20)
	for sc.Scan() {
		lines = append(lines, sc.Text())
	}
	return lines
}

func activePacks(gameDir string) []string {
	for _, l := range readOptionLines(filepath.Join(gameDir, "options.txt")) {
		if strings.HasPrefix(l, "resourcePacks:") {
			var list []string
			if json.Unmarshal([]byte(strings.TrimPrefix(l, "resourcePacks:")), &list) == nil {
				return list
			}
		}
	}
	return nil
}

func setActivePacks(gameDir string, list []string) error {
	path := filepath.Join(gameDir, "options.txt")
	lines := readOptionLines(path)
	b, _ := json.Marshal(list)
	entry := "resourcePacks:" + string(b)
	found := false
	for i, l := range lines {
		if strings.HasPrefix(l, "resourcePacks:") {
			lines[i], found = entry, true
		}
	}
	if !found {
		lines = append(lines, entry)
	}
	if err := os.MkdirAll(gameDir, 0o755); err != nil {
		return err
	}
	return os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o644)
}

// ---------- Iris (aktiver Shader) ----------

func irisPath(gameDir string) string { return filepath.Join(gameDir, "config", "iris.properties") }

func activeShader(gameDir string) string {
	enabled, pack := true, ""
	for _, l := range readOptionLines(irisPath(gameDir)) {
		if v, ok := strings.CutPrefix(l, "shaderPack="); ok {
			pack = strings.TrimSpace(v)
		}
		if v, ok := strings.CutPrefix(l, "enableShaders="); ok {
			enabled = strings.TrimSpace(v) == "true"
		}
	}
	if !enabled {
		return ""
	}
	return pack
}

func setActiveShader(gameDir, pack string) error {
	path := irisPath(gameDir)
	lines := readOptionLines(path)
	set := func(key, val string) {
		for i, l := range lines {
			if strings.HasPrefix(l, key+"=") {
				lines[i] = key + "=" + val
				return
			}
		}
		lines = append(lines, key+"="+val)
	}
	if pack == "" {
		set("enableShaders", "false")
	} else {
		set("shaderPack", pack)
		set("enableShaders", "true")
	}
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return err
	}
	return os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o644)
}

// ---------- HTTP ----------

func (s *server) contentList(w http.ResponseWriter, r *http.Request) {
	kind := r.URL.Query().Get("kind")
	p, dir, err := contentDir(r.URL.Query().Get("id"), kind)
	if err != nil {
		fail(w, 404, err)
		return
	}
	mcDir, _ := minecraftDir()
	gameDir := profileGameDir(mcDir, p)
	active := map[string]bool{}
	if kind == "resourcepacks" {
		for _, a := range activePacks(gameDir) {
			active[strings.TrimPrefix(a, "file/")] = true
		}
	} else if a := activeShader(gameDir); a != "" {
		active[a] = true
	}
	items := []contentItem{}
	entries, _ := os.ReadDir(dir)
	for _, e := range entries {
		n := e.Name()
		if strings.HasPrefix(n, ".") || strings.HasSuffix(n, ".part") || strings.HasSuffix(n, ".txt") {
			continue
		}
		if !e.IsDir() && !strings.HasSuffix(strings.ToLower(n), ".zip") {
			continue
		}
		it := contentItem{File: n, Folder: e.IsDir(), Enabled: active[n]}
		if info, err := e.Info(); err == nil && !e.IsDir() {
			it.Size = info.Size()
		}
		items = append(items, it)
	}
	sort.Slice(items, func(i, j int) bool { return strings.ToLower(items[i].File) < strings.ToLower(items[j].File) })
	writeJSON(w, 200, map[string]any{"items": items, "irisInstalled": irisInstalled(p)})
}

// irisInstalled: Shader brauchen die Mod Iris (Fabric).
func irisInstalled(p Profile) bool {
	dir, err := modsDirOf(p)
	if err != nil {
		return false
	}
	m, _ := filepath.Glob(filepath.Join(dir, "iris*.jar"))
	if len(m) > 0 {
		return true
	}
	for _, mi := range listMods(dir) {
		if mi.Enabled && readModMeta(filepath.Join(dir, mi.File)).ID == "iris" {
			return true
		}
	}
	return false
}

func (s *server) contentToggle(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID   string `json:"id"`
		Kind string `json:"kind"`
		File string `json:"file"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	p, dir, err := contentDir(b.ID, b.Kind)
	if err != nil {
		fail(w, 404, err)
		return
	}
	if isRunning(p.ID) {
		fail(w, 409, errors.New("Bitte zuerst Minecraft beenden (sonst ueberschreibt das Spiel die Auswahl)."))
		return
	}
	name, err := safeChild(b.File)
	if err != nil {
		fail(w, 400, err)
		return
	}
	if !exists(filepath.Join(dir, name)) {
		fail(w, 404, errors.New("Datei nicht gefunden"))
		return
	}
	mcDir, _ := minecraftDir()
	gameDir := profileGameDir(mcDir, p)
	if b.Kind == "resourcepacks" {
		list := activePacks(gameDir)
		if list == nil {
			list = []string{"vanilla"}
			if !p.isVanilla() {
				list = append(list, "fabric")
			}
		}
		key, on := "file/"+name, false
		out := []string{}
		for _, x := range list {
			if x == key {
				on = true
				continue
			}
			out = append(out, x)
		}
		if !on {
			out = append(out, key)
		}
		err = setActivePacks(gameDir, out)
	} else {
		if activeShader(gameDir) == name {
			name = ""
		}
		err = setActiveShader(gameDir, name)
	}
	if err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) contentDelete(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID   string `json:"id"`
		Kind string `json:"kind"`
		File string `json:"file"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	_, dir, err := contentDir(b.ID, b.Kind)
	if err != nil {
		fail(w, 404, err)
		return
	}
	name, err := safeChild(b.File)
	if err != nil {
		fail(w, 400, err)
		return
	}
	if err := os.RemoveAll(filepath.Join(dir, name)); err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func safeZipName(n string) (string, error) {
	name, err := safeChild(n)
	if err != nil {
		return "", err
	}
	if !strings.HasSuffix(strings.ToLower(name), ".zip") {
		return "", errors.New("nur .zip-Dateien erlaubt")
	}
	return name, nil
}

func (s *server) contentInstall(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID       string `json:"id"`
		Kind     string `json:"kind"`
		URL      string `json:"url"`
		Filename string `json:"filename"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	_, dir, err := contentDir(b.ID, b.Kind)
	if err != nil {
		fail(w, 404, err)
		return
	}
	name, err := safeZipName(b.Filename)
	if err != nil {
		fail(w, 400, err)
		return
	}
	u, err := url.Parse(b.URL)
	if err != nil || u.Scheme != "https" || u.Hostname() != "cdn.modrinth.com" {
		fail(w, 400, errors.New("nur Downloads von cdn.modrinth.com erlaubt"))
		return
	}
	if err := os.MkdirAll(dir, 0o755); err != nil {
		fail(w, 500, err)
		return
	}
	if err := fetchMod(b.URL, filepath.Join(dir, name), ""); err != nil {
		fail(w, 502, err)
		return
	}
	logln("Installiert: " + name)
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) contentUpload(w http.ResponseWriter, r *http.Request) {
	q := r.URL.Query()
	_, dir, err := contentDir(q.Get("id"), q.Get("kind"))
	if err != nil {
		fail(w, 404, err)
		return
	}
	name, err := safeZipName(q.Get("filename"))
	if err != nil {
		fail(w, 400, err)
		return
	}
	r.Body = http.MaxBytesReader(w, r.Body, 600<<20)
	if err := os.MkdirAll(dir, 0o755); err != nil {
		fail(w, 500, err)
		return
	}
	tmp := filepath.Join(dir, name+".part")
	f, err := os.Create(tmp)
	if err != nil {
		fail(w, 500, err)
		return
	}
	head := make([]byte, 2)
	n, _ := io.ReadFull(r.Body, head)
	if n < 2 || string(head) != "PK" {
		f.Close()
		os.Remove(tmp)
		fail(w, 400, errors.New("Datei ist keine gueltige .zip"))
		return
	}
	_, _ = f.Write(head)
	_, cerr := io.Copy(f, r.Body)
	f.Close()
	if cerr != nil {
		os.Remove(tmp)
		fail(w, 400, cerr)
		return
	}
	if err := os.Rename(tmp, filepath.Join(dir, name)); err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// ---------- Screenshots ----------

type shotItem struct {
	File string `json:"file"`
	Size int64  `json:"size"`
	Time string `json:"time"`
}

func shotsDir(id string) (string, error) {
	p, err := profileByID(id)
	if err != nil {
		return "", err
	}
	mcDir, err := minecraftDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(profileGameDir(mcDir, p), "screenshots"), nil
}

func (s *server) screenshots(w http.ResponseWriter, r *http.Request) {
	dir, err := shotsDir(r.URL.Query().Get("id"))
	if err != nil {
		fail(w, 404, err)
		return
	}
	entries, _ := os.ReadDir(dir)
	items := []shotItem{}
	for _, e := range entries {
		if e.IsDir() || !strings.HasSuffix(strings.ToLower(e.Name()), ".png") {
			continue
		}
		info, err := e.Info()
		if err != nil {
			continue
		}
		items = append(items, shotItem{File: e.Name(), Size: info.Size(), Time: info.ModTime().Format(time.RFC3339)})
	}
	sort.Slice(items, func(i, j int) bool { return items[i].Time > items[j].Time })
	if len(items) > 500 {
		items = items[:500]
	}
	writeJSON(w, 200, map[string]any{"items": items})
}

func (s *server) screenshotFile(w http.ResponseWriter, r *http.Request) {
	dir, err := shotsDir(r.URL.Query().Get("id"))
	if err != nil {
		http.NotFound(w, r)
		return
	}
	name, err := safeChild(r.URL.Query().Get("f"))
	if err != nil || !strings.HasSuffix(strings.ToLower(name), ".png") {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", "image/png")
	w.Header().Set("Cache-Control", "max-age=600")
	http.ServeFile(w, r, filepath.Join(dir, name))
}

func (s *server) screenshotDelete(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID   string `json:"id"`
		File string `json:"file"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	dir, err := shotsDir(b.ID)
	if err != nil {
		fail(w, 404, err)
		return
	}
	name, err := safeChild(b.File)
	if err != nil || !strings.HasSuffix(strings.ToLower(name), ".png") {
		fail(w, 400, errors.New("ungueltiger Name"))
		return
	}
	if err := os.Remove(filepath.Join(dir, name)); err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// ---------- Welten ----------

type worldItem struct {
	Folder     string `json:"folder"`
	LastPlayed string `json:"lastPlayed"`
	Icon       bool   `json:"icon"`
}

func (s *server) worlds(w http.ResponseWriter, r *http.Request) {
	p, err := profileByID(r.URL.Query().Get("id"))
	if err != nil {
		fail(w, 404, err)
		return
	}
	mcDir, _ := minecraftDir()
	dir := filepath.Join(profileGameDir(mcDir, p), "saves")
	entries, _ := os.ReadDir(dir)
	items := []worldItem{}
	for _, e := range entries {
		if !e.IsDir() {
			continue
		}
		st, err := os.Stat(filepath.Join(dir, e.Name(), "level.dat"))
		if err != nil {
			continue
		}
		items = append(items, worldItem{Folder: e.Name(), LastPlayed: st.ModTime().Format(time.RFC3339), Icon: exists(filepath.Join(dir, e.Name(), "icon.png"))})
	}
	sort.Slice(items, func(i, j int) bool { return items[i].LastPlayed > items[j].LastPlayed })
	writeJSON(w, 200, map[string]any{"items": items})
}

func (s *server) worldIcon(w http.ResponseWriter, r *http.Request) {
	p, err := profileByID(r.URL.Query().Get("id"))
	if err != nil {
		http.NotFound(w, r)
		return
	}
	name := r.URL.Query().Get("w")
	if name == "" || name != filepath.Base(name) || strings.ContainsAny(name, `/\`) || strings.Contains(name, "..") {
		http.NotFound(w, r)
		return
	}
	mcDir, _ := minecraftDir()
	w.Header().Set("Content-Type", "image/png")
	http.ServeFile(w, r, filepath.Join(profileGameDir(mcDir, p), "saves", name, "icon.png"))
}
