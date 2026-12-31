package main

// Update-System: Der Launcher liest eine signierte update.json (z. B. auf GitHub).
// Darin stehen die neueste Launcher-Version, die JenoXx-Mod pro Minecraft-Version,
// News und empfohlene Server. Jede Datei wird per SHA-256 geprueft, die update.json
// selbst per Ed25519-Signatur (update.json.sig). Den privaten Schluessel hat nur der
// Entwickler (tools/release erzeugt ihn beim ersten Release).

import (
	"crypto/ed25519"
	"crypto/sha256"
	_ "embed"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"
)

//go:embed version.txt
var versionTxt string

//go:embed update_url.txt
var updateURLTxt string

//go:embed update_pubkey.txt
var updatePubKeyTxt string

// launcherVersion ist die Version dieses Programms (version.txt).
func launcherVersion() string { return strings.TrimSpace(versionTxt) }

type modRelease struct {
	Version string `json:"version"`
	URL     string `json:"url"`
	SHA256  string `json:"sha256"`
	Size    int64  `json:"size,omitempty"`
}

type newsItem struct {
	Title string `json:"title"`
	Date  string `json:"date,omitempty"`
	Tag   string `json:"tag,omitempty"`
	Text  string `json:"text"`
	Link  string `json:"link,omitempty"`
	TitleEN string `json:"titleEn,omitempty"` // fuer alle anderen Sprachen als Deutsch
	TextEN string `json:"textEn,omitempty"`
	Image string `json:"image,omitempty"` // Bild aus ui/news (im Launcher eingebaut)
}

type serverItem struct {
	Name    string `json:"name"`
	Address string `json:"address"`
	Text    string `json:"text,omitempty"`
	MC      string `json:"mc,omitempty"` // empfohlene Version (optional)
}

type updateManifest struct {
	Format   int    `json:"format"`
	Channel  string `json:"channel"`
	Message  string `json:"message,omitempty"` // optionaler Hinweis oben auf der Startseite
	Launcher struct {
		Version string `json:"version"`
		URL     string `json:"url"`
		SHA256  string `json:"sha256"`
		Size    int64  `json:"size,omitempty"`
		Notes   string `json:"notes,omitempty"`
		// Linux und Mac: "linux-amd64", "darwin-arm64" ... -> gepackter Launcher
		Systems map[string]struct {
			URL    string `json:"url"`
			SHA256 string `json:"sha256"`
			Size   int64  `json:"size,omitempty"`
		} `json:"systems,omitempty"`
	} `json:"launcher"`
	Mods    map[string]modRelease `json:"mods"`
	News    []newsItem            `json:"news"`
	Servers []serverItem          `json:"servers"`
}

// ---------- Versionen vergleichen ----------

var reVerNum = regexp.MustCompile(`\d+`)

// compareVersions vergleicht "1.2.3", "1.0.0-beta.2" usw. Vorabversionen (mit "-")
// sind kleiner als die gleiche Version ohne Zusatz. Ergebnis: -1, 0, 1.
func compareVersions(a, b string) int {
	a, b = strings.TrimPrefix(strings.TrimSpace(a), "v"), strings.TrimPrefix(strings.TrimSpace(b), "v")
	if a == b {
		return 0
	}
	split := func(s string) (string, string) {
		s = strings.SplitN(s, "+", 2)[0]
		if i := strings.Index(s, "-"); i >= 0 {
			return s[:i], s[i+1:]
		}
		return s, ""
	}
	am, ap := split(a)
	bm, bp := split(b)
	if c := cmpNums(am, bm); c != 0 {
		return c
	}
	switch {
	case ap == "" && bp == "":
		return 0
	case ap == "":
		return 1
	case bp == "":
		return -1
	}
	// Vorabversionen: erst Wortteil (alpha < beta < rc), dann Zahlen
	aw, bw := strings.TrimRight(strings.SplitN(ap, ".", 2)[0], "0123456789"), strings.TrimRight(strings.SplitN(bp, ".", 2)[0], "0123456789")
	if aw != bw {
		if aw < bw {
			return -1
		}
		return 1
	}
	return cmpNums(ap, bp)
}

func cmpNums(a, b string) int {
	an, bn := reVerNum.FindAllString(a, -1), reVerNum.FindAllString(b, -1)
	for i := 0; i < len(an) || i < len(bn); i++ {
		x, y := 0, 0
		if i < len(an) {
			x, _ = strconv.Atoi(an[i])
		}
		if i < len(bn) {
			y, _ = strconv.Atoi(bn[i])
		}
		if x != y {
			if x < y {
				return -1
			}
			return 1
		}
	}
	return 0
}

// ---------- Manifest laden ----------

var upd = struct {
	sync.Mutex
	m       *updateManifest
	at      time.Time
	err     string
	signed  bool
	working bool // Launcher-Update laeuft
}{}

func updatePubKey() ed25519.PublicKey {
	s := strings.TrimSpace(updatePubKeyTxt)
	if s == "" {
		return nil
	}
	b, err := base64.StdEncoding.DecodeString(s)
	if err != nil || len(b) != ed25519.PublicKeySize {
		return nil
	}
	return ed25519.PublicKey(b)
}

// updateURL: Einstellung > update_url.txt. "{channel}" wird durch den Kanal ersetzt.
func updateURL() string {
	u := strings.TrimSpace(settings.get().UpdateURL)
	if u == "" {
		u = strings.TrimSpace(updateURLTxt)
	}
	if u == "" {
		return ""
	}
	return strings.ReplaceAll(serverURL(u, false), "{channel}", settings.get().channel())
}

// verifyManifest prueft die Signatur (falls der Build einen Schluessel hat) und liest das Manifest.
func verifyManifest(raw, sig []byte, pub ed25519.PublicKey) (*updateManifest, error) {
	if pub != nil {
		s, err := base64.StdEncoding.DecodeString(strings.TrimSpace(string(sig)))
		if err != nil || len(s) != ed25519.SignatureSize || !ed25519.Verify(pub, raw, s) {
			return nil, errors.New("Signatur der update.json ist ungueltig - Update abgelehnt")
		}
	}
	// Ohne eingebauten Schluessel (Standard bei GitHub-Builds): update.json kommt nur per HTTPS von der
	// fest eingebauten Adresse; EXE und Jars werden weiterhin per SHA-256 geprueft.
	var m updateManifest
	if err := json.Unmarshal(raw, &m); err != nil {
		return nil, fmt.Errorf("update.json nicht lesbar: %w", err)
	}
	if runtime.GOOS != "windows" { // fehlt das System, gibt es kein Launcher-Update (URL leer)
		key := runtime.GOOS + "-" + runtime.GOARCH
		if appImage() != "" {
			key += "-appimage"
		}
		f := m.Launcher.Systems[key]
		m.Launcher.URL, m.Launcher.SHA256, m.Launcher.Size = f.URL, f.SHA256, f.Size
	}
	return &m, nil
}

// appImage: die Datei, wenn der Launcher als AppImage laeuft (Linux), sonst leer.
func appImage() string {
	f, dir := os.Getenv("APPIMAGE"), os.Getenv("APPDIR")
	exe, err := os.Executable()
	if runtime.GOOS != "linux" || err != nil || f == "" || dir == "" || !strings.HasPrefix(exe, strings.TrimSuffix(dir, "/")+"/") || !exists(f) {
		return ""
	}
	return f
}

func manifestCachePath() string {
	wd, err := workDir()
	if err != nil {
		return ""
	}
	return filepath.Join(wd, "update-cache.json")
}

// loadManifest liefert das Manifest (max. 10 Minuten alt; force laedt neu).
// Ohne Internet wird die zuletzt gespeicherte (bereits gepruefte) Fassung genutzt.
func loadManifest(force bool) (*updateManifest, error) {
	upd.Lock()
	if !force && upd.m != nil && time.Since(upd.at) < 10*time.Minute {
		m := upd.m
		upd.Unlock()
		return m, nil
	}
	upd.Unlock()

	u := updateURL()
	if u == "" {
		return nil, errors.New("keine Update-Adresse eingestellt (update_url.txt)")
	}
	pu, err := url.Parse(u)
	if err != nil || pu.Scheme != "https" {
		return nil, errors.New("Update-Adresse muss mit https:// beginnen")
	}
	m, raw, sig, err := fetchManifest(u)
	if settings.get().TestBuilds {
		// die neuere gewinnt: Test-Version, bis das richtige Update da ist
		if tm, tr, ts, terr := fetchManifest(serverURL(u, true)); terr == nil && (err != nil || compareVersions(tm.Launcher.Version, m.Launcher.Version) > 0) {
			m, raw, sig, err = tm, tr, ts, nil
		}
	}
	if err != nil {
		upd.Lock()
		upd.err = err.Error()
		cached := upd.m
		upd.Unlock()
		if cached == nil {
			cached = readCachedManifest()
		}
		if cached != nil {
			upd.Lock()
			upd.m = cached
			upd.Unlock()
			return cached, nil
		}
		return nil, err
	}
	if p := manifestCachePath(); p != "" {
		_ = os.WriteFile(p, raw, 0o644)
		_ = os.WriteFile(p+".sig", sig, 0o644)
	}
	upd.Lock()
	upd.m, upd.at, upd.err, upd.signed = m, time.Now(), "", true
	upd.Unlock()
	return m, nil
}

// fetchManifest laedt update.json samt Signatur und prueft sie.
func fetchManifest(u string) (m *updateManifest, raw, sig []byte, err error) {
	if raw, err = httpGet(u + cacheBust()); err != nil {
		return nil, nil, nil, err
	}
	if updatePubKey() != nil {
		if sig, err = httpGet(u + ".sig" + cacheBust()); err != nil {
			return nil, nil, nil, err
		}
	}
	m, err = verifyManifest(raw, sig, updatePubKey())
	return m, raw, sig, err
}

// cacheBust umgeht Zwischenspeicher (GitHub liefert sonst bis zu 5 Minuten alte Dateien).
func cacheBust() string { return "?t=" + strconv.FormatInt(time.Now().Unix()/60, 10) }

func readCachedManifest() *updateManifest {
	p := manifestCachePath()
	if p == "" {
		return nil
	}
	raw, err := os.ReadFile(p)
	if err != nil {
		return nil
	}
	sig, err := os.ReadFile(p + ".sig")
	if err != nil && updatePubKey() != nil {
		return nil
	}
	m, err := verifyManifest(raw, sig, updatePubKey())
	if err != nil {
		return nil
	}
	return m
}

// cachedManifest gibt das Manifest zurueck, ohne das Netz zu fragen (kann nil sein).
func cachedManifest() *updateManifest {
	upd.Lock()
	m := upd.m
	upd.Unlock()
	if m == nil {
		if m = readCachedManifest(); m != nil {
			upd.Lock()
			if upd.m == nil {
				upd.m = m
			}
			upd.Unlock()
		}
	}
	return m
}

// ---------- JenoXx-Mod aus dem Manifest ----------

// modReleaseFor liefert die Mod-Version fuer eine Minecraft-Version, falls veroeffentlicht.
func modReleaseFor(mc string) (modRelease, bool) {
	m := cachedManifest()
	if m == nil || m.Mods == nil {
		return modRelease{}, false
	}
	r, ok := m.Mods[mc]
	if !ok || r.URL == "" || !reSHA256.MatchString(r.SHA256) || !reModVersion.MatchString(r.Version) {
		return modRelease{}, false
	}
	return r, true
}

var (
	reSHA256     = regexp.MustCompile(`^[0-9a-fA-F]{64}$`)
	reModVersion = regexp.MustCompile(`^[0-9A-Za-z.+\-]{1,40}$`)
)

// fetchModRelease laedt die Jar (mit Zwischenspeicher) und prueft SHA-256.
func fetchModRelease(r modRelease) (name string, data []byte, err error) {
	name = "jenoxx-client-" + r.Version + ".jar"
	wd, err := workDir()
	if err != nil {
		return "", nil, err
	}
	dir := filepath.Join(wd, "modcache")
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return "", nil, err
	}
	cache := filepath.Join(dir, strings.ToLower(r.SHA256)+".jar")
	if b, err := os.ReadFile(cache); err == nil && sha256Hex(b) == strings.ToLower(r.SHA256) {
		return name, b, nil
	}
	logln("      lade " + name + " (Update-Server)")
	if err := downloadChecked(r.URL, cache, r.SHA256, 200<<20); err != nil {
		return "", nil, err
	}
	b, err := os.ReadFile(cache)
	return name, b, err
}

func sha256Hex(b []byte) string {
	h := sha256.Sum256(b)
	return hex.EncodeToString(h[:])
}

// downloadChecked laedt eine grosse Datei und prueft die SHA-256-Pruefsumme.
func downloadChecked(rawURL, dest, wantSHA string, limit int64) error {
	u, err := url.Parse(rawURL)
	if err != nil || u.Scheme != "https" {
		return errors.New("Download-Adresse muss https sein")
	}
	req, err := http.NewRequest(http.MethodGet, rawURL, nil)
	if err != nil {
		return err
	}
	req.Header.Set("User-Agent", userAgent)
	resp, err := bigClient.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 {
		return fmt.Errorf("Download fehlgeschlagen (HTTP %d)", resp.StatusCode)
	}
	tmp := dest + ".part"
	f, err := os.Create(tmp)
	if err != nil {
		return err
	}
	h := sha256.New()
	total := resp.ContentLength
	var got int64
	buf := make([]byte, 64<<10)
	lastEmit := time.Time{}
	for {
		n, rerr := resp.Body.Read(buf)
		if n > 0 {
			got += int64(n)
			if got > limit {
				f.Close()
				os.Remove(tmp)
				return errors.New("Datei ist zu gross")
			}
			if _, werr := f.Write(buf[:n]); werr != nil {
				f.Close()
				os.Remove(tmp)
				return werr
			}
			h.Write(buf[:n])
			if total > 0 && time.Since(lastEmit) > 200*time.Millisecond {
				ui.progress(float64(got)*100/float64(total), "Update wird geladen")
				lastEmit = time.Now()
			}
		}
		if rerr == io.EOF {
			break
		}
		if rerr != nil {
			f.Close()
			os.Remove(tmp)
			return rerr
		}
	}
	f.Close()
	ui.progress(-2, "")
	if hex.EncodeToString(h.Sum(nil)) != strings.ToLower(wantSHA) {
		os.Remove(tmp)
		return errors.New("Pruefsumme stimmt nicht - Datei beschaedigt oder manipuliert")
	}
	return os.Rename(tmp, dest)
}

// installedOwnModVersion liest die Version der installierten JenoXx-Mod ("" = keine).
func installedOwnModVersion(modsDir string) (file, version string) {
	m, _ := filepath.Glob(filepath.Join(modsDir, modJarGlob))
	for _, f := range m {
		if isModJar(filepath.Base(f)) {
			return filepath.Base(f), readModMeta(f).Version
		}
	}
	return "", ""
}

// updateOwnModIn ersetzt die Mod im Profil, wenn auf dem Update-Server eine neuere liegt.
// Ergebnis: neue Version oder "" (nichts zu tun).
func updateOwnModIn(p Profile) (string, error) {
	if p.isVanilla() || p.Pack != "" {
		return "", nil
	}
	r, ok := modReleaseFor(p.MC)
	if !ok {
		return "", nil
	}
	dir, err := modsDirOf(p)
	if err != nil {
		return "", err
	}
	file, ver := installedOwnModVersion(dir)
	if file == "" {
		if d, _ := filepath.Glob(filepath.Join(dir, "jenoxx-client*.jar.disabled")); len(d) > 0 {
			return "", nil // vom Spieler deaktiviert
		}
	} else if !replaceVersion(r.Version, ver) {
		return "", nil
	}
	name, data, err := fetchModRelease(r)
	if err != nil {
		return "", err
	}
	if err := writeOwnMod(dir, name, data); err != nil {
		return "", err
	}
	return r.Version, nil
}

func writeOwnMod(modsDir, name string, data []byte) error {
	if err := os.MkdirAll(modsDir, 0o755); err != nil {
		return err
	}
	tmp := filepath.Join(modsDir, name+".part")
	if err := os.WriteFile(tmp, data, 0o644); err != nil {
		return err
	}
	if old, _ := filepath.Glob(filepath.Join(modsDir, modJarGlob)); len(old) > 0 {
		for _, f := range old {
			if isModJar(filepath.Base(f)) && filepath.Base(f) != name {
				_ = os.Remove(f)
			}
		}
	}
	return os.Rename(tmp, filepath.Join(modsDir, name))
}

// ---------- Launcher selbst aktualisieren ----------

// launcherUpdateAvailable: neuere Launcher-Version im Manifest.
func launcherUpdateAvailable(m *updateManifest) bool {
	return m != nil && m.Launcher.URL != "" && reSHA256.MatchString(m.Launcher.SHA256) &&
		replaceVersion(m.Launcher.Version, launcherVersion())
}

// applyLauncherUpdate laedt die neue .exe, tauscht sie gegen die laufende und startet neu.
func applyLauncherUpdate(m *updateManifest) error {
	if !launcherUpdateAvailable(m) {
		return errors.New("kein neueres Update vorhanden")
	}
	if len(runningIDs()) > 0 {
		return errors.New("Bitte zuerst Minecraft beenden.")
	}
	upd.Lock()
	if upd.working {
		upd.Unlock()
		return errors.New("Update laeuft bereits")
	}
	upd.working = true
	upd.Unlock()
	defer func() { upd.Lock(); upd.working = false; upd.Unlock() }()

	exe, err := os.Executable()
	if err != nil {
		return err
	}
	if r, err := filepath.EvalSymlinks(exe); err == nil {
		exe = r
	}
	logln("Lade JenoXx Launcher " + m.Launcher.Version + "...")
	if runtime.GOOS != "windows" {
		restart, err := replaceUnix(exe, m.Launcher.URL, m.Launcher.SHA256)
		if err != nil {
			return err
		}
		logln("Update installiert - Launcher startet neu...")
		if err := restart(); err != nil {
			return fmt.Errorf("Neustart fehlgeschlagen - bitte den Launcher neu oeffnen: %w", err)
		}
		ui.emit(event{Type: "restart", Text: m.Launcher.Version})
		go func() { time.Sleep(1500 * time.Millisecond); os.Exit(0) }()
		return nil
	}
	newPath, oldPath := exe+".new", exe+".old"
	if err := downloadChecked(m.Launcher.URL, newPath, m.Launcher.SHA256, 300<<20); err != nil {
		return err
	}
	_ = os.Remove(oldPath)
	if err := os.Rename(exe, oldPath); err != nil {
		os.Remove(newPath)
		return fmt.Errorf("Launcher-Datei kann nicht ersetzt werden (liegt sie in einem geschuetzten Ordner?): %w", err)
	}
	if err := os.Rename(newPath, exe); err != nil {
		_ = os.Rename(oldPath, exe)
		return err
	}
	logln("Update installiert - Launcher startet neu...")
	cmd := exec.Command(exe, "-updated")
	cmd.Dir = filepath.Dir(exe)
	if err := cmd.Start(); err != nil {
		return fmt.Errorf("Neustart fehlgeschlagen - bitte den Launcher neu oeffnen: %w", err)
	}
	ui.emit(event{Type: "restart", Text: m.Launcher.Version})
	go func() { time.Sleep(1500 * time.Millisecond); os.Exit(0) }()
	return nil
}

// cleanupOldExe entfernt die alte .exe nach einem Update (sie ist evtl. noch kurz gesperrt).
func cleanupOldExe() {
	exe, err := os.Executable()
	if err != nil {
		return
	}
	old := exe + ".old"
	for i := 0; i < 20 && exists(old); i++ {
		if os.Remove(old) == nil {
			return
		}
		time.Sleep(time.Second)
	}
}

// ---------- HTTP ----------

type updateStatus struct {
	Version    string            `json:"version"`
	Channel    string            `json:"channel"`
	Configured bool              `json:"configured"`
	Signed     bool              `json:"signed"`
	Error      string            `json:"error,omitempty"`
	Latest     string            `json:"latest,omitempty"`
	Notes      string            `json:"notes,omitempty"`
	Available  bool              `json:"available"`
	Message    string            `json:"message,omitempty"`
	News       []newsItem        `json:"news"`
	Servers    []serverItem      `json:"servers"`
	Mods       map[string]string `json:"mods"` // MC-Version -> Mod-Version
	Working    bool              `json:"working"`
	BuiltInMC  string            `json:"builtInMC"`
	Test       bool              `json:"test,omitempty"` // laeuft gerade eine Test-Version?
}

func buildUpdateStatus(m *updateManifest) updateStatus {
	st := updateStatus{Version: launcherVersion(), Channel: settings.get().channel(), Configured: updateURL() != "",
		News: []newsItem{}, Servers: []serverItem{}, Mods: map[string]string{}, BuiltInMC: mcVersion, Test: isTestVersion(launcherVersion())}
	upd.Lock()
	st.Error, st.Working, st.Signed = upd.err, upd.working, upd.signed
	upd.Unlock()
	if m != nil {
		st.Latest, st.Notes, st.Message = m.Launcher.Version, m.Launcher.Notes, m.Message
		st.Available = launcherUpdateAvailable(m)
		if m.News != nil {
			st.News = m.News
		}
		if m.Servers != nil {
			st.Servers = m.Servers
		}
		for mc, r := range m.Mods {
			st.Mods[mc] = r.Version
		}
	}
	return st
}

func (s *server) updateStatusHandler(w http.ResponseWriter, r *http.Request) {
	var m *updateManifest
	if r.URL.Query().Get("force") == "1" {
		m, _ = loadManifest(true)
	}
	if m == nil {
		m = cachedManifest() // sofort antworten; die Pruefung beim Start laeuft im Hintergrund
	}
	writeJSON(w, 200, buildUpdateStatus(m))
}

func (s *server) updateLauncherHandler(w http.ResponseWriter, r *http.Request) {
	m, err := loadManifest(true)
	if err != nil {
		fail(w, 502, err)
		return
	}
	if s.isBusy() {
		fail(w, 409, errors.New("Es laeuft gerade eine Installation."))
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
	go func() {
		if err := applyLauncherUpdate(m); err != nil {
			logln("Update: " + err.Error())
			ui.emit(event{Type: "update", OK: false, Text: err.Error()})
		}
	}()
}

// updateModsHandler bringt die JenoXx-Mod in allen Profilen auf den neuesten Stand.
func (s *server) updateModsHandler(w http.ResponseWriter, r *http.Request) {
	if _, err := loadManifest(true); err != nil && cachedManifest() == nil {
		fail(w, 502, err)
		return
	}
	var done []string
	var errs []string
	for _, p := range profiles.all() {
		if isRunning(p.ID) || !p.Ready {
			continue
		}
		v, err := updateOwnModIn(p)
		if err != nil {
			errs = append(errs, p.Name+": "+err.Error())
		} else if v != "" {
			done = append(done, p.Name)
			logln("JenoXx-Mod in \"" + p.Name + "\" auf " + v + " aktualisiert")
		}
	}
	writeJSON(w, 200, map[string]any{"updated": done, "errors": errs})
}

// autoUpdateOnStart prueft beim Start auf Updates (im Hintergrund).
func autoUpdateOnStart() {
	time.Sleep(1500 * time.Millisecond)
	m, err := loadManifest(true)
	ui.emit(event{Type: "update", OK: true, State: "checked"})
	if err != nil || m == nil {
		return
	}
	if launcherUpdateAvailable(m) {
		ui.emit(event{Type: "update", OK: true, State: "available", Text: m.Launcher.Version})
		if settings.get().AutoUpdateLauncher {
			if err := applyLauncherUpdate(m); err != nil {
				logln("Auto-Update: " + err.Error())
			}
		}
	}
}
