package main

import (
	"bytes"
	"crypto/rand"
	"crypto/sha1"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Cloud-Sync: Profile wandern mit dem Minecraft-Konto von PC zu PC.
//
// Gesichert werden die Profil-Einstellungen und die Dateien, die ein Profil ausmachen: Mods, Ressourcenpakete,
// Shader, options.txt, servers.dat und der config-Ordner (keine Welten, keine Screenshots). Dateien, die es auf
// Modrinth gibt, landen nur als Download-Link in der Cloud; alles andere wird hochgeladen (friend-server/src/cloud.js).
//
// Ablauf: alle 45 Sekunden (und sofort nach dem Schliessen von Minecraft) vergleicht der Launcher jedes Profil mit
// dem Stand der letzten Synchronisation. Hat sich nur hier etwas geaendert -> hochladen; nur in der Cloud ->
// uebernehmen; beides -> die Cloud gewinnt, ausser das Spiel wurde gerade hier geschlossen. Laufende Profile werden
// nie angefasst. Dateien, die beim Uebernehmen wegfallen, landen in "<Spielordner>/.jenoxx-cloud-alt".

const (
	cloudEvery     = 45 * time.Second
	cloudMaxBlob   = 24 << 20
	cloudMaxConfig = 1 << 20
	cloudConfigSum = 8 << 20
	cloudConfigMax = 2000
	cloudAltDir    = ".jenoxx-cloud-alt"
	cloudPackPath  = "@pack" // die .mrpack-Datei eines importierten Modpacks
)

type cloudFile struct {
	Path string `json:"path"`
	SHA1 string `json:"sha1"`
	Size int64  `json:"size"`
	URL  string `json:"url,omitempty"`  // Modrinth-Download
	Blob bool   `json:"blob,omitempty"` // liegt in der Cloud
}

type cloudMeta struct {
	Name       string   `json:"name"`
	MC         string   `json:"mc"`
	Kind       string   `json:"kind,omitempty"`
	Icon       string   `json:"icon,omitempty"`
	RAM        int      `json:"ram"`
	JVMArgs    string   `json:"jvmArgs,omitempty"`
	Width      int      `json:"width,omitempty"`
	Height     int      `json:"height,omitempty"`
	Fullscreen bool     `json:"fullscreen,omitempty"`
	Subs       []string `json:"subs,omitempty"`
	Pack       string   `json:"pack,omitempty"`
	Created    string   `json:"created,omitempty"`
}

type cloudData struct {
	Meta  cloudMeta   `json:"meta"`
	Files []cloudFile `json:"files"`
}

type cloudEntry struct {
	ID      string    `json:"id"`
	Rev     int64     `json:"rev"`
	Device  string    `json:"device"`
	Deleted bool      `json:"deleted"`
	Data    cloudData `json:"data"`
}

type cloudKnown struct {
	Hash string `json:"hash"`
	Rev  int64  `json:"rev"`
}

type mrHit struct {
	URL    string `json:"url,omitempty"` // leer = nicht auf Modrinth
	SHA512 string `json:"sha512,omitempty"`
	At     int64  `json:"at,omitempty"`
}

type cloudStateFile struct {
	Device   string                           `json:"device"`
	Accounts map[string]map[string]cloudKnown `json:"accounts"` // UUID -> Profil -> Stand der letzten Synchronisation
	Modrinth map[string]mrHit                 `json:"modrinth"` // SHA-1 -> Download (Cache)
}

type cloudStatus struct {
	On      bool   `json:"on"`
	State   string `json:"state"` // off | login | idle | sync | ok | error
	Text    string `json:"text,omitempty"`
	Last    string `json:"last,omitempty"`
	Account string `json:"account,omitempty"`
	Count   int    `json:"count"` // Profile in der Cloud
}

type cloudSync struct {
	mu      sync.Mutex // schuetzt st, status, hashes
	run     sync.Mutex // nur ein Durchlauf gleichzeitig
	st      cloudStateFile
	loaded  bool
	status  cloudStatus
	hashes  map[string]hashEntry
	trigger chan string
	srv     *server
}

type hashEntry struct {
	size int64
	mod  time.Time
	sha  string
}

var cloud = &cloudSync{trigger: make(chan string, 16), hashes: map[string]hashEntry{}}

// cloudBaseURL: Adresse des JenoXx-Servers (zum Testen: JENOXX_CLOUD_URL).
func cloudBaseURL() string {
	if u := os.Getenv("JENOXX_CLOUD_URL"); u != "" {
		return strings.TrimRight(u, "/")
	}
	return "https://" + friendHost()
}

// ---------- Zustand ----------

func cloudStatePath() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(wd, "cloud.json"), nil
}

func (c *cloudSync) loadLocked() {
	if c.loaded {
		return
	}
	c.loaded = true
	if p, err := cloudStatePath(); err == nil {
		if data, err := os.ReadFile(p); err == nil {
			_ = json.Unmarshal(data, &c.st)
		}
	}
	if c.st.Device == "" {
		b := make([]byte, 8)
		_, _ = rand.Read(b)
		host, _ := os.Hostname()
		c.st.Device = strings.TrimSpace(clip(host, 40) + " " + hex.EncodeToString(b)[:6])
	}
	if c.st.Accounts == nil {
		c.st.Accounts = map[string]map[string]cloudKnown{}
	}
	if c.st.Modrinth == nil {
		c.st.Modrinth = map[string]mrHit{}
	}
}

func clip(s string, n int) string {
	if len(s) > n {
		return s[:n]
	}
	return s
}

func (c *cloudSync) saveLocked() {
	p, err := cloudStatePath()
	if err != nil {
		return
	}
	if data, err := json.Marshal(c.st); err == nil {
		tmp := p + ".tmp"
		if os.WriteFile(tmp, data, 0o644) == nil {
			_ = os.Rename(tmp, p)
		}
	}
}

func (c *cloudSync) known(uuid string) map[string]cloudKnown {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.loadLocked()
	out := map[string]cloudKnown{}
	for k, v := range c.st.Accounts[uuid] {
		out[k] = v
	}
	return out
}

func (c *cloudSync) setKnown(uuid, id string, k cloudKnown) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.loadLocked()
	if c.st.Accounts[uuid] == nil {
		c.st.Accounts[uuid] = map[string]cloudKnown{}
	}
	c.st.Accounts[uuid][id] = k
	c.saveLocked()
}

func (c *cloudSync) device() string {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.loadLocked()
	return c.st.Device
}

// An/Aus steht in der Datei "cloud.off" im Launcher-Ordner: so kann auch der JenoXx-Mod im Spiel den Sync
// umschalten (er bekommt den Ordner per -Djenoxx.home, siehe run.go). Fehlt die Datei, ist der Sync an.
func cloudOffPath() string {
	wd, err := workDir()
	if err != nil {
		return ""
	}
	return filepath.Join(wd, "cloud.off")
}

func cloudEnabled() bool {
	p := cloudOffPath()
	return p == "" || !exists(p)
}

func setCloudEnabled(on bool) error {
	p := cloudOffPath()
	if p == "" {
		return errors.New("Launcher-Ordner nicht gefunden")
	}
	if on {
		if err := os.Remove(p); err != nil && !errors.Is(err, fs.ErrNotExist) {
			return err
		}
		return nil
	}
	return os.WriteFile(p, []byte("Cloud-Sync ist aus. Datei loeschen = wieder an.\n"), 0o644)
}

// writeStatusFile: Stand fuer den Mod im Spiel (cloud-status.json im Launcher-Ordner).
func (c *cloudSync) writeStatusFile() {
	wd, err := workDir()
	if err != nil {
		return
	}
	st := c.getStatus()
	if data, err := json.Marshal(st); err == nil {
		_ = os.WriteFile(filepath.Join(wd, "cloud-status.json"), data, 0o644)
	}
}

func (c *cloudSync) setStatus(fn func(*cloudStatus)) {
	c.mu.Lock()
	fn(&c.status)
	c.mu.Unlock()
}

func (c *cloudSync) getStatus() cloudStatus {
	c.mu.Lock()
	defer c.mu.Unlock()
	s := c.status
	s.On = cloudEnabled()
	if !s.On {
		s.State = "off"
	}
	return s
}

// ---------- Dateien eines Profils ----------

// fileHash: SHA-1 mit Cache (Groesse + Aenderungszeit), damit nicht alle 45 Sekunden jede Mod neu gelesen wird.
func (c *cloudSync) fileHash(path string, st fs.FileInfo) (string, error) {
	c.mu.Lock()
	e, ok := c.hashes[path]
	c.mu.Unlock()
	if ok && e.size == st.Size() && e.mod.Equal(st.ModTime()) {
		return e.sha, nil
	}
	sum, err := fileSHA1(path)
	if err != nil {
		return "", err
	}
	c.mu.Lock()
	c.hashes[path] = hashEntry{size: st.Size(), mod: st.ModTime(), sha: sum}
	c.mu.Unlock()
	return sum, nil
}

// cloudFiles: alle Dateien, die zum Profil gehoeren (Pfade relativ zum Spielordner, mit "/").
func (c *cloudSync) cloudFiles(p Profile) ([]cloudFile, error) {
	mcDir, err := minecraftDir()
	if err != nil {
		return nil, err
	}
	game := profileGameDir(mcDir, p)
	var out []cloudFile
	add := func(rel string) {
		full := filepath.Join(game, filepath.FromSlash(rel))
		st, err := os.Stat(full)
		if err != nil || st.IsDir() {
			return
		}
		sum, err := c.fileHash(full, st)
		if err != nil {
			return
		}
		out = append(out, cloudFile{Path: rel, SHA1: sum, Size: st.Size()})
	}
	if !p.isVanilla() {
		for _, m := range listMods(filepath.Join(game, "mods")) {
			if !m.Core { // Fabric API und JenoXx-Mod richtet der Launcher selbst ein
				add("mods/" + m.File)
			}
		}
	}
	for _, dir := range []string{"resourcepacks", "shaderpacks"} {
		entries, _ := os.ReadDir(filepath.Join(game, dir))
		for _, e := range entries {
			if !e.IsDir() && strings.EqualFold(filepath.Ext(e.Name()), ".zip") {
				add(dir + "/" + e.Name())
			}
		}
	}
	if !p.isSub() {
		add("options.txt")
		add("servers.dat")
		var total int64
		n := 0
		root := filepath.Join(game, "config")
		_ = filepath.WalkDir(root, func(path string, d fs.DirEntry, err error) error {
			if err == nil && d.IsDir() && d.Name() == watchDir {
				return filepath.SkipDir
			}
			if err != nil || d.IsDir() || n >= cloudConfigMax {
				return nil
			}
			rel, err := filepath.Rel(game, path)
			if err != nil {
				return nil
			}
			rel = filepath.ToSlash(rel)
			if strings.Count(rel, "/") > 6 || blockedExt[strings.ToLower(filepath.Ext(rel))] {
				return nil
			}
			if _, err := safeRelPath(rel); err != nil {
				return nil
			}
			info, err := d.Info()
			if err != nil || info.Size() > cloudMaxConfig || total+info.Size() > cloudConfigSum {
				return nil
			}
			total += info.Size()
			n++
			add(rel)
			return nil
		})
	}
	if p.Pack != "" {
		if pf, err := packFilePath(p.ID); err == nil {
			if st, err := os.Stat(pf); err == nil && st.Size() <= cloudMaxBlob {
				if sum, err := c.fileHash(pf, st); err == nil {
					out = append(out, cloudFile{Path: cloudPackPath, SHA1: sum, Size: st.Size()})
				}
			}
		}
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Path < out[j].Path })
	return out, nil
}

func metaOf(p Profile) cloudMeta {
	return cloudMeta{Name: p.Name, MC: p.MC, Kind: p.Kind, Icon: p.Icon, RAM: p.RAM, JVMArgs: p.JVMArgs, Width: p.Width, Height: p.Height,
		Fullscreen: p.Fullscreen, Subs: p.Subs, Pack: p.Pack, Created: p.Created}
}

// cloudHash: Fingerabdruck von Einstellungen + Dateien (ohne Download-Links).
func cloudHash(m cloudMeta, files []cloudFile) string {
	h := sha256.New()
	mj, _ := json.Marshal(m)
	h.Write(mj)
	for _, f := range files {
		fmt.Fprintf(h, "\n%s\t%s", f.Path, strings.ToLower(f.SHA1))
	}
	return hex.EncodeToString(h.Sum(nil))
}

// ---------- Modrinth ----------

// resolveModrinth sucht Dateien per SHA-1 auf Modrinth (mit Cache). Ergebnis: SHA-1 -> Treffer (URL leer = unbekannt).
func (c *cloudSync) resolveModrinth(shas []string) map[string]mrHit {
	out := map[string]mrHit{}
	var ask []string
	now := time.Now().Unix()
	c.mu.Lock()
	c.loadLocked()
	for _, s := range shas {
		if h, ok := c.st.Modrinth[s]; ok && (h.URL != "" || now-h.At < 7*24*3600) {
			out[s] = h
		} else {
			ask = append(ask, s)
		}
	}
	c.mu.Unlock()
	for len(ask) > 0 {
		part := ask
		if len(part) > 400 {
			part = part[:400]
		}
		ask = ask[len(part):]
		body, _ := json.Marshal(map[string]any{"hashes": part, "algorithm": "sha1"})
		code, data, err := modrinthRequest("POST", "/version_files", body)
		if err != nil || code != 200 {
			continue // spaeter erneut (nicht als "unbekannt" merken)
		}
		var res map[string]struct {
			Files []struct {
				URL    string            `json:"url"`
				Hashes map[string]string `json:"hashes"`
			} `json:"files"`
		}
		if json.Unmarshal(data, &res) != nil {
			continue
		}
		c.mu.Lock()
		for _, s := range part {
			h := mrHit{At: now}
			for _, f := range res[s].Files {
				if strings.EqualFold(f.Hashes["sha1"], s) {
					if u, err := url.Parse(f.URL); err == nil && u.Scheme == "https" && packHosts[u.Hostname()] {
						h.URL, h.SHA512 = f.URL, f.Hashes["sha512"]
					}
				}
			}
			c.st.Modrinth[s] = h
			out[s] = h
		}
		c.saveLocked()
		c.mu.Unlock()
	}
	return out
}

// ---------- Server ----------

type cloudHTTPError struct {
	code int
	msg  string
	rev  int64
}

func (e *cloudHTTPError) Error() string { return e.msg }

func cloudCall(method, path string, body []byte, ctype string) ([]byte, error) {
	b := make([]byte, 16)
	_, _ = rand.Read(b)
	challenge := "cloud:" + strconv.FormatInt(time.Now().UnixMilli(), 10) + ":" + hex.EncodeToString(b)
	req, err := http.NewRequest(method, cloudBaseURL()+path, bytes.NewReader(body))
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", userAgent)
	req.Header.Set("X-JX-Challenge", challenge)
	if off := os.Getenv("JENOXX_CLOUD_OFFLINE"); off != "" { // nur Test-Server mit ALLOW_OFFLINE nehmen das an
		req.Header.Set("X-JX-Offline", off)
		req.Header.Set("X-JX-Offline-Name", os.Getenv("JENOXX_CLOUD_OFFLINE_NAME"))
	} else {
		fields, _, err := authFields(challenge)
		if err != nil {
			return nil, err
		}
		fj, _ := json.Marshal(fields)
		req.Header.Set("X-JX-Auth", base64.RawURLEncoding.EncodeToString(fj))
	}
	if ctype != "" {
		req.Header.Set("Content-Type", ctype)
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, fmt.Errorf("JenoXx-Cloud nicht erreichbar: %w", err)
	}
	defer resp.Body.Close()
	data, err := io.ReadAll(io.LimitReader(resp.Body, 64<<20))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode != 200 {
		var e struct {
			Error string `json:"error"`
			Rev   int64  `json:"rev"`
		}
		_ = json.Unmarshal(data, &e)
		if e.Error == "" {
			e.Error = "HTTP " + strconv.Itoa(resp.StatusCode)
		}
		return nil, &cloudHTTPError{code: resp.StatusCode, msg: "Cloud: " + e.Error, rev: e.Rev}
	}
	return data, nil
}

func cloudIndex() ([]cloudEntry, error) {
	data, err := cloudCall("GET", "/cloud/index", nil, "")
	if err != nil {
		return nil, err
	}
	var out []cloudEntry
	return out, json.Unmarshal(data, &out)
}

func cloudGet(id string) (cloudEntry, error) {
	var e cloudEntry
	data, err := cloudCall("GET", "/cloud/profile?id="+url.QueryEscape(id), nil, "")
	if err != nil {
		return e, err
	}
	return e, json.Unmarshal(data, &e)
}

// ---------- Durchlauf ----------

// cloudLoop laeuft im Hintergrund, solange der Launcher offen ist.
func cloudLoop(s *server) {
	if settings.get().CloudOff { // alter Schalter (beta.48) -> Datei
		if setCloudEnabled(false) == nil {
			_, _ = settings.set(func(l *launcherSettings) { l.CloudOff = false })
		}
	}
	time.Sleep(4 * time.Second)
	force := map[string]bool{}
	for {
		cloud.once(force)
		force = map[string]bool{}
		select {
		case id := <-cloud.trigger:
			if id != "" {
				force[id] = true
			}
			time.Sleep(1500 * time.Millisecond) // Dateien nach dem Spielende kurz zur Ruhe kommen lassen
			for len(cloud.trigger) > 0 {
				if id := <-cloud.trigger; id != "" {
					force[id] = true
				}
			}
		case <-time.After(cloudEvery):
		}
	}
}

// cloudNow stoesst einen Durchlauf an (id: Profil, das gerade hier geschlossen wurde - es gewinnt bei Konflikten).
func cloudNow(id string) {
	select {
	case cloud.trigger <- id:
	default:
	}
}

func (c *cloudSync) once(force map[string]bool) {
	c.run.Lock()
	defer c.run.Unlock()
	defer c.writeStatusFile()
	if !cloudEnabled() {
		c.setStatus(func(s *cloudStatus) { s.State, s.Text = "off", "" })
		return
	}
	if onTestServer() { // der Test-Server hat einen alten Stand: er wuerde die eigenen Einstellungen ueberschreiben
		c.setStatus(func(s *cloudStatus) { s.State, s.Text = "paused", "" })
		return
	}
	info := auth.info()
	if off := os.Getenv("JENOXX_CLOUD_OFFLINE"); off != "" { // Test gegen einen lokalen Server mit ALLOW_OFFLINE
		info.LoggedIn, info.UUID, info.Name = true, off, "Test"
	}
	if !info.LoggedIn || info.UUID == "" {
		c.setStatus(func(s *cloudStatus) {
			s.State, s.Text, s.Account = "login", "Melde dich an, damit deine Profile mitwandern.", ""
		})
		return
	}
	if c.srv != nil && c.srv.isBusy() {
		return // waehrend einer Installation nichts anfassen
	}
	uuid := strings.ReplaceAll(strings.ToLower(info.UUID), "-", "")
	c.setStatus(func(s *cloudStatus) { s.State, s.Account = "sync", info.Name })
	idx, err := cloudIndex()
	if err != nil {
		c.setStatus(func(s *cloudStatus) { s.State, s.Text = "error", err.Error() })
		return
	}
	remote := map[string]cloudEntry{}
	for _, e := range idx {
		remote[e.ID] = e
	}
	known := c.known(uuid)
	local := map[string]Profile{}
	ids := map[string]bool{}
	for _, p := range profiles.all() {
		local[p.ID] = p
		ids[p.ID] = true
	}
	for id := range remote {
		ids[id] = true
	}
	for id := range known {
		ids[id] = true
	}
	order := make([]string, 0, len(ids))
	for id := range ids {
		order = append(order, id)
	}
	sort.Strings(order)
	var errs []string
	for _, id := range order {
		if !reSafeID.MatchString(id) || isRunning(id) {
			continue
		}
		lp, hasLocal := local[id]
		r, hasRemote := remote[id]
		k, hasKnown := known[id]
		var files []cloudFile
		hash := ""
		if hasLocal {
			if files, err = c.cloudFiles(lp); err != nil {
				errs = append(errs, lp.Name+": "+err.Error())
				continue
			}
			hash = cloudHash(metaOf(lp), files)
		}
		localChanged := (hasKnown && hash != k.Hash) || (!hasKnown && hasLocal)
		remoteChanged := (hasRemote && r.Rev != k.Rev) || (!hasRemote && hasKnown && k.Rev != 0)
		if !localChanged && !remoteChanged {
			continue
		}
		if remoteChanged && hasRemote && !(localChanged && force[id]) {
			if err := c.pull(uuid, id, lp, hasLocal); err != nil {
				errs = append(errs, err.Error())
			}
			continue
		}
		if !hasLocal && !hasKnown {
			continue
		}
		base := int64(0)
		if hasRemote {
			base = r.Rev
		}
		if err := c.push(uuid, id, lp, hasLocal, files, hash, base); err != nil {
			errs = append(errs, err.Error())
		}
	}
	n := 0
	if idx2, err := cloudIndex(); err == nil {
		for _, e := range idx2 {
			if !e.Deleted {
				n++
			}
		}
	}
	c.setStatus(func(s *cloudStatus) {
		s.Last, s.Count = time.Now().Format(time.RFC3339), n
		if len(errs) > 0 {
			s.State, s.Text = "error", strings.Join(errs, " · ")
		} else {
			s.State, s.Text = "ok", ""
		}
	})
}

// push laedt ein Profil hoch (oder meldet es als geloescht).
func (c *cloudSync) push(uuid, id string, p Profile, hasLocal bool, files []cloudFile, hash string, base int64) error {
	body := map[string]any{"id": id, "base": base, "device": c.device()}
	if !hasLocal {
		body["deleted"] = true
		body["data"] = map[string]any{}
	} else {
		label := p.Name
		mcDir, _ := minecraftDir()
		game := profileGameDir(mcDir, p)
		// Download-Links von Modrinth, der Rest geht in die Cloud
		var shas []string
		for _, f := range files {
			if strings.HasSuffix(f.Path, ".jar") || strings.HasSuffix(f.Path, ".jar.disabled") || strings.HasSuffix(strings.ToLower(f.Path), ".zip") {
				shas = append(shas, f.SHA1)
			}
		}
		hits := c.resolveModrinth(shas)
		var need []string
		kept := files[:0:0]
		for _, f := range files {
			if h := hits[f.SHA1]; h.URL != "" {
				f.URL = h.URL
			} else if f.Size <= cloudMaxBlob {
				f.Blob = true
				need = append(need, f.SHA1)
			} else {
				logln("Cloud: " + f.Path + " ist zu gross zum Hochladen und nicht auf Modrinth - wird nicht synchronisiert")
				continue
			}
			kept = append(kept, f)
		}
		if len(need) > 0 {
			nj, _ := json.Marshal(need)
			data, err := cloudCall("POST", "/cloud/missing", nj, "application/json")
			if err != nil {
				return fmt.Errorf("%s: %w", label, err)
			}
			var missing []string
			_ = json.Unmarshal(data, &missing)
			miss := map[string]bool{}
			for _, s := range missing {
				miss[s] = true
			}
			for _, f := range kept {
				if !f.Blob || !miss[f.SHA1] {
					continue
				}
				full := filepath.Join(game, filepath.FromSlash(f.Path))
				if f.Path == cloudPackPath {
					full, _ = packFilePath(id)
				}
				b, err := os.ReadFile(full)
				if err != nil {
					return fmt.Errorf("%s: %w", label, err)
				}
				sum := sha1.Sum(b)
				if hex.EncodeToString(sum[:]) != f.SHA1 {
					return fmt.Errorf("%s: %s hat sich waehrend des Hochladens geaendert", label, f.Path)
				}
				if _, err := cloudCall("PUT", "/cloud/blob?sha="+f.SHA1, b, "application/octet-stream"); err != nil {
					return fmt.Errorf("%s: %w", label, err)
				}
				delete(miss, f.SHA1)
			}
		}
		body["data"] = cloudData{Meta: metaOf(p), Files: kept}
	}
	bj, _ := json.Marshal(body)
	data, err := cloudCall("POST", "/cloud/profile", bj, "application/json")
	var he *cloudHTTPError
	if errors.As(err, &he) && he.code == 409 {
		return nil // Cloud hat sich inzwischen geaendert: der naechste Durchlauf klaert das
	}
	if err != nil {
		return fmt.Errorf("%s: %w", p.Name, err)
	}
	var res struct {
		Rev int64 `json:"rev"`
	}
	if err := json.Unmarshal(data, &res); err != nil {
		return err
	}
	c.setKnown(uuid, id, cloudKnown{Hash: hash, Rev: res.Rev})
	if hasLocal {
		logln("Cloud: Profil „" + p.Name + "“ gesichert")
	}
	return nil
}

// pull uebernimmt den Stand aus der Cloud.
func (c *cloudSync) pull(uuid, id string, lp Profile, hasLocal bool) error {
	e, err := cloudGet(id)
	if err != nil {
		return err
	}
	if e.Deleted {
		if hasLocal {
			profiles.remove(id)
			dropSub(id)
			if pf, err := packFilePath(id); err == nil {
				_ = os.Remove(pf)
			}
			logln("Cloud: Profil „" + lp.Name + "“ wurde auf einem anderen PC geloescht - hier entfernt (Dateien bleiben)")
			ui.emit(event{Type: "cloud", Text: "„" + lp.Name + "“ wurde auf einem anderen PC gelöscht", State: "removed"})
		}
		c.setKnown(uuid, id, cloudKnown{Hash: "", Rev: e.Rev})
		return nil
	}
	m := e.Data.Meta
	if _, err := validateName(m.Name); err != nil || !reMC.MatchString(m.MC) || (m.Kind != "" && m.Kind != "vanilla" && m.Kind != kindSub) {
		return errors.New("Cloud: Profil " + id + " ist ungueltig")
	}
	if m.RAM < 1024 || m.RAM > 65536 {
		m.RAM = 4096
	}
	if validateJVMArgs(m.JVMArgs) != nil {
		m.JVMArgs = ""
	}
	apply := func(q *Profile) {
		if q.MC != m.MC || q.Kind != m.Kind {
			q.Ready, q.VersionID, q.Loader = false, "", ""
		}
		q.Name, q.MC, q.Kind, q.Icon, q.RAM, q.JVMArgs = m.Name, m.MC, m.Kind, m.Icon, m.RAM, fixJVMArgs(m.JVMArgs)
		q.Width, q.Height, q.Fullscreen, q.Subs, q.Pack = m.Width, m.Height, m.Fullscreen, m.Subs, m.Pack
		if q.Created == "" {
			q.Created = m.Created
		}
	}
	p := lp
	if hasLocal {
		p, _ = profiles.update(id, apply)
	} else {
		p = Profile{ID: id}
		apply(&p)
		if err := profiles.add(p); err != nil {
			return err
		}
		p, _ = profiles.get(id)
	}
	ok, err := c.applyFiles(p, e.Data.Files)
	if err != nil {
		return fmt.Errorf("%s: %w", p.Name, err)
	}
	if !ok {
		return errors.New(p.Name + ": nicht alle Dateien geladen - neuer Versuch gleich")
	}
	files, err := c.cloudFiles(p)
	if err != nil {
		return err
	}
	c.setKnown(uuid, id, cloudKnown{Hash: cloudHash(metaOf(p), files), Rev: e.Rev})
	from := e.Device
	if from == "" {
		from = "einem anderen PC"
	}
	logln("Cloud: Profil „" + p.Name + "“ von " + from + " uebernommen")
	ui.emit(event{Type: "cloud", Text: "„" + p.Name + "“ von " + from + " übernommen", State: "pulled"})
	return nil
}

// applyFiles bringt die Dateien auf den Stand der Cloud. ok=false: einzelne Dateien fehlen noch.
func (c *cloudSync) applyFiles(p Profile, want []cloudFile) (bool, error) {
	mcDir, err := minecraftDir()
	if err != nil {
		return false, err
	}
	game := profileGameDir(mcDir, p)
	have, err := c.cloudFiles(p)
	if err != nil {
		return false, err
	}
	bySHA := map[string]string{}
	haveAt := map[string]string{}
	for _, f := range have {
		bySHA[f.SHA1] = f.Path
		haveAt[f.Path] = f.SHA1
	}
	wanted := map[string]bool{}
	ok := true
	alt := filepath.Join(game, cloudAltDir, time.Now().Format("2006-01-02_15-04-05"))
	moveAway := func(rel string) {
		src := filepath.Join(game, filepath.FromSlash(rel))
		dst := filepath.Join(alt, filepath.FromSlash(rel))
		if os.MkdirAll(filepath.Dir(dst), 0o755) == nil {
			if os.Rename(src, dst) != nil {
				_ = os.Remove(src)
			}
		}
	}
	for _, f := range want {
		var dest string
		if f.Path == cloudPackPath {
			if p.Pack == "" {
				continue
			}
			if dest, err = packFilePath(p.ID); err != nil {
				continue
			}
			_ = os.MkdirAll(filepath.Join(game), 0o755)
			_ = os.WriteFile(filepath.Join(game, overridesMarker), []byte("cloud"), 0o644) // Konfiguration kommt aus der Cloud
		} else {
			rel, err := safeRelPath(f.Path)
			if err != nil || !cloudPathAllowed(f.Path) {
				continue
			}
			dest = filepath.Join(game, rel)
			wanted[f.Path] = true
			if haveAt[f.Path] == f.SHA1 {
				continue
			}
		}
		if !reSHA1.MatchString(f.SHA1) {
			continue
		}
		if st, err := os.Stat(dest); err == nil && !st.IsDir() {
			if sum, err := c.fileHash(dest, st); err == nil && sum == f.SHA1 {
				continue
			}
		}
		if err := os.MkdirAll(filepath.Dir(dest), 0o755); err != nil {
			return false, err
		}
		if haveAt[f.Path] != "" {
			moveAway(f.Path) // alte Fassung aufheben
		}
		// gleiche Datei unter anderem Namen schon da (z. B. Mod aus- statt eingeschaltet)?
		if src, okk := bySHA[f.SHA1]; okk && src != f.Path && f.Path != cloudPackPath {
			if copyFile(filepath.Join(game, filepath.FromSlash(src)), dest) == nil {
				continue
			}
		}
		if err := cloudFetch(f, dest); err != nil {
			logln("Cloud: " + f.Path + ": " + err.Error())
			ok = false
		}
	}
	for _, f := range have {
		if f.Path != cloudPackPath && !wanted[f.Path] {
			moveAway(f.Path)
		}
	}
	pruneAlt(filepath.Join(game, cloudAltDir), 5)
	return ok, nil
}

// pruneAlt behaelt nur die neuesten keep Sicherungen (Ordnernamen sind Zeitstempel).
func pruneAlt(dir string, keep int) {
	entries, err := os.ReadDir(dir)
	if err != nil {
		return
	}
	var names []string
	for _, e := range entries {
		if e.IsDir() {
			names = append(names, e.Name())
		}
	}
	sort.Strings(names)
	for i := 0; i < len(names)-keep; i++ {
		_ = os.RemoveAll(filepath.Join(dir, names[i]))
	}
}

var reSHA1 = regexp.MustCompile(`^[a-f0-9]{40}$`)

// cloudPathAllowed: nur die Bereiche, die der Sync verwaltet.
func cloudPathAllowed(rel string) bool {
	if rel == "options.txt" || rel == "servers.dat" {
		return true
	}
	for _, pre := range []string{"mods/", "resourcepacks/", "shaderpacks/"} {
		if strings.HasPrefix(rel, pre) && !strings.Contains(rel[len(pre):], "/") {
			return true
		}
	}
	return strings.HasPrefix(rel, "config/") && !strings.HasPrefix(rel, "config/"+watchDir+"/")
}

// watchDir: Browser-Ordner von Watch Together (bis beta.124 in config/). Darin stehen Anmeldungen bei YouTube und anderen:
// er bleibt auf diesem PC, also nie in die Cloud, in einen Export oder in eine Kopie des Profils.
const watchDir = "jenoxx-watch"

func cloudFetch(f cloudFile, dest string) error {
	var data []byte
	var err error
	if f.URL != "" {
		u, perr := url.Parse(f.URL)
		if perr != nil || u.Scheme != "https" || !packHosts[u.Hostname()] {
			return errors.New("Download-Adresse nicht erlaubt")
		}
		data, err = httpGet(f.URL)
	} else if f.Blob {
		data, err = cloudCall("GET", "/cloud/blob?sha="+f.SHA1, nil, "")
	} else {
		return errors.New("keine Quelle")
	}
	if err != nil {
		return err
	}
	sum := sha1.Sum(data)
	if hex.EncodeToString(sum[:]) != f.SHA1 {
		return errors.New("Pruefsumme stimmt nicht")
	}
	tmp := dest + ".part"
	if err := os.WriteFile(tmp, data, 0o644); err != nil {
		return err
	}
	return os.Rename(tmp, dest)
}

// ---------- Oberflaeche ----------

func (s *server) cloudStatusGet(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, cloud.getStatus())
}

func (s *server) cloudEnable(w http.ResponseWriter, r *http.Request) {
	var b struct {
		On bool `json:"on"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if err := setCloudEnabled(b.On); err != nil {
		fail(w, 500, err)
		return
	}
	cloudNow("")
	writeJSON(w, 200, cloud.getStatus())
}

func (s *server) cloudSyncNow(w http.ResponseWriter, r *http.Request) {
	cloudNow("")
	writeJSON(w, 200, cloud.getStatus())
}
