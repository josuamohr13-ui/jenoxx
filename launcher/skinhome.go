package main

// Skin fuer die 3D-Ansicht auf der Startseite. Robust gegen Aussetzer: erst die Minecraft-Services
// (aktives Konto), dann Mojangs oeffentlicher Profil-Server, zuletzt der lokale Zwischenspeicher.
// So bleibt die Buehne nicht leer, wenn ein Dienst gerade hakt oder kein Netz da ist.

import (
	"encoding/json"
	"errors"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"strings"
)

type homeSkinMeta struct {
	Variant string `json:"variant"`
	URL     string `json:"url"`
}

func homeSkinPaths(uuid string) (string, string, error) {
	d, err := wardrobeDir()
	if err != nil {
		return "", "", err
	}
	base := filepath.Join(d, "home-"+strings.ToLower(uuid))
	return base + ".png", base + ".json", nil
}

// homeSkinFetch holt Adresse + Modell des aktuellen Skins und laedt die Textur.
func homeSkinFetch(uuid string) ([]byte, homeSkinMeta, error) {
	var meta homeSkinMeta
	var errs []string
	if s, err := auth.session(); err == nil && strings.EqualFold(strings.ReplaceAll(s.UUID, "-", ""), uuid) {
		var p mcProfile
		if _, err := servicesRequest(http.MethodGet, "/minecraft/profile", "", nil, &p); err == nil {
			for _, sk := range p.Skins {
				if sk.State == "ACTIVE" || meta.URL == "" {
					meta = homeSkinMeta{Variant: normVariant(sk.Variant), URL: httpsTexture(sk.URL)}
				}
			}
		} else {
			errs = append(errs, err.Error())
		}
	}
	if meta.URL == "" {
		u, slim, err := skinInfo(uuid)
		if err != nil {
			errs = append(errs, err.Error())
		} else {
			meta = homeSkinMeta{Variant: "classic", URL: httpsTexture(u)}
			if slim {
				meta.Variant = "slim"
			}
		}
	}
	if meta.URL == "" {
		return nil, meta, errors.New(strings.Join(errs, "; "))
	}
	pu, err := url.Parse(meta.URL)
	if err != nil || pu.Scheme != "https" || !skinHostOK(pu.Hostname()) {
		return nil, meta, errors.New("ungueltige Textur-Adresse")
	}
	data, err := httpGet(meta.URL)
	if err != nil {
		return nil, meta, err
	}
	if err := validSkinPNG(data); err != nil {
		return nil, meta, err
	}
	return data, meta, nil
}

// GET api/skin/home?uuid=<32 hex> -> PNG, Kopfzeile X-Skin-Variant (classic/slim), X-Skin-Cached (1 = alter Stand)
func (s *server) skinHome(w http.ResponseWriter, r *http.Request) {
	uuid := strings.ReplaceAll(r.URL.Query().Get("uuid"), "-", "")
	if !reUUIDHex.MatchString(uuid) {
		fail(w, 400, errors.New("ungueltige UUID"))
		return
	}
	pngPath, metaPath, perr := homeSkinPaths(uuid)
	data, meta, err := homeSkinFetch(uuid)
	cached := false
	if err == nil && perr == nil {
		_ = os.WriteFile(pngPath+".tmp", data, 0o644)
		_ = os.Rename(pngPath+".tmp", pngPath)
		mb, _ := json.Marshal(meta)
		_ = os.WriteFile(metaPath, mb, 0o644)
	}
	if err != nil {
		if perr != nil {
			fail(w, 502, err)
			return
		}
		b, rerr := os.ReadFile(pngPath)
		if rerr != nil || validSkinPNG(b) != nil {
			fail(w, 502, err)
			return
		}
		data, cached = b, true
		if mb, merr := os.ReadFile(metaPath); merr == nil {
			_ = json.Unmarshal(mb, &meta)
		}
	}
	if meta.Variant != "slim" {
		meta.Variant = "classic"
	}
	w.Header().Set("Content-Type", "image/png")
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("X-Skin-Variant", meta.Variant)
	if cached {
		w.Header().Set("X-Skin-Cached", "1")
	}
	_, _ = w.Write(data)
}
