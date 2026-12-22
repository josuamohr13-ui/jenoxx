package main

import (
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"os"
	"strings"
	"testing"
)

func TestBridge(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	b, ln, err := startBridge()
	if err != nil {
		t.Fatal(err)
	}
	defer ln.Close()
	b.accounts = func() []accountBrief { return []accountBrief{{"Alex", "u1", true}, {"Steve", "u2", false}} }
	b.session = func(uuid string) (session, error) {
		if uuid != "u2" {
			return session{}, errors.New("Konto nicht gefunden")
		}
		return session{"Steve", "u2", "geheim"}, nil
	}
	go func() { _ = b.serve(ln) }()

	path, _ := bridgeFile()
	raw, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	var f struct{ URL string }
	if json.Unmarshal(raw, &f) != nil || f.URL != b.url() || !strings.HasPrefix(f.URL, "http://127.0.0.1:") || !b.mine() {
		t.Fatalf("bridge.json falsch: %s", raw)
	}
	do := func(method, url, body string, head ...string) (int, string) {
		req, _ := http.NewRequest(method, url, strings.NewReader(body))
		for i := 0; i+1 < len(head); i += 2 {
			req.Header.Set(head[i], head[i+1])
		}
		if len(head) == 2 && head[0] == "Host" {
			req.Host = head[1]
		}
		r, err := http.DefaultClient.Do(req)
		if err != nil {
			t.Fatal(err)
		}
		defer r.Body.Close()
		out, _ := io.ReadAll(r.Body)
		return r.StatusCode, string(out)
	}
	if c, s := do("GET", f.URL+"accounts", ""); c != 200 || !strings.Contains(s, `"name":"Steve"`) || strings.Contains(s, "geheim") {
		t.Fatal("accounts", c, s)
	}
	if c, s := do("POST", f.URL+"session", `{"uuid":"u2"}`); c != 200 || !strings.Contains(s, `"token":"geheim"`) {
		t.Fatal("session", c, s)
	}
	if c, s := do("POST", f.URL+"session", `{"uuid":"weg"}`); c != 502 || !strings.Contains(s, "no longer saved") {
		t.Fatal("unbekanntes Konto", c, s)
	}
	if c, _ := do("GET", f.URL+"session", ""); c != 404 {
		t.Fatal("GET session", c)
	}
	if c, _ := do("GET", "http://"+b.addr+"/falsch/accounts", ""); c != 404 {
		t.Fatal("falscher Schluessel", c)
	}
	if c, _ := do("GET", f.URL+"accounts", "", "Origin", "http://"+b.addr); c != 404 {
		t.Fatal("Browser", c)
	}
	if c, _ := do("GET", f.URL+"accounts", "", "Sec-Fetch-Site", "cross-site"); c != 404 {
		t.Fatal("fremde Seite", c)
	}
	if c, _ := do("GET", f.URL+"accounts", "", "Host", "boese.example"); c != 404 {
		t.Fatal("fremder Host", c)
	}
}
