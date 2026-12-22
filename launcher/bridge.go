package main

import (
	"encoding/json"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"time"
)

// Bruecke fuer den Konto-Wechsel im Spiel: der JenoXx-Mod liest bridge.json (nur fuer diesen Windows-Nutzer lesbar)
// und fragt hier nach der Kontoliste und nach einer Anmeldung. Eigener Port und eigener Schluessel im Pfad, damit der
// Mod nicht an die uebrige Oberflaeche kommt. Webseiten kommen nicht heran: Host, Herkunft und Schluessel werden geprueft.

type bridge struct {
	addr, token string
	last        atomic.Int64
	accounts    func() []accountBrief
	session     func(uuid string) (session, error)
}

func bridgeFile() (string, error) {
	dir, err := workDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(dir, "bridge.json"), nil
}

func (b *bridge) url() string { return "http://" + b.addr + "/" + b.token + "/" }

func (b *bridge) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	setSecurityHeaders(w.Header())
	base := "/" + b.token + "/"
	if r.Host != b.addr || len(r.URL.Path) < len(base) || !tokenOK(r.URL.Path[:len(base)], base) ||
		r.Header.Get("Origin") != "" || r.Header.Get("Sec-Fetch-Site") != "" { // Browser schicken das immer mit
		http.NotFound(w, r)
		return
	}
	b.last.Store(time.Now().UnixNano())
	switch rel := r.URL.Path[len(base):]; {
	case rel == "accounts" && r.Method == http.MethodGet:
		writeJSON(w, 200, map[string]any{"accounts": b.accounts()})
	case rel == "session" && r.Method == http.MethodPost:
		var in struct {
			UUID string `json:"uuid"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4<<10)).Decode(&in); err != nil || in.UUID == "" {
			writeJSON(w, 400, map[string]string{"error": "Pick an account first."})
			return
		}
		s, err := b.session(in.UUID)
		b.last.Store(time.Now().UnixNano())
		if err != nil {
			writeJSON(w, 502, map[string]string{"error": bridgeError(err)})
			return
		}
		writeJSON(w, 200, map[string]string{"name": s.Name, "uuid": s.UUID, "token": s.Token})
	default:
		http.NotFound(w, r)
	}
}

// bridgeError: das Spiel ist englisch, die Meldungen des Launchers sind deutsch.
func bridgeError(err error) string {
	t := err.Error()
	switch {
	case strings.Contains(t, "nicht gefunden"):
		return "This account is no longer saved in the launcher."
	case strings.Contains(t, "abgelaufen"), strings.Contains(t, "entschluesselt"), strings.Contains(t, "Nicht angemeldet"):
		return "The sign-in has expired. Sign in to this account again in the launcher."
	case strings.Contains(t, "zu viele"), strings.Contains(t, "429"):
		return "Too many sign-ins. Try again in a few minutes."
	case strings.Contains(t, "Internet"):
		return "No connection to Microsoft. Check your internet and try again."
	}
	return "Minecraft did not accept the sign-in. Try again, or sign in again in the launcher."
}

// startBridge oeffnet die Bruecke und schreibt ihre Adresse nach bridge.json.
func startBridge() (*bridge, net.Listener, error) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return nil, nil, err
	}
	b := &bridge{addr: ln.Addr().String(), token: newToken(), accounts: func() []accountBrief { return auth.info().Accounts }, session: auth.sessionFor}
	b.last.Store(time.Now().UnixNano())
	path, err := bridgeFile()
	if err == nil {
		out, _ := json.Marshal(map[string]string{"url": b.url()})
		tmp := path + ".tmp"
		if err = os.WriteFile(tmp, out, 0o600); err == nil {
			err = os.Rename(tmp, path)
		}
	}
	if err != nil {
		_ = ln.Close()
		return nil, nil, err
	}
	return b, ln, nil
}

func (b *bridge) serve(ln net.Listener) error {
	srv := &http.Server{Handler: b, ReadHeaderTimeout: 5 * time.Second, IdleTimeout: 30 * time.Second, MaxHeaderBytes: 16 << 10}
	return srv.Serve(ln)
}

// mine: steht in bridge.json noch unsere Adresse? (sonst hat ein neuer Launcher uebernommen)
func (b *bridge) mine() bool {
	path, err := bridgeFile()
	if err != nil {
		return false
	}
	raw, err := os.ReadFile(path)
	return err == nil && strings.Contains(string(raw), b.token)
}

// runBridge: nur die Bruecke, ohne Fenster (der Mod startet sie, wenn der Launcher zu ist). Endet nach einer Minute Ruhe.
func runBridge() error {
	auth.load()
	b, ln, err := startBridge()
	if err != nil {
		return err
	}
	go func() {
		for range time.Tick(2 * time.Second) {
			if !b.mine() || time.Since(time.Unix(0, b.last.Load())) > time.Minute {
				if b.mine() {
					if path, err := bridgeFile(); err == nil {
						_ = os.Remove(path)
					}
				}
				os.Exit(0)
			}
		}
	}()
	return b.serve(ln)
}
