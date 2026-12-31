package main

import (
	"encoding/json"
	"errors"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"sync"
)

// Launcher-Einstellungen (settings.json im JenoXxClient-Ordner).
type launcherSettings struct {
	Channel            string `json:"channel"`            // beta | stable
	AutoUpdateLauncher bool   `json:"autoUpdateLauncher"` // Launcher-Update beim Start sofort installieren
	AutoUpdateMods     bool   `json:"autoUpdateMods"`     // JenoXx-Mod vor dem Start aktualisieren
	Accent             string `json:"accent"`             // alt (vor dem neuen Design), nur noch gelesen
	ThemeMode          string `json:"themeMode"`          // dark | light | system
	ThemePreset        string `json:"themePreset"`        // mono, zitrone, ... oder custom
	ThemeAccent        string `json:"themeAccent"`        // eigene Knopf-Farbe (#rrggbb, bei custom)
	ThemeBg            string `json:"themeBg"`            // eigene Hintergrundfarbe (#rrggbb, bei custom)
	Corners            string `json:"corners"`            // round | square
	ThemeSync          bool   `json:"themeSync"`          // Design beim Start ins Spiel uebernehmen
	ThemeResolved      string `json:"themeResolved"`      // bei "system": tatsaechlich angezeigter Modus (vom Fenster)
	Animations         bool   `json:"animations"`
	DefaultRAM         int    `json:"defaultRam"`
	Selected           string `json:"selected,omitempty"` // zuletzt gewaehltes Profil
	UpdateURL          string `json:"updateUrl,omitempty"`
	TestBuilds         bool   `json:"testBuilds,omitempty"` // neue Versionen vor allen anderen testen (testbuild.go)
	ShowSnapshots      bool   `json:"showSnapshots"`
	// Spielstart und neue Profile
	ConsoleOnLaunch   bool   `json:"consoleOnLaunch"`   // beim Spielstart zur Konsole wechseln
	BugAuto           string `json:"bugAuto"`           // Abstuerze an das JenoXx-Team: "" = fragen, always, never
	ShareTech         string `json:"shareTech"`         // System, RAM, Grafikkarte und Mods fuer die Statistik: "" = noch nicht gefragt, on, off
	ShareTime         string `json:"shareTime"`         // gesamte Spielzeit an das JenoXx-Team: "" = noch nicht gefragt, on, off
	NotifyGameEnd     bool   `json:"notifyGameEnd"`     // Hinweis, wenn Minecraft beendet wurde
	DefaultJVMArgs    string `json:"defaultJvmArgs"`    // JVM-Argumente fuer neue Profile
	DefaultFullscreen bool   `json:"defaultFullscreen"` // neue Profile im Vollbild
	DownloadWorkers   int    `json:"downloadWorkers"`   // gleichzeitige Downloads
	HidePreview       bool   `json:"hidePreview"`       // Startseite: 3D-Skin mit Cosmetics ausblenden
	CloudOff          bool   `json:"cloudOff"`          // Cloud-Sync der Profile ausgeschaltet
	StartPage         string `json:"startPage"`         // "" = Start, sonst eine Seite aus startPages
	UIScale           int    `json:"uiScale"`           // Groesse der Oberflaeche in Prozent (0 = 100)
	NoBlur            bool   `json:"noBlur"`            // Milchglas ohne Weichzeichnen (schwache Grafikkarten)
	CompactLists      bool   `json:"compactLists"`      // Mods, Packs und Welten enger untereinander
	NormalPriority    bool   `json:"normalPriority"`    // Minecraft ohne erhoehte Prioritaet starten
	NoRunWarning      bool   `json:"noRunWarning"`      // nicht nachfragen, wenn das Profil schon laeuft
	DefaultWidth      int    `json:"defaultWidth"`      // Fenstergroesse fuer neue Profile (0 = Minecraft-Standard)
	DefaultHeight     int    `json:"defaultHeight"`
	// Allgemein und Minecraft-Fenster (siehe play.go)
	Font         string `json:"font"`         // Schrift der Oberflaeche ("" = Montserrat)
	Language     string `json:"language"`     // Sprache des Launchers ("" = Deutsch)
	GameLanguage string `json:"gameLanguage"` // eigene Sprache fuer Minecraft; "" = siehe LangOnlyHere
	LangOnlyHere bool   `json:"langOnlyHere"` // ohne GameLanguage: Minecraft behaelt seine Sprache, sonst dieselbe wie der Launcher
	AfterLaunch  string `json:"afterLaunch"`  // Launcher nach dem Spielstart: "" = offen, min, close
	ReopenAfter  bool   `json:"reopenAfter"`  // nach dem Spielen wieder oeffnen (bei close)
	GameWindow   string `json:"gameWindow"`   // "" = wie im Profil, full, window
	GameRatio    string `json:"gameRatio"`    // zuletzt gewaehltes Seitenverhaeltnis (nur fuer die Anzeige)
	GameWidth    int    `json:"gameWidth"`    // Fenstergroesse bei window (0 = Minecraft-Standard)
	GameHeight   int    `json:"gameHeight"`
	// Hintergrund (siehe background.go)
	BgMode         string `json:"bgMode"`         // "" = Standard, color, gradient, image
	BgScene        string `json:"bgScene"`        // Minecraft-Szene im Modus Standard ("" = Kirschblueten, siehe bgScenes)
	BgColor        string `json:"bgColor"`        // Farbe bzw. Verlauf-Start
	BgColor2       string `json:"bgColor2"`       // Verlauf-Ende
	BgAngle        int    `json:"bgAngle"`        // Verlauf-Richtung (Grad)
	BgPattern      string `json:"bgPattern"`      // "" = 3D-Gitter (Standard), none, dots, ...
	BgPatternAlpha int    `json:"bgPatternAlpha"` // Muster-Staerke 0..100 (0 = Standard)
	BgImage        string `json:"bgImage"`        // eigenes Bild (Datei in backgrounds)
	BgDim          int    `json:"bgDim"`          // Bild abdunkeln 0..90 %
	BgBlur         int    `json:"bgBlur"`         // Bild weichzeichnen 0..30 px
	BgNoGlow       bool   `json:"bgNoGlow"`       // Leuchtflecken in Akzentfarbe aus
	// Skin-Buehne auf der Startseite (eigener Hintergrund hinter dem 3D-Skin)
	StageMode         string `json:"stageMode"` // "" = Standard, clear, color, gradient, image
	StageColor        string `json:"stageColor"`
	StageColor2       string `json:"stageColor2"`
	StageAngle        int    `json:"stageAngle"`
	StageImage        string `json:"stageImage"` // Datei in backgrounds (gleiche Bilder wie der Hintergrund)
	StageDim          int    `json:"stageDim"`
	StageBlur         int    `json:"stageBlur"`
	StagePattern      string `json:"stagePattern"` // "" = keins
	StagePatternAlpha int    `json:"stagePatternAlpha"`
	StageNoLight      bool   `json:"stageNoLight"` // Licht hinter dem Skin aus
}

// workers: gleichzeitige Downloads (Assets bekommen die volle Zahl, der Rest die Haelfte).
func (l launcherSettings) workers(full bool) int {
	n := l.DownloadWorkers
	if n < 2 || n > 32 {
		n = 16
	}
	if !full {
		n = (n + 1) / 2
	}
	return n
}

func (l launcherSettings) channel() string {
	if l.Channel == "stable" {
		return "stable"
	}
	return "beta"
}

type settingsStore struct {
	mu sync.Mutex
	s  launcherSettings
	ok bool
}

var settings = &settingsStore{}

func defaultSettings() launcherSettings {
	return launcherSettings{Channel: "beta", AutoUpdateLauncher: true, AutoUpdateMods: true, Accent: "#ffffff", Animations: true, DefaultRAM: 4096,
		NotifyGameEnd: true, DefaultJVMArgs: defaultJVMArgs, DownloadWorkers: 16,
		ThemeMode: "dark", ThemePreset: "mono", ThemeAccent: "#ffffff", ThemeBg: "#101014", Corners: "round", ThemeSync: true}
}

func settingsPath() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(wd, "settings.json"), nil
}

func (st *settingsStore) get() launcherSettings {
	st.mu.Lock()
	defer st.mu.Unlock()
	if !st.ok {
		st.s, st.ok = defaultSettings(), true
		if p, err := settingsPath(); err == nil {
			if b, err := os.ReadFile(p); err == nil {
				_ = json.Unmarshal(b, &st.s)
				if isTestURL(st.s.UpdateURL) { // so schaltet man die erste Test-Version ein
					st.s.UpdateURL, st.s.TestBuilds = "", true
				}
			}
		}
	}
	return st.s
}

func (st *settingsStore) set(fn func(*launcherSettings)) (launcherSettings, error) {
	cur := st.get()
	fn(&cur)
	p, err := settingsPath()
	if err != nil {
		return cur, err
	}
	b, _ := json.MarshalIndent(cur, "", "  ")
	if err := os.WriteFile(p, b, 0o644); err != nil {
		return cur, err
	}
	st.mu.Lock()
	st.s = cur
	st.mu.Unlock()
	return cur, nil
}

var startPages = map[string]bool{"": true, "profiles": true, "mods": true, "skins": true, "capes": true, "stats": true, "clips": true, "friends": true}

var reHexColor = regexp.MustCompile(`^#[0-9a-fA-F]{6}$`)

func (s *server) settingsGet(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, settings.get())
}

func (s *server) settingsSet(w http.ResponseWriter, r *http.Request) {
	var b launcherSettings
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if b.Channel != "beta" && b.Channel != "stable" {
		b.Channel = "beta"
	}
	if !reHexColor.MatchString(b.Accent) {
		b.Accent = "#ffffff"
	}
	cleanBackground(&b)
	normalizeTheme(&b)
	cleanPlaySettings(&b)
	if b.DefaultRAM < 1024 || b.DefaultRAM > 65536 {
		b.DefaultRAM = 4096
	}
	b.DefaultJVMArgs = strings.TrimSpace(b.DefaultJVMArgs)
	if err := validateJVMArgs(b.DefaultJVMArgs); err != nil {
		fail(w, 400, err)
		return
	}
	if b.DefaultJVMArgs == "" {
		b.DefaultJVMArgs = defaultJVMArgs
	}
	if b.DownloadWorkers < 2 || b.DownloadWorkers > 32 {
		b.DownloadWorkers = 16
	}
	if !startPages[b.StartPage] {
		b.StartPage = ""
	}
	if b.UIScale < 80 || b.UIScale > 130 {
		b.UIScale = 0
	}
	if validateWindow(b.DefaultWidth, b.DefaultHeight) != nil {
		b.DefaultWidth, b.DefaultHeight = 0, 0
	}
	b.UpdateURL = strings.TrimSpace(b.UpdateURL)
	if b.UpdateURL != "" {
		u, err := url.Parse(b.UpdateURL)
		if err != nil || u.Scheme != "https" || u.Host == "" {
			fail(w, 400, errors.New("Update-Adresse muss mit https:// beginnen"))
			return
		}
	}
	old := settings.get()
	if len(b.Selected) > 64 {
		b.Selected = old.Selected
	}
	out, err := settings.set(func(l *launcherSettings) { *l = b })
	if err != nil {
		fail(w, 500, err)
		return
	}
	if old.channel() != out.channel() || old.UpdateURL != out.UpdateURL || old.TestBuilds != out.TestBuilds {
		upd.Lock()
		upd.m, upd.err, upd.signed = nil, "", false
		upd.Unlock()
		if p := manifestCachePath(); p != "" {
			_ = os.Remove(p)
			_ = os.Remove(p + ".sig")
		}
	}
	writeJSON(w, 200, out)
}

// selectProfile merkt sich das zuletzt gewaehlte Profil.
func (s *server) selectProfile(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID string `json:"id"`
	}
	if err := decode(r, &b); err != nil || len(b.ID) > 64 {
		fail(w, 400, errors.New("ungueltig"))
		return
	}
	_, _ = settings.set(func(l *launcherSettings) { l.Selected = b.ID })
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// Gueltige Design-Vorlagen (gleiche Liste wie Webseite und Mod).
var themePresets = map[string]bool{"mono": true, "zitrone": true, "smaragd": true, "minze": true, "lavendel": true,
	"pink": true, "kirsche": true, "mandarine": true, "sand": true, "rose": true, "custom": true}

func normalizeTheme(b *launcherSettings) {
	if b.ThemeMode != "light" && b.ThemeMode != "system" {
		b.ThemeMode = "dark"
	}
	if !themePresets[b.ThemePreset] {
		b.ThemePreset = "mono"
	}
	if !reHexColor.MatchString(b.ThemeAccent) {
		b.ThemeAccent = "#ffffff"
	}
	if !reHexColor.MatchString(b.ThemeBg) {
		b.ThemeBg = "#101014"
	}
	if b.Corners != "square" {
		b.Corners = "round"
	}
	if b.ThemeResolved != "light" {
		b.ThemeResolved = "dark"
	}
}
