package main

import (
	"encoding/json"
	"os"
	"strings"
	"testing"
)

// Jede Szene braucht Bild und Vorschau, die Oberflaeche muss dieselben Namen kennen, Unbekanntes faellt auf Standard zurueck.
func TestScenes(t *testing.T) {
	for id := range bgScenes {
		names := []string{"scenes/" + id + ".webp", "scenes/" + id + "_s.webp"}
		if id == "" {
			names = []string{"scenes/cherry_s.webp"}
		}
		for _, n := range names {
			if b, err := uiPics.ReadFile("ui/" + n); err != nil || len(b) < 1000 || string(b[8:12]) != "WEBP" || !rePic.MatchString(n) {
				t.Errorf("Szene %q: %s fehlt oder ist kein WebP (%v)", id, n, err)
			}
		}
		if !strings.Contains(string(indexHTML), `["`+id+`", "`) {
			t.Errorf("Szene %q fehlt in der Oberflaeche", id)
		}
		s := launcherSettings{bgLook: bgLook{BgScene: id}}
		if cleanBackground(&s); s.BgScene != id {
			t.Errorf("Szene %q geht beim Speichern verloren", id)
		}
	}
	s := launcherSettings{bgLook: bgLook{BgScene: "../../x"}}
	if cleanBackground(&s); s.BgScene != "" {
		t.Error("unbekannte Szene bleibt stehen")
	}
}

// Selbst gebaute Hintergruende: Werte bleiben flach im JSON, ueberleben das Speichern und Unsinn faellt heraus.
func TestLooks(t *testing.T) {
	var s launcherSettings
	in := `{"bgMode":"image","bgShader":"sunset","bgFx":"storm","bgHue":999,"bgTint":"red","bgLooks":[{"name":"  Nacht ","bgScene":"night","bgFx":"x","bgZoom":-4},{"name":" "}]}`
	if err := json.Unmarshal([]byte(in), &s); err != nil {
		t.Fatal(err)
	}
	cleanBackground(&s)
	if s.BgMode != "image" || s.BgShader != "sunset" || s.BgFx != "storm" || s.BgHue != 180 || s.BgTint != "" {
		t.Errorf("Werte falsch: %+v", s.bgLook)
	}
	if len(s.BgLooks) != 1 || s.BgLooks[0].Name != "Nacht" || s.BgLooks[0].BgScene != "night" || s.BgLooks[0].BgFx != "" || s.BgLooks[0].BgZoom != 0 {
		t.Errorf("gespeicherte Looks falsch: %+v", s.BgLooks)
	}
	b, _ := json.Marshal(s)
	if !strings.Contains(string(b), `"bgShader":"sunset"`) || strings.Contains(string(b), "bgLook\":") {
		t.Errorf("JSON nicht flach: %s", b)
	}
	for _, m := range []map[string]bool{bgShaders, bgEffects} { // die Oberflaeche kennt dieselben Namen
		for id := range m {
			if !strings.Contains(string(indexHTML), `["`+id+`", "`) {
				t.Errorf("%q fehlt in der Oberflaeche", id)
			}
		}
	}
}

// Bilder in den Neuigkeiten muessen im Launcher eingebaut sein.
func TestNewsImages(t *testing.T) {
	b, err := os.ReadFile("../release-config.json")
	if err != nil {
		t.Skip(err)
	}
	var c struct {
		News []newsItem `json:"news"`
	}
	if err := json.Unmarshal(b, &c); err != nil {
		t.Fatal(err)
	}
	for _, n := range c.News {
		if n.Image != "" {
			if _, err := uiPics.ReadFile("ui/news/" + n.Image); err != nil || !rePic.MatchString("news/"+n.Image) {
				t.Errorf("Neuigkeit %q: Bild %s fehlt", n.Title, n.Image)
			}
		}
	}
}
