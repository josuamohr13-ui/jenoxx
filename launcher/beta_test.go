package main

import (
	"archive/zip"
	"bytes"
	"crypto/ed25519"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"image"
	"image/png"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestCompareVersions(t *testing.T) {
	cases := []struct {
		a, b string
		want int
	}{
		{"1.0.0", "1.0.0", 0},
		{"1.0.1", "1.0.0", 1},
		{"1.0.0-beta.1", "1.0.0", -1},
		{"1.0.0", "1.0.0-beta.9", 1},
		{"1.0.0-beta.2", "1.0.0-beta.10", -1},
		{"1.0.0-rc.1", "1.0.0-beta.5", 1},
		{"1.0.0-alpha", "1.0.0-beta", -1},
		{"1.10.0", "1.9.9", 1},
		{"v2.0", "1.99", 1},
		{"1.0.0+build5", "1.0.0", 0},
	}
	for _, c := range cases {
		if got := compareVersions(c.a, c.b); got != c.want {
			t.Errorf("compare(%q,%q)=%d, want %d", c.a, c.b, got, c.want)
		}
	}
}

func TestSupportedVersions(t *testing.T) {
	for _, v := range []string{"1.8.9", "1.17", "1.17.1", "1.20.6", "1.21.4", "1.21.11", "26.1", "26.3", "26.3.1"} {
		if !supportedMC(v) {
			t.Errorf("%s sollte unterstuetzt sein", v)
		}
	}
	for _, v := range []string{"1.8.8", "1.12.2", "1.16.5", "24w14a", "1.21-pre1", "1.21.5-rc1", "x", ""} {
		if supportedMC(v) {
			t.Errorf("%s sollte nicht unterstuetzt sein", v)
		}
	}
	if fabricSupported("1.8.9") || !fabricSupported("1.21.4") || !fabricSupported("26.2") {
		t.Error("fabricSupported")
	}
	if mcMinor("26.1") < 20 || mcMinor("1.21.4") != 21 {
		t.Error("mcMinor fuer neue Versionen")
	}
}

func signedManifest(t *testing.T, m updateManifest) (raw, sig []byte, pub ed25519.PublicKey) {
	pub, priv, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	raw, _ = json.Marshal(m)
	sig = []byte(base64.StdEncoding.EncodeToString(ed25519.Sign(priv, raw)))
	return raw, sig, pub
}

func TestManifestSignature(t *testing.T) {
	var m updateManifest
	m.Launcher.Version = "1.0.1"
	m.Mods = map[string]modRelease{"1.21.4": {Version: "1.0.1", URL: "https://x/y.jar", SHA256: strings.Repeat("a", 64)}}
	raw, sig, pub := signedManifest(t, m)
	got, err := verifyManifest(raw, sig, pub)
	if err != nil || got.Launcher.Version != "1.0.1" {
		t.Fatalf("gueltige Signatur abgelehnt: %v", err)
	}
	bad := bytes.Replace(raw, []byte("1.0.1"), []byte("9.9.9"), 1)
	if _, err := verifyManifest(bad, sig, pub); err == nil {
		t.Error("veraenderte update.json akzeptiert")
	}
	if got, err := verifyManifest(raw, nil, nil); err != nil || got.Launcher.Version != "1.0.1" {
		t.Errorf("Build ohne Schluessel muss die update.json lesen: %v", err)
	}
	other, _, _ := ed25519.GenerateKey(rand.Reader)
	if _, err := verifyManifest(raw, sig, other); err == nil {
		t.Error("fremder Schluessel akzeptiert")
	}
}

func TestLauncherUpdateAvailable(t *testing.T) {
	m := &updateManifest{}
	m.Launcher.Version, m.Launcher.URL, m.Launcher.SHA256 = "99.0.0", "https://x/a.exe", strings.Repeat("b", 64)
	if !launcherUpdateAvailable(m) {
		t.Error("neuere Version nicht erkannt")
	}
	m.Launcher.Version = launcherVersion()
	if launcherUpdateAvailable(m) {
		t.Error("gleiche Version als Update erkannt")
	}
	m.Launcher.Version, m.Launcher.SHA256 = "99.0.0", "kaputt"
	if launcherUpdateAvailable(m) {
		t.Error("ohne gueltige Pruefsumme akzeptiert")
	}
}

func TestDownloadChecked(t *testing.T) {
	body := []byte("JenoXx-Inhalt")
	srv := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { _, _ = w.Write(body) }))
	defer srv.Close()
	old := bigClient
	bigClient = srv.Client()
	defer func() { bigClient = old }()
	sum := sha256.Sum256(body)
	dest := filepath.Join(t.TempDir(), "f.jar")
	if err := downloadChecked(srv.URL+"/f", dest, hex.EncodeToString(sum[:]), 1<<20); err != nil {
		t.Fatal(err)
	}
	if b, _ := os.ReadFile(dest); !bytes.Equal(b, body) {
		t.Error("Inhalt falsch")
	}
	dest2 := filepath.Join(t.TempDir(), "g.jar")
	if err := downloadChecked(srv.URL+"/f", dest2, strings.Repeat("0", 64), 1<<20); err == nil || exists(dest2) || exists(dest2+".part") {
		t.Error("falsche Pruefsumme akzeptiert oder Datei liegen gelassen")
	}
	if err := downloadChecked(srv.URL+"/f", dest2, hex.EncodeToString(sum[:]), 4); err == nil {
		t.Error("Groessenlimit ignoriert")
	}
	if err := downloadChecked("http://example.com/x", dest2, hex.EncodeToString(sum[:]), 1<<20); err == nil {
		t.Error("http ohne s akzeptiert")
	}
}

func TestMultiAccount(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	a := &authState{}
	a.mu.Lock()
	a.mode, a.refresh, a.name, a.uuid = "live", "R1", "Steve", "u1"
	_ = a.saveAccountLocked()
	// zweites Konto kommt dazu (wie in finishLogin)
	a.stashActiveLocked()
	a.dropOtherLocked("u2")
	a.refresh, a.name, a.uuid = "R2", "Alex", "u2"
	_ = a.saveOthersLocked()
	_ = a.saveAccountLocked()
	a.mu.Unlock()

	b := &authState{}
	b.load()
	info := b.info()
	if info.Name != "Alex" || len(info.Accounts) != 2 || !info.Accounts[0].Active || info.Accounts[1].Name != "Steve" {
		t.Fatalf("Konten: %+v", info)
	}
	if err := b.switchTo("u1"); err != nil {
		t.Fatal(err)
	}
	if b.refresh != "R1" || b.name != "Steve" || len(b.others) != 1 || b.others[0].UUID != "u2" {
		t.Fatalf("Wechsel: %+v", b)
	}
	c := &authState{}
	c.load()
	if c.name != "Steve" || len(c.others) != 1 {
		t.Fatalf("nach Neustart: %+v", c.info())
	}
	c.logout() // Alex wird aktiv
	if c.name != "Alex" || c.refresh != "R2" || len(c.others) != 0 {
		t.Fatalf("Abmelden: %+v", c.info())
	}
	c.removeAccount("u2")
	if c.info().LoggedIn || len(c.info().Accounts) != 0 {
		t.Error("Entfernen")
	}
	if err := c.switchTo("gibts-nicht"); err == nil {
		t.Error("unbekanntes Konto")
	}
}

func TestResourcePackOptions(t *testing.T) {
	dir := t.TempDir()
	_ = os.WriteFile(filepath.Join(dir, "options.txt"), []byte("version:4189\nresourcePacks:[\"vanilla\",\"fabric\"]\nfov:0.5\n"), 0o644)
	list := activePacks(dir)
	if len(list) != 2 {
		t.Fatalf("%v", list)
	}
	if err := setActivePacks(dir, append(list, "file/Faithful.zip")); err != nil {
		t.Fatal(err)
	}
	b, _ := os.ReadFile(filepath.Join(dir, "options.txt"))
	if !strings.Contains(string(b), `resourcePacks:["vanilla","fabric","file/Faithful.zip"]`) || !strings.Contains(string(b), "fov:0.5") {
		t.Errorf("options.txt: %s", b)
	}
	empty := t.TempDir()
	if err := setActivePacks(empty, []string{"vanilla", "file/x.zip"}); err != nil || len(activePacks(empty)) != 2 {
		t.Error("neue options.txt")
	}
}

func TestShaderOptions(t *testing.T) {
	dir := t.TempDir()
	if activeShader(dir) != "" {
		t.Error("ohne Datei kein Shader")
	}
	if err := setActiveShader(dir, "BSL.zip"); err != nil || activeShader(dir) != "BSL.zip" {
		t.Error("Shader setzen")
	}
	_ = setActiveShader(dir, "")
	if activeShader(dir) != "" {
		t.Error("Shader aus")
	}
	b, _ := os.ReadFile(irisPath(dir))
	if !strings.Contains(string(b), "shaderPack=BSL.zip") || !strings.Contains(string(b), "enableShaders=false") {
		t.Errorf("iris.properties: %s", b)
	}
}

func TestSafeChild(t *testing.T) {
	for _, ok := range []string{"Faithful 32x.zip", "BSL_v8.2.09.zip", "Pack (1).zip"} {
		if _, err := safeChild(ok); err != nil {
			t.Errorf("%s: %v", ok, err)
		}
	}
	for _, bad := range []string{"../x.zip", "a/b.zip", `a\b.zip`, "..", "", "C:x.zip"} {
		if _, err := safeChild(bad); err == nil {
			t.Errorf("%q akzeptiert", bad)
		}
	}
	if _, err := safeZipName("x.exe"); err == nil {
		t.Error("exe akzeptiert")
	}
}

func TestSkinValidation(t *testing.T) {
	mk := func(w, h int) []byte {
		var buf bytes.Buffer
		_ = png.Encode(&buf, image.NewNRGBA(image.Rect(0, 0, w, h)))
		return buf.Bytes()
	}
	if validSkinPNG(mk(64, 64)) != nil || validSkinPNG(mk(64, 32)) != nil {
		t.Error("gueltiger Skin abgelehnt")
	}
	if validSkinPNG(mk(128, 128)) == nil || validSkinPNG([]byte("kein png")) == nil {
		t.Error("ungueltiger Skin akzeptiert")
	}
	if normVariant("SLIM") != "slim" || normVariant("x") != "classic" {
		t.Error("Variante")
	}
}

func TestOwnModUpdate(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("APPDATA", t.TempDir())
	if err := profiles.load(); err != nil {
		t.Fatal(err)
	}
	p := Profile{ID: "t1", Name: "T", MC: "1.21.4", Ready: true}
	_ = profiles.add(p)
	dir, _ := modsDirOf(p)
	_ = os.MkdirAll(dir, 0o755)
	// ohne Manifest: nichts zu tun
	upd.Lock()
	upd.m = nil
	upd.Unlock()
	if v, err := updateOwnModIn(p); v != "" || err != nil {
		t.Errorf("ohne Manifest: %q %v", v, err)
	}
	// Vanilla-Profile bekommen nie die Mod
	if v, _ := updateOwnModIn(Profile{ID: "v", MC: "1.8.9", Kind: "vanilla"}); v != "" {
		t.Error("Vanilla bekam Mod")
	}
	if !ownModSupported("1.21.4") || ownModSupported("1.8.9") {
		t.Error("ownModSupported")
	}
	upd.Lock()
	upd.m = &updateManifest{Mods: map[string]modRelease{"1.21.5": {Version: "1.0.0", URL: "https://x/y.jar", SHA256: strings.Repeat("c", 64)}}}
	upd.Unlock()
	if !ownModSupported("1.21.5") {
		t.Error("neue Version aus Manifest nicht erkannt")
	}
	upd.Lock()
	upd.m = nil
	upd.Unlock()
}

func TestUpdateStatusEndpoint(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	st := buildUpdateStatus(nil)
	if st.Version != launcherVersion() || st.News == nil || st.Mods == nil || st.BuiltInMC != mcVersion {
		t.Errorf("%+v", st)
	}
}

func makeModJar(t *testing.T, version string) []byte {
	var buf bytes.Buffer
	zw := zip.NewWriter(&buf)
	f, _ := zw.Create("fabric.mod.json")
	_, _ = f.Write([]byte(`{"id":"jenoxxclient","name":"JenoXx Client","version":"` + version + `"}`))
	_ = zw.Close()
	return buf.Bytes()
}

// Gesamter Ablauf: signierte update.json vom Server -> Mod im Profil wird aktualisiert.
func TestUpdateFlowEndToEnd(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("APPDATA", t.TempDir())
	newJar := makeModJar(t, "1.0.0-beta.2")
	sum := sha256.Sum256(newJar)
	var m updateManifest
	m.Mods = map[string]modRelease{}
	mux := http.NewServeMux()
	srv := httptest.NewTLSServer(mux)
	defer srv.Close()
	m.Mods["1.21.4"] = modRelease{Version: "1.0.0-beta.2", URL: srv.URL + "/mod.jar", SHA256: hex.EncodeToString(sum[:])}
	m.News = []newsItem{{Title: "Hallo", Text: "Test"}}
	raw, sig, pub := signedManifest(t, m)
	mux.HandleFunc("/beta/update.json", func(w http.ResponseWriter, r *http.Request) { _, _ = w.Write(raw) })
	mux.HandleFunc("/beta/update.json.sig", func(w http.ResponseWriter, r *http.Request) { _, _ = w.Write(sig) })
	mux.HandleFunc("/mod.jar", func(w http.ResponseWriter, r *http.Request) { _, _ = w.Write(newJar) })

	oldC, oldC11, oldBig, oldPub := httpClient, httpClient11, bigClient, updatePubKeyTxt
	httpClient, httpClient11, bigClient = srv.Client(), srv.Client(), srv.Client()
	updatePubKeyTxt = base64.StdEncoding.EncodeToString(pub)
	defer func() { httpClient, httpClient11, bigClient, updatePubKeyTxt = oldC, oldC11, oldBig, oldPub }()
	settings.mu.Lock()
	settings.s, settings.ok = defaultSettings(), true
	settings.s.UpdateURL = srv.URL + "/{channel}/update.json"
	settings.mu.Unlock()
	defer func() { settings.mu.Lock(); settings.ok = false; settings.mu.Unlock() }()
	upd.Lock()
	upd.m = nil
	upd.Unlock()

	got, err := loadManifest(true)
	if err != nil || len(got.News) != 1 {
		t.Fatalf("Manifest: %v", err)
	}
	if err := profiles.load(); err != nil {
		t.Fatal(err)
	}
	p := Profile{ID: "e2e", Name: "E2E", MC: "1.21.4", Ready: true}
	_ = profiles.add(p)
	dir, _ := modsDirOf(p)
	_ = os.MkdirAll(dir, 0o755)
	_ = os.WriteFile(filepath.Join(dir, "jenoxx-client-1.0.0-beta.1.jar"), makeModJar(t, "1.0.0-beta.1"), 0o644)

	v, err := updateOwnModIn(p)
	if err != nil || v != "1.0.0-beta.2" {
		t.Fatalf("Update: %q %v", v, err)
	}
	if exists(filepath.Join(dir, "jenoxx-client-1.0.0-beta.1.jar")) || !exists(filepath.Join(dir, "jenoxx-client-1.0.0-beta.2.jar")) {
		t.Error("alte Jar nicht ersetzt")
	}
	if v, _ := updateOwnModIn(p); v != "" {
		t.Error("zweites Update obwohl aktuell")
	}
	// Offline: zwischengespeichertes Manifest wird weiter genutzt
	upd.Lock()
	upd.m = nil
	upd.Unlock()
	srv.Close()
	if c := cachedManifest(); c == nil || c.Mods["1.21.4"].Version != "1.0.0-beta.2" {
		t.Error("Cache fehlt")
	}
	// Manipulierte Cache-Datei wird verworfen
	_ = os.WriteFile(manifestCachePath(), bytes.Replace(raw, []byte("Hallo"), []byte("Bös"), 1), 0o644)
	upd.Lock()
	upd.m = nil
	upd.Unlock()
	if readCachedManifest() != nil {
		t.Error("manipulierter Cache akzeptiert")
	}
}

// Einfache Anmeldung ohne Azure-App: Geraete-Code bei login.live.com -> Xbox (t=) -> XSTS -> Minecraft.
func TestLiveLoginEndToEnd(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	var gotTicket, gotScope, gotClient string
	polls := 0
	mux := http.NewServeMux()
	mux.HandleFunc("/device", func(w http.ResponseWriter, r *http.Request) {
		_ = r.ParseForm()
		gotScope, gotClient = r.Form.Get("scope"), r.Form.Get("client_id")
		if r.Form.Get("response_type") != "device_code" {
			w.WriteHeader(400)
			return
		}
		_, _ = w.Write([]byte(`{"device_code":"DC","user_code":"ABCD1234","verification_uri":"https://www.microsoft.com/link","interval":2,"expires_in":60}`))
	})
	mux.HandleFunc("/token", func(w http.ResponseWriter, r *http.Request) {
		_ = r.ParseForm()
		if r.Form.Get("grant_type") == "refresh_token" {
			_, _ = w.Write([]byte(`{"access_token":"AT2","refresh_token":"RT2"}`))
			return
		}
		polls++
		if polls < 2 {
			w.WriteHeader(400)
			_, _ = w.Write([]byte(`{"error":"authorization_pending"}`))
			return
		}
		_, _ = w.Write([]byte(`{"access_token":"AT","refresh_token":"RT"}`))
	})
	mux.HandleFunc("/xbl", func(w http.ResponseWriter, r *http.Request) {
		var b struct{ Properties map[string]string }
		_ = json.NewDecoder(r.Body).Decode(&b)
		gotTicket = b.Properties["RpsTicket"]
		_, _ = w.Write([]byte(`{"Token":"XBL","DisplayClaims":{"xui":[{"uhs":"UHS"}]}}`))
	})
	mux.HandleFunc("/xsts", func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`{"Token":"XSTS","DisplayClaims":{"xui":[{"uhs":"UHS"}]}}`))
	})
	mux.HandleFunc("/mc", func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`{"access_token":"MC","expires_in":86400}`))
	})
	mux.HandleFunc("/prof", func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`{"id":"0123456789abcdef0123456789abcdef","name":"Josua"}`))
	})
	srv := httptest.NewTLSServer(mux)
	defer srv.Close()
	old := []string{liveDeviceURL, liveTokenURL, xblURL, xstsURL, mcLoginURL, mcProfURL}
	oldC := authClient
	liveDeviceURL, liveTokenURL, xblURL, xstsURL, mcLoginURL, mcProfURL = srv.URL+"/device", srv.URL+"/token", srv.URL+"/xbl", srv.URL+"/xsts", srv.URL+"/mc", srv.URL+"/prof"
	authClient = srv.Client()
	defer func() {
		liveDeviceURL, liveTokenURL, xblURL, xstsURL, mcLoginURL, mcProfURL = old[0], old[1], old[2], old[3], old[4], old[5]
		authClient = oldC
	}()

	a := &authState{} // keine Client-ID eingetragen
	if !a.info().ClientIDSet {
		t.Fatal("ohne Azure-App muss die Anmeldung trotzdem moeglich sein")
	}
	dc, err := a.startDeviceLogin()
	if err != nil || dc.UserCode != "ABCD1234" {
		t.Fatalf("Code: %v", err)
	}
	if gotClient != liveClientID || gotScope != liveScope {
		t.Errorf("falsche Anfrage: %s %s", gotClient, gotScope)
	}
	for i := 0; i < 100 && !a.info().LoggedIn; i++ {
		time.Sleep(100 * time.Millisecond)
	}
	if !a.info().LoggedIn || a.name != "Josua" || a.mode != "live" || a.refresh != "RT" {
		t.Fatalf("nicht angemeldet: %+v mode=%s", a.info(), a.mode)
	}
	if gotTicket != "t=AT" {
		t.Errorf("RpsTicket = %q", gotTicket)
	}
	// nach Neustart: Anmeldeart bleibt, Token wird ueber login.live.com erneuert
	b := &authState{}
	b.load()
	if b.mode != "live" || b.name != "Josua" {
		t.Fatalf("gespeichert: mode=%s name=%s", b.mode, b.name)
	}
	// der Minecraft-Token wurde mitgespeichert: kein erneutes Anmelden nach dem Neustart (HTTP 429)
	if b.mcToken != "MC" {
		t.Fatalf("Minecraft-Token nicht gespeichert: %q", b.mcToken)
	}
	b.mcToken = "" // abgelaufen: jetzt muss erneuert werden
	s, err := b.session()
	if err != nil || s.Token != "MC" || b.refresh != "RT2" {
		t.Fatalf("Erneuern: %v %+v", err, s)
	}
}
