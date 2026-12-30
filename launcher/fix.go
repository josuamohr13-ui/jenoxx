package main

// Loesungen anwenden: feste, umkehrbare Schritte fuer ein Profil. Sie kommen aus der eigenen Absturzanalyse (crash.go) oder vom
// JenoXx-Team (Dev JenoXx). Von aussen kommt immer nur der Name eines Schritts, nie Code, Pfade oder Werte; ausgefuehrt wird erst,
// wenn der Spieler geklickt hat.

import (
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"
	"sync"
	"time"
)

type fixStep struct {
	Do   string `json:"do"`
	ID   string `json:"id,omitempty"`   // modoff: Mod-ID
	Name string `json:"name,omitempty"` // modoff: Anzeigename
	From string `json:"from,omitempty"`
	To   string `json:"to,omitempty"`
	Able bool   `json:"able"`
	Note string `json:"note,omitempty"` // warum nicht: fine (ist schon so), max, gone, locked
	Err  string `json:"err,omitempty"`
}

// fixUndo: der Stand vor den letzten Aenderungen eines Profils. nil/leer = nicht geaendert.
type fixUndo struct {
	At    string    `json:"at"`
	Steps []fixStep `json:"steps"`
	RAM   int       `json:"ram,omitempty"`
	Java  *string   `json:"java,omitempty"`
	JVM   *string   `json:"jvm,omitempty"`
	Mods  []string  `json:"mods,omitempty"` // Dateien, die jetzt .disabled heissen
	Shade string    `json:"shader,omitempty"`
	Packs []string  `json:"packs,omitempty"`
	View  int       `json:"view,omitempty"`
}

func (u fixUndo) empty() bool {
	return u.RAM == 0 && u.Java == nil && u.JVM == nil && len(u.Mods) == 0 && u.Shade == "" && u.Packs == nil && u.View == 0
}

var fixMu sync.Mutex

func undoPath() string { return filepath.Join(filepath.Dir(statsPath()), "fix-undo.json") }

func readUndo() map[string]fixUndo {
	m := map[string]fixUndo{}
	if b, err := os.ReadFile(undoPath()); err == nil {
		_ = json.Unmarshal(b, &m)
	}
	if m == nil {
		m = map[string]fixUndo{}
	}
	return m
}

func writeUndo(m map[string]fixUndo) error {
	b, _ := json.MarshalIndent(m, "", " ")
	tmp := undoPath() + ".tmp"
	if err := os.WriteFile(tmp, b, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, undoPath())
}

func gbText(mb int) string {
	return strings.TrimSuffix(strconv.FormatFloat(float64(mb)/1024, 'f', 1, 64), ".0") + " GB"
}

// moreRAM: 2 GB mehr, aber nie mehr als gut die Haelfte des PCs (sonst wird alles andere langsam).
func moreRAM(now, total int) int {
	top := 8192
	if total > 0 {
		top = min(total*55/100, 12288)
	}
	return max(now, min(max(now+2048, 4096), top/512*512))
}

// lessRAM: hoechstens 45 % des PCs; passt das schon, dann ein Viertel weniger.
func lessRAM(now, total int) int {
	want := now * 3 / 4
	if total > 0 {
		want = min(want, total*45/100)
	}
	return min(now, max(want/512*512, 2048))
}

func viewDistance(gameDir string) int {
	for _, l := range readOptionLines(filepath.Join(gameDir, "options.txt")) {
		if v, ok := strings.CutPrefix(l, "renderDistance:"); ok {
			n, _ := strconv.Atoi(strings.TrimSpace(v))
			return n
		}
	}
	return 0
}

func lessView(now int) int {
	if now > 14 {
		return 10
	}
	return max(now-4, 6)
}

// ownPacks: was der Spieler selbst eingeschaltet hat (nicht "vanilla", "fabric" und Pakete aus Mods).
func ownPacks(gameDir string) (own, rest []string) {
	rest = []string{}
	for _, p := range activePacks(gameDir) {
		if strings.HasPrefix(p, "file/") {
			own = append(own, p)
		} else {
			rest = append(rest, p)
		}
	}
	return
}

// planFix prueft fuer dieses Profil, was ein Schritt aendern wuerde.
func planFix(p Profile, gameDir string, s fixStep) fixStep {
	out := fixStep{Do: s.Do, ID: s.ID, Name: s.Name}
	change := func(from, to string) fixStep {
		out.From, out.To, out.Able = from, to, true
		return out
	}
	not := func(why string) fixStep { out.Note = why; return out }
	ram := p.RAM
	if ram < 512 {
		ram = 4096
	}
	switch s.Do {
	case "ram":
		if n := moreRAM(ram, totalRAMMB()); n > ram {
			return change(gbText(ram), gbText(n))
		}
		return not("max")
	case "ramless":
		if n := lessRAM(ram, totalRAMMB()); n < ram {
			return change(gbText(ram), gbText(n))
		}
		return not("max")
	case "modoff":
		m, ok := findMod(gameDir, s.ID)
		if !ok || !m.Enabled {
			return not("gone")
		}
		if m.Core {
			return not("locked")
		}
		out.Name = orDefault(m.Title, m.Name) // der Name aus der Datei des Spielers, nicht der geschickte
		return change("", "")
	case "update":
		if r, ok := modReleaseFor(p.MC); ok && !p.isVanilla() && p.Pack == "" {
			if f, v := installedOwnModVersion(filepath.Join(gameDir, "mods")); f != "" && compareVersions(r.Version, v) > 0 {
				return change(plainVersion(v), plainVersion(r.Version))
			}
		}
		return not("fine")
	case "repair":
		return change("", "")
	case "shaderoff":
		if sh := activeShader(gameDir); sh != "" {
			return change(strings.TrimSuffix(sh, ".zip"), "")
		}
	case "packsoff":
		if own, _ := ownPacks(gameDir); len(own) > 0 {
			return change(strconv.Itoa(len(own)), "")
		}
	case "jvm":
		if a := strings.TrimSpace(p.JVMArgs); a != "" && a != defaultJVMArgs {
			return change("", "")
		}
	case "java":
		if p.JavaPath != "" {
			return change("", "")
		}
	case "view":
		if v := viewDistance(gameDir); v > lessView(v) {
			return change(strconv.Itoa(v), strconv.Itoa(lessView(v)))
		}
	}
	return not("fine")
}

func plainVersion(v string) string {
	return strings.TrimPrefix(strings.SplitN(v, "+", 2)[0], "1.0.0-")
}

func findMod(gameDir, id string) (modInfo, bool) {
	dir := filepath.Join(gameDir, "mods")
	mods := listMods(dir)
	fillModMeta(dir, mods)
	var off modInfo
	for _, m := range mods {
		if id != "" && strings.EqualFold(m.ID, id) {
			if m.Enabled {
				return m, true
			}
			off = m
		}
	}
	return off, off.File != ""
}

var reFixID = regexp.MustCompile(`^[a-z0-9_-]{2,64}$`)

func validFix(steps []fixStep) error {
	if len(steps) > 8 {
		return errors.New("Zu viele Schritte")
	}
	for _, s := range steps {
		switch s.Do {
		case "ram", "ramless", "update", "repair", "shaderoff", "packsoff", "jvm", "java", "view":
		case "modoff":
			if !reFixID.MatchString(s.ID) {
				return errors.New("Unbekannte Mod")
			}
		default:
			return errors.New("Diesen Schritt kennt dein Launcher noch nicht. Aktualisiere ihn zuerst.")
		}
	}
	return nil
}

func setOption(gameDir, key, val string) error {
	path := filepath.Join(gameDir, "options.txt")
	lines := readOptionLines(path)
	for i, l := range lines {
		if strings.HasPrefix(l, key+":") {
			lines[i] = key + ":" + val
			return os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o644)
		}
	}
	return errors.New("Einstellung nicht gefunden")
}

// applyFix fuehrt die Schritte aus und merkt sich den alten Stand. repair macht danach die Oberflaeche (wie der Knopf "Reparieren").
func applyFix(p Profile, gameDir string, steps []fixStep) ([]fixStep, fixUndo) {
	u := fixUndo{At: time.Now().Format(time.RFC3339)}
	var out []fixStep
	for _, s := range steps {
		if q, ok := profiles.get(p.ID); ok {
			p = q
		}
		r := planFix(p, gameDir, s)
		if !r.Able {
			out = append(out, r)
			continue
		}
		var err error
		switch s.Do {
		case "ram", "ramless":
			old := p.RAM
			if old < 512 {
				old = 4096
			}
			n := moreRAM(old, totalRAMMB())
			if s.Do == "ramless" {
				n = lessRAM(old, totalRAMMB())
			}
			if u.RAM == 0 {
				u.RAM = old
			}
			profiles.update(p.ID, func(q *Profile) { q.RAM = n })
		case "modoff":
			m, _ := findMod(gameDir, s.ID)
			if err = toggleMod(filepath.Join(gameDir, "mods"), m.File); err == nil {
				u.Mods = append(u.Mods, m.File+".disabled")
			}
		case "update":
			_, err = updateOwnModIn(p)
		case "shaderoff":
			sh := activeShader(gameDir)
			if err = setActiveShader(gameDir, ""); err == nil {
				u.Shade = sh
			}
		case "packsoff":
			all := activePacks(gameDir)
			_, rest := ownPacks(gameDir)
			if err = setActivePacks(gameDir, rest); err == nil {
				u.Packs = all
			}
		case "jvm":
			old := p.JVMArgs
			u.JVM = &old
			profiles.update(p.ID, func(q *Profile) { q.JVMArgs = defaultJVMArgs })
		case "java":
			old := p.JavaPath
			u.Java = &old
			profiles.update(p.ID, func(q *Profile) { q.JavaPath = "" })
		case "view":
			v := viewDistance(gameDir)
			if err = setOption(gameDir, "renderDistance", strconv.Itoa(lessView(v))); err == nil {
				u.View = v
			}
		}
		if err != nil {
			r.Able, r.Err = false, err.Error()
		}
		out = append(out, r)
	}
	u.Steps = out
	return out, u
}

// undoFix stellt den alten Stand wieder her. Was der Spieler inzwischen selbst geaendert hat, wird dabei ueberschrieben.
func undoFix(p Profile, gameDir string, u fixUndo) error {
	profiles.update(p.ID, func(q *Profile) {
		if u.RAM > 0 {
			q.RAM = u.RAM
		}
		if u.JVM != nil {
			q.JVMArgs = *u.JVM
		}
		if u.Java != nil {
			q.JavaPath = *u.Java
		}
	})
	var errs []error
	for _, f := range u.Mods {
		dir := filepath.Join(gameDir, "mods")
		if exists(filepath.Join(dir, f)) && !exists(filepath.Join(dir, strings.TrimSuffix(f, ".disabled"))) {
			errs = append(errs, toggleMod(dir, f))
		}
	}
	if u.Shade != "" {
		errs = append(errs, setActiveShader(gameDir, u.Shade))
	}
	if u.Packs != nil {
		errs = append(errs, setActivePacks(gameDir, u.Packs))
	}
	if u.View > 0 {
		errs = append(errs, setOption(gameDir, "renderDistance", strconv.Itoa(u.View)))
	}
	return errors.Join(errs...)
}

// ---------- HTTP ----------

// fixHandler: { id, steps, run, undo }. Ohne run nur nachsehen, was sich aendern wuerde.
func (s *server) fixHandler(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID    string    `json:"id"`
		Steps []fixStep `json:"steps"`
		Run   bool      `json:"run"`
		Undo  bool      `json:"undo"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	p, err := profileByID(b.ID)
	if err == nil {
		err = validFix(b.Steps)
	}
	if err != nil {
		fail(w, 400, err)
		return
	}
	mcDir, err := minecraftDir()
	if err != nil {
		fail(w, 500, err)
		return
	}
	gameDir := profileGameDir(mcDir, p)
	fixMu.Lock()
	defer fixMu.Unlock()
	undo := readUndo()
	if b.Run || b.Undo {
		if isRunning(p.ID) {
			fail(w, 409, errors.New("Beende zuerst Minecraft."))
			return
		}
		if s.isBusy() {
			fail(w, 409, errors.New("Es laeuft gerade eine Installation."))
			return
		}
	}
	if b.Undo {
		u, ok := undo[p.ID]
		if !ok {
			fail(w, 404, errors.New("Es gibt nichts rückgängig zu machen."))
			return
		}
		if err := undoFix(p, gameDir, u); err != nil {
			fail(w, 500, err)
			return
		}
		delete(undo, p.ID)
		_ = writeUndo(undo)
		logln("Lösung rückgängig gemacht: " + p.Name)
		writeJSON(w, 200, map[string]bool{"ok": true})
		return
	}
	for _, x := range b.Steps {
		if x.Do == "update" {
			_, _ = loadManifest(false) // neueste Version kennen
			break
		}
	}
	if !b.Run {
		out := []fixStep{}
		for _, x := range b.Steps {
			out = append(out, planFix(p, gameDir, x))
		}
		res := map[string]any{"steps": out}
		if u, ok := undo[p.ID]; ok {
			res["undo"] = map[string]any{"at": u.At, "steps": u.Steps}
		}
		writeJSON(w, 200, res)
		return
	}
	out, u := applyFix(p, gameDir, b.Steps)
	if !u.empty() {
		undo[p.ID] = u
		if err := writeUndo(undo); err != nil {
			logln("Rückgängig konnte nicht gespeichert werden: " + err.Error())
		}
	}
	for _, x := range out {
		if x.Able {
			logln(fmt.Sprintf("Lösung angewendet (%s): %s %s", p.Name, x.Do, x.ID))
		}
	}
	writeJSON(w, 200, map[string]any{"steps": out, "undo": !u.empty()})
}

// ---------- Vorschlaege aus der eigenen Absturzanalyse ----------

var (
	reFixDep = regexp.MustCompile(`Mod '[^']+' \(([\w-]+)\)[^\n]*?\brequires\b|(?:Replace|Remove) mod '[^']+' \(([\w-]+)\)`)
	reFixSus = regexp.MustCompile(`\(([a-z][\w-]+)\)`)
)

// fixFor: welche Schritte zu einem Absturz passen. Ob sie bei diesem Profil etwas aendern, prueft planFix.
func fixFor(rule int, text string, suspects []string) []fixStep {
	switch rule {
	case 0:
		return []fixStep{{Do: "ram"}, {Do: "view"}}
	case 1:
		return []fixStep{{Do: "ramless"}, {Do: "jvm"}}
	case 2:
		return []fixStep{{Do: "java"}}
	case 3:
		return []fixStep{{Do: "repair"}}
	case 6:
		return []fixStep{{Do: "shaderoff"}}
	case 8:
		return []fixStep{{Do: "shaderoff"}, {Do: "repair"}}
	}
	var ids []string
	add := func(id string) {
		id = strings.ToLower(id)
		switch id {
		case "", "minecraft", "java", "fabricloader", "fabric-api", "fabric", "jenoxxclient", "mixinextras":
			return
		}
		if !strings.HasPrefix(id, "fabric-") && reFixID.MatchString(id) && len(ids) < 2 {
			ids = addUnique(ids, id)
		}
	}
	for _, m := range reMixinMod.FindAllStringSubmatch(text, 3) {
		add(m[1])
	}
	if rule == 4 {
		for _, m := range reFixDep.FindAllStringSubmatch(text, 6) {
			add(m[1] + m[2])
		}
	}
	if len(ids) == 0 && len(suspects) == 1 { // bei mehreren waere es geraten
		if m := reFixSus.FindStringSubmatch(suspects[0]); m != nil {
			add(m[1])
		}
	}
	var out []fixStep
	for _, id := range ids {
		out = append(out, fixStep{Do: "modoff", ID: id})
	}
	return out
}

// usefulFix laesst nur Schritte uebrig, die hier etwas aendern.
func usefulFix(p Profile, gameDir string, steps []fixStep) []fixStep {
	var out []fixStep
	for _, s := range steps {
		if r := planFix(p, gameDir, s); r.Able {
			out = append(out, fixStep{Do: s.Do, ID: s.ID, Name: r.Name})
		}
	}
	return out
}
