package main

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestImportLocal(t *testing.T) {
	app, home := t.TempDir(), t.TempDir()
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("APPDATA", app)
	t.Setenv("USERPROFILE", home)
	t.Setenv("HOME", home)
	saved := profiles
	profiles = &store{}
	defer func() { profiles = saved }()
	if err := profiles.load(); err != nil {
		t.Fatal(err)
	}

	// OneClient: Mods im Cluster, Einstellungen im gemeinsamen .minecraft
	oc := filepath.Join(app, "Polyfrost", "OneClient")
	cl := filepath.Join(oc, "clusters", "1.21.11 Fabric")
	os.MkdirAll(filepath.Join(cl, "mods"), 0o755)
	os.WriteFile(filepath.Join(cl, ".instance.json"), []byte(`{"name":"1.21.11 Fabric","mc_version":"1.21.11","mc_loader":"Fabric"}`), 0o644)
	fakeMod(t, filepath.Join(cl, "mods"), "sodium.jar", "sodium", "1")
	fakeMod(t, filepath.Join(cl, "mods"), "jenoxx-client-old.jar", "jenoxxclient", "0.1")
	os.MkdirAll(filepath.Join(oc, ".minecraft", "config"), 0o755)
	os.WriteFile(filepath.Join(oc, ".minecraft", "config", "sodium.json"), []byte("{}"), 0o644)
	os.WriteFile(filepath.Join(oc, ".minecraft", "options.txt"), []byte("fov:1"), 0o644)
	// leerer Cluster wird nicht gezeigt
	os.MkdirAll(filepath.Join(oc, "clusters", "26.1 Fabric"), 0o755)
	os.WriteFile(filepath.Join(oc, "clusters", "26.1 Fabric", ".instance.json"), []byte(`{"name":"26.1 Fabric","mc_version":"26.1","mc_loader":"Fabric"}`), 0o644)

	// Prism: Version aus mmc-pack.json, Name aus instance.cfg
	pi := filepath.Join(app, "PrismLauncher", "instances", "pvp")
	os.MkdirAll(filepath.Join(pi, ".minecraft", "mods"), 0o755)
	os.WriteFile(filepath.Join(pi, "mmc-pack.json"), []byte(`{"components":[{"uid":"net.minecraft","version":"1.21.4"},{"uid":"net.fabricmc.fabric-loader","version":"0.16.0"}]}`), 0o644)
	os.WriteFile(filepath.Join(pi, "instance.cfg"), []byte("InstanceType=OneSix\nname=My PvP\n"), 0o644)
	fakeMod(t, filepath.Join(pi, ".minecraft", "mods"), "a.jar", "a", "1")

	// CurseForge mit Forge: wird gezeigt, aber nicht importierbar
	cf := filepath.Join(home, "curseforge", "minecraft", "Instances", "forgey")
	os.MkdirAll(filepath.Join(cf, "mods"), 0o755)
	os.WriteFile(filepath.Join(cf, "minecraftinstance.json"), []byte(`{"name":"forgey","gameVersion":"1.20.1","baseModLoader":{"name":"forge-47.1.0"}}`), 0o644)
	os.WriteFile(filepath.Join(cf, "mods", "x.jar"), []byte("nope"), 0o644)

	list := scanLocalInstances()
	byName := map[string]localInst{}
	for _, in := range list {
		byName[in.Name] = in
	}
	if len(list) != 3 {
		t.Fatalf("erwartet 3 Instanzen, bekommen %d: %+v", len(list), list)
	}
	o := byName["1.21.11 Fabric"]
	if o.Launcher != "OneClient" || o.MC != "1.21.11" || o.Mods != 2 || !o.HasConfig || !o.HasOptions || !o.Supported {
		t.Errorf("OneClient falsch: %+v", o)
	}
	if p := byName["My PvP"]; p.MC != "1.21.4" || p.Loader != "fabric" || !p.Supported {
		t.Errorf("Prism falsch: %+v", p)
	}
	if f := byName["forgey"]; !f.Supported || !strings.Contains(f.Note, "Fabric") {
		t.Errorf("Forge sollte ueber Fabric-Versionen gehen: %+v", f)
	}

	mc, _ := minecraftDir()
	p, n, err := importLocal(mc, o, importParts{Mods: true, Config: true, Options: true}, "")
	if err != nil {
		t.Fatal(err)
	}
	if n != 1 || p.MC != "1.21.11" || p.Origin != "OneClient" {
		t.Errorf("Import falsch: n=%d %+v", n, p)
	}
	dst := profileGameDir(mc, p)
	for _, f := range []string{"mods/sodium.jar", "config/sodium.json", "options.txt"} {
		if !exists(filepath.Join(dst, filepath.FromSlash(f))) {
			t.Errorf("%s fehlt", f)
		}
	}
	if exists(filepath.Join(dst, "mods", "jenoxx-client-old.jar")) {
		t.Error("alter JenoXx-Mod wurde mitkopiert")
	}
	if _, ok := profiles.get(p.ID); !ok {
		t.Error("Profil nicht angelegt")
	}
	// ohne Mods (kein Netz im Test): Forge-Instanz wird als Fabric-Profil uebernommen
	if fp, _, err := importLocal(mc, byName["forgey"], importParts{Config: true}, ""); err != nil || fp.MC != "1.20.1" {
		t.Errorf("Forge-Import: %v %+v", err, fp)
	}
}
