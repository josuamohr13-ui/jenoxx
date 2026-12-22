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
		s := launcherSettings{BgScene: id}
		if cleanBackground(&s); s.BgScene != id {
			t.Errorf("Szene %q geht beim Speichern verloren", id)
		}
	}
	s := launcherSettings{BgScene: "../../x"}
	if cleanBackground(&s); s.BgScene != "" {
		t.Error("unbekannte Szene bleibt stehen")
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
