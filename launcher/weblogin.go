package main

import (
	"encoding/json"
	"errors"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"sync"
	"time"
)

// Anmelden im Website-Shop mit dem Konto des Launchers (Server: friend-server/src/weblogin.js).
//   - Knopf "Shop": der Launcher holt ein einmaliges Ticket, die Website ist dann gleich angemeldet.
//   - "Anmelden" auf der Website: der Link jenoxx://login?id=... oeffnet den Launcher, der zeigt den Code von der
//     Website und fragt nach. Ohne diese Zustimmung passiert nichts.

var webLinkRe = regexp.MustCompile(`^jenoxx://login/?\?id=([a-f0-9]{32})(&ms=1)?$`)

// webAsk: Anfrage der Website, die noch auf eine Antwort im Launcher wartet.
type webAsk struct {
	ID   string `json:"id"`
	Code string `json:"code,omitempty"`
	MS   bool   `json:"ms,omitempty"` // auf der Website "Mit Microsoft": Konto erst auswaehlen oder neu anmelden
}

var pendingWeb struct {
	sync.Mutex
	ask *webAsk
	at  time.Time
}

func parseWebLink(s string) *webAsk {
	m := webLinkRe.FindStringSubmatch(s)
	if m == nil {
		return nil
	}
	return &webAsk{ID: m[1], MS: m[2] != ""}
}

func setWebAsk(a *webAsk) {
	pendingWeb.Lock()
	pendingWeb.ask, pendingWeb.at = a, time.Now()
	pendingWeb.Unlock()
}

func openFile() string {
	wd, err := workDir()
	if err != nil {
		return ""
	}
	return filepath.Join(wd, "open.json")
}

// markOpen merkt sich die Adresse des laufenden Launchers, damit ein Link von der Website dort ankommt.
func markOpen() {
	b, _ := json.Marshal(map[string]string{"url": uiURL})
	_ = os.WriteFile(openFile(), b, 0o600)
}

// handWebAsk gibt die Anfrage an einen schon laufenden Launcher weiter; true = hat geklappt.
func handWebAsk(a *webAsk) bool {
	b, err := os.ReadFile(openFile())
	if err != nil {
		return false
	}
	var o struct {
		URL string `json:"url"`
	}
	if json.Unmarshal(b, &o) != nil || !strings.HasPrefix(o.URL, "http://127.0.0.1:") {
		return false
	}
	allowForeground()
	body, _ := json.Marshal(a)
	c := http.Client{Timeout: 3 * time.Second}
	r, err := c.Post(o.URL+"api/web/ask", "application/json", strings.NewReader(string(body)))
	if err != nil {
		return false
	}
	defer r.Body.Close()
	return r.StatusCode == http.StatusOK
}

func (s *server) webAskSet(w http.ResponseWriter, r *http.Request) {
	var a webAsk
	if err := decode(r, &a); err != nil || !regexp.MustCompile(`^[a-f0-9]{32}$`).MatchString(a.ID) {
		fail(w, 400, errors.New("Anfrage ungueltig"))
		return
	}
	setWebAsk(&webAsk{ID: a.ID, MS: a.MS})
	if s.windowOpen() {
		frontWindow()
		ui.emit(event{Type: "web"})
	} else {
		go openWindow(uiURL)
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// webAskGet liefert die offene Anfrage genau einmal an die Oberflaeche (mit dem Code vom Server).
func (s *server) webAskGet(w http.ResponseWriter, r *http.Request) {
	pendingWeb.Lock()
	a, at := pendingWeb.ask, pendingWeb.at
	pendingWeb.ask = nil
	pendingWeb.Unlock()
	if a == nil || time.Since(at) > 10*time.Minute {
		writeJSON(w, 200, map[string]any{})
		return
	}
	var info struct {
		Code string `json:"code"`
	}
	if err := getJSON(cloudBaseURL()+"/web/info?id="+a.ID, &info); err != nil || info.Code == "" {
		fail(w, 404, errors.New("Die Anmeldung von der Website ist abgelaufen. Klick dort noch einmal auf Anmelden."))
		return
	}
	writeJSON(w, 200, webAsk{ID: a.ID, Code: info.Code, MS: a.MS})
}

func (s *server) webApprove(w http.ResponseWriter, r *http.Request) {
	var a webAsk
	if err := decode(r, &a); err != nil {
		fail(w, 400, err)
		return
	}
	body, _ := json.Marshal(map[string]string{"id": a.ID})
	if _, err := cloudCall("POST", "/web/approve", body, "application/json"); err != nil {
		fail(w, 502, webErr(err))
		return
	}
	writeJSON(w, 200, map[string]string{"name": auth.info().Name})
}

// shopOpen oeffnet den Shop im Browser, angemeldet mit dem aktiven Konto. Klappt das nicht, oeffnet er sich ohne Anmeldung.
func (s *server) shopOpen(w http.ResponseWriter, r *http.Request) {
	u, signed := cloudBaseURL()+"/shop.html", false
	if auth.info().LoggedIn {
		if data, err := cloudCall("POST", "/web/ticket", []byte("{}"), "application/json"); err == nil {
			var t struct {
				Ticket string `json:"ticket"`
			}
			if json.Unmarshal(data, &t) == nil && t.Ticket != "" {
				// hinter dem "#": dieser Teil einer Adresse geht nie an einen Server und steht in keinem Protokoll
				u, signed = u+"#ticket="+url.QueryEscape(t.Ticket), true
			}
		}
	}
	openExternal(u)
	writeJSON(w, 200, map[string]bool{"signedIn": signed})
}

func webErr(err error) error { return errors.New(strings.TrimPrefix(err.Error(), "Cloud: ")) }
