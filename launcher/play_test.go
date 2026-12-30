package main

import (
	"encoding/json"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"testing"
	"time"
)

// Jede Sprache der Einstellungen hat ein lesbares Woerterbuch, dessen Platzhalter zum deutschen Text passen.
func TestLanguages(t *testing.T) {
	var en map[string]string
	re := regexp.MustCompile(`\{\}|\$\d`)
	for _, l := range []string{"en", "es", "fr", "pt", "ru", "tr", "zh"} {
		if gameLangs[l] == "" {
			t.Errorf("%s: kein Sprachcode fuer Minecraft", l)
		}
		b, err := uiLang.ReadFile("ui/lang/" + l + ".json")
		if err != nil {
			t.Fatal(err)
		}
		if strings.Contains(string(b), "</") {
			t.Errorf("%s: </ wuerde das Skript beenden", l)
		}
		m := map[string]string{}
		if err := json.Unmarshal(b, &m); err != nil {
			t.Fatalf("%s: %v", l, err)
		}
		for k, v := range m {
			if v == "" || len(re.FindAllString(k, -1)) != len(re.FindAllString(v, -1)) {
				t.Errorf("%s: %q -> %q", l, k, v)
			}
		}
		if l == "en" {
			en = m
		} else {
			for k := range m {
				if en[k] == "" {
					t.Errorf("%s: %q fehlt auf Englisch", l, k)
				}
			}
		}
		p := string(indexFor(l))
		if !strings.Contains(p, `window.L10N=["`+l+`"`) || !strings.Contains(p, `<html lang="`+l+`" `) {
			t.Errorf("%s: Woerterbuch nicht auf der Seite", l)
		}
	}
	if string(indexFor("de")) != string(indexHTML) || string(indexFor("")) != string(indexHTML) || string(indexFor("../x")) != string(indexHTML) {
		t.Error("Deutsch und Unbekanntes muessen die Seite unveraendert lassen")
	}
}

func TestGameOptions(t *testing.T) {
	dir := t.TempDir()
	f := filepath.Join(dir, "options.txt")
	if err := os.WriteFile(f, []byte("version:4189\r\nlang:en_us\r\nkey_key.jump:key.keyboard.space\r\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := writeGameOptions(dir, gameOptions(launcherSettings{Language: "fr", GameWindow: "full"})); err != nil {
		t.Fatal(err)
	}
	b, _ := os.ReadFile(f)
	if got := string(b); got != "version:4189\nlang:fr_fr\nkey_key.jump:key.keyboard.space\nfullscreen:true\n" {
		t.Errorf("options.txt: %q", got)
	}
	if v := gameOptions(launcherSettings{Language: "fr", LangOnlyHere: true}); len(v) != 0 {
		t.Errorf("nur Launcher: %v", v)
	}
	for _, c := range []struct {
		st   launcherSettings
		want string
	}{
		{launcherSettings{Language: "de", GameLanguage: "en"}, "en_us"},
		{launcherSettings{Language: "de", GameLanguage: "en", LangOnlyHere: true}, "en_us"},
		{launcherSettings{GameLanguage: "ja"}, "ja_jp"},
		{launcherSettings{Language: "de"}, "de_de"},
		{launcherSettings{Language: "de", LangOnlyHere: true}, ""},
	} {
		if got := gameOptions(c.st)["lang"]; got != c.want {
			t.Errorf("Sprache %q/%q/%v: %q statt %q", c.st.Language, c.st.GameLanguage, c.st.LangOnlyHere, got, c.want)
		}
	}
	if v := gameOptions(launcherSettings{}); len(v) != 0 {
		t.Errorf("ohne Einstellung: %v", v)
	}
	st := launcherSettings{Language: "xx", GameLanguage: "de_de", Font: "comic", AfterLaunch: "x", GameWindow: "x", GameWidth: 5, GameHeight: 5}
	cleanPlaySettings(&st)
	if st.Language+st.GameLanguage+st.Font+st.AfterLaunch+st.GameWindow != "" || st.GameWidth != 0 {
		t.Errorf("Unsinn blieb stehen: %+v", st)
	}
}

func TestStreaks(t *testing.T) {
	today := time.Date(2026, 12, 28, 15, 0, 0, 0, time.Local)
	d := func(n int) string { return today.AddDate(0, 0, -n).Format("2006-01-02") }
	days := map[string]int64{d(1): 3600, d(2): 3600, d(3): 3600, d(10): 900, d(11): 900, d(12): 900, d(13): 900}
	now, best, active := streaks(days, today)
	if now != 3 || best != 4 || active {
		t.Errorf("gestern gespielt: jetzt %d, beste %d, heute %v", now, best, active)
	}
	days[d(0)] = 600
	if now, _, active = streaks(days, today); now != 4 || !active {
		t.Errorf("heute gespielt: jetzt %d, heute %v", now, active)
	}
	if now, _, _ = streaks(map[string]int64{d(2): 3600}, today); now != 0 {
		t.Errorf("vorgestern: Serie muss vorbei sein, ist %d", now)
	}
}

// Bei mehreren Konten bekommt nur das meistgespielte die gesamte Spielzeit.
func TestTimeOf(t *testing.T) {
	st := &statsFile{Before: 1000, Tracked: 200, Sessions: []playSession{{Player: "Haupt", Secs: 150}, {Player: "Zweit", Secs: 50}, {Player: "Weg", Secs: 900}}}
	for _, c := range []struct {
		name string
		want int64
	}{{"haupt", 1200}, {"Zweit", 0}} {
		if got := st.timeOf(c.name, []string{"Haupt", "Zweit"}); got != c.want {
			t.Errorf("%s: %d statt %d", c.name, got, c.want)
		}
	}
	if got := (&statsFile{Before: 7}).timeOf("Neu", []string{"Neu"}); got != 7 {
		t.Errorf("ohne Sitzungen: %d", got)
	}
}
