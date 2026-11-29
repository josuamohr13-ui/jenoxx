package main

// Skins & Umhaenge: aktiven Skin/Umhang ueber die Minecraft-Services aendern und
// eine lokale Skin-Sammlung ("Garderobe") verwalten.

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"image/png"
	"io"
	"mime/multipart"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"sync"
	"time"
)

var mcServicesBase = "https://api.minecraftservices.com"

type skinEntry struct {
	ID      string `json:"id"`
	State   string `json:"state"`
	URL     string `json:"url"`
	Variant string `json:"variant"`
	Alias   string `json:"alias,omitempty"`
}

type mcProfile struct {
	ID    string      `json:"id"`
	Name  string      `json:"name"`
	Skins []skinEntry `json:"skins"`
	Capes []skinEntry `json:"capes"`
}

func servicesRequest(method, path, contentType string, body io.Reader, out any) (int, error) {
	s, err := auth.session()
	if err != nil {
		return 0, err
	}
	req, err := http.NewRequest(method, mcServicesBase+path, body)
	if err != nil {
		return 0, err
	}
	req.Header.Set("Authorization", "Bearer "+s.Token)
	req.Header.Set("User-Agent", userAgent)
	if contentType != "" {
		req.Header.Set("Content-Type", contentType)
	}
	resp, err := authClient.Do(req)
	if err != nil {
		return 0, fmt.Errorf("Minecraft-Services nicht erreichbar: %w", err)
	}
	defer resp.Body.Close()
	data, _ := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if resp.StatusCode >= 300 {
		var e struct {
			ErrorMessage string `json:"errorMessage"`
			Error        string `json:"error"`
		}
		_ = json.Unmarshal(data, &e)
		msg := orDefault(e.ErrorMessage, e.Error)
		if resp.StatusCode == 429 {
			msg = "Zu viele Aenderungen - bitte kurz warten"
		}
		return resp.StatusCode, fmt.Errorf("Minecraft-Services: HTTP %d %s", resp.StatusCode, msg)
	}
	if out != nil && len(data) > 0 {
		_ = json.Unmarshal(data, out)
	}
	return resp.StatusCode, nil
}

func (s *server) skinProfile(w http.ResponseWriter, r *http.Request) {
	var p mcProfile
	if _, err := servicesRequest(http.MethodGet, "/minecraft/profile", "", nil, &p); err != nil {
		fail(w, 502, err)
		return
	}
	for i := range p.Skins {
		p.Skins[i].URL = httpsTexture(p.Skins[i].URL)
	}
	for i := range p.Capes {
		p.Capes[i].URL = httpsTexture(p.Capes[i].URL)
	}
	if p.Skins == nil {
		p.Skins = []skinEntry{}
	}
	if p.Capes == nil {
		p.Capes = []skinEntry{}
	}
	writeJSON(w, 200, p)
}

func httpsTexture(u string) string {
	if strings.HasPrefix(u, "http://") {
		return "https://" + strings.TrimPrefix(u, "http://")
	}
	return u
}

// validSkinPNG: PNG mit 64x64 oder 64x32 Pixeln.
func validSkinPNG(data []byte) error {
	if len(data) > 1<<20 {
		return errors.New("Skin-Datei ist zu gross (max. 1 MB)")
	}
	cfg, err := png.DecodeConfig(bytes.NewReader(data))
	if err != nil {
		return errors.New("Datei ist kein gueltiges PNG-Bild")
	}
	if cfg.Width != 64 || (cfg.Height != 64 && cfg.Height != 32) {
		return fmt.Errorf("Skin muss 64x64 oder 64x32 Pixel gross sein (ist %dx%d)", cfg.Width, cfg.Height)
	}
	return nil
}

func normVariant(v string) string {
	if strings.EqualFold(v, "slim") {
		return "slim"
	}
	return "classic"
}

func uploadSkin(data []byte, variant string) error {
	if err := validSkinPNG(data); err != nil {
		return err
	}
	var buf bytes.Buffer
	mw := multipart.NewWriter(&buf)
	_ = mw.WriteField("variant", normVariant(variant))
	fw, err := mw.CreateFormFile("file", "skin.png")
	if err != nil {
		return err
	}
	_, _ = fw.Write(data)
	_ = mw.Close()
	_, err = servicesRequest(http.MethodPost, "/minecraft/profile/skins", mw.FormDataContentType(), &buf, nil)
	if err == nil {
		headCache.Lock()
		headCache.m = map[string]cachedHead{} // Kopf neu laden
		headCache.Unlock()
	}
	return err
}

func (s *server) skinUpload(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 1<<20)
	data, err := io.ReadAll(r.Body)
	if err != nil {
		fail(w, 400, err)
		return
	}
	if err := uploadSkin(data, r.URL.Query().Get("variant")); err != nil {
		fail(w, 400, err)
		return
	}
	logln("Skin geaendert")
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) skinCape(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID string `json:"id"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	var err error
	if b.ID == "" {
		_, err = servicesRequest(http.MethodDelete, "/minecraft/profile/capes/active", "", nil, nil)
	} else {
		body, _ := json.Marshal(map[string]string{"capeId": b.ID})
		_, err = servicesRequest(http.MethodPut, "/minecraft/profile/capes/active", "application/json", bytes.NewReader(body), nil)
	}
	if err != nil {
		fail(w, 502, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) skinReset(w http.ResponseWriter, r *http.Request) {
	if _, err := servicesRequest(http.MethodDelete, "/minecraft/profile/skins/active", "", nil, nil); err != nil {
		fail(w, 502, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// ---------- Texturen (nur textures.minecraft.net) ----------

var texCache = struct {
	sync.Mutex
	m map[string][]byte
}{m: map[string][]byte{}}

func (s *server) skinTexture(w http.ResponseWriter, r *http.Request) {
	raw := httpsTexture(r.URL.Query().Get("u"))
	u, err := url.Parse(raw)
	if err != nil || u.Scheme != "https" || !skinHostOK(u.Hostname()) {
		fail(w, 400, errors.New("ungueltige Textur-Adresse"))
		return
	}
	texCache.Lock()
	data, ok := texCache.m[raw]
	texCache.Unlock()
	if !ok {
		data, err = httpGet(raw)
		if err != nil || len(data) > 2<<20 {
			fail(w, 502, errors.New("Textur nicht abrufbar"))
			return
		}
		texCache.Lock()
		if len(texCache.m) > 64 {
			texCache.m = map[string][]byte{}
		}
		texCache.m[raw] = data
		texCache.Unlock()
	}
	w.Header().Set("Content-Type", "image/png")
	w.Header().Set("Cache-Control", "max-age=3600")
	_, _ = w.Write(data)
}

// ---------- Garderobe (lokale Skin-Sammlung) ----------

type wardrobeSkin struct {
	ID      string `json:"id"`
	Name    string `json:"name"`
	Variant string `json:"variant"`
	Added   string `json:"added"`
}

var (
	wardrobeMu sync.Mutex
	reSkinID   = regexp.MustCompile(`^[a-f0-9]{16}$`)
)

func wardrobeDir() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	d := filepath.Join(wd, "skins")
	return d, os.MkdirAll(d, 0o755)
}

func readWardrobe() ([]wardrobeSkin, string, error) {
	d, err := wardrobeDir()
	if err != nil {
		return nil, "", err
	}
	list := []wardrobeSkin{}
	if b, err := os.ReadFile(filepath.Join(d, "skins.json")); err == nil {
		_ = json.Unmarshal(b, &list)
	}
	return list, d, nil
}

func writeWardrobe(d string, list []wardrobeSkin) error {
	b, _ := json.MarshalIndent(list, "", "  ")
	return os.WriteFile(filepath.Join(d, "skins.json"), b, 0o644)
}

func cleanSkinName(n string) string {
	n = strings.TrimSpace(n)
	if len([]rune(n)) > 32 {
		n = string([]rune(n)[:32])
	}
	n = strings.Map(func(r rune) rune {
		if r < 32 {
			return -1
		}
		return r
	}, n)
	if n == "" {
		n = "Skin"
	}
	return n
}

func (s *server) wardrobeList(w http.ResponseWriter, r *http.Request) {
	wardrobeMu.Lock()
	list, _, err := readWardrobe()
	wardrobeMu.Unlock()
	if err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]any{"skins": list})
}

func (s *server) wardrobeFile(w http.ResponseWriter, r *http.Request) {
	id := r.URL.Query().Get("id")
	if !reSkinID.MatchString(id) {
		http.NotFound(w, r)
		return
	}
	d, err := wardrobeDir()
	if err != nil {
		fail(w, 500, err)
		return
	}
	data, err := os.ReadFile(filepath.Join(d, id+".png"))
	if err != nil {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", "image/png")
	_, _ = w.Write(data)
}

func (s *server) wardrobeAdd(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 1<<20)
	data, err := io.ReadAll(r.Body)
	if err != nil {
		fail(w, 400, err)
		return
	}
	if err := validSkinPNG(data); err != nil {
		fail(w, 400, err)
		return
	}
	wardrobeMu.Lock()
	defer wardrobeMu.Unlock()
	list, d, err := readWardrobe()
	if err != nil {
		fail(w, 500, err)
		return
	}
	id := sha256Hex(data)[:16]
	for _, e := range list {
		if e.ID == id {
			writeJSON(w, 200, e)
			return
		}
	}
	if len(list) >= 200 {
		fail(w, 400, errors.New("Garderobe ist voll (200 Skins)"))
		return
	}
	if err := os.WriteFile(filepath.Join(d, id+".png"), data, 0o644); err != nil {
		fail(w, 500, err)
		return
	}
	e := wardrobeSkin{ID: id, Name: cleanSkinName(r.URL.Query().Get("name")), Variant: normVariant(r.URL.Query().Get("variant")), Added: time.Now().Format(time.RFC3339)}
	list = append(list, e)
	sort.SliceStable(list, func(i, j int) bool { return list[i].Added > list[j].Added })
	if err := writeWardrobe(d, list); err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, e)
}

func (s *server) wardrobeEdit(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID      string `json:"id"`
		Name    string `json:"name"`
		Variant string `json:"variant"`
		Delete  bool   `json:"delete"`
		Apply   bool   `json:"apply"`
	}
	if err := decode(r, &b); err != nil || !reSkinID.MatchString(b.ID) {
		fail(w, 400, errors.New("ungueltig"))
		return
	}
	wardrobeMu.Lock()
	list, d, err := readWardrobe()
	if err != nil {
		wardrobeMu.Unlock()
		fail(w, 500, err)
		return
	}
	idx := -1
	for i, e := range list {
		if e.ID == b.ID {
			idx = i
		}
	}
	if idx < 0 {
		wardrobeMu.Unlock()
		fail(w, 404, errors.New("Skin nicht gefunden"))
		return
	}
	switch {
	case b.Delete:
		list = append(list[:idx], list[idx+1:]...)
		_ = os.Remove(filepath.Join(d, b.ID+".png"))
	case b.Apply:
		e := list[idx]
		wardrobeMu.Unlock()
		data, err := os.ReadFile(filepath.Join(d, b.ID+".png"))
		if err == nil {
			err = uploadSkin(data, e.Variant)
		}
		if err != nil {
			fail(w, 400, err)
			return
		}
		logln("Skin \"" + e.Name + "\" angelegt")
		writeJSON(w, 200, map[string]bool{"ok": true})
		return
	default:
		list[idx].Name = cleanSkinName(b.Name)
		list[idx].Variant = normVariant(b.Variant)
	}
	err = writeWardrobe(d, list)
	wardrobeMu.Unlock()
	if err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// cosmeticsPreview liefert die 3D-Form der getragenen Cosmetics, die die JenoXx-Mod beim Aendern ablegt
// (%LOCALAPPDATA%\JenoXxClient\cosmetics\<uuid>.bin). Fehlt sie, zeigt die Startseite nur den Skin.
func (s *server) cosmeticsPreview(w http.ResponseWriter, r *http.Request) {
	id := strings.ToLower(strings.ReplaceAll(r.URL.Query().Get("uuid"), "-", ""))
	if !reUUIDHex.MatchString(id) {
		fail(w, 400, errors.New("ungueltige UUID"))
		return
	}
	wd, err := workDir()
	if err != nil {
		fail(w, 500, err)
		return
	}
	data, err := os.ReadFile(filepath.Join(wd, "cosmetics", id+".bin"))
	if err != nil || len(data) < 10 || len(data) > 32<<20 || string(data[:4]) != "JXC1" {
		fail(w, 404, errors.New("keine Cosmetics-Vorschau"))
		return
	}
	w.Header().Set("Content-Type", "application/octet-stream")
	w.Header().Set("Cache-Control", "no-store")
	_, _ = w.Write(data)
}
