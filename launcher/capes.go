package main

import (
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/url"
	"regexp"
	"strings"
	"time"
)

// Community-Capes: Umhaenge, die Spieler hochladen und andere tragen koennen (friend-server/src/capes.js).
// Liste und Bilder sind oeffentlich, alles andere laeuft mit derselben Anmeldung wie der Cloud-Sync.

const capeMaxPNG = 256 << 10

var reCapeID = regexp.MustCompile(`^[0-9a-f]{20}$`)

var capeHTTP = &http.Client{Timeout: 20 * time.Second, CheckRedirect: secureRedirect}

func capeFail(w http.ResponseWriter, err error) {
	code := http.StatusBadGateway
	var he *cloudHTTPError
	if errors.As(err, &he) {
		code = he.code
		err = errors.New(strings.TrimPrefix(he.msg, "Cloud: "))
	}
	fail(w, code, err)
}

// capeGet holt eine oeffentliche Adresse vom JenoXx-Server.
func capeGet(path string, max int64) ([]byte, int, error) {
	req, err := http.NewRequest(http.MethodGet, cloudBaseURL()+path, nil)
	if err != nil {
		return nil, 0, err
	}
	req.Header.Set("User-Agent", userAgent)
	resp, err := capeHTTP.Do(req)
	if err != nil {
		return nil, 0, errors.New("Der JenoXx-Server ist gerade nicht erreichbar")
	}
	defer resp.Body.Close()
	data, err := io.ReadAll(io.LimitReader(resp.Body, max))
	return data, resp.StatusCode, err
}

func (s *server) capesList(w http.ResponseWriter, r *http.Request) {
	in, q := r.URL.Query(), url.Values{}
	q.Set("sort", "popular")
	if in.Get("sort") == "new" {
		q.Set("sort", "new")
	}
	q.Set("q", clip(in.Get("q"), 64))
	q.Set("page", clip(in.Get("page"), 6))
	data, code, err := capeGet("/capes/list?"+q.Encode(), 1<<20)
	if err != nil {
		fail(w, http.StatusBadGateway, err)
		return
	}
	var v struct {
		Capes []json.RawMessage `json:"capes"`
		Total int               `json:"total"`
		Page  int               `json:"page"`
		Pages int               `json:"pages"`
	}
	if code != 200 || json.Unmarshal(data, &v) != nil {
		fail(w, http.StatusBadGateway, errors.New("Die Umhänge konnten nicht geladen werden"))
		return
	}
	writeJSON(w, 200, v)
}

func (s *server) capesImage(w http.ResponseWriter, r *http.Request) {
	id := r.URL.Query().Get("id")
	if !reCapeID.MatchString(id) {
		http.NotFound(w, r)
		return
	}
	data, code, err := capeGet("/capes/img?id="+id, capeMaxPNG+1)
	if err != nil || code != 200 || len(data) < 8 || string(data[1:4]) != "PNG" {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", "image/png")
	w.Header().Set("Cache-Control", "private, max-age=86400")
	_, _ = w.Write(data)
}

func (s *server) capesMe(w http.ResponseWriter, r *http.Request) {
	data, err := cloudCall(http.MethodGet, "/capes/me", nil, "")
	if err != nil {
		capeFail(w, err)
		return
	}
	writeJSON(w, 200, json.RawMessage(data))
}

// capesAction: use, report, delete, allow - alle mit {id}.
func (s *server) capesAction(action string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		var b struct {
			ID string `json:"id"`
		}
		if err := decode(r, &b); err != nil || (!reCapeID.MatchString(b.ID) && !(action == "use" && b.ID == "")) {
			fail(w, 400, errors.New("Umhang fehlt"))
			return
		}
		body, _ := json.Marshal(b)
		if _, err := cloudCall(http.MethodPost, "/capes/"+action, body, "application/json"); err != nil {
			capeFail(w, err)
			return
		}
		writeJSON(w, 200, map[string]bool{"ok": true})
	}
}

func (s *server) capesUpload(w http.ResponseWriter, r *http.Request) {
	data, err := io.ReadAll(io.LimitReader(r.Body, capeMaxPNG+1))
	if err != nil || len(data) == 0 {
		fail(w, 400, errors.New("Das Bild konnte nicht gelesen werden"))
		return
	}
	if len(data) > capeMaxPNG {
		fail(w, 413, errors.New("Das Bild ist zu groß (höchstens 256 KB)"))
		return
	}
	out, err := cloudCall(http.MethodPost, "/capes/upload?name="+url.QueryEscape(clip(r.URL.Query().Get("name"), 120)), data, "image/png")
	if err != nil {
		capeFail(w, err)
		return
	}
	writeJSON(w, 200, json.RawMessage(out))
}
