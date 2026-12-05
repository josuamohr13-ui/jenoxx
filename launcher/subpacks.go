package main

import (
	"errors"
	"net/http"
	"os"
	"path/filepath"
	"sort"
	"strings"
)

// Unterpacks: kleine Profile nur mit Mods (z. B. "PvP", "Performance", "Shader"), die man in echte Profile
// einhaengt. Sie werden nicht gestartet und nicht in den Mods-Ordner des Profils kopiert - Fabric laedt ihre
// Mods beim Start zusaetzlich (-Dfabric.addMods). So bleibt das Hauptpack uebersichtlich, und ein Unterpack
// kann in mehreren Profilen stecken.

const kindSub = "sub"

func (p Profile) isSub() bool { return p.Kind == kindSub }

// subPackMods: Jar-Dateien der eingehaengten Unterpacks, ohne Mods, die das Profil (oder ein frueheres
// Unterpack) schon hat - doppelte Mod-IDs wuerden Fabric sonst abbrechen lassen.
func subPackMods(p Profile) []string {
	if len(p.Subs) == 0 || p.isVanilla() || p.isSub() {
		return nil
	}
	seen := map[string]bool{}
	if dir, err := modsDirOf(p); err == nil {
		for _, m := range listMods(dir) {
			if m.Enabled {
				seen[modKey(filepath.Join(dir, m.File))] = true
			}
		}
	}
	var out []string
	for _, id := range p.Subs {
		sub, err := profileByID(id)
		if err != nil || !sub.isSub() || sub.MC != p.MC {
			continue
		}
		dir, err := modsDirOf(sub)
		if err != nil {
			continue
		}
		for _, m := range listMods(dir) {
			if !m.Enabled {
				continue
			}
			path := filepath.Join(dir, m.File)
			k := modKey(path)
			if seen[k] {
				continue
			}
			seen[k] = true
			out = append(out, path)
		}
	}
	return out
}

// modKey: Mod-ID aus fabric.mod.json (sonst der Dateiname).
func modKey(path string) string {
	if id := readModMeta(path).ID; id != "" {
		return "id:" + strings.ToLower(id)
	}
	return "file:" + strings.ToLower(filepath.Base(path))
}

// subPackJVM: Startargument fuer Fabric mit den zusaetzlichen Mods (leer, wenn keine).
func subPackJVM(p Profile) []string {
	paths := subPackMods(p)
	if essentialEnabled(p) {
		kept := paths[:0:0]
		for _, j := range paths {
			if isEssentialBreaker(j) {
				logln(filepath.Base(j) + " (Unterpack) wird nicht geladen - es verhindert, dass Essential im Spiel funktioniert.")
				continue
			}
			kept = append(kept, j)
		}
		paths = kept
	}
	if len(paths) == 0 {
		return nil
	}
	return []string{"-Dfabric.addMods=" + strings.Join(paths, string(os.PathListSeparator))}
}

// essentialOrderJVM: Essential muss seine Mixins (und sein MixinExtras) als ERSTES anmelden. Laeuft vorher der
// preLaunch eines anderen Mods (ReplayMod, Sodium, OneConfig, Axiom ...), ist MixinExtras schon gestartet und
// Essential scheitert mit "Failed to select mixin config: mixins.essential.json" - es laedt, tut im Spiel aber
// nichts. Darum kommen alle anderen Mods mit preLaunch ans Ende (fabric.debug.loadLate).
func essentialOrderJVM(p Profile) []string {
	if p.isVanilla() || p.isSub() {
		return nil
	}
	return loadLateArgs(append(profileModJars(p), subPackMods(p)...))
}

func loadLateArgs(jars []string) []string {
	hasEssential := false
	var late []string
	seen := map[string]bool{}
	for _, j := range jars {
		m := readModMeta(j)
		id := strings.ToLower(m.ID)
		if strings.HasPrefix(id, "essential") {
			hasEssential = true
			continue
		}
		if m.PreLaunch && id != "" && !seen[id] && !strings.ContainsAny(id, ", ") {
			seen[id] = true
			late = append(late, id)
		}
	}
	if !hasEssential || len(late) == 0 {
		return nil
	}
	sort.Strings(late)
	return []string{"-Dfabric.debug.loadLate=" + strings.Join(late, ",")}
}

// validSubs prueft die gewuenschten Unterpacks fuer ein Profil (gleiche Minecraft-Version, keine doppelten).
func validSubs(p Profile, ids []string) ([]string, error) {
	if p.isSub() {
		return nil, errors.New("Ein Unterpack kann keine weiteren Unterpacks enthalten")
	}
	if p.isVanilla() {
		return nil, errors.New("Vanilla-Profile haben keine Mods - Unterpacks gehen nur mit Fabric")
	}
	out := []string{}
	seen := map[string]bool{}
	for _, id := range ids {
		if seen[id] {
			continue
		}
		sub, err := profileByID(id)
		if err != nil || !sub.isSub() {
			return nil, errors.New("Unterpack nicht gefunden")
		}
		if sub.MC != p.MC {
			return nil, errors.New("„" + sub.Name + "“ ist fuer Minecraft " + sub.MC + " - das Profil nutzt " + p.MC)
		}
		seen[id] = true
		out = append(out, id)
	}
	if len(out) > 20 {
		return nil, errors.New("Hoechstens 20 Unterpacks pro Profil")
	}
	return out, nil
}

// profileSubs: Unterpacks eines Profils setzen {id, subs: [...]}.
func (s *server) profileSubs(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID   string   `json:"id"`
		Subs []string `json:"subs"`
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
	subs, err := validSubs(p, b.Subs)
	if err != nil {
		fail(w, 400, err)
		return
	}
	p, ok := profiles.update(b.ID, func(q *Profile) { q.Subs = subs })
	if !ok {
		fail(w, 404, errors.New("Profil nicht gefunden"))
		return
	}
	mcDir, _ := minecraftDir()
	writeJSON(w, 200, viewOf(mcDir, p))
}

// dropSub entfernt ein geloeschtes Unterpack aus allen Profilen.
func dropSub(id string) {
	for _, p := range profiles.all() {
		for _, x := range p.Subs {
			if x == id {
				profiles.update(p.ID, func(q *Profile) {
					keep := q.Subs[:0:0]
					for _, y := range q.Subs {
						if y != id {
							keep = append(keep, y)
						}
					}
					q.Subs = keep
				})
				break
			}
		}
	}
}

// essentialBreakers: Mods, die sich per Mixin in Essentials Start-Klasse (gg.essential.loader.stage0) haengen.
// Das ist die erste Mixin-Anwendung im Spiel - MixinExtras startet dadurch, BEVOR Essential sein eigenes
// MixinExtras anmelden kann. Essential laedt dann zwar, seine Mixins fehlen aber ("Failed to select mixin config:
// mixins.essential.json", spaeter ClassCastException ... MinecraftExt). Ist Essential an, bleiben diese Mods aus.
var essentialBreakers = map[string]bool{"notsoessential": true}

// essentialEnabled: steckt Essential (aktiv) im Profil oder einem eingehaengten Unterpack?
func essentialEnabled(p Profile) bool {
	if p.isVanilla() || p.isSub() {
		return false
	}
	for _, j := range append(profileModJars(p), subPackMods(p)...) {
		if strings.HasPrefix(strings.ToLower(readModMeta(j).ID), "essential") {
			return true
		}
	}
	return false
}

func profileModJars(p Profile) []string {
	var jars []string
	if dir, err := modsDirOf(p); err == nil {
		for _, m := range listMods(dir) {
			if m.Enabled {
				jars = append(jars, filepath.Join(dir, m.File))
			}
		}
	}
	return jars
}

func isEssentialBreaker(jar string) bool {
	return essentialBreakers[strings.ToLower(readModMeta(jar).ID)]
}

// fixEssentialBreakers schaltet Essential-Blocker im eigenen Mods-Ordner aus (wie der Aus-Schalter in der
// Mod-Liste - der Spieler kann sie wieder einschalten, dann aber ohne Essential). Unterpack-Mods werden nur
// beim Start weggelassen (subPackJVM), ihre Dateien bleiben unberuehrt.
func fixEssentialBreakers(p Profile) {
	if !essentialEnabled(p) {
		return
	}
	dir, err := modsDirOf(p)
	if err != nil {
		return
	}
	for _, m := range listMods(dir) {
		if m.Enabled && isEssentialBreaker(filepath.Join(dir, m.File)) {
			if toggleMod(dir, m.File) == nil {
				logln(m.Name + " wurde ausgeschaltet - es verhindert, dass Essential im Spiel funktioniert.")
			}
		}
	}
}
