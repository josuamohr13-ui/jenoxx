package main

import (
	"os"
	"path/filepath"
	"runtime"
	"testing"
)

func TestWebLink(t *testing.T) {
	id := "0123456789abcdef0123456789abcdef"
	if a := parseWebLink("jenoxx://login?id=" + id); a == nil || a.ID != id || a.MS {
		t.Errorf("Link: %+v", a)
	}
	if a := parseWebLink("jenoxx://login/?id=" + id + "&ms=1"); a == nil || !a.MS {
		t.Errorf("Link mit Microsoft: %+v", a)
	}
	for _, s := range []string{"", "jenoxx://login?id=" + id[1:], "jenoxx://play?id=" + id, "https://x/?id=" + id, "jenoxx://login?id=" + id + "&x=1", "jenoxx://login?id=" + id + "\n"} {
		if parseWebLink(s) != nil {
			t.Errorf("%q darf nicht gehen", s)
		}
	}
}

func TestFonts(t *testing.T) {
	for id, want := range map[string]bool{"": true, "inter": true, "comic": false, "sys:Comic Sans MS": true, "sys:": false, `sys:a"b`: false, "sys:a;b": false, "sys:游ゴシック": true} {
		if validFont(id) != want {
			t.Errorf("validFont(%q) != %v", id, want)
		}
	}
	if n := fontFamily(filepath.Join("ui", "fonts", "poppins_500.ttf")); n != "Poppins" {
		t.Errorf("Poppins: %q", n)
	}
	bad := filepath.Join(t.TempDir(), "x.ttf")
	_ = os.WriteFile(bad, []byte("ttcf\x00\x01\x00\x00\x00\x00\x00\x01\xff\xff\xff\xff kaputt"), 0o644)
	if n := fontFamily(bad); n != "" {
		t.Errorf("kaputte Datei: %q", n)
	}
	if runtime.GOOS == "windows" {
		l := systemFonts(fontDirs())
		t.Logf("%d Schriften: %q", len(l), l)
		has := map[string]bool{}
		for _, n := range l {
			has[n] = true
		}
		if !has["Arial"] || !has["Segoe UI"] || has["Wingdings"] {
			t.Error("Arial/Segoe UI fehlen oder Symbolschrift dabei")
		}
	}
}
