package main

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestSubPacks(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("APPDATA", t.TempDir())
	if err := profiles.load(); err != nil {
		t.Fatal(err)
	}
	main := Profile{ID: "main", Name: "Main", MC: "1.21.4", Ready: true}
	pvp := Profile{ID: "pvp", Name: "PvP", MC: "1.21.4", Kind: kindSub}
	perf := Profile{ID: "perf", Name: "Perf", MC: "1.21.4", Kind: kindSub}
	old := Profile{ID: "old", Name: "Old", MC: "1.21.1", Kind: kindSub}
	for _, p := range []Profile{main, pvp, perf, old} {
		_ = profiles.add(p)
		dir, _ := modsDirOf(p)
		_ = os.MkdirAll(dir, 0o755)
	}
	md, _ := modsDirOf(main)
	fakeMod(t, md, "fabric-api.jar", "fabric-api", "1")
	pd, _ := modsDirOf(pvp)
	fakeMod(t, pd, "hitboxes.jar", "hitboxes", "1")
	fakeMod(t, pd, "fabric-api-copy.jar", "fabric-api", "1") // hat das Profil schon -> nicht doppelt laden
	fakeMod(t, pd, "off.jar.disabled", "off", "1")           // ausgeschaltet -> nicht laden
	fd, _ := modsDirOf(perf)
	fakeMod(t, fd, "sodium.jar", "sodium", "1")
	fakeMod(t, fd, "hitboxes-2.jar", "hitboxes", "2") // schon im ersten Unterpack

	// pruefen: andere Version und Unterpack in Unterpack werden abgelehnt
	if _, err := validSubs(main, []string{"old"}); err == nil {
		t.Error("andere Minecraft-Version angenommen")
	}
	if _, err := validSubs(pvp, []string{"perf"}); err == nil {
		t.Error("Unterpack in Unterpack angenommen")
	}
	if _, err := validSubs(Profile{ID: "v", MC: "1.21.4", Kind: "vanilla"}, []string{"pvp"}); err == nil {
		t.Error("Vanilla angenommen")
	}
	subs, err := validSubs(main, []string{"pvp", "perf", "pvp"})
	if err != nil || len(subs) != 2 {
		t.Fatalf("validSubs: %v %v", subs, err)
	}
	main.Subs = subs
	got := subPackMods(main)
	names := []string{}
	for _, p := range got {
		names = append(names, filepath.Base(p))
	}
	if strings.Join(names, ",") != "hitboxes.jar,sodium.jar" {
		t.Errorf("zusaetzliche Mods: %v", names)
	}
	jvm := subPackJVM(main)
	if len(jvm) != 1 || !strings.HasPrefix(jvm[0], "-Dfabric.addMods=") || !strings.Contains(jvm[0], string(os.PathListSeparator)) {
		t.Errorf("JVM-Argument: %v", jvm)
	}
	// ohne Unterpacks kein Argument; Unterpacks selbst bekommen keins
	if subPackJVM(Profile{ID: "main", MC: "1.21.4"}) != nil || subPackJVM(pvp) != nil {
		t.Error("unnoetiges Argument")
	}
	// Loeschen eines Unterpacks nimmt es aus allen Profilen
	profiles.update("main", func(q *Profile) { q.Subs = subs })
	dropSub("pvp")
	if p, _ := profileByID("main"); len(p.Subs) != 1 || p.Subs[0] != "perf" {
		t.Errorf("nach dropSub: %v", p.Subs)
	}
}
