package main

import (
	"errors"
	"fmt"
	"net/url"
	"sync"
	"time"
)

// Mehrere Konten gleichzeitig: ein Profil kann mit einem zweiten Konto noch einmal gestartet werden,
// ohne das aktive Konto zu wechseln. Dafuer braucht es eine Sitzung fuer ein gespeichertes (nicht aktives) Konto.

var otherTokens = struct {
	sync.Mutex
	m map[string]session // uuid -> Sitzung
	e map[string]time.Time
}{m: map[string]session{}, e: map[string]time.Time{}}

// sessionFor liefert eine Minecraft-Sitzung fuer das Konto uuid ("" = aktives Konto).
func (a *authState) sessionFor(uuid string) (session, error) {
	a.mu.Lock()
	active := a.uuid
	var other *accountFile
	for i := range a.others {
		if a.others[i].UUID == uuid {
			o := a.others[i]
			other = &o
		}
	}
	a.mu.Unlock()
	if uuid == "" || uuid == active {
		return a.session()
	}
	if other == nil {
		return session{}, errors.New("Konto nicht gefunden")
	}
	otherTokens.Lock()
	if s, ok := otherTokens.m[uuid]; ok && time.Until(otherTokens.e[uuid]) > 5*time.Minute {
		otherTokens.Unlock()
		return s, nil
	}
	otherTokens.Unlock()
	refresh, err := decodeRefresh(other.Refresh)
	if err != nil {
		return session{}, errors.New("Konto kann nicht entschluesselt werden - bitte neu anmelden")
	}
	var tok struct {
		AccessToken  string `json:"access_token"`
		RefreshToken string `json:"refresh_token"`
		Error        string `json:"error"`
	}
	code, err := postForm(tokenURLFor(other.Mode), url.Values{
		"grant_type": {"refresh_token"}, "client_id": {liveClientID}, "refresh_token": {refresh}, "scope": {liveScope},
	}, &tok)
	if err != nil {
		return session{}, fmt.Errorf("Anmeldung konnte nicht erneuert werden (Internet?): %w", err)
	}
	if code != 200 || tok.AccessToken == "" {
		return session{}, fmt.Errorf("Anmeldung von %s abgelaufen - bitte dieses Konto neu anmelden (%s)", other.Name, tok.Error)
	}
	mcToken, expires, name, id, err := minecraftLogin(tok.AccessToken, other.Mode)
	if err != nil {
		return session{}, err
	}
	// neues Refresh-Token merken (das alte wird von Microsoft ungueltig)
	if tok.RefreshToken != "" {
		if enc, err := encodeRefresh(tok.RefreshToken); err == nil {
			a.mu.Lock()
			for i := range a.others {
				if a.others[i].UUID == uuid {
					a.others[i].Refresh = enc
					a.others[i].Name = name
				}
			}
			_ = a.saveOthersLocked()
			a.mu.Unlock()
		}
	}
	s := session{name, id, mcToken}
	otherTokens.Lock()
	otherTokens.m[uuid] = s
	otherTokens.e[uuid] = expires
	otherTokens.Unlock()
	return s, nil
}
