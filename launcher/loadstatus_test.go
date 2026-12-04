package main

import (
	"archive/zip"
	"os"
	"path/filepath"
	"testing"
	"time"
)

func TestLoadStatus(t *testing.T) {
	game := t.TempDir()
	os.MkdirAll(filepath.Join(game, "logs"), 0o755)
	os.MkdirAll(filepath.Join(game, "mods"), 0o755)
	log := "[14:03:52] [main/INFO]: Loading 4 mods:\n\t- essential-container 1.0.0\n\t   \\-- essential-loader 1.3.3\n\t- sodium 0.8\n\t   |-- inner 1.0\n\t        |    |-- deep 1.0\n\t        |    \\-- deeper 1.0\n\t- jenoxxclient 1.0.0\n[14:03:55] [main/INFO]: Starting Essential v1.5.2.1\n[14:03:56] [main/WARN]: Failed to select mixin config: mixins.essential.json\n"
	writeJar(t, filepath.Join(game, "mods", "essential.jar"), `{"id":"essential-container","mixins":[{"config":"mixins.essential.json"}]}`)
	writeJar(t, filepath.Join(game, "mods", "sodium.jar"), `{"id":"sodium","mixins":["sodium.mixins.json"]}`)
	writeJar(t, filepath.Join(game, "mods", "gone.jar"), `{"id":"gone"}`)
	old := time.Now().Add(-time.Hour)
	for _, f := range []string{"essential.jar", "sodium.jar", "gone.jar"} {
		os.Chtimes(filepath.Join(game, "mods", f), old, old)
	}
	writeJar(t, filepath.Join(game, "mods", "fresh.jar"), `{"id":"fresh"}`)
	os.WriteFile(filepath.Join(game, "logs", "latest.log"), []byte(log), 0o644)
	os.Chtimes(filepath.Join(game, "logs", "latest.log"), time.Now().Add(-time.Minute), time.Now().Add(-time.Minute))
	g := readLoadLog(game)
	if g == nil || !g.Loaded["inner"] || !g.Loaded["essential-loader"] || !g.Loaded["jenoxxclient"] || !g.Loaded["deep"] || !g.Loaded["deeper"] {
		t.Fatalf("Mod-Liste falsch gelesen: %+v", g)
	}
	dir := filepath.Join(game, "mods")
	mods := listMods(dir)
	fillModMeta(dir, mods)
	applyLoadStatus(dir, mods, g)
	want := map[string]string{"essential.jar": "error", "sodium.jar": "ok", "gone.jar": "missing", "fresh.jar": "new"}
	for _, m := range mods {
		if m.Loaded != want[m.File] {
			t.Errorf("%s: %q, erwartet %q (%s)", m.File, m.Loaded, want[m.File], m.LoadNote)
		}
	}
}

func writeJar(t *testing.T, path, modJSON string) {
	t.Helper()
	f, err := os.Create(path)
	if err != nil {
		t.Fatal(err)
	}
	zw := zip.NewWriter(f)
	w, _ := zw.Create("fabric.mod.json")
	w.Write([]byte(modJSON))
	zw.Close()
	f.Close()
}
