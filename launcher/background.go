package main

import (
	"crypto/sha1"
	"encoding/hex"
	"errors"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
)

// Eigene Hintergrundbilder fuer den Launcher: liegen in JenoXxClient\backgrounds, Name = Inhalt-Hash + Endung.
// Die Auswahl (Modus, Farben, Muster, Bild, Abdunkeln, Unschaerfe) steht in den Einstellungen.

// Mitgelieferte Minecraft-Szenen (ui/scenes/<name>.webp, kleine Vorschau <name>_s.webp); "" = Kirschblueten.
var bgScenes = map[string]bool{"": true, "jungle": true, "village": true, "cave": true, "snow": true, "nether": true, "end": true, "night": true}

const maxBackgrounds = 24

var reBgID = regexp.MustCompile(`^[0-9a-f]{16}\.(png|jpg|gif|webp)$`)

var bgTypes = map[string]string{"image/png": "png", "image/jpeg": "jpg", "image/gif": "gif", "image/webp": "webp"}

func backgroundDir() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(wd, "backgrounds"), nil
}

type bgInfo struct {
	ID   string `json:"id"`
	Size int64  `json:"size"`
	time int64
}

func listBackgrounds() []bgInfo {
	dir, err := backgroundDir()
	out := []bgInfo{}
	if err != nil {
		return out
	}
	es, _ := os.ReadDir(dir)
	for _, e := range es {
		if e.IsDir() || !reBgID.MatchString(e.Name()) {
			continue
		}
		if fi, err := e.Info(); err == nil {
			out = append(out, bgInfo{ID: e.Name(), Size: fi.Size(), time: fi.ModTime().UnixNano()})
		}
	}
	sort.Slice(out, func(i, j int) bool { return out[i].time > out[j].time }) // neueste zuerst
	return out
}

// saveBackground prueft das Bild (nur PNG/JPEG/GIF/WebP, hoechstens 25 MB) und legt es ab.
func saveBackground(data []byte) (string, error) {
	if len(data) < 32 {
		return "", errors.New("Datei ist leer")
	}
	ext, ok := bgTypes[http.DetectContentType(data)]
	if !ok {
		return "", errors.New("Nur Bilder (PNG, JPG, GIF, WebP) gehen als Hintergrund")
	}
	if len(listBackgrounds()) >= maxBackgrounds {
		return "", errors.New("Höchstens 24 eigene Bilder - lösche zuerst eins")
	}
	dir, err := backgroundDir()
	if err != nil {
		return "", err
	}
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return "", err
	}
	sum := sha1.Sum(data)
	id := hex.EncodeToString(sum[:8]) + "." + ext
	tmp := filepath.Join(dir, id+".tmp")
	if err := os.WriteFile(tmp, data, 0o644); err != nil {
		return "", err
	}
	if err := os.Rename(tmp, filepath.Join(dir, id)); err != nil {
		_ = os.Remove(tmp)
		return "", err
	}
	return id, nil
}

func (s *server) backgroundList(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, 200, listBackgrounds())
}

func (s *server) backgroundImage(w http.ResponseWriter, r *http.Request) {
	id := r.URL.Query().Get("id")
	dir, err := backgroundDir()
	if err != nil || !reBgID.MatchString(id) {
		fail(w, 400, errors.New("ungueltiges Bild"))
		return
	}
	data, err := os.ReadFile(filepath.Join(dir, id))
	if err != nil {
		fail(w, 404, errors.New("Bild nicht gefunden"))
		return
	}
	ext := strings.TrimPrefix(filepath.Ext(id), ".")
	for t, e := range bgTypes {
		if e == ext {
			w.Header().Set("Content-Type", t)
		}
	}
	w.Header().Set("Cache-Control", "max-age=31536000, immutable") // Name = Inhalt
	_, _ = w.Write(data)
}

func (s *server) backgroundUpload(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 25<<20)
	data, err := io.ReadAll(r.Body)
	if err != nil {
		fail(w, 400, errors.New("Bild zu groß (höchstens 25 MB)"))
		return
	}
	id, err := saveBackground(data)
	if err != nil {
		fail(w, 400, err)
		return
	}
	logln("Hintergrundbild hinzugefuegt")
	writeJSON(w, 200, map[string]string{"id": id})
}

func (s *server) backgroundDelete(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID string `json:"id"`
	}
	dir, err := backgroundDir()
	if err := decode(r, &b); err != nil || !reBgID.MatchString(b.ID) {
		fail(w, 400, errors.New("ungueltiges Bild"))
		return
	}
	if err != nil {
		fail(w, 500, err)
		return
	}
	if err := os.Remove(filepath.Join(dir, b.ID)); err != nil && !os.IsNotExist(err) {
		fail(w, 500, err)
		return
	}
	if cur := settings.get(); cur.BgImage == b.ID || cur.StageImage == b.ID {
		_, _ = settings.set(func(l *launcherSettings) {
			if l.BgImage == b.ID {
				l.BgImage = ""
			}
			for i := range l.BgLooks {
				if l.BgLooks[i].BgImage == b.ID {
					l.BgLooks[i].BgImage = ""
				}
			}
			if l.StageImage == b.ID {
				l.StageImage = ""
			}
		})
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// bgLook: alles, was das Aussehen des Hintergrunds ausmacht. Regler stehen als Abweichung drin: 0 = unveraendert.
type bgLook struct {
	BgMode         string `json:"bgMode"`         // "" = Minecraft-Welt, live, color, gradient, image
	BgScene        string `json:"bgScene"`        // Minecraft-Szene im Modus Standard ("" = Kirschblueten, siehe bgScenes)
	BgShader       string `json:"bgShader"`       // "" = normal, sonst Licht wie mit einem Shader (siehe bgShaders)
	BgColor        string `json:"bgColor"`        // Farbe bzw. Verlauf-Start
	BgColor2       string `json:"bgColor2"`       // Verlauf-Ende
	BgAngle        int    `json:"bgAngle"`        // Verlauf-Richtung (Grad)
	BgPattern      string `json:"bgPattern"`      // "" = 3D-Gitter (Standard), none, dots, ...
	BgPatternAlpha int    `json:"bgPatternAlpha"` // Muster-Staerke 0..100 (0 = Standard)
	BgImage        string `json:"bgImage"`        // eigenes Bild (Datei in backgrounds)
	BgDim          int    `json:"bgDim"`          // abdunkeln 0..90 %
	BgBlur         int    `json:"bgBlur"`         // weichzeichnen 0..30 px
	BgNoGlow       bool   `json:"bgNoGlow"`       // Leuchtflecken in Akzentfarbe aus
	BgBright       int    `json:"bgBright"`       // Helligkeit -60..60
	BgContrast     int    `json:"bgContrast"`     // Kontrast -50..50
	BgSat          int    `json:"bgSat"`          // Farbkraft -100..100
	BgHue          int    `json:"bgHue"`          // Farbton -180..180
	BgZoom         int    `json:"bgZoom"`         // naeher heran 0..150 %
	BgX            int    `json:"bgX"`            // Ausschnitt -50..50
	BgY            int    `json:"bgY"`            // Ausschnitt -50..50
	BgVignette     int    `json:"bgVignette"`     // dunkler Rand 0..100
	BgTint         string `json:"bgTint"`         // Farbfilter
	BgTintAlpha    int    `json:"bgTintAlpha"`    // Farbfilter 0..100
	BgDrift        int    `json:"bgDrift"`        // langsame Kamerafahrt 0..100
	BgSharp        bool   `json:"bgSharp"`        // auch auf den anderen Seiten scharf
	BgFx           string `json:"bgFx"`           // Animation (siehe bgEffects)
	BgFxAmount     int    `json:"bgFxAmount"`     // Menge 0..100 (0 = Standard)
	BgFxSpeed      int    `json:"bgFxSpeed"`      // Tempo 0..100 (0 = Standard)
	BgFxColor      string `json:"bgFxColor"`      // eigene Farbe der Animation
	BgLive         string `json:"bgLive"`         // animierter Hintergrund im Modus live ("" = Blitz, siehe bgLives)
	BgLiveColor    string `json:"bgLiveColor"`    // eigene Farbe dafuer
	BgLiveAmount   int    `json:"bgLiveAmount"`   // Staerke 0..100 (0 = Standard)
	BgLiveSpeed    int    `json:"bgLiveSpeed"`    // Tempo 0..100 (0 = Standard)
}

type savedLook struct {
	Name string `json:"name"`
	bgLook
}

var bgShaders = map[string]bool{"": true, "day": true, "sunset": true, "night": true, "dream": true, "mist": true, "cinema": true, "neon": true}
var bgLives = map[string]bool{"": true, "bolt": true, "storm": true, "glass": true, "nebula": true, "aurora": true, "runes": true, "portal": true, "voxel": true,
	"lava": true, "code": true, "waves": true, "net": true, "chrome": true, "silk": true, "retro": true, "warp": true}
var bgEffects = map[string]bool{"": true, "storm": true, "rain": true, "snow": true, "petals": true, "aurora": true, "stars": true,
	"fireflies": true, "embers": true, "clouds": true, "portal": true, "blobs": true}

const maxLooks = 24

// cleanBackground: unbekannte Werte auf Standard zuruecksetzen (Einstellungen kommen aus der Oberflaeche).
func cleanLook(b *bgLook) {
	switch b.BgMode {
	case "", "default", "live", "color", "gradient", "image":
	default:
		b.BgMode = ""
	}
	if !bgScenes[b.BgScene] {
		b.BgScene = ""
	}
	switch b.BgPattern {
	case "", "none", "grid3d", "grid", "dots", "lines", "checks", "hex", "waves", "stars", "pixels", "circuit":
	default:
		b.BgPattern = ""
	}
	if b.BgColor != "" && !reHexColor.MatchString(b.BgColor) {
		b.BgColor = ""
	}
	if b.BgColor2 != "" && !reHexColor.MatchString(b.BgColor2) {
		b.BgColor2 = ""
	}
	if b.BgImage != "" && !reBgID.MatchString(b.BgImage) {
		b.BgImage = ""
	}
	clamp := clampInt
	clamp(&b.BgDim, 0, 90)
	clamp(&b.BgBlur, 0, 30)
	clamp(&b.BgAngle, 0, 360)
	clamp(&b.BgPatternAlpha, 0, 100)
	clamp(&b.BgBright, -60, 60)
	clamp(&b.BgContrast, -50, 50)
	clamp(&b.BgSat, -100, 100)
	clamp(&b.BgHue, -180, 180)
	clamp(&b.BgZoom, 0, 150)
	clamp(&b.BgX, -50, 50)
	clamp(&b.BgY, -50, 50)
	clamp(&b.BgVignette, 0, 100)
	clamp(&b.BgTintAlpha, 0, 100)
	clamp(&b.BgDrift, 0, 100)
	clamp(&b.BgFxAmount, 0, 100)
	clamp(&b.BgFxSpeed, 0, 100)
	clamp(&b.BgLiveAmount, 0, 100)
	clamp(&b.BgLiveSpeed, 0, 100)
	if !bgLives[b.BgLive] {
		b.BgLive = ""
	}
	if b.BgLiveColor != "" && !reHexColor.MatchString(b.BgLiveColor) {
		b.BgLiveColor = ""
	}
	if !bgShaders[b.BgShader] {
		b.BgShader = ""
	}
	if !bgEffects[b.BgFx] {
		b.BgFx = ""
	}
	if b.BgTint != "" && !reHexColor.MatchString(b.BgTint) {
		b.BgTint = ""
	}
	if b.BgFxColor != "" && !reHexColor.MatchString(b.BgFxColor) {
		b.BgFxColor = ""
	}
}

func clampInt(v *int, lo, hi int) {
	*v = max(lo, min(hi, *v))
}

func cleanBackground(b *launcherSettings) {
	cleanLook(&b.bgLook)
	looks := []savedLook{}
	for _, l := range b.BgLooks {
		if l.Name = strings.TrimSpace(l.Name); l.Name == "" || len(looks) >= maxLooks {
			continue
		}
		if r := []rune(l.Name); len(r) > 30 {
			l.Name = string(r[:30])
		}
		cleanLook(&l.bgLook)
		looks = append(looks, l)
	}
	b.BgLooks = looks
	clamp := clampInt

	switch b.StageMode {
	case "", "default", "clear", "color", "gradient", "image":
	default:
		b.StageMode = ""
	}
	switch b.StagePattern {
	case "", "none", "grid", "dots", "lines", "checks", "hex", "waves", "stars", "pixels", "circuit":
	default:
		b.StagePattern = ""
	}
	if b.StageColor != "" && !reHexColor.MatchString(b.StageColor) {
		b.StageColor = ""
	}
	if b.StageColor2 != "" && !reHexColor.MatchString(b.StageColor2) {
		b.StageColor2 = ""
	}
	if b.StageImage != "" && !reBgID.MatchString(b.StageImage) {
		b.StageImage = ""
	}
	clamp(&b.StageDim, 0, 90)
	clamp(&b.StageBlur, 0, 30)
	clamp(&b.StageAngle, 0, 360)
	clamp(&b.StagePatternAlpha, 0, 100)
}
