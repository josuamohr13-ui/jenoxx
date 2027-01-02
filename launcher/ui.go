package main

import (
	"bytes"
	"crypto/rand"
	"embed"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strings"
	"sync"
	"time"
)

//go:embed ui/index.html
var indexHTML []byte

//go:embed ui/lang
var uiLang embed.FS

//go:embed ui/glyph.svg
var glyphSVG []byte

//go:embed ui/land.webp
var landWebP []byte

//go:embed ui/scenes ui/news
var uiPics embed.FS

var rePic = regexp.MustCompile(`^(scenes|news)/[a-z0-9_]+\.webp$`)

//go:embed ui/logo.png
var logoPNG []byte

//go:embed ui/fonts
var uiFonts embed.FS

//go:embed ui/icon.png
var iconPNG []byte

//go:embed assets/icon.ico
var iconICO []byte

// indexFor liefert die Oberflaeche in der gewaehlten Sprache: index.html ist deutsch, fuer andere Sprachen kommt
// das Woerterbuch aus ui/lang dazu (plus Englisch fuer Texte, die dort fehlen).
func indexFor(lang string) []byte {
	if lang == "" || lang == "de" {
		return indexHTML
	}
	en, err := uiLang.ReadFile("ui/lang/en.json")
	if err != nil {
		return indexHTML
	}
	own := []byte("null")
	if lang != "en" {
		if own, err = uiLang.ReadFile("ui/lang/" + lang + ".json"); err != nil {
			return indexHTML
		}
	}
	js := "<script>window.L10N=[\"" + lang + "\"," + string(own) + "," + string(en) + "]</script>\n</head>"

	out := bytes.Replace(indexHTML, []byte("</head>"), []byte(js), 1)
	return bytes.Replace(out, []byte("<html lang=\"de\""), []byte("<html lang=\""+lang+"\""), 1)
}

// ---------- Ereignis-Hub (Log/Schritte/Fortschritt -> Browserfenster) ----------

type event struct {
	Type    string  `json:"type"` // log | step | progress | reset | done | account | game
	ID      int     `json:"id,omitempty"`
	State   string  `json:"state,omitempty"` // run | done | error
	Text    string  `json:"text,omitempty"`
	Percent float64 `json:"percent"`
	OK      bool    `json:"ok,omitempty"`
	Same    bool    `json:"same,omitempty"` // account: dasselbe Konto wie vorher wurde angemeldet
}

type hub struct {
	mu      sync.Mutex
	subs    map[chan event]struct{}
	history []event
}

var ui = &hub{subs: map[chan event]struct{}{}}

func (h *hub) emit(e event) {
	h.mu.Lock()
	defer h.mu.Unlock()
	switch e.Type {
	case "log", "step", "done":
		h.history = append(h.history, e)
		if len(h.history) > 1500 {
			h.history = h.history[len(h.history)-1500:]
		}
	case "reset":
		h.history = nil
	}
	for ch := range h.subs {
		select {
		case ch <- e:
		default:
		}
	}
}

func (h *hub) subscribe() (chan event, []event) {
	h.mu.Lock()
	defer h.mu.Unlock()
	ch := make(chan event, 512)
	h.subs[ch] = struct{}{}
	return ch, append([]event(nil), h.history...)
}

func (h *hub) unsubscribe(ch chan event) {
	h.mu.Lock()
	defer h.mu.Unlock()
	delete(h.subs, ch)
}

func (h *hub) log(text string) { h.emit(event{Type: "log", Text: text}) }
func (h *hub) step(id int, state, text string) {
	h.emit(event{Type: "step", ID: id, State: state, Text: text})
}

// progress: percent >= 0 bestimmt, -1 unbestimmt, -2 ausblenden.
func (h *hub) progress(percent float64, label string) {
	h.emit(event{Type: "progress", Percent: percent, Text: label})
}

func logln(a ...any) {
	text := strings.TrimSpace(fmt.Sprint(a...))
	if text == "" {
		return
	}
	ui.log(text)
	_, _ = fmt.Fprintln(os.Stdout, text)
}

// ---------- HTTP-Server ----------

type server struct {
	token string
	addr  string

	mu       sync.Mutex
	busy     bool
	busyID   string
	subCount int
	everConn bool
	zeroAt   time.Time
}

func newToken() string {
	b := make([]byte, 32)
	if _, err := rand.Read(b); err != nil {
		panic("kein Zufall verfuegbar: " + err.Error()) // lieber abbrechen als einen erratbaren Token nutzen
	}
	return hex.EncodeToString(b)
}

func writeJSON(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}

func (s *server) setBusy(b bool) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	if b && s.busy {
		return false
	}
	s.busy = b
	return true
}

func (s *server) busyProfile() string {
	s.mu.Lock()
	defer s.mu.Unlock()
	if !s.busy {
		return ""
	}
	return s.busyID
}

func (s *server) isBusy() bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.busy
}

func (s *server) connChange(delta int) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.subCount += delta
	if delta > 0 {
		s.everConn = true
	}
	if s.subCount == 0 {
		s.zeroAt = time.Now()
	}
}

// watchdog beendet das Programm, wenn das Fenster geschlossen wurde.
func (s *server) watchdog(started time.Time) {
	hidden := false
	for range time.Tick(2 * time.Second) {
		s.mu.Lock()
		closed := s.everConn && s.subCount == 0
		idle := s.subCount == 0 && !s.busy
		gone := s.everConn && idle && time.Since(s.zeroAt) > 8*time.Second
		never := !s.everConn && time.Since(started) > 2*time.Minute
		s.mu.Unlock()
		need := stillNeeded()
		if h := closed && need; h != hidden {
			hidden = h
			markHidden(h)
		}
		if (gone || never) && !need {
			os.Exit(0)
		}
	}
}

func (s *server) handler() http.Handler {
	base := "/" + s.token + "/"
	get := map[string]http.HandlerFunc{
		"events":                s.events,
		"api/state":             s.state,
		"api/shared/list":       s.sharedList,
		"api/versions":          s.versions,
		"api/mods":              s.modsList,
		"api/account":           s.accountState,
		"api/health":            s.healthHandler,
		"api/diagnose":          s.diagnoseHandler,
		"api/bug":               s.bugHandler,
		"api/mods/hashes":       s.modsHashes,
		"api/cf/status":         s.cfStatus,
		"api/avatar":            s.avatar,
		"api/cf/search":         s.cfSearch,
		"api/versions/all":      s.versionsAll,
		"api/update":            s.updateStatusHandler,
		"api/settings":          s.settingsGet,
		"api/skin/profile":      s.skinProfile,
		"api/skin/texture":      s.skinTexture,
		"api/skin/home":         s.skinHome,
		"api/cosmetics/preview": s.cosmeticsPreview,
		"api/capes/list":        s.capesList,
		"api/capes/img":         s.capesImage,
		"api/capes/me":          s.capesMe,
		"api/background/list":   s.backgroundList,
		"api/background/image":  s.backgroundImage,
		"api/servers/recent":    s.serversRecent,
		"api/friends/info":      s.friendsInfo,
		"api/fonts":             s.fontsList,
		"api/fpscap":            s.fpsCapGet,
		"api/web/ask":           s.webAskGet,
		"api/wardrobe":          s.wardrobeList,
		"api/wardrobe/file":     s.wardrobeFile,
		"api/content":           s.contentList,
		"api/screenshots":       s.screenshots,
		"api/clips":             s.clipsList,
		"api/stats":             s.statsGet,
		"api/stats/time":        s.statsTime,
		"api/stats/tech":        s.techHandler,
		"api/ui/state":          s.uiStateGet,
		"api/clips/frame":       s.clipFrame,
		"api/clips/audio":       s.clipAudio,
		"api/clips/peaks":       s.clipPeaks,
		"api/clips/mixed":       s.clipMixed,
		"api/clips/edit/state":  s.clipEditState,
		"api/screenshot":        s.screenshotFile,
		"api/worlds":            s.worlds,
		"api/world/icon":        s.worldIcon,
		"api/log":               s.logHistory,
		"api/import/local":      s.importLocalList,
	}
	post := map[string]http.HandlerFunc{
		"api/fix":               s.fixHandler,
		"api/profile/create":    s.profileCreate,
		"api/profile/duplicate": s.profileDuplicate,
		"api/profile/official":  s.profileOfficial,
		"api/profile/update":    s.profileUpdate,
		"api/profile/delete":    s.profileDelete,
		"api/profile/install":   s.profileInstall,
		"api/profile/play":      s.profilePlay,
		"api/profile/stop":      s.profileStop,
		"api/profile/subs":      s.profileSubs,
		"api/cloud/status":      s.cloudStatusGet,
		"api/discord/get":       s.discordGet,
		"api/discord/set":       s.discordSet,
		"api/cloud/enable":      s.cloudEnable,
		"api/cloud/sync":        s.cloudSyncNow,
		"api/profile/export":    s.profileExport,
		"api/friends/auth":      s.friendsAuth,
		"api/web/ask":           s.webAskSet,
		"api/web/approve":       s.webApprove,
		"api/fpscap/open":       s.fpsCapOpen,
		"api/shop":              s.shopOpen,
		"api/account/login":     s.accountLogin,
		"api/account/logout":    s.accountLogout,
		"api/openurl":           s.openURL,
		"api/mods/toggle":       s.modsToggle,
		"api/mods/delete":       s.modsDelete,
		"api/mods/install":      s.modsInstall,
		"api/mods/prefetch":     s.modsPrefetch,
		"api/mods/upload":       s.modsUpload,
		"api/openfolder":        s.openFolder,
		"api/clips/delete":      s.clipDelete,
		"api/clips/mix":         s.clipMix,
		"api/clips/edit":        s.clipEdit,
		"api/clips/edit/cancel": s.clipEditCancel,
		"api/clips/rename":      s.clipRename,
		"api/clips/show":        s.clipShow,
		"api/crash/clear":       s.crashClear,
		"api/modrinth":          s.modrinthProxy,
		"api/cf/key":            s.cfSetKey,
		"api/cf/install":        s.cfInstallHandler,
		"api/modpack/import":    s.modpackImport,
		"api/modpack/upload":    s.modpackUpload,
		"api/shared/import":     s.sharedImport,
		"api/shared/remove":     s.sharedRemove,
		"api/import/local/run":  s.importLocalRun,
		"api/quit":              s.quit,
		"api/window/show":       s.windowShow,
		"api/ui/state/save":     s.uiStateSet,
		"api/account/switch":    s.accountSwitch,
		"api/account/remove":    s.accountRemove,
		"api/account/reopen":    s.accountReopen,
		"api/update/launcher":   s.updateLauncherHandler,
		"api/update/mods":       s.updateModsHandler,
		"api/settings/save":     s.settingsSet,
		"api/select":            s.selectProfile,
		"api/skin/upload":       s.skinUpload,
		"api/background/upload": s.backgroundUpload,
		"api/background/delete": s.backgroundDelete,
		"api/skin/cape":         s.skinCape,
		"api/capes/use":         s.capesAction("use"),
		"api/capes/report":      s.capesAction("report"),
		"api/capes/delete":      s.capesAction("delete"),
		"api/capes/allow":       s.capesAction("allow"),
		"api/capes/upload":      s.capesUpload,
		"api/skin/reset":        s.skinReset,
		"api/wardrobe/add":      s.wardrobeAdd,
		"api/wardrobe/edit":     s.wardrobeEdit,
		"api/content/toggle":    s.contentToggle,
		"api/content/delete":    s.contentDelete,
		"api/content/install":   s.contentInstall,
		"api/content/upload":    s.contentUpload,
		"api/screenshot/delete": s.screenshotDelete,
	}
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		setSecurityHeaders(w.Header())
		if r.Host != s.addr || len(r.URL.Path) < len(base) || !tokenOK(r.URL.Path[:len(base)], base) {
			http.NotFound(w, r)
			return
		}
		if !sameOrigin(r, s.addr) {
			http.Error(w, "Anfrage von fremder Herkunft abgelehnt", http.StatusForbidden)
			return
		}
		rel := r.URL.Path[len(base):]
		switch {
		case rel == "":
			w.Header().Set("Content-Type", "text/html; charset=utf-8")
			w.Header().Set("Cache-Control", "no-store")
			_, _ = w.Write(indexFor(settings.get().Language))
		case rel == "favicon.ico":
			w.Header().Set("Content-Type", "image/x-icon")
			w.Header().Set("Cache-Control", "max-age=86400")
			_, _ = w.Write(iconICO)
		case rel == "icon.png":
			w.Header().Set("Content-Type", "image/png")
			w.Header().Set("Cache-Control", "max-age=86400")
			_, _ = w.Write(iconPNG)
		case rel == "logo.png":
			w.Header().Set("Content-Type", "image/png")
			w.Header().Set("Cache-Control", "max-age=86400")
			_, _ = w.Write(logoPNG)
		case rel == "land.webp":
			w.Header().Set("Content-Type", "image/webp")
			w.Header().Set("Cache-Control", "max-age=86400")
			_, _ = w.Write(landWebP)
		case rePic.MatchString(rel):
			data, err := uiPics.ReadFile("ui/" + rel)
			if err != nil {
				http.NotFound(w, r)
				return
			}
			w.Header().Set("Content-Type", "image/webp")
			w.Header().Set("Cache-Control", "max-age=86400")
			_, _ = w.Write(data)
		case rel == "glyph.svg":
			w.Header().Set("Content-Type", "image/svg+xml")
			w.Header().Set("Cache-Control", "max-age=3600")
			_, _ = w.Write(glyphSVG)
		case strings.HasPrefix(rel, "fonts/") && strings.HasSuffix(rel, ".ttf") && !strings.Contains(rel[6:], "/"):
			data, err := uiFonts.ReadFile("ui/" + rel)
			if err != nil {
				http.NotFound(w, r)
				return
			}
			w.Header().Set("Content-Type", "font/ttf")
			w.Header().Set("Cache-Control", "max-age=86400")
			_, _ = w.Write(data)
		default:
			if h, ok := get[rel]; ok && r.Method == http.MethodGet {
				h(w, r)
				return
			}
			if rel == "api/ui/state" && r.Method == http.MethodPost {
				rel = "api/ui/state/save"
			}
			if h, ok := post[rel]; ok {
				if r.Method != http.MethodPost {
					http.Error(w, "POST erforderlich", http.StatusMethodNotAllowed)
					return
				}
				if rel != "api/mods/upload" && rel != "api/modpack/upload" && rel != "api/content/upload" && rel != "api/clips/edit" {
					r.Body = http.MaxBytesReader(w, r.Body, 1<<20)
				}
				h(w, r)
				return
			}
			http.NotFound(w, r)
		}
	})
}

func fail(w http.ResponseWriter, code int, err error) {
	writeJSON(w, code, map[string]string{"error": err.Error()})
}

func decode(r *http.Request, v any) error {
	return json.NewDecoder(r.Body).Decode(v)
}

// profileFrom liest die Profil-ID aus Body-Struktur oder Query.
func profileByID(id string) (Profile, error) {
	p, ok := profiles.get(id)
	if !ok {
		return Profile{}, errors.New("Profil nicht gefunden")
	}
	return p, nil
}

func (s *server) events(w http.ResponseWriter, r *http.Request) {
	fl, ok := w.(http.Flusher)
	if !ok {
		http.Error(w, "kein Streaming", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Content-Type", "text/event-stream")
	w.Header().Set("Cache-Control", "no-cache")
	ch, hist := ui.subscribe()
	defer ui.unsubscribe(ch)
	s.connChange(1)
	defer s.connChange(-1)

	send := func(e event) {
		b, _ := json.Marshal(e)
		_, _ = fmt.Fprintf(w, "data: %s\n\n", b)
		fl.Flush()
	}
	for _, e := range hist {
		send(e)
	}
	send(event{Type: "ready"}) // Ende der Vorgeschichte
	ping := time.NewTicker(10 * time.Second)
	defer ping.Stop()
	for {
		select {
		case <-r.Context().Done():
			return
		case e := <-ch:
			send(e)
		case <-ping.C:
			_, _ = fmt.Fprint(w, ": ping\n\n")
			fl.Flush()
		}
	}
}

type profileView struct {
	Profile
	OwnVersion string     `json:"ownVersion,omitempty"`
	OwnLatest  string     `json:"ownLatest,omitempty"`
	Installed  bool       `json:"installed"`
	ModCount   int        `json:"modCount"`
	OwnMod     bool       `json:"ownMod"`
	Running    bool       `json:"running"`
	RunningAs  []string   `json:"runningAs,omitempty"`  // Spielernamen der laufenden Instanzen
	RunningIDs []string   `json:"runningIds,omitempty"` // deren Konto-UUIDs
	Crash      *crashDiag `json:"crash,omitempty"`
}

func viewOf(mcDir string, p Profile) profileView {
	v := profileView{Profile: p, Installed: installedOnDisk(mcDir, p), OwnMod: !p.isVanilla() && !p.isSub() && ownModSupported(p.MC) && p.Pack == "", Running: isRunning(p.ID)}
	v.RunningAs, v.RunningIDs = runningAs(p.ID)
	if v.OwnMod {
		if dir, err := modsDirOf(p); err == nil {
			_, v.OwnVersion = installedOwnModVersion(dir)
		}
		if r, ok := modReleaseFor(p.MC); ok {
			v.OwnLatest = r.Version
		}
	}
	if d, ok := crashOf(p.ID); ok {
		v.Crash = &d
	}
	if dir, err := modsDirOf(p); err == nil {
		for _, m := range listMods(dir) {
			if m.Enabled {
				v.ModCount++
			}
		}
	}
	return v
}

func (s *server) state(w http.ResponseWriter, r *http.Request) {
	mcDir, _ := minecraftDir()
	views := []profileView{}
	for _, p := range profiles.all() {
		views = append(views, viewOf(mcDir, p))
	}
	writeJSON(w, 200, map[string]any{
		"app":      appName,
		"version":  launcherVersion(),
		"ownMC":    mcVersion,
		"mcDir":    mcDir,
		"busy":     s.isBusy(),
		"busyID":   s.busyProfile(),
		"windows":  runtime.GOOS == "windows",
		"os":       runtime.GOOS,
		"sysRamMB": totalRAMMB(),
		"profiles": views,
		"selected": settings.get().Selected,
	})
}

func (s *server) versions(w http.ResponseWriter, r *http.Request) {
	v, err := fabricGameVersions()
	if err != nil {
		fail(w, 502, fmt.Errorf("Versionsliste nicht abrufbar: %w", err))
		return
	}
	writeJSON(w, 200, map[string]any{"versions": v})
}

func (s *server) profileCreate(w http.ResponseWriter, r *http.Request) {
	var b struct {
		Name string `json:"name"`
		MC   string `json:"mc"`
		Kind string `json:"kind"`
		Icon string `json:"icon"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	name, err := validateName(b.Name)
	if err != nil {
		fail(w, 400, err)
		return
	}
	if !reMC.MatchString(b.MC) || !supportedMC(b.MC) {
		fail(w, 400, errors.New("diese Minecraft-Version wird nicht unterstuetzt"))
		return
	}
	kind := ""
	if b.Kind == kindSub {
		if !fabricSupported(b.MC) {
			fail(w, 400, errors.New("Unterpacks gibt es nur fuer Minecraft-Versionen mit Fabric"))
			return
		}
		kind = kindSub
	} else if b.Kind == "vanilla" || !fabricSupported(b.MC) {
		kind = "vanilla"
	}
	icon, err := validateIcon(b.Icon)
	if err != nil {
		fail(w, 400, err)
		return
	}
	ram := settings.get().DefaultRAM
	if ram < 1024 {
		ram = 4096
	}
	p := Profile{ID: newProfileID(name), Name: name, MC: b.MC, RAM: ram, Kind: kind, Icon: icon, Created: time.Now().Format(time.RFC3339),
		Fullscreen: settings.get().DefaultFullscreen, Width: settings.get().DefaultWidth, Height: settings.get().DefaultHeight}
	if err := profiles.add(p); err != nil {
		fail(w, 500, err)
		return
	}
	if p.isSub() {
		if dir, err := modsDirOf(p); err == nil {
			_ = os.MkdirAll(dir, 0o755)
		}
	}
	mcDir, _ := minecraftDir()
	writeJSON(w, 200, viewOf(mcDir, p))
}

func (s *server) profileUpdate(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID       string `json:"id"`
		Name     string `json:"name"`
		RAM      int    `json:"ram"`
		JavaPath string `json:"javaPath"`
		JVMArgs  string `json:"jvmArgs"`
		Server   string `json:"server"`
		Width    int    `json:"width"`
		Height   int    `json:"height"`
		Full     bool   `json:"fullscreen"`
		Icon     string `json:"icon"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	icon, err := validateIcon(b.Icon)
	if err != nil {
		fail(w, 400, err)
		return
	}
	server, err := validateServer(b.Server)
	if err != nil {
		fail(w, 400, err)
		return
	}
	if err := validateWindow(b.Width, b.Height); err != nil {
		fail(w, 400, err)
		return
	}
	name, err := validateName(b.Name)
	if err != nil {
		fail(w, 400, err)
		return
	}
	if err := validateSettings(b.RAM, b.JavaPath); err != nil {
		fail(w, 400, err)
		return
	}
	if err := validateJVMArgs(b.JVMArgs); err != nil {
		fail(w, 400, err)
		return
	}
	p, ok := profiles.update(b.ID, func(p *Profile) {
		p.Name, p.RAM = name, b.RAM
		p.JavaPath, p.JVMArgs = strings.TrimSpace(b.JavaPath), strings.TrimSpace(b.JVMArgs)
		p.Server, p.Width, p.Height, p.Fullscreen = server, b.Width, b.Height, b.Full
		p.Icon = icon
	})
	if !ok {
		fail(w, 404, errors.New("Profil nicht gefunden"))
		return
	}
	mcDir, _ := minecraftDir()
	writeJSON(w, 200, viewOf(mcDir, p))
}

func (s *server) profileDelete(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID          string `json:"id"`
		DeleteFiles bool   `json:"deleteFiles"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if s.isBusy() {
		fail(w, 409, errors.New("Es laeuft gerade eine Installation."))
		return
	}
	if isRunning(b.ID) {
		fail(w, 409, errors.New("Das Spiel laeuft noch - zuerst beenden."))
		return
	}
	p, ok := profiles.remove(b.ID)
	if !ok {
		fail(w, 404, errors.New("Profil nicht gefunden"))
		return
	}
	mcDir, _ := minecraftDir()
	if b.DeleteFiles {
		if err := deleteProfileFiles(mcDir, p); err != nil {
			fail(w, 500, err)
			return
		}
	}
	if pf, err := packFilePath(p.ID); err == nil {
		_ = os.Remove(pf)
	}
	clearCrash(p.ID)
	if p.isSub() {
		dropSub(p.ID)
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) profileInstall(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID    string `json:"id"`
		Force bool   `json:"force"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if ip, err := profileByID(b.ID); err != nil {
		fail(w, 404, err)
		return
	} else if ip.isSub() {
		fail(w, 400, errors.New("Unterpacks werden nicht installiert - haeng es in ein Profil ein"))
		return
	}
	if !s.setBusy(true) {
		fail(w, 409, errors.New("Es laeuft bereits eine Installation."))
		return
	}
	s.mu.Lock()
	s.busyID = b.ID
	s.mu.Unlock()
	writeJSON(w, 200, map[string]bool{"ok": true})
	go func() {
		defer s.setBusy(false)
		err := runInstall(b.ID, b.Force)
		if err != nil {
			logln("FEHLER: " + err.Error())
			ui.emit(event{Type: "done", OK: false, Text: err.Error(), State: b.ID})
			return
		}
		ui.emit(event{Type: "done", OK: true, Text: b.ID})
	}()
}

func (s *server) profilePlay(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID      string `json:"id"`
		Server  string `json:"server"`
		Account string `json:"account"` // optional: anderes gespeichertes Konto (zweite Instanz)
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
	if p.isSub() {
		fail(w, 400, errors.New("Ein Unterpack kann man nicht starten - haeng es in ein Profil ein und starte das Profil"))
		return
	}
	if b.Server != "" {
		srv, err := validateServer(b.Server)
		if err != nil {
			fail(w, 400, err)
			return
		}
		p.Server = srv // nur fuer diesen Start
	}
	if s.isBusy() {
		fail(w, 409, errors.New("Es laeuft gerade eine Installation."))
		return
	}
	mcDir, _ := minecraftDir()
	if !installedOnDisk(mcDir, p) {
		fail(w, 400, errors.New("Profil ist noch nicht installiert"))
		return
	}
	if _, err := auth.sessionFor(b.Account); err != nil {
		fail(w, 401, err)
		return
	}
	if settings.get().AutoUpdateMods && !isRunning(p.ID) {
		if v, err := updateOwnModIn(p); err != nil {
			logln("JenoXx-Mod-Update uebersprungen: " + err.Error())
		} else if v != "" {
			logln("JenoXx-Mod auf " + v + " aktualisiert")
		}
	}
	if !isRunning(p.ID) {
		syncBundledProfile(p, false)
	}
	if err := launchGame(p, b.Account); err != nil {
		logln("FEHLER: " + err.Error())
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) profileStop(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID string `json:"id"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if err := stopGame(b.ID); err != nil {
		fail(w, 400, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// ---------- Konto ----------

func (s *server) accountState(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, auth.info())
}

func (s *server) accountLogin(w http.ResponseWriter, r *http.Request) {
	// nur die normale Microsoft-Anmeldung (Code, der im Microsoft-Fenster schon eingetragen ist)
	dc, err := auth.startDeviceLogin()
	if err != nil {
		fail(w, 400, err)
		return
	}
	link := liveLinkURL + url.QueryEscape(dc.UserCode)
	loginLinkMu.Lock()
	loginLink = link
	loginLinkMu.Unlock()
	openBrowser(link)
	writeJSON(w, 200, map[string]any{"mode": "code", "userCode": dc.UserCode, "uri": dc.VerificationURI, "link": link, "expiresIn": dc.ExpiresIn})
}

// Zuletzt geoeffnete Anmeldeseite (fuer "Fenster erneut oeffnen" - wieder privat, nicht im Standardbrowser).
var (
	loginLinkMu sync.Mutex
	loginLink   string
)

func (s *server) accountReopen(w http.ResponseWriter, r *http.Request) {
	loginLinkMu.Lock()
	link := loginLink
	loginLinkMu.Unlock()
	if link == "" {
		link = "https://www.microsoft.com/link"
	}
	openBrowser(link)
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) accountLogout(w http.ResponseWriter, r *http.Request) {
	auth.logout()
	writeJSON(w, 200, auth.info())
}

func (s *server) accountSwitch(w http.ResponseWriter, r *http.Request) {
	var b struct {
		UUID string `json:"uuid"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if err := auth.switchTo(b.UUID); err != nil {
		fail(w, 400, err)
		return
	}
	writeJSON(w, 200, auth.info())
}

func (s *server) accountRemove(w http.ResponseWriter, r *http.Request) {
	var b struct {
		UUID string `json:"uuid"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	auth.removeAccount(b.UUID)
	writeJSON(w, 200, auth.info())
}

// logHistory: bisherige Protokollzeilen (fuer die Konsole beim Oeffnen).
func (s *server) logHistory(w http.ResponseWriter, r *http.Request) {
	ui.mu.Lock()
	lines := []string{}
	for _, e := range ui.history {
		if e.Type == "log" {
			lines = append(lines, e.Text)
		}
	}
	ui.mu.Unlock()
	writeJSON(w, 200, map[string]any{"lines": lines})
}

// openURL oeffnet nur bekannte Microsoft-/Mojang-Seiten im Standardbrowser.
var openAllowed = map[string]bool{
	"www.microsoft.com": true, "microsoft.com": true, "login.microsoftonline.com": true, "login.live.com": true,
	"aka.ms": true, "portal.azure.com": true, "learn.microsoft.com": true, "help.minecraft.net": true,
	"console.curseforge.com": true, "www.curseforge.com": true, "modrinth.com": true,
	"support.curseforge.com": true, "client.jenoxx-client.workers.dev": true,
}

func (s *server) openURL(w http.ResponseWriter, r *http.Request) {
	var b struct {
		URL string `json:"url"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	u, err := url.Parse(b.URL)
	if err != nil || u.Scheme != "https" || !openAllowed[u.Hostname()] {
		fail(w, 400, errors.New("diese Adresse darf nicht geoeffnet werden"))
		return
	}
	openLink(u.String())
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) modsDirFor(id string) (string, error) {
	p, err := profileByID(id)
	if err != nil {
		return "", err
	}
	return modsDirOf(p)
}

func (s *server) modsList(w http.ResponseWriter, r *http.Request) {
	id := r.URL.Query().Get("id")
	dir, err := s.modsDirFor(id)
	if err != nil {
		fail(w, 404, err)
		return
	}
	mods := listMods(dir)
	fillModMeta(dir, mods)
	if p, err := profileByID(id); err == nil {
		applyLoadStatus(dir, mods, loadLogFor(p))
	}
	var bundled []bundledEntry
	if p, err := profileByID(id); err == nil && bundledFor(p) {
		bundled = readBundledState(dir).Mods
	}
	writeJSON(w, 200, map[string]any{"mods": mods, "bundled": bundled})
}

func (s *server) modsToggle(w http.ResponseWriter, r *http.Request) {
	s.modsFileOp(w, r, toggleMod)
}

func (s *server) modsDelete(w http.ResponseWriter, r *http.Request) {
	s.modsFileOp(w, r, deleteMod)
}

func (s *server) modsFileOp(w http.ResponseWriter, r *http.Request, op func(dir, file string) error) {
	var b struct {
		ID   string `json:"id"`
		File string `json:"file"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	dir, err := s.modsDirFor(b.ID)
	if err != nil {
		fail(w, 404, err)
		return
	}
	if err := op(dir, b.File); err != nil {
		fail(w, 400, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// modsPrefetch laedt Mod-Dateien schon einmal im Hintergrund.
func (s *server) modsPrefetch(w http.ResponseWriter, r *http.Request) {
	var b struct {
		Files []modWish `json:"files"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if len(b.Files) > 200 {
		b.Files = b.Files[:200]
	}
	go prefetchMods(b.Files)
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) modsInstall(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID       string `json:"id"`
		URL      string `json:"url"`
		Filename string `json:"filename"`
		Replace  string `json:"replace"` // beim Update: alte Datei, die ersetzt wird
		SHA1     string `json:"sha1"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	dir, err := s.modsDirFor(b.ID)
	if err != nil {
		fail(w, 404, err)
		return
	}
	skipped, err := installModReplace(dir, b.URL, b.Filename, b.Replace, b.SHA1)
	if err != nil {
		fail(w, 502, err)
		return
	}
	logln("Mod installiert: " + b.Filename)
	writeJSON(w, 200, map[string]bool{"ok": true, "skipped": skipped})
}

func (s *server) modsUpload(w http.ResponseWriter, r *http.Request) {
	dir, err := s.modsDirFor(r.URL.Query().Get("id"))
	if err != nil {
		fail(w, 404, err)
		return
	}
	r.Body = http.MaxBytesReader(w, r.Body, 150<<20)
	filename := r.URL.Query().Get("filename")
	skipped, err := saveUploadedModReplace(dir, filename, r.URL.Query().Get("replace"), r.Body)
	if err != nil {
		fail(w, 400, err)
		return
	}
	logln("Mod installiert: " + filename)
	writeJSON(w, 200, map[string]bool{"ok": true, "skipped": skipped})
}

func (s *server) openFolder(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID    string `json:"id"`
		Which string `json:"which"` // mods (Standard) | crash | game
	}
	_ = decode(r, &b)
	// Ordner ohne Profil: Launcher-Daten bzw. .minecraft
	if b.Which == "launcher" || b.Which == "minecraft" {
		dir, err := workDir()
		if b.Which == "minecraft" {
			dir, err = minecraftDir()
		}
		if err == nil {
			_ = os.MkdirAll(dir, 0o755)
			openFolder(dir)
		}
		writeJSON(w, 200, map[string]bool{"ok": true})
		return
	}
	p, err := profileByID(b.ID)
	if err != nil {
		writeJSON(w, 200, map[string]bool{"ok": true})
		return
	}
	mcDir, _ := minecraftDir()
	dir := filepath.Join(profileGameDir(mcDir, p), "mods")
	switch b.Which {
	case "crash":
		dir = filepath.Join(profileGameDir(mcDir, p), "crash-reports")
		if !exists(dir) {
			dir = profileGameDir(mcDir, p)
		}
	case "game":
		dir = profileGameDir(mcDir, p)
	case "screenshots", "resourcepacks", "shaderpacks", "saves", "config":
		dir = filepath.Join(profileGameDir(mcDir, p), b.Which)
	}
	_ = os.MkdirAll(dir, 0o755)
	openFolder(dir)
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) quit(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, map[string]bool{"ok": true})
	go func() { time.Sleep(200 * time.Millisecond); os.Exit(0) }()
}

// ---------- Start ----------

func startGUI(noOpen bool) error {
	if err := profiles.load(); err != nil {
		return err
	}
	auth.load()
	settings.get()
	go autoUpdateOnStart()
	go loadLiveJava()
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return err
	}
	s := &server{token: newToken(), addr: ln.Addr().String()}
	pageURL := "http://" + s.addr + "/" + s.token + "/"

	go s.watchdog(time.Now())
	if b, bl, err := startBridge(); err == nil {
		go func() { _ = b.serve(bl) }()
	}
	uiURL = pageURL
	markOpen()
	cloud.srv = s
	go cloudLoop(s)
	go statsLoop()
	if noOpen {
		fmt.Println(pageURL)
	} else {
		go openWindow(pageURL)
	}
	srv := &http.Server{
		Handler:           s.handler(),
		ReadHeaderTimeout: 10 * time.Second,
		IdleTimeout:       2 * time.Minute,
		MaxHeaderBytes:    32 << 10,
	}
	return srv.Serve(ln)
}

func exists(p string) bool {
	_, err := os.Stat(p)
	return err == nil
}

// freshLoginProfile: jede Anmeldung bekommt ein leeres Browser-Profil. Sonst meldet Microsoft automatisch
// wieder das zuletzt benutzte Konto an - ein zweites Konto liesse sich dann nicht hinzufuegen.
// Alte Anmelde-Profile werden dabei weggeraeumt (gesperrte, noch offene werden beim naechsten Mal entfernt).
func freshLoginProfile() string {
	if wd, err := workDir(); err == nil {
		if entries, err := os.ReadDir(wd); err == nil {
			for _, e := range entries {
				if e.IsDir() && (e.Name() == "login-profile" || strings.HasPrefix(e.Name(), "login-profile-")) {
					_ = os.RemoveAll(filepath.Join(wd, e.Name()))
				}
			}
		}
	}
	b := make([]byte, 4)
	_, _ = rand.Read(b)
	return "login-profile-" + hex.EncodeToString(b)
}

// openWindow oeffnet die Oberflaeche im eigenen Fenster (window_windows.go), sonst als App-Fenster (Edge/Chrome)
// oder im Standardbrowser.
func openWindow(u string) {
	if !openOwnWindow(u, 1280, 800) {
		openAppWindow(u, 1280, 800, "window-profile", false)
	}
}

// openAppWindow oeffnet u als eigenes App-Fenster (Edge/Chrome ohne Adressleiste).
// private = InPrivate/Inkognito: Edge meldet sonst automatisch das Windows-Microsoft-Konto an
// (auch in einem leeren Profil) - dann koennte man bei der Anmeldung kein anderes Konto waehlen.
func openAppWindow(u string, width, height int, profileName string, private bool) {
	var edge, chrome []string
	for _, env := range []string{"ProgramFiles(x86)", "ProgramFiles"} {
		if b := os.Getenv(env); b != "" {
			edge = append(edge, filepath.Join(b, "Microsoft", "Edge", "Application", "msedge.exe"))
		}
	}
	for _, env := range []string{"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"} {
		if b := os.Getenv(env); b != "" {
			chrome = append(chrome, filepath.Join(b, "Google", "Chrome", "Application", "chrome.exe"))
		}
	}
	cands := append(append(edge, chrome...), browserPaths()...)
	if private {
		// Anmeldung lieber in Chrome: Edge meldet ein neues Profil still mit dem Windows-Microsoft-Konto an
		// (auch mit --inprivate), dann waehlt login.live.com immer dieses Konto. Chrome tut das nicht.
		cands = append(chrome, edge...)
	}
	profile := ""
	if wd, err := workDir(); err == nil {
		profile = filepath.Join(wd, profileName)
	}
	for _, c := range cands {
		if !exists(c) {
			continue
		}
		args := []string{"--app=" + u, fmt.Sprintf("--window-size=%d,%d", width, height), "--no-first-run", "--no-default-browser-check", "--disable-features=Translate"}
		if profile != "" && !strings.HasPrefix(c, "/snap/") { // Snap-Browser duerfen nicht in versteckte Ordner schreiben
			args = append(args, "--user-data-dir="+profile)
		}
		if private {
			// Chrome: das frische, leere Profil reicht (Inkognito wuerde das App-Fenster zum normalen Tab machen)
			if strings.Contains(strings.ToLower(c), "edge") {
				args = append(args, "--inprivate", "--disable-sync")
			}
		}
		if exec.Command(c, args...).Start() == nil {
			return
		}
	}
	openLink(u)
}

// reportFatal schreibt Startfehler in eine Datei (das Programm hat kein Konsolenfenster).
func reportFatal(err error) {
	fmt.Fprintln(os.Stderr, "Fehler:", err)
	if wd, werr := workDir(); werr == nil {
		_ = os.WriteFile(filepath.Join(wd, "error.log"), []byte(err.Error()+"\n"), 0o644)
	}
}

// ---------- Diagnose, Zustand, Updates, Modpacks ----------

func (s *server) healthHandler(w http.ResponseWriter, r *http.Request) {
	p, err := profileByID(r.URL.Query().Get("id"))
	if err != nil {
		fail(w, 404, err)
		return
	}
	mcDir, _ := minecraftDir()
	writeJSON(w, 200, map[string]any{"items": healthCheck(mcDir, p)})
}

func (s *server) diagnoseHandler(w http.ResponseWriter, r *http.Request) {
	p, err := profileByID(r.URL.Query().Get("id"))
	if err != nil {
		fail(w, 404, err)
		return
	}
	mcDir, _ := minecraftDir()
	writeJSON(w, 200, map[string]string{"text": buildDiagnostics(mcDir, p)})
}

func (s *server) crashClear(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID string `json:"id"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	clearCrash(b.ID)
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) modsHashes(w http.ResponseWriter, r *http.Request) {
	dir, err := s.modsDirFor(r.URL.Query().Get("id"))
	if err != nil {
		fail(w, 404, err)
		return
	}
	writeJSON(w, 200, map[string]any{"hashes": hashMods(dir)})
}

// importTemp legt eine Zwischendatei fuer einen Modpack-Import an.
func importTemp() (string, error) {
	d, err := packsDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(d, "tmp-"+newToken()[:8]+".mrpack"), nil
}

func (s *server) modpackImport(w http.ResponseWriter, r *http.Request) {
	var b struct {
		URL      string `json:"url"`
		Filename string `json:"filename"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	u, err := url.Parse(b.URL)
	if err != nil || u.Scheme != "https" || u.Hostname() != "cdn.modrinth.com" || !reMrpackName.MatchString(b.Filename) {
		fail(w, 400, errors.New("nur .mrpack-Dateien von cdn.modrinth.com erlaubt"))
		return
	}
	tmp, err := importTemp()
	if err != nil {
		fail(w, 500, err)
		return
	}
	defer os.Remove(tmp)
	if err := download(b.URL, tmp); err != nil {
		fail(w, 502, err)
		return
	}
	s.finishImport(w, tmp)
}

func (s *server) modpackUpload(w http.ResponseWriter, r *http.Request) {
	if !reMrpackName.MatchString(r.URL.Query().Get("filename")) {
		fail(w, 400, errors.New("bitte eine .mrpack-Datei waehlen"))
		return
	}
	tmp, err := importTemp()
	if err != nil {
		fail(w, 500, err)
		return
	}
	defer os.Remove(tmp)
	r.Body = http.MaxBytesReader(w, r.Body, 400<<20)
	f, err := os.Create(tmp)
	if err != nil {
		fail(w, 500, err)
		return
	}
	_, cerr := io.Copy(f, r.Body)
	f.Close()
	if cerr != nil {
		fail(w, 400, cerr)
		return
	}
	s.finishImport(w, tmp)
}

func (s *server) finishImport(w http.ResponseWriter, tmp string) {
	p, err := importPackFile(tmp)
	if err != nil {
		fail(w, 400, err)
		return
	}
	logln("Modpack importiert: " + p.Name + " (Minecraft " + p.MC + ")")
	mcDir, _ := minecraftDir()
	writeJSON(w, 200, viewOf(mcDir, p))
}

func (s *server) profileDuplicate(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID string `json:"id"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	src, err := profileByID(b.ID)
	if err != nil {
		fail(w, 404, err)
		return
	}
	mcDir, _ := minecraftDir()
	p, err := duplicateProfile(mcDir, src)
	if err != nil {
		fail(w, 500, err)
		return
	}
	logln("Profil dupliziert: " + src.Name + " -> " + p.Name)
	writeJSON(w, 200, viewOf(mcDir, p))
}

// openBrowser oeffnet die Microsoft-Anmeldeseite in einem kleinen eigenen Fenster.
func openBrowser(u string) {
	if runtime.GOOS == "windows" {
		openAppWindow(u, 520, 760, freshLoginProfile(), true)
	} else {
		openLink(u) // im normalen Browser, dort ist man meistens schon angemeldet
	}
}
