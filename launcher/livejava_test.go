package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
)

func TestJavaTarget(t *testing.T) {
	d := t.TempDir()
	for in, want := range map[string]string{"jbr-25/bin/java.exe": "bin/java.exe", "./jbr/lib/modules": "lib/modules", "jbr/": "", "jbr/lib/src.zip": "", "jbr/jmods/a.jmod": ""} {
		got, err := javaTarget(d, in)
		if want != "" {
			want = filepath.Join(d, filepath.FromSlash(want))
		}
		if err != nil || got != want {
			t.Errorf("%s: %q %v", in, got, err)
		}
	}
	for _, bad := range []string{"jbr/../../x", "jbr/..", "a//etc/passwd"} {
		if got, err := javaTarget(d, bad); err == nil {
			t.Errorf("%s erlaubt: %s", bad, got)
		}
	}
}

func TestLiveJavaOnlyWhenItFits(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("XDG_CONFIG_HOME", t.TempDir())
	t.Setenv("HOME", t.TempDir())
	p := Profile{ID: "x", MC: "1.21.11"}
	if liveJavaFor(p, 21) != "" {
		t.Fatal("ohne Download benutzt")
	}
	home, err := liveJavaHome()
	if err != nil {
		t.Fatal(err)
	}
	if err := writeJavaFile(liveJavaExe(home), strings.NewReader("x"), 0o755); err != nil {
		t.Fatal(err)
	}
	if liveJavaFor(p, 21) == "" {
		t.Fatal("nicht gefunden")
	}
	for name, q := range map[string]Profile{"vanilla": {Kind: "vanilla"}, "eigenes Java": {JavaPath: "C:/x/java.exe"}, "ZGC": {JVMArgs: "-XX:+UseZGC"}, "schon gescheitert": {NoLive: liveJavaVersion}} {
		if liveJavaFor(q, 21) != "" {
			t.Error(name)
		}
	}
	if liveJavaFor(p, 17) != "" || liveJavaFor(p, 8) != "" {
		t.Error("alte Minecraft-Versionen")
	}
}

// Nur auf den GitHub-Rechnern (JENOXX_NET=1): das echte Java laden, pruefen, auspacken und mit allen Schaltern starten.
func TestLiveJavaDownload(t *testing.T) {
	if os.Getenv("JENOXX_NET") == "" {
		t.Skip("nur mit JENOXX_NET=1")
	}
	dir := t.TempDir()
	t.Setenv("LOCALAPPDATA", dir)
	t.Setenv("XDG_CONFIG_HOME", dir)
	t.Setenv("HOME", dir)
	if err := ensureLiveJava(); err != nil {
		t.Fatal(err)
	}
	p := Profile{ID: "x", MC: "1.21.11", RAM: 1024}
	exe := liveJavaFor(p, 21)
	if exe == "" {
		t.Fatal("nicht benutzt")
	}
	args := append(append(liveJavaArgs(), strings.Fields(p.javaArgs())...), "-version")
	out, err := exec.Command(exe, args...).CombinedOutput()
	t.Log(string(out))
	if err != nil || !strings.Contains(string(out), "25.0.5") {
		t.Fatal(err)
	}
}
