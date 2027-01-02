package main

import (
	"bytes"
	"encoding/json"
	"errors"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"time"
)

// Was beim Spielstart mit dem Launcher und dem Minecraft-Fenster passiert (Optionen -> Minecraft und Allgemein).

// moreGameLangs: Sprachen, die es nur fuer Minecraft zur Auswahl gibt (der Launcher selbst kann sie nicht).
var moreGameLangs = map[string]string{"it": "it_it", "nl": "nl_nl", "pl": "pl_pl", "uk": "uk_ua", "ja": "ja_jp", "ko": "ko_kr"}

// gameLang: Sprachcode fuer die options.txt; "" = Minecraft behaelt seine Sprache.
func gameLang(st launcherSettings) string {
	if l := gameLangs[st.GameLanguage]; l != "" {
		return l
	}
	if l := moreGameLangs[st.GameLanguage]; l != "" {
		return l
	}
	if st.LangOnlyHere {
		return ""
	}
	return gameLangs[st.Language]
}

// gameLangs: Sprachen der Oberflaeche -> Sprachcode von Minecraft (options.txt).
var gameLangs = map[string]string{"de": "de_de", "en": "en_us", "es": "es_es", "fr": "fr_fr", "pt": "pt_br", "ru": "ru_ru", "tr": "tr_tr", "zh": "zh_cn"}

var uiFontNames = map[string]bool{"": true, "inter": true, "poppins": true, "segoe": true, "bahn": true, "serif": true, "mono": true}

func cleanPlaySettings(b *launcherSettings) {
	if !validFont(b.Font) {
		b.Font = ""
	}
	if _, ok := gameLangs[b.Language]; !ok {
		b.Language = ""
	}
	if gameLangs[b.GameLanguage] == "" && moreGameLangs[b.GameLanguage] == "" {
		b.GameLanguage = ""
	}
	if b.BugAuto != "always" && b.BugAuto != "never" {
		b.BugAuto = ""
	}
	if b.ShareTech != "on" && b.ShareTech != "off" {
		b.ShareTech = ""
	}
	if b.ShareTime != "on" && b.ShareTime != "off" {
		b.ShareTime = ""
	}
	if b.AfterLaunch != "min" && b.AfterLaunch != "close" {
		b.AfterLaunch = ""
	}
	if b.GameWindow != "full" && b.GameWindow != "window" {
		b.GameWindow = ""
	}
	if validateWindow(b.GameWidth, b.GameHeight) != nil {
		b.GameWidth, b.GameHeight = 0, 0
	}
	if len(b.GameRatio) > 8 {
		b.GameRatio = ""
	}
}

// windowed uebernimmt die Fenster-Einstellung des Launchers fuer diesen Start ("" = jedes Profil entscheidet selbst).
func windowed(p Profile, st launcherSettings) Profile {
	switch st.GameWindow {
	case "full":
		p.Fullscreen = true
	case "window":
		p.Fullscreen, p.Width, p.Height = false, st.GameWidth, st.GameHeight
	}
	return p
}

// gameOptions: was vor dem Start in die options.txt des Profils gehoert.
func gameOptions(st launcherSettings) map[string]string {
	vals := map[string]string{}
	if l := gameLang(st); l != "" {
		vals["lang"] = l
	}
	switch st.GameWindow {
	case "full":
		vals["fullscreen"] = "true"
	case "window":
		vals["fullscreen"] = "false" // sonst schaltet Minecraft nach dem Start wieder ins Vollbild
	}
	return vals
}

// writeGameOptions aendert nur die genannten Zeilen der options.txt ("name:wert"), alles andere bleibt.
func writeGameOptions(gameDir string, vals map[string]string) error {
	if len(vals) == 0 {
		return nil
	}
	path := filepath.Join(gameDir, "options.txt")
	b, err := os.ReadFile(path)
	if err != nil && !os.IsNotExist(err) {
		return err
	}
	var lines []string
	if t := strings.TrimRight(strings.ReplaceAll(string(b), "\r\n", "\n"), "\n"); t != "" {
		lines = strings.Split(t, "\n")
	}
	left := map[string]string{}
	for k, v := range vals {
		left[k] = v
	}
	for i, l := range lines {
		k, _, ok := strings.Cut(l, ":")
		if v, want := left[k]; ok && want {
			lines[i] = k + ":" + v
			delete(left, k)
		}
	}
	for _, k := range []string{"lang", "fullscreen"} {
		if v, ok := left[k]; ok {
			lines = append(lines, k+":"+v)
		}
	}
	out := []byte(strings.Join(lines, "\n") + "\n")
	if bytes.Equal(out, b) {
		return nil
	}
	tmp := path + ".jenoxx"
	if err := os.WriteFile(tmp, out, 0o644); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}

// gameShown: an diesen Zeilen erkennt man, dass das Minecraft-Fenster da ist.
func gameShown(line string) bool {
	return strings.Contains(line, "Sound engine started") || strings.Contains(line, "Reloading ResourceManager")
}

// announceReady meldet der Oberflaeche, dass Minecraft zu sehen ist (dann minimiert oder schliesst sie sich).
func announceReady(id string, shown <-chan struct{}, ended <-chan struct{}) {
	select {
	case <-shown:
		time.Sleep(1200 * time.Millisecond)
	case <-ended:
		return
	case <-time.After(40 * time.Second):
	}
	select {
	case <-ended:
	default:
		ui.emit(event{Type: "game", State: "ready", Text: id})
	}
}

// ---------- Weiterlaufen ohne Fenster ----------
// Ist das Fenster zu, waehrend Minecraft laeuft, bleibt das Programm unsichtbar da: Es zaehlt die Spielzeit, erkennt
// Abstuerze und gleicht danach die Cloud ab. Ein neuer Start des Launchers holt dann dieses Fenster zurueck.

var (
	uiURL       string
	lastGameEnd time.Time // unter games.Mutex
)

func gamesRunning() bool {
	games.Lock()
	defer games.Unlock()
	return len(games.m) > 0
}

// stillNeeded: das Programm darf trotz geschlossenem Fenster noch nicht enden.
func stillNeeded() bool {
	games.Lock()
	n, end := len(games.m), lastGameEnd
	games.Unlock()
	if n > 0 || liveJavaBusy.Load() {
		return true
	}
	since := time.Since(end)
	return !end.IsZero() && (since < 10*time.Second || since < 3*time.Minute && cloud.getStatus().State == "sync")
}

func (s *server) windowOpen() bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.subCount > 0
}

// afterGame holt das Fenster nach dem Spielen zurueck (auf Wunsch, nach einem Absturz immer).
func (s *server) afterGame(crashed bool) {
	st := settings.get()
	if s != nil && uiURL != "" && !s.windowOpen() && !gamesRunning() && (crashed || st.AfterLaunch == "close" && st.ReopenAfter) {
		openWindow(uiURL)
	}
}

func hiddenFile() string {
	wd, err := workDir()
	if err != nil {
		return ""
	}
	return filepath.Join(wd, "running.json")
}

func markHidden(on bool) {
	f := hiddenFile()
	if f == "" {
		return
	}
	if !on {
		_ = os.Remove(f)
		return
	}
	b, _ := json.Marshal(map[string]string{"url": uiURL})
	_ = os.WriteFile(f, b, 0o600)
}

// wakeHidden bittet einen unsichtbar laufenden Launcher, sein Fenster zu zeigen; true = hat geklappt.
func wakeHidden() bool {
	b, err := os.ReadFile(hiddenFile())
	if err != nil {
		return false
	}
	var h struct {
		URL string `json:"url"`
	}
	if json.Unmarshal(b, &h) != nil || !strings.HasPrefix(h.URL, "http://127.0.0.1:") {
		return false
	}
	c := http.Client{Timeout: 2 * time.Second}
	r, err := c.Post(h.URL+"api/window/show", "application/json", strings.NewReader("{}"))
	if err != nil {
		_ = os.Remove(hiddenFile())
		return false
	}
	defer r.Body.Close()
	return r.StatusCode == http.StatusOK
}

func (s *server) windowShow(w http.ResponseWriter, r *http.Request) {
	if !s.windowOpen() {
		s.mu.Lock()
		s.zeroAt = time.Now().Add(20 * time.Second) // Zeit zum Oeffnen
		s.mu.Unlock()
		go openWindow(uiURL)
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// ---------- Kleine Merkliste der Oberflaeche ----------
// Die Adresse der Oberflaeche ist bei jedem Start anders, darum merkt sich der Browser nichts. Hier liegt z. B.,
// welche Nachrichten schon gelesen sind (zwei Ebenen: Bereich -> Konto -> Werte).

const maxUIState = 256 << 10

func (s *server) uiStateGet(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, readUIState())
}

func readUIState() map[string]map[string]json.RawMessage {
	out := map[string]map[string]json.RawMessage{}
	if wd, err := workDir(); err == nil {
		if b, err := os.ReadFile(filepath.Join(wd, "ui-state.json")); err == nil && json.Unmarshal(b, &out) != nil {
			out = map[string]map[string]json.RawMessage{}
		}
	}
	return out
}

func (s *server) uiStateSet(w http.ResponseWriter, r *http.Request) {
	var b map[string]map[string]json.RawMessage
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	cur := readUIState()
	for area, vals := range b {
		if cur[area] == nil {
			cur[area] = map[string]json.RawMessage{}
		}
		for k, v := range vals {
			cur[area][k] = v
		}
	}
	out, err := json.Marshal(cur)
	wd, werr := workDir()
	if err != nil || werr != nil || len(out) > maxUIState {
		fail(w, 400, errors.New("zu viele Daten"))
		return
	}
	if err := os.WriteFile(filepath.Join(wd, "ui-state.json"), out, 0o600); err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}
