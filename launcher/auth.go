package main

import (
	"bytes"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

// Microsoft-Anmeldung per Device-Code-Flow -> Xbox Live -> XSTS -> Minecraft Services.
// Ohne eigene Azure-App wird die einfache Microsoft-Konto-Anmeldung (live) genutzt.

const (

	// Einfache Anmeldung ohne eigene Azure-App: Microsoft-Konto-Anmeldung (login.live.com)
	// mit der oeffentlichen Minecraft-Client-ID und Geraete-Code (microsoft.com/link).
	liveClientID = "00000000402b5328"
	liveScope    = "service::user.auth.xboxlive.com::MBI_SSL"
	liveLinkURL  = "https://login.live.com/oauth20_remoteconnect.srf?otc="
)

// Adressen als Variablen, damit Tests sie umlenken koennen.
var (
	liveDeviceURL = "https://login.live.com/oauth20_connect.srf"
	liveTokenURL  = "https://login.live.com/oauth20_token.srf"
	xblURL        = "https://user.auth.xboxlive.com/user/authenticate"
	xstsURL       = "https://xsts.auth.xboxlive.com/xsts/authorize"
	mcLoginURL    = "https://api.minecraftservices.com/authentication/login_with_xbox"
	mcProfURL     = "https://api.minecraftservices.com/minecraft/profile"
)

// ---------- Konfiguration + gespeichertes Konto ----------

type accountFile struct {
	Name    string `json:"name"`
	UUID    string `json:"uuid"`
	Refresh string `json:"refresh"`         // base64(DPAPI(refresh_token))
	Mode    string `json:"mode,omitempty"`  // "live" = einfache Anmeldung, "" = eigene Azure-App
	MC      string `json:"mc,omitempty"`    // base64(DPAPI(Minecraft-Token)), nur fuer das aktive Konto
	MCExp   int64  `json:"mcExp,omitempty"` // Ablauf des Minecraft-Tokens (Unix-Sekunden)
}

type authState struct {
	mu        sync.Mutex
	name      string
	uuid      string
	refresh   string // MS-Refresh-Token (Klartext nur im Speicher)
	mcToken   string
	mcExpires time.Time
	loggingIn bool
	others    []accountFile // weitere gespeicherte Konten (Token verschluesselt)
	mode      string        // Anmeldeart des aktiven Kontos
	renew     sync.Mutex    // nur eine Erneuerung gleichzeitig (sonst mehrere Anmeldungen -> HTTP 429)
	coolUntil time.Time     // nach HTTP 429 eine Weile nicht erneut bei Mojang anmelden
	coolErr   error
}

var auth = &authState{}

func authDir() (string, error) { return workDir() }

func (a *authState) load() {
	a.mu.Lock()
	defer a.mu.Unlock()
	dir, err := authDir()
	if err != nil {
		return
	}
	// Frueher konnte eine eigene Azure-App eingetragen werden - jetzt gibt es nur noch die normale
	// Microsoft-Anmeldung. Alte Einstellung und damit angemeldete Konten (ungueltig) entfernen.
	azure := false
	if err := os.Remove(filepath.Join(dir, "config.json")); err == nil {
		azure = true
	}
	if b, err := os.ReadFile(filepath.Join(dir, "accounts.json")); err == nil {
		var list []accountFile
		if json.Unmarshal(b, &list) == nil {
			for _, o := range list {
				if o.Mode == "live" {
					a.others = append(a.others, o)
				} else {
					azure = true
				}
			}
		}
	}
	defer func() {
		if azure {
			_ = a.saveOthersLocked()
		}
	}()
	data, err := os.ReadFile(filepath.Join(dir, "account.json"))
	if err != nil {
		return
	}
	var f accountFile
	if json.Unmarshal(data, &f) != nil || f.Refresh == "" {
		return
	}
	if f.Mode != "live" { // mit einer Azure-App angemeldet: neu anmelden
		_ = os.Remove(filepath.Join(dir, "account.json"))
		return
	}
	enc, err := base64.StdEncoding.DecodeString(f.Refresh)
	if err != nil {
		return
	}
	plain, err := unprotectData(enc)
	if err != nil {
		return
	}
	a.name, a.uuid, a.refresh, a.mode = f.Name, f.UUID, string(plain), f.Mode
	// gespeicherten Minecraft-Token weiterverwenden (spart die Neuanmeldung bei jedem Start -> kein HTTP 429)
	if f.MC != "" && f.MCExp > time.Now().Add(10*time.Minute).Unix() {
		if b, err := base64.StdEncoding.DecodeString(f.MC); err == nil {
			if tok, err := unprotectData(b); err == nil {
				a.mcToken, a.mcExpires = string(tok), time.Unix(f.MCExp, 0)
			}
		}
	}
}

func (a *authState) saveAccountLocked() error {
	dir, err := authDir()
	if err != nil {
		return err
	}
	path := filepath.Join(dir, "account.json")
	if a.refresh == "" {
		if err := os.Remove(path); err != nil && !errors.Is(err, fs.ErrNotExist) {
			return err
		}
		return nil
	}
	enc, err := protectData([]byte(a.refresh))
	if err != nil {
		return err
	}
	f := accountFile{Name: a.name, UUID: a.uuid, Refresh: base64.StdEncoding.EncodeToString(enc), Mode: a.mode}
	if a.mcToken != "" && time.Until(a.mcExpires) > 10*time.Minute {
		if mc, err := protectData([]byte(a.mcToken)); err == nil {
			f.MC, f.MCExp = base64.StdEncoding.EncodeToString(mc), a.mcExpires.Unix()
		}
	}
	out, _ := json.MarshalIndent(f, "", "  ")
	return os.WriteFile(path, out, 0o600)
}

type accountBrief struct {
	Name   string `json:"name"`
	UUID   string `json:"uuid"`
	Active bool   `json:"active"`
}

type accountInfo struct {
	ClientIDSet bool           `json:"clientIdSet"`
	LoggedIn    bool           `json:"loggedIn"`
	Name        string         `json:"name"`
	UUID        string         `json:"uuid"`
	LoggingIn   bool           `json:"loggingIn"`
	Accounts    []accountBrief `json:"accounts"`
}

func (a *authState) info() accountInfo {
	a.mu.Lock()
	defer a.mu.Unlock()
	list := []accountBrief{}
	if a.refresh != "" {
		list = append(list, accountBrief{a.name, a.uuid, true})
	}
	for _, o := range a.others {
		list = append(list, accountBrief{o.Name, o.UUID, false})
	}
	return accountInfo{ClientIDSet: true, LoggedIn: a.refresh != "", Name: a.name, UUID: a.uuid, LoggingIn: a.loggingIn, Accounts: list}
}

// logout meldet das aktive Konto ab; ein weiteres gespeichertes Konto wird aktiv.
func (a *authState) logout() {
	a.mu.Lock()
	defer a.mu.Unlock()
	a.refresh, a.name, a.uuid, a.mcToken = "", "", "", ""
	for len(a.others) > 0 && a.refresh == "" {
		o := a.others[0]
		a.others = a.others[1:]
		if plain, err := decodeRefresh(o.Refresh); err == nil {
			a.name, a.uuid, a.refresh, a.mode = o.Name, o.UUID, plain, o.Mode
		}
	}
	_ = a.saveOthersLocked()
	_ = a.saveAccountLocked()
}

func decodeRefresh(s string) (string, error) {
	enc, err := base64.StdEncoding.DecodeString(s)
	if err != nil {
		return "", err
	}
	plain, err := unprotectData(enc)
	if err != nil {
		return "", err
	}
	return string(plain), nil
}

func encodeRefresh(plain string) (string, error) {
	enc, err := protectData([]byte(plain))
	if err != nil {
		return "", err
	}
	return base64.StdEncoding.EncodeToString(enc), nil
}

func (a *authState) saveOthersLocked() error {
	dir, err := authDir()
	if err != nil {
		return err
	}
	path := filepath.Join(dir, "accounts.json")
	if len(a.others) == 0 {
		if err := os.Remove(path); err != nil && !errors.Is(err, fs.ErrNotExist) {
			return err
		}
		return nil
	}
	out, _ := json.MarshalIndent(a.others, "", "  ")
	return os.WriteFile(path, out, 0o600)
}

// stashActiveLocked legt das aktive Konto zu den weiteren Konten (vor einem Wechsel).
func (a *authState) stashActiveLocked() {
	if a.refresh == "" || a.uuid == "" {
		return
	}
	enc, err := encodeRefresh(a.refresh)
	if err != nil {
		return
	}
	a.dropOtherLocked(a.uuid)
	a.others = append([]accountFile{{Name: a.name, UUID: a.uuid, Refresh: enc, Mode: a.mode}}, a.others...)
	if len(a.others) > 8 {
		a.others = a.others[:8]
	}
}

func (a *authState) dropOtherLocked(uuid string) {
	out := a.others[:0]
	for _, o := range a.others {
		if o.UUID != uuid {
			out = append(out, o)
		}
	}
	a.others = out
}

// switchTo macht ein gespeichertes Konto zum aktiven.
func (a *authState) switchTo(uuid string) error {
	a.mu.Lock()
	defer a.mu.Unlock()
	if uuid == a.uuid {
		return nil
	}
	for _, o := range a.others {
		if o.UUID != uuid {
			continue
		}
		plain, err := decodeRefresh(o.Refresh)
		if err != nil {
			return errors.New("Konto kann nicht entschluesselt werden - bitte neu anmelden")
		}
		a.stashActiveLocked()
		a.dropOtherLocked(uuid)
		a.name, a.uuid, a.refresh, a.mcToken, a.mode = o.Name, o.UUID, plain, "", o.Mode
		_ = a.saveOthersLocked()
		return a.saveAccountLocked()
	}
	return errors.New("Konto nicht gefunden")
}

// removeAccount entfernt ein Konto (aktiv oder gespeichert).
func (a *authState) removeAccount(uuid string) {
	a.mu.Lock()
	if uuid != a.uuid {
		a.dropOtherLocked(uuid)
		_ = a.saveOthersLocked()
		a.mu.Unlock()
		return
	}
	a.mu.Unlock()
	a.logout()
}

// ---------- HTTP-Helfer ----------

var authClient = &http.Client{Timeout: 30 * time.Second, CheckRedirect: secureRedirect}

func postForm(u string, form url.Values, out any) (int, error) {
	req, err := http.NewRequest(http.MethodPost, u, strings.NewReader(form.Encode()))
	if err != nil {
		return 0, err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.Header.Set("Accept", "application/json")
	req.Header.Set("User-Agent", userAgent)
	return doJSON(req, out)
}

func postJSON(u string, body any, out any) (int, error) {
	b, _ := json.Marshal(body)
	req, err := http.NewRequest(http.MethodPost, u, bytes.NewReader(b))
	if err != nil {
		return 0, err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json")
	req.Header.Set("User-Agent", userAgent)
	return doJSON(req, out)
}

func doJSON(req *http.Request, out any) (int, error) {
	resp, err := authClient.Do(req)
	if err != nil {
		return 0, err
	}
	defer resp.Body.Close()
	data, _ := io.ReadAll(io.LimitReader(resp.Body, 4<<20))
	if out != nil && len(data) > 0 {
		_ = json.Unmarshal(data, out)
	}
	return resp.StatusCode, nil
}

// ---------- Device-Code-Anmeldung ----------

type DeviceCode struct {
	DeviceCode      string `json:"device_code"`
	UserCode        string `json:"user_code"`
	VerificationURI string `json:"verification_uri"`
	ExpiresIn       int    `json:"expires_in"`
	Interval        int    `json:"interval"`
	Error           string `json:"error"`
	ErrorDesc       string `json:"error_description"`
}

// startDeviceLogin: Anmeldung per Code. Ohne eigene Azure-App wird die einfache
// Microsoft-Konto-Anmeldung (live) genutzt - es muss nichts eingerichtet werden.
func (a *authState) startDeviceLogin() (*DeviceCode, error) {
	a.mu.Lock()
	if a.loggingIn {
		a.mu.Unlock()
		return nil, errors.New("Anmeldung laeuft bereits")
	}
	a.loggingIn = true
	a.mu.Unlock()

	var dc DeviceCode
	code, err := postForm(liveDeviceURL, url.Values{"client_id": {liveClientID}, "scope": {liveScope}, "response_type": {"device_code"}}, &dc)
	if err != nil || code != 200 || dc.DeviceCode == "" {
		a.setLoggingIn(false)
		if err == nil {
			err = fmt.Errorf("Microsoft antwortet mit HTTP %d: %s %s", code, dc.Error, dc.ErrorDesc)
		}
		return nil, err
	}
	if dc.VerificationURI == "" {
		dc.VerificationURI = "https://www.microsoft.com/link"
	}
	go a.pollDevice(liveClientID, dc, "live")
	return &dc, nil
}

func tokenURLFor(mode string) string { return liveTokenURL }

func (a *authState) setLoggingIn(b bool) {
	a.mu.Lock()
	a.loggingIn = b
	a.mu.Unlock()
}

func (a *authState) pollDevice(cid string, dc DeviceCode, mode string) {
	defer a.setLoggingIn(false)
	interval := time.Duration(dc.Interval) * time.Second
	if interval < 2*time.Second {
		interval = 5 * time.Second
	}
	deadline := time.Now().Add(time.Duration(dc.ExpiresIn) * time.Second)
	if dc.ExpiresIn <= 0 {
		deadline = time.Now().Add(15 * time.Minute)
	}
	for time.Now().Before(deadline) {
		time.Sleep(interval)
		var tok struct {
			AccessToken  string `json:"access_token"`
			RefreshToken string `json:"refresh_token"`
			Error        string `json:"error"`
			ErrorDesc    string `json:"error_description"`
		}
		_, err := postForm(tokenURLFor(mode), url.Values{
			"grant_type": {"urn:ietf:params:oauth:grant-type:device_code"},
			"client_id":  {cid}, "device_code": {dc.DeviceCode},
		}, &tok)
		if err != nil {
			continue
		}
		switch tok.Error {
		case "":
			before := a.info()
			if err := a.finishLogin(tok.AccessToken, tok.RefreshToken, mode); err != nil {
				loginFailed(err.Error())
			} else {
				loginDone(before)
			}
			return
		case "authorization_pending":
		case "slow_down":
			interval += 5 * time.Second
		default:
			loginFailed(tok.Error + ": " + tok.ErrorDesc)
			return
		}
	}
	loginFailed("Der Code ist abgelaufen. Bitte erneut anmelden.")
}

// loginFailed meldet einen Anmeldefehler in der Oberflaeche und im Protokoll (Konsole).
func loginFailed(msg string) {
	ui.log("Anmeldung fehlgeschlagen: " + msg)
	ui.emit(event{Type: "account", OK: false, Text: msg})
}

// loginDone meldet eine erfolgreiche Anmeldung - und sagt es deutlich, wenn es dasselbe Konto wie vorher war.
func loginDone(before accountInfo) {
	now := auth.info()
	if before.LoggedIn && before.UUID == now.UUID {
		ui.emit(event{Type: "account", OK: true, Text: now.Name, Same: true})
		return
	}
	ui.emit(event{Type: "account", OK: true, Text: now.Name})
}

// finishLogin: MS-Token -> Xbox -> XSTS -> Minecraft; speichert Konto.
func (a *authState) finishLogin(msAccess, msRefresh, mode string) error {
	mcToken, expires, name, uuid, err := minecraftLogin(msAccess, mode)
	if err != nil {
		return err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.uuid != "" && a.uuid != uuid { // weiteres Konto hinzugefuegt: bisheriges merken
		a.stashActiveLocked()
	}
	a.dropOtherLocked(uuid)
	if msRefresh != "" {
		a.refresh = msRefresh
	}
	a.name, a.uuid, a.mcToken, a.mcExpires, a.mode = name, uuid, mcToken, expires, mode
	_ = a.saveOthersLocked()
	return a.saveAccountLocked()
}

func minecraftLogin(msAccess, mode string) (token string, expires time.Time, name, uuid string, err error) {
	var xbl struct {
		Token         string `json:"Token"`
		DisplayClaims struct {
			Xui []struct {
				Uhs string `json:"uhs"`
			} `json:"xui"`
		} `json:"DisplayClaims"`
	}
	tickets := []string{"d=" + msAccess}
	if mode == "live" { // Token von login.live.com: "t=" (aeltere Server nehmen ihn auch ohne Vorsatz)
		tickets = []string{"t=" + msAccess, msAccess}
	}
	var code int
	for _, ticket := range tickets {
		code, err = postJSON(xblURL, map[string]any{
			"Properties":   map[string]string{"AuthMethod": "RPS", "SiteName": "user.auth.xboxlive.com", "RpsTicket": ticket},
			"RelyingParty": "http://auth.xboxlive.com", "TokenType": "JWT",
		}, &xbl)
		if err != nil {
			return "", time.Time{}, "", "", err
		}
		if code == 200 && xbl.Token != "" {
			break
		}
	}
	if code != 200 || xbl.Token == "" {
		return "", time.Time{}, "", "", fmt.Errorf("Xbox-Live-Anmeldung fehlgeschlagen (HTTP %d)", code)
	}

	var xsts struct {
		Token         string `json:"Token"`
		XErr          int64  `json:"XErr"`
		DisplayClaims struct {
			Xui []struct {
				Uhs string `json:"uhs"`
			} `json:"xui"`
		} `json:"DisplayClaims"`
	}
	code, err = postJSON(xstsURL, map[string]any{
		"Properties":   map[string]any{"SandboxId": "RETAIL", "UserTokens": []string{xbl.Token}},
		"RelyingParty": "rp://api.minecraftservices.com/", "TokenType": "JWT",
	}, &xsts)
	if err != nil {
		return "", time.Time{}, "", "", err
	}
	if code != 200 {
		return "", time.Time{}, "", "", errors.New(xstsError(xsts.XErr, code))
	}
	if len(xsts.DisplayClaims.Xui) == 0 {
		return "", time.Time{}, "", "", errors.New("XSTS lieferte keine Benutzerdaten")
	}
	uhs := xsts.DisplayClaims.Xui[0].Uhs

	var mc struct {
		AccessToken string `json:"access_token"`
		ExpiresIn   int    `json:"expires_in"`
		Error       string `json:"error"`
		ErrorMsg    string `json:"errorMessage"`
	}
	code, err = postJSON(mcLoginURL, map[string]string{"identityToken": "XBL3.0 x=" + uhs + ";" + xsts.Token}, &mc)
	if err != nil {
		return "", time.Time{}, "", "", err
	}
	if code != 200 || mc.AccessToken == "" {
		if code == 403 {
			return "", time.Time{}, "", "", errors.New("Minecraft Services lehnt die Azure-App ab (HTTP 403, \"Invalid app registration\"). Die App muss bei Mojang freigeschaltet sein: https://aka.ms/AppRegInfo")
		}
		return "", time.Time{}, "", "", fmt.Errorf("Minecraft-Anmeldung fehlgeschlagen (HTTP %d) %s %s", code, mc.Error, mc.ErrorMsg)
	}

	req, _ := http.NewRequest(http.MethodGet, mcProfURL, nil)
	req.Header.Set("Authorization", "Bearer "+mc.AccessToken)
	req.Header.Set("User-Agent", userAgent)
	var prof struct {
		ID   string `json:"id"`
		Name string `json:"name"`
	}
	code, err = doJSON(req, &prof)
	if err != nil {
		return "", time.Time{}, "", "", err
	}
	if code == 404 {
		return "", time.Time{}, "", "", errors.New("Dieses Microsoft-Konto besitzt kein Minecraft: Java Edition")
	}
	if code != 200 || prof.ID == "" {
		return "", time.Time{}, "", "", fmt.Errorf("Minecraft-Profil nicht abrufbar (HTTP %d)", code)
	}
	exp := time.Now().Add(time.Duration(mc.ExpiresIn) * time.Second)
	if mc.ExpiresIn <= 0 {
		exp = time.Now().Add(20 * time.Hour)
	}
	return mc.AccessToken, exp, prof.Name, prof.ID, nil
}

func xstsError(x int64, code int) string {
	switch x {
	case 2148916233:
		return "Dieses Microsoft-Konto hat kein Xbox-Konto. Erstelle eines auf xbox.com."
	case 2148916235:
		return "Xbox Live ist in deinem Land nicht verfuegbar."
	case 2148916236, 2148916237:
		return "Das Konto braucht eine Altersverifizierung bei Xbox."
	case 2148916238:
		return "Kinderkonto: Ein Erwachsener muss das Konto zu einer Xbox-Familie hinzufuegen."
	}
	return fmt.Sprintf("Xbox-Autorisierung fehlgeschlagen (HTTP %d, XErr %d)", code, x)
}

// session liefert einen gueltigen Minecraft-Token (erneuert ihn bei Bedarf).
type session struct{ Name, UUID, Token string }

func (a *authState) session() (session, error) {
	a.mu.Lock()
	cid, refresh, mode := liveClientID, a.refresh, a.mode
	if refresh == "" || cid == "" {
		a.mu.Unlock()
		return session{}, errors.New("Nicht angemeldet. Bitte zuerst mit Microsoft anmelden.")
	}
	if a.mcToken != "" && time.Until(a.mcExpires) > 5*time.Minute {
		s := session{a.name, a.uuid, a.mcToken}
		a.mu.Unlock()
		return s, nil
	}
	a.mu.Unlock()

	// Nur eine Erneuerung gleichzeitig; wer wartet, bekommt danach den frischen Token.
	a.renew.Lock()
	defer a.renew.Unlock()
	a.mu.Lock()
	if a.mcToken != "" && time.Until(a.mcExpires) > 5*time.Minute {
		s := session{a.name, a.uuid, a.mcToken}
		a.mu.Unlock()
		return s, nil
	}
	if time.Now().Before(a.coolUntil) {
		err := a.coolErr
		a.mu.Unlock()
		return session{}, err
	}
	refresh, mode = a.refresh, a.mode
	a.mu.Unlock()

	var tok struct {
		AccessToken  string `json:"access_token"`
		RefreshToken string `json:"refresh_token"`
		Error        string `json:"error"`
		ErrorDesc    string `json:"error_description"`
	}
	scope := liveScope
	code, err := postForm(tokenURLFor(mode), url.Values{
		"grant_type": {"refresh_token"}, "client_id": {cid}, "refresh_token": {refresh}, "scope": {scope},
	}, &tok)
	if err != nil {
		return session{}, fmt.Errorf("Anmeldung konnte nicht erneuert werden (Internet?): %w", err)
	}
	if code != 200 || tok.AccessToken == "" {
		return session{}, fmt.Errorf("Anmeldung abgelaufen - bitte neu anmelden (%s)", tok.Error)
	}
	if err := a.finishLogin(tok.AccessToken, tok.RefreshToken, mode); err != nil {
		if strings.Contains(err.Error(), "HTTP 429") {
			// Mojang drosselt: 2 Minuten Ruhe, damit wir die Sperre nicht verlaengern
			err = errors.New("Minecraft meldet zu viele Anmeldungen - bitte in ein paar Minuten nochmal versuchen")
			a.mu.Lock()
			a.coolUntil, a.coolErr = time.Now().Add(2*time.Minute), err
			a.mu.Unlock()
		}
		return session{}, err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	return session{a.name, a.uuid, a.mcToken}, nil
}
