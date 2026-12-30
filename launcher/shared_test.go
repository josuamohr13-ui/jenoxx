package main

import (
	"archive/zip"
	"os"
	"path/filepath"
	"testing"
)

func TestSharedPacks(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	if n := len(sharedPacks()); n != 0 {
		t.Fatalf("leer erwartet, %d", n)
	}
	d, _ := sharedDir()
	_ = os.MkdirAll(d, 0o755)
	f, _ := os.Create(filepath.Join(d, "Alex's pack.mrpack"))
	z := zip.NewWriter(f)
	w, _ := z.Create("modrinth.index.json")
	_, _ = w.Write([]byte(`{"formatVersion":1,"game":"minecraft","versionId":"1","name":"Alex's pack","files":[],"dependencies":{"minecraft":"1.21.11","fabric-loader":"0.18.1"}}`))
	z.Close()
	f.Close()
	_ = os.WriteFile(filepath.Join(d, "kaputt.mrpack"), []byte("nix"), 0o644)
	l := sharedPacks()
	if len(l) != 1 || l[0].Name != "Alex's pack" || l[0].MC != "1.21.11" {
		t.Fatalf("%+v", l)
	}
	for _, bad := range []string{"", "..", "../profiles.json", `..\x.mrpack`, "C:x.mrpack", "x.exe", "fehlt.mrpack"} {
		if _, err := sharedFile(bad); err == nil {
			t.Errorf("%q erlaubt", bad)
		}
	}
}
