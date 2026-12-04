package main

import (
	"bufio"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"time"
)

// Lade-Status der Mods: "heruntergeladen" heisst noch nicht "laeuft". Nach jedem Spielstart steht in
// logs/latest.log, welche Mods Fabric wirklich geladen hat und welche beim Start kaputtgegangen sind
// (z. B. Essential: "Failed to select mixin config: mixins.essential.json"). Das zeigt die Mod-Liste an.

type gameLoadLog struct {
	When    time.Time         // Zeitpunkt des Logs (letzter Spielstart)
	Loaded  map[string]bool   // geladene Mod-IDs (auch eingebettete)
	Failed  map[string]string // Mixin-Konfiguration -> Fehlertext
	Essence bool              // Essential hat wirklich gestartet ("Starting Essential v...")
}

var (
	reLoadingMods = regexp.MustCompile(`Loading \d+ mods:`)
	reModLine     = regexp.MustCompile(`^\s+[|\s]*(?:- |[|\\]-- )([a-zA-Z0-9_.\-]+) \S`)
	reMixinFail   = regexp.MustCompile(`Failed to select mixin config: ([^\s]+)`)
	reMixinApply  = regexp.MustCompile(`Mixin apply for mod ([a-z0-9_.\-]+) failed`)
)

// readLoadLog liest das letzte Spiel-Log eines Spielordners (nil, wenn es keins gibt).
func readLoadLog(gameDir string) *gameLoadLog {
	path := filepath.Join(gameDir, "logs", "latest.log")
	st, err := os.Stat(path)
	if err != nil {
		return nil
	}
	f, err := os.Open(path)
	if err != nil {
		return nil
	}
	defer f.Close()
	g := &gameLoadLog{When: st.ModTime(), Loaded: map[string]bool{}, Failed: map[string]string{}}
	sc := bufio.NewScanner(f)
	sc.Buffer(make([]byte, 64<<10), 4<<20)
	inList, lines := false, 0
	for sc.Scan() && lines < 400000 {
		lines++
		l := sc.Text()
		if !inList && reLoadingMods.MatchString(l) {
			inList = true
			continue
		}
		if inList {
			if m := reModLine.FindStringSubmatch(l); m != nil {
				g.Loaded[m[1]] = true
				continue
			}
			inList = false
		}
		if m := reMixinFail.FindStringSubmatch(l); m != nil {
			g.Failed[m[1]] = "Startet nicht richtig (Mixin-Fehler beim Laden)"
		} else if m := reMixinApply.FindStringSubmatch(l); m != nil {
			g.Failed["mod:"+m[1]] = "Fehler beim Anwenden der Mod"
		} else if strings.Contains(l, "Starting Essential v") {
			g.Essence = true
		}
	}
	if len(g.Loaded) == 0 {
		return nil // Spiel ist vor der Mod-Liste abgebrochen - nichts Verlaessliches
	}
	return g
}

// applyLoadStatus setzt Loaded/LoadNote je Mod. Mods, die nach dem letzten Start dazukamen, bleiben offen.
func applyLoadStatus(dir string, mods []modInfo, g *gameLoadLog) {
	if g == nil {
		return
	}
	for i := range mods {
		m := &mods[i]
		if !m.Enabled || m.ID == "" {
			continue
		}
		if st, err := os.Stat(filepath.Join(dir, m.File)); err == nil && st.ModTime().After(g.When) {
			m.Loaded = "new" // nach dem letzten Spielstart installiert
			continue
		}
		if !g.Loaded[m.ID] {
			m.Loaded = "missing"
			m.LoadNote = "Wurde beim letzten Start nicht geladen"
			continue
		}
		m.Loaded = "ok"
		if note, bad := g.Failed["mod:"+m.ID]; bad {
			m.Loaded, m.LoadNote = "error", note
		}
		for _, cfg := range readModMeta(filepath.Join(dir, m.File)).Mixins {
			if note, bad := g.Failed[cfg]; bad {
				m.Loaded, m.LoadNote = "error", note
			}
		}
		// Essential laedt seinen Kern erst beim Start nach: "geladen" zaehlt nur, wenn der Kern lief und keine Fehler kamen
		if m.ID == "essential-container" || m.ID == "essential" {
			if _, bad := g.Failed["mixins.essential.json"]; bad || !g.Essence {
				m.Loaded = "error"
				m.LoadNote = "Essential ist heruntergeladen, startet aber nicht (Fehler beim Laden)"
			}
		}
	}
}

// loadLogFor: das Spiel-Log, das fuer die Mods eines Profils gilt (Unterpacks laufen in den Profilen, die sie nutzen).
func loadLogFor(p Profile) *gameLoadLog {
	mcDir, err := minecraftDir()
	if err != nil {
		return nil
	}
	if !p.isSub() {
		return readLoadLog(profileGameDir(mcDir, p))
	}
	var best *gameLoadLog
	for _, q := range profiles.all() {
		for _, s := range q.Subs {
			if s == p.ID {
				if g := readLoadLog(profileGameDir(mcDir, q)); g != nil && (best == nil || g.When.After(best.When)) {
					best = g
				}
			}
		}
	}
	return best
}
