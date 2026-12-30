package main

import (
	"archive/zip"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func testJar(t *testing.T, path, id, name string) {
	t.Helper()
	f, err := os.Create(path)
	if err != nil {
		t.Fatal(err)
	}
	z := zip.NewWriter(f)
	w, _ := z.Create("fabric.mod.json")
	_, _ = w.Write([]byte(`{"schemaVersion":1,"id":"` + id + `","name":"` + name + `","version":"1.0"}`))
	z.Close()
	f.Close()
}

func TestFixAndUndo(t *testing.T) {
	old := profiles
	defer func() { profiles = old }()
	dir := t.TempDir()
	p := Profile{ID: "x", MC: "1.21.11", RAM: 2048, JavaPath: "C:/java.exe", JVMArgs: "-XX:+UseZGC"}
	profiles = &store{path: filepath.Join(dir, "p.json"), list: []Profile{p}}
	mods := filepath.Join(dir, "mods")
	for _, d := range []string{mods, filepath.Join(dir, "config")} {
		if err := os.MkdirAll(d, 0o755); err != nil {
			t.Fatal(err)
		}
	}
	testJar(t, filepath.Join(mods, "bad.jar"), "badmod", "Bad Mod")
	testJar(t, filepath.Join(mods, "fabric-api-1.jar"), "fabric-api", "Fabric API")
	opts := "lang:de_de\nrenderDistance:16\nresourcePacks:[\"vanilla\",\"file/x.zip\"]\n"
	iris := "shaderPack=a.zip\nenableShaders=true\n"
	_ = os.WriteFile(filepath.Join(dir, "options.txt"), []byte(opts), 0o644)
	_ = os.WriteFile(irisPath(dir), []byte(iris), 0o644)

	steps := []fixStep{{Do: "ram"}, {Do: "modoff", ID: "badmod"}, {Do: "modoff", ID: "fabric-api"}, {Do: "modoff", ID: "weg"}, {Do: "shaderoff"}, {Do: "packsoff"}, {Do: "jvm"}, {Do: "java"}, {Do: "view"}}
	out, u := applyFix(p, dir, steps)
	for i, s := range out {
		if want := i != 2 && i != 3; s.Able != want {
			t.Errorf("%s %s: %v (%s %s)", s.Do, s.ID, s.Able, s.Note, s.Err)
		}
	}
	if out[2].Note != "locked" || out[3].Note != "gone" || out[1].Name != "Bad Mod" {
		t.Errorf("Hinweise: %+v", out)
	}
	q, _ := profiles.get("x")
	b, _ := os.ReadFile(filepath.Join(dir, "options.txt"))
	if q.RAM < 4096 && totalRAMMB() > 8000 || q.JavaPath != "" || q.JVMArgs != defaultJVMArgs || !exists(filepath.Join(mods, "bad.jar.disabled")) || activeShader(dir) != "" || !strings.Contains(string(b), "renderDistance:10") || strings.Contains(string(b), "x.zip") || !strings.Contains(string(b), "lang:de_de") {
		t.Errorf("nicht angewendet: %+v\n%s", q, b)
	}
	for _, s := range steps[3:] {
		if r := planFix(q, dir, s); r.Able && s.Do != "view" {
			t.Errorf("%s aendert zweimal etwas", s.Do)
		}
	}
	if err := undoFix(q, dir, u); err != nil {
		t.Fatal(err)
	}
	q, _ = profiles.get("x")
	b, _ = os.ReadFile(filepath.Join(dir, "options.txt"))
	if q.RAM != p.RAM || q.JavaPath != p.JavaPath || q.JVMArgs != p.JVMArgs || !exists(filepath.Join(mods, "bad.jar")) || activeShader(dir) != "a.zip" || string(b) != opts {
		t.Errorf("nicht rueckgaengig: %+v\n%s", q, b)
	}
}

func TestFixLimits(t *testing.T) {
	for _, c := range [][4]int{{4096, 16384, 6144, 3072}, {8192, 16384, 8704, 6144}, {12288, 65536, 12288, 9216}, {2048, 8192, 4096, 2048}, {4096, 0, 6144, 3072}, {4096, 4096, 4096, 2048}} {
		if a, b := moreRAM(c[0], c[1]), lessRAM(c[0], c[1]); a != c[2] || b != c[3] {
			t.Errorf("%v: %d %d", c, a, b)
		}
	}
	for _, s := range []fixStep{{Do: "exec"}, {Do: ""}, {Do: "modoff", ID: "../x"}, {Do: "modoff"}} {
		if validFix([]fixStep{s}) == nil {
			t.Errorf("erlaubt: %+v", s)
		}
	}
}

func TestCrashFix(t *testing.T) {
	name := func(l ...string) string {
		var out []string
		for _, s := range analyzeCrash(l, "", 1).Fix {
			out = append(out, strings.TrimSuffix(s.Do+":"+s.ID, ":"))
		}
		return strings.Join(out, " ")
	}
	for text, want := range map[string]string{
		"java.lang.OutOfMemoryError: Java heap space":                            "ram view",
		"Error: Could not create the Java Virtual Machine.":                      "ramless jvm",
		"java.lang.UnsupportedClassVersionError: x":                              "java",
		"java.util.zip.ZipException: zip END header not found":                   "repair",
		"Mixin apply for mod badmod failed bad.json":                             "modoff:badmod",
		"Mixin apply for mod jenoxxclient failed x":                              "",
		"Incompatible mod set!\nMod 'Bad' (bad_mod) 1.0 requires version 2 of x": "modoff:bad_mod",
		"GLFW error 65542":           "shaderoff",
		"EXCEPTION_ACCESS_VIOLATION": "shaderoff repair",
		"alles normal":               "",
	} {
		if got := name(text); got != want {
			t.Errorf("%q: %q statt %q", text, got, want)
		}
	}
}

func TestTech(t *testing.T) {
	dir := t.TempDir()
	testJar(t, filepath.Join(dir, "a.jar"), "sodiumextra", "Sodium Extra")
	testJar(t, filepath.Join(dir, "b.jar.disabled"), "aus", "Aus")
	testJar(t, filepath.Join(dir, "jenoxx-client-1.jar"), "jenoxxclient", "JenoXx")
	x := buildTech(Profile{RAM: 6144}, dir)
	if len(x.Mods) != 1 || x.Mods[0][0] != "sodiumextra" || x.PRAM != 6 || x.OS == "" {
		t.Errorf("%+v", x)
	}
	t.Logf("%s, %d GB, %s", x.OS, x.RAM, x.GPU)
}
