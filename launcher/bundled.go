package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

// JenoXx Client Mods: Mods, die der Client fest mitbringt (Performance, Shulker-Vorschau, AppleSkin, Tier Tagger,
// Voice Chat). Der Launcher laedt sie passend zur Minecraft-Version von Modrinth, haelt sie aktuell und zeigt sie
// gesperrt an: Spieler koennen sie nicht ausschalten oder loeschen - geaendert wird die Liste nur mit einem Update.
// Die Dateien heissen "jxb-<original>.jar" und stehen im mods-Ordner des Profils.

type bundledMod struct {
	Slug   string   `json:"slug"`
	ModID  string   `json:"modId"`
	Title  string   `json:"title"`
	Desc   string   `json:"desc"`
	Skipif []string `json:"-"` // Mod-IDs, mit denen diese Mod nicht zusammen laeuft
}

var bundledMods = []bundledMod{
	{Slug: "sodium", ModID: "sodium", Title: "Sodium", Desc: "Deutlich mehr FPS", Skipif: []string{"optifabric", "embeddium"}},
	{Slug: "lithium", ModID: "lithium", Title: "Lithium", Desc: "Schnellere Spiel-Logik"},
	{Slug: "ferrite-core", ModID: "ferritecore", Title: "FerriteCore", Desc: "Weniger Arbeitsspeicher"},
	{Slug: "entityculling", ModID: "entityculling", Title: "Entity Culling", Desc: "Versteckte Mobs und Kisten werden nicht gezeichnet"},
	{Slug: "immediatelyfast", ModID: "immediatelyfast", Title: "ImmediatelyFast", Desc: "Schnelleres HUD, Text und Items"},
	{Slug: "badoptimizations", ModID: "badoptimizations", Title: "BadOptimizations", Desc: "Spart Rechenzeit bei Licht, Himmel und HUD"},
	{Slug: "moreculling", ModID: "moreculling", Title: "More Culling", Desc: "Noch weniger unnoetige Bloecke zeichnen"},
	{Slug: "modernfix", ModID: "modernfix", Title: "ModernFix", Desc: "Schnellerer Start, weniger RAM"},
	{Slug: "shulkerboxtooltip", ModID: "shulkerboxtooltip", Title: "Shulker Box Tooltip", Desc: "Inhalt von Shulker-Kisten als Vorschau"},
	{Slug: "appleskin", ModID: "appleskin", Title: "AppleSkin", Desc: "Saettigung und Essens-Werte an der Hungerleiste"},
	{Slug: "tiertagger", ModID: "tier-tagger", Title: "Tier Tagger", Desc: "PvP-Tiers neben Spielernamen"},
	{Slug: "simple-voice-chat", ModID: "voicechat", Title: "Simple Voice Chat", Desc: "Voice Chat auf Servern mit dem Plugin (JenoXx zeigt das schoenere Overlay)"},
}

const (
	bundledPrefix   = "jxb-"
	bundledManifest = ".jenoxx-bundled.json"
	fabricAPIID     = "P7dR8mSH" // Modrinth-Projekt der Fabric API (kommt schon vom Launcher)
	bundledRecheck  = 6 * time.Hour
)

// bundledEntry: Zustand einer JenoXx-Client-Mod in einem Profil.
type bundledEntry struct {
	Slug    string `json:"slug"`
	Title   string `json:"title"`
	Desc    string `json:"desc,omitempty"`
	File    string `json:"file,omitempty"`
	Version string `json:"version,omitempty"`
	ModID   string `json:"modId,omitempty"`
	Dep     bool   `json:"dep,omitempty"`  // nur als Abhaengigkeit dabei
	Status  string `json:"status"`         // ok, own, unavailable, error
	Note    string `json:"note,omitempty"` // Erklaerung (z. B. Fehler)
}

type bundledState struct {
	MC      string         `json:"mc"`
	Checked int64          `json:"checked"`
	Mods    []bundledEntry `json:"mods"`
}

var bundledLock sync.Mutex

func isBundledFile(name string) bool {
	return strings.HasPrefix(name, bundledPrefix)
}

func readBundledState(modsDir string) bundledState {
	var st bundledState
	if b, err := os.ReadFile(filepath.Join(modsDir, bundledManifest)); err == nil {
		_ = json.Unmarshal(b, &st)
	}
	return st
}

func writeBundledState(modsDir string, st bundledState) {
	if b, err := json.MarshalIndent(st, "", "  "); err == nil {
		_ = os.WriteFile(filepath.Join(modsDir, bundledManifest), b, 0o644)
	}
}

// ownModIDs: Mod-IDs aller Mods, die der Spieler selbst im Profil hat (auch ausgeschaltete).
func ownModIDs(modsDir string) map[string]bool {
	ids := map[string]bool{}
	entries, _ := os.ReadDir(modsDir)
	for _, e := range entries {
		n := e.Name()
		if e.IsDir() || isBundledFile(n) || !(strings.HasSuffix(n, ".jar") || strings.HasSuffix(n, ".jar.disabled")) {
			continue
		}
		if m := readModMeta(filepath.Join(modsDir, n)); m.ID != "" {
			ids[m.ID] = true
		}
	}
	return ids
}

type bundledVersion struct {
	ID            string `json:"id"`
	ProjectID     string `json:"project_id"`
	VersionNumber string `json:"version_number"`
	Files         []bundledFile `json:"files"`
	Dependencies  []struct {
		ProjectID string `json:"project_id"`
		Type      string `json:"dependency_type"`
	} `json:"dependencies"`
}

type bundledFile struct {
	URL      string            `json:"url"`
	Filename string            `json:"filename"`
	Primary  bool              `json:"primary"`
	Size     int64             `json:"size"`
	Hashes   map[string]string `json:"hashes"`
}

// main ist die Hauptdatei (manche Versionen haben noch Quelltext oder Extras dabei).
func (v *bundledVersion) main() bundledFile {
	for _, x := range v.Files {
		if x.Primary {
			return x
		}
	}
	return v.Files[0]
}

func latestModrinthVersion(project, mc string) (*bundledVersion, error) {
	q := url.Values{}
	q.Set("loaders", `["fabric"]`)
	q.Set("game_versions", `["`+mc+`"]`)
	var list []bundledVersion
	if err := getJSON("https://api.modrinth.com/v2/project/"+url.PathEscape(project)+"/version?"+q.Encode(), &list); err != nil {
		return nil, err
	}
	if len(list) == 0 {
		return nil, nil
	}
	return &list[0], nil
}

// syncBundledMods bringt die JenoXx Client Mods eines Profils auf den neuesten Stand (hoechstens alle 6 Stunden,
// ausser force). Fehler einzelner Mods stoppen nichts - sie stehen danach mit Status "error" in der Liste.
func syncBundledMods(modsDir, mc string, force bool) error {
	bundledLock.Lock()
	defer bundledLock.Unlock()
	if err := os.MkdirAll(modsDir, 0o755); err != nil {
		return err
	}
	old := readBundledState(modsDir)
	if !force && old.MC == mc && time.Since(time.Unix(old.Checked, 0)) < bundledRecheck && bundledFilesPresent(modsDir, old) && bundledListed(old) {
		return nil
	}
	own := ownModIDs(modsDir)
	st := bundledState{MC: mc, Checked: time.Now().Unix()}
	keep := map[string]bool{}
	seen := map[string]bool{fabricAPIID: true}
	oldFile := map[string]string{}
	for _, e := range old.Mods {
		oldFile[e.Slug] = e.File
	}
	type job struct {
		project string
		mod     bundledMod
		dep     bool
	}
	var queue []job
	for _, m := range bundledMods {
		queue = append(queue, job{project: m.Slug, mod: m})
	}
	online := true
	latest := newLatestMods(mc)
	ahead := make([]string, 0, len(bundledMods)+len(old.Mods))
	for _, m := range bundledMods { // alles gleichzeitig holen, die Schleife darunter findet es dann fertig vor
		if (m.ModID == "" || !own[m.ModID]) && conflictWith(m, own) == "" {
			ahead = append(ahead, m.Slug)
		}
	}
	latest.ahead(ahead, func(f bundledFile) bool {
		return upToDate(filepath.Join(modsDir, bundledPrefix+filepath.Base(f.Filename)), f.Size, f.Hashes["sha1"])
	})
	for len(queue) > 0 {
		j := queue[0]
		queue = queue[1:]
		if seen[j.project] {
			continue
		}
		seen[j.project] = true
		e := bundledEntry{Slug: j.project, Title: j.mod.Title, Desc: j.mod.Desc, ModID: j.mod.ModID, Dep: j.dep}
		if j.mod.ModID != "" && own[j.mod.ModID] {
			e.Status, e.Note = "own", "Du hast schon eine eigene Version dieser Mod im Profil"
			st.Mods = append(st.Mods, e)
			continue
		}
		if c := conflictWith(j.mod, own); c != "" {
			e.Status, e.Note = "own", "Aus, weil "+c+" im Profil ist"
			st.Mods = append(st.Mods, e)
			continue
		}
		var v *bundledVersion
		var err error
		if online {
			v, err = latest.get(j.project)
		} else {
			err = errors.New("Modrinth nicht erreichbar")
		}
		if err != nil {
			online = false
			// offline: vorhandene Datei behalten
			if f := oldFile[j.project]; f != "" && fileExists(filepath.Join(modsDir, f)) {
				for _, oe := range old.Mods {
					if oe.Slug == j.project {
						e = oe
					}
				}
				keep[f] = true
			} else {
				e.Status, e.Note = "error", err.Error()
			}
			st.Mods = append(st.Mods, e)
			continue
		}
		if v == nil || len(v.Files) == 0 {
			e.Status, e.Note = "unavailable", "Gibt es (noch) nicht fuer Minecraft "+mc
			st.Mods = append(st.Mods, e)
			continue
		}
		f := v.main()
		base := filepath.Base(f.Filename)
		if !strings.HasSuffix(base, ".jar") || strings.ContainsAny(base, `/\`) {
			e.Status, e.Note = "error", "unerwarteter Dateiname"
			st.Mods = append(st.Mods, e)
			continue
		}
		name := bundledPrefix + base
		dest := filepath.Join(modsDir, name)
		if upToDate(dest, f.Size, f.Hashes["sha1"]) {
			err = nil
		} else if modrinthFile(f.URL) {
			err = fetchMod(f.URL, dest, f.Hashes["sha1"])
		} else {
			err = fetchVerified(f.URL, dest, f.Hashes["sha1"], f.Size)
		}
		if err != nil {
			e.Status, e.Note = "error", err.Error()
			if of := oldFile[j.project]; of != "" && fileExists(filepath.Join(modsDir, of)) {
				keep[of] = true
				e.File = of
			}
			st.Mods = append(st.Mods, e)
			continue
		}
		meta := readModMeta(dest)
		if e.ModID == "" {
			e.ModID = meta.ID
		}
		if e.Title == "" {
			e.Title = orDefault(meta.Name, j.project)
		}
		if meta.ID != "" && own[meta.ID] { // Abhaengigkeit hat der Spieler schon selbst
			_ = os.Remove(dest)
			e.Status, e.Note = "own", "Du hast schon eine eigene Version dieser Mod im Profil"
			st.Mods = append(st.Mods, e)
			continue
		}
		e.File, e.Version, e.Status = name, v.VersionNumber, "ok"
		keep[name] = true
		st.Mods = append(st.Mods, e)
		for _, d := range v.Dependencies {
			if d.Type == "required" && d.ProjectID != "" && !seen[d.ProjectID] {
				queue = append(queue, job{project: d.ProjectID, dep: true})
			}
		}
	}
	// alte Dateien (andere Version, nicht mehr in der Liste) entfernen
	entries, _ := os.ReadDir(modsDir)
	for _, de := range entries {
		n := de.Name()
		if isBundledFile(n) && !keep[n] {
			_ = os.Remove(filepath.Join(modsDir, n))
		}
	}
	writeBundledState(modsDir, st)
	return nil
}

func conflictWith(m bundledMod, own map[string]bool) string {
	for _, id := range m.Skipif {
		if own[id] {
			return id
		}
	}
	return ""
}

func bundledFilesPresent(modsDir string, st bundledState) bool {
	for _, e := range st.Mods {
		if e.Status == "ok" && !fileExists(filepath.Join(modsDir, e.File)) {
			return false
		}
	}
	return len(st.Mods) > 0
}

// bundledListed: passt der gespeicherte Stand zur Liste? (nach einem Launcher-Update kommen neue dazu oder fallen weg)
func bundledListed(st bundledState) bool {
	have := map[string]bool{}
	for _, e := range st.Mods {
		have[e.Slug] = true
	}
	listed := map[string]bool{}
	for _, m := range bundledMods {
		if !have[m.Slug] {
			return false
		}
		listed[m.Slug] = true
	}
	for _, e := range st.Mods {
		if !e.Dep && !listed[e.Slug] {
			return false
		}
	}
	return true
}

func fileExists(p string) bool {
	_, err := os.Stat(p)
	return err == nil
}

// bundledFor: soll das Profil die JenoXx Client Mods bekommen? (nicht bei Modpacks - die bringen ihre eigenen mit)
func bundledFor(p Profile) bool {
	return p.Pack == "" && p.Kind != "vanilla" && ownModSupported(p.MC)
}

// syncBundledProfile: fuer Install und Spielstart; Fehler nur ins Log.
func syncBundledProfile(p Profile, force bool) {
	if !bundledFor(p) {
		return
	}
	dir, err := modsDirOf(p)
	if err != nil {
		return
	}
	if err := syncBundledMods(dir, p.MC, force); err != nil {
		logln("JenoXx Client Mods: " + err.Error())
		return
	}
	st := readBundledState(dir)
	n := 0
	for _, e := range st.Mods {
		if e.Status == "ok" {
			n++
		}
	}
	logln(fmt.Sprintf("JenoXx Client Mods: %d aktiv", n))
}

var errBundledLocked = errors.New("Diese Mod gehoert zum JenoXx Client und wird mit Updates verwaltet - sie kann nicht geaendert werden.")
