package main

import (
	"archive/zip"
	"net/http"
	"net/http/httptest"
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

func TestExportAndCloudFiles(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("APPDATA", t.TempDir())
	home := t.TempDir()
	t.Setenv("USERPROFILE", home)
	t.Setenv("HOME", home)
	_ = os.MkdirAll(filepath.Join(home, "Downloads"), 0o755)
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { _, _ = w.Write([]byte("{}")) }))
	defer srv.Close()
	old := modrinthBase
	modrinthBase = srv.URL + "/v2"
	defer func() { modrinthBase = old }()
	if err := profiles.load(); err != nil {
		t.Fatal(err)
	}
	p := Profile{ID: "exp", Name: "Mein Pack", MC: "1.21.4", Loader: "0.16.10", Subs: []string{"extra"}}
	sub := Profile{ID: "extra", Name: "Extra", MC: "1.21.4", Kind: kindSub}
	_ = profiles.add(p)
	_ = profiles.add(sub)
	mcDir, _ := minecraftDir()
	game := profileGameDir(mcDir, p)
	_ = os.MkdirAll(filepath.Join(game, "mods"), 0o755)
	fakeMod(t, filepath.Join(game, "mods"), "a.jar", "a", "1")
	fakeMod(t, filepath.Join(game, "mods"), "fabric-api-1.jar", "fabric-api", "1") // Basis-Mod: nicht im Sync, aber im Export
	_ = os.MkdirAll(filepath.Join(game, "config", "deep"), 0o755)
	_ = os.WriteFile(filepath.Join(game, "config", "deep", "x.json"), []byte("{}"), 0o644)
	_ = os.MkdirAll(filepath.Join(game, "config", watchDir, "profile"), 0o755) // Anmeldungen von Watch Together: nie mitnehmen
	_ = os.WriteFile(filepath.Join(game, "config", watchDir, "profile", "Cookies"), []byte("geheim"), 0o644)
	_ = os.WriteFile(filepath.Join(game, "options.txt"), []byte("fov:1"), 0o644)
	sd, _ := modsDirOf(sub)
	_ = os.MkdirAll(sd, 0o755)
	fakeMod(t, sd, "b.jar", "b", "1")

	files, err := cloud.cloudFiles(p)
	if err != nil {
		t.Fatal(err)
	}
	var paths []string
	for _, f := range files {
		paths = append(paths, f.Path)
	}
	if strings.Join(paths, ",") != "config/deep/x.json,mods/a.jar,options.txt" {
		t.Errorf("Sync-Dateien: %v", paths)
	}
	for _, bad := range []string{"saves/x/level.dat", "mods/sub/x.jar", "../x", "logs/latest.log", "config/jenoxx-watch/profile/Cookies"} {
		if cloudPathAllowed(bad) {
			t.Errorf("%s darf nicht synchronisiert werden", bad)
		}
	}

	out, n, err := exportPack(p, true)
	if err != nil {
		t.Fatal(err)
	}
	if n != 5 {
		t.Errorf("Dateien im Export: %d", n)
	}
	idx, err := readMrpackIndex(out)
	if err != nil {
		t.Fatalf("Export laesst sich nicht wieder einlesen: %v", err)
	}
	if idx.Dependencies["fabric-loader"] != "0.16.10" || idx.Name != "Mein Pack" {
		t.Errorf("Index: %+v", idx)
	}
	zr, err := zip.OpenReader(out)
	if err != nil {
		t.Fatal(err)
	}
	defer zr.Close()
	var names []string
	for _, f := range zr.File {
		names = append(names, f.Name)
	}
	got := strings.Join(names, ",")
	for _, want := range []string{"overrides/mods/a.jar", "overrides/mods/b.jar", "overrides/mods/fabric-api-1.jar", "overrides/options.txt", "overrides/config/deep/x.json"} {
		if !strings.Contains(got, want) {
			t.Errorf("%s fehlt im Export: %s", want, got)
		}
	}
}

// NotSoEssential haengt sich in Essentials Start-Klasse - mit Essential bleibt es aus (Unterpack: nicht geladen,
// eigener Ordner: ausgeschaltet), ohne Essential wird nichts angefasst.
func TestEssentialBreakers(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("APPDATA", t.TempDir())
	if err := profiles.load(); err != nil {
		t.Fatal(err)
	}
	main := Profile{ID: "main", Name: "Main", MC: "1.21.11", Ready: true, Subs: []string{"poly"}}
	poly := Profile{ID: "poly", Name: "Poly", MC: "1.21.11", Kind: kindSub}
	for _, p := range []Profile{main, poly} {
		_ = profiles.add(p)
		dir, _ := modsDirOf(p)
		_ = os.MkdirAll(dir, 0o755)
	}
	md, _ := modsDirOf(main)
	pd, _ := modsDirOf(poly)
	fakeMod(t, pd, "NotSoEssential.jar", "notsoessential", "1")
	fakeMod(t, pd, "blur.jar", "blur", "1")

	// ohne Essential: alles bleibt
	if jvm := subPackJVM(main); len(jvm) != 1 || !strings.Contains(jvm[0], "NotSoEssential.jar") {
		t.Fatalf("ohne Essential veraendert: %v", jvm)
	}

	fakeMod(t, md, "essential.jar", "essential-container", "1")
	jvm := subPackJVM(main)
	if len(jvm) != 1 || strings.Contains(jvm[0], "NotSoEssential") || !strings.Contains(jvm[0], "blur.jar") {
		t.Errorf("mit Essential: %v", jvm)
	}
	if _, err := os.Stat(filepath.Join(pd, "NotSoEssential.jar")); err != nil {
		t.Error("Unterpack-Datei angefasst")
	}
	// eigener Mods-Ordner: wird ausgeschaltet, aber nur mit Essential
	fakeMod(t, md, "nse2.jar", "notsoessential", "1")
	fixEssentialBreakers(main)
	if _, err := os.Stat(filepath.Join(md, "nse2.jar.disabled")); err != nil {
		t.Error("NotSoEssential im Profil nicht ausgeschaltet")
	}
	_ = os.Remove(filepath.Join(md, "essential.jar"))
	_ = os.Rename(filepath.Join(md, "nse2.jar.disabled"), filepath.Join(md, "nse2.jar"))
	fixEssentialBreakers(main)
	if _, err := os.Stat(filepath.Join(md, "nse2.jar")); err != nil {
		t.Error("ohne Essential ausgeschaltet")
	}
}
