package main

import (
	"os"
	"path/filepath"
	"testing"
)

func TestBundledModsLocked(t *testing.T) {
	dir := t.TempDir()
	f := filepath.Join(dir, "jxb-sodium-fabric-1.0.jar")
	if err := os.WriteFile(f, []byte("x"), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := toggleMod(dir, "jxb-sodium-fabric-1.0.jar"); err != errBundledLocked {
		t.Fatalf("toggle: %v", err)
	}
	if err := deleteMod(dir, "jxb-sodium-fabric-1.0.jar"); err != errBundledLocked {
		t.Fatalf("delete: %v", err)
	}
	mods := listMods(dir)
	if len(mods) != 1 || !mods[0].Core || !mods[0].Bundled {
		t.Fatalf("list: %+v", mods)
	}
}

// Echter Download von Modrinth: JENOXX_NET=1 go test -run TestBundledSyncNet
func TestBundledSyncNet(t *testing.T) {
	if os.Getenv("JENOXX_NET") == "" {
		t.Skip("nur mit JENOXX_NET=1")
	}
	dir := t.TempDir()
	if err := syncBundledMods(dir, "1.21.11", true); err != nil {
		t.Fatal(err)
	}
	st := readBundledState(dir)
	for _, e := range st.Mods {
		t.Logf("%-20s %-12s %-40s %s", e.Slug, e.Status, e.File, e.Note)
	}
	if len(st.Mods) < len(bundledMods) {
		t.Fatalf("zu wenige Eintraege: %d", len(st.Mods))
	}
	// zweiter Lauf ohne force: nichts neu laden
	if err := syncBundledMods(dir, "1.21.11", false); err != nil {
		t.Fatal(err)
	}
}

// Faellt eine Mod aus der Liste, muss der Launcher sofort neu abgleichen (sonst bliebe ihre Datei noch Stunden liegen).
func TestBundledListedAfterChange(t *testing.T) {
	var st bundledState
	for _, m := range bundledMods {
		st.Mods = append(st.Mods, bundledEntry{Slug: m.Slug, Status: "ok"})
	}
	st.Mods = append(st.Mods, bundledEntry{Slug: "irgendeine-bibliothek", Dep: true})
	if !bundledListed(st) {
		t.Fatal("unveraenderte Liste muss passen")
	}
	st.Mods = append(st.Mods, bundledEntry{Slug: "ukus-armor-hud", Status: "ok"})
	if bundledListed(st) {
		t.Fatal("entfernte Mod nicht erkannt")
	}
}
