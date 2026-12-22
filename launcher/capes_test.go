package main

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestCapesProxy(t *testing.T) {
	id := strings.Repeat("ab", 10)
	var got []string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		got = append(got, r.URL.String())
		switch r.URL.Path {
		case "/capes/list":
			_, _ = w.Write([]byte(`{"capes":[{"id":"` + id + `","name":"Test","by":"Mika","users":3}],"total":1,"page":0,"pages":1}`))
		case "/capes/img":
			_, _ = w.Write([]byte("\x89PNG\r\n\x1a\n...."))
		}
	}))
	defer srv.Close()
	t.Setenv("JENOXX_CLOUD_URL", srv.URL)
	s := &server{}
	call := func(h http.HandlerFunc, url, body string) *httptest.ResponseRecorder {
		rec, m := httptest.NewRecorder(), http.MethodGet
		if body != "" {
			m = http.MethodPost
		}
		h(rec, httptest.NewRequest(m, url, strings.NewReader(body)))
		return rec
	}
	if r := call(s.capesList, "/x?sort=bad&q=a%26sort%3Dnew&page=2", ""); r.Code != 200 || !strings.Contains(r.Body.String(), `"users":3`) {
		t.Fatalf("Liste: %d %s", r.Code, r.Body)
	}
	if got[0] != "/capes/list?page=2&q=a%26sort%3Dnew&sort=popular" {
		t.Fatalf("Adresse: %s", got[0])
	}
	if r := call(s.capesImage, "/x?id="+id, ""); r.Code != 200 || r.Header().Get("Content-Type") != "image/png" {
		t.Fatalf("Bild: %d", r.Code)
	}
	n := len(got)
	for _, bad := range []string{"", "../update.json", id + "x"} {
		if r := call(s.capesImage, "/x?id="+bad, ""); r.Code != 404 {
			t.Fatalf("Bild %q: %d", bad, r.Code)
		}
	}
	if r := call(s.capesAction("delete"), "/x", `{"id":""}`); r.Code != 400 {
		t.Fatalf("Loeschen ohne Umhang: %d", r.Code)
	}
	if len(got) != n {
		t.Fatal("falsche Angaben duerfen den Server nicht erreichen")
	}
	if r := call(s.capesUpload, "/x?name=a", strings.Repeat("x", capeMaxPNG+1)); r.Code != 413 {
		t.Fatalf("zu gross: %d", r.Code)
	}
}
