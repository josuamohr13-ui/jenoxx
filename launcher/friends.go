package main

import (
	"crypto"
	"crypto/rand"
	"crypto/rsa"
	"crypto/sha256"
	"crypto/x509"
	"encoding/base64"
	"encoding/pem"
	"errors"
	"net/http"
	"net/url"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Freunde im Launcher: die Oberflaeche verbindet sich selbst per WebSocket mit dem JenoXx-Freunde-Server.
// Fuer die Anmeldung ("AUTH_KEY", siehe friend-server/src/auth.js) braucht es das von Mojang ausgestellte
// Spieler-Schluesselpaar - das holt und benutzt nur der Launcher; der private Schluessel verlaesst ihn nie.

const defaultFriendHost = "client.jenoxx-client.workers.dev"

var (
	certURL        = "https://api.minecraftservices.com/player/certificates"
	sessionProfURL = "https://sessionserver.mojang.com/session/minecraft/profile/"
)

type playerCert struct {
	key     *rsa.PrivateKey
	pubDER  []byte
	sigV2   string
	expires time.Time
	uuid    string
	texVal  string
	texSig  string
	texAt   time.Time
}

var certCache = struct {
	sync.Mutex
	c *playerCert
}{}

// friendHost: Server der Freunde (gleicher wie die Update-Adresse, sonst der JenoXx-Standard).
func friendHost() string {
	if u, err := url.Parse(serverURL(updateURL(), onTestServer())); err == nil && u.Host != "" {
		return u.Host
	}
	return defaultFriendHost
}

func (s *server) friendsInfo(w http.ResponseWriter, r *http.Request) {
	info := auth.info()
	writeJSON(w, 200, map[string]any{"ws": "wss://" + friendHost() + "/friends", "name": info.Name, "uuid": info.UUID, "loggedIn": info.LoggedIn})
}

// fetchCert holt das Spieler-Zertifikat (gilt etwa 48 Stunden) fuer das aktive Konto.
func fetchCert(sess session) (*playerCert, error) {
	certCache.Lock()
	c := certCache.c
	certCache.Unlock()
	if c != nil && c.uuid == sess.UUID && time.Until(c.expires) > time.Hour {
		return c, nil
	}
	req, _ := http.NewRequest(http.MethodPost, certURL, strings.NewReader(""))
	req.Header.Set("Authorization", "Bearer "+sess.Token)
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("User-Agent", userAgent)
	var out struct {
		KeyPair struct {
			PrivateKey string `json:"privateKey"`
			PublicKey  string `json:"publicKey"`
		} `json:"keyPair"`
		PublicKeySignatureV2 string `json:"publicKeySignatureV2"`
		ExpiresAt            string `json:"expiresAt"`
	}
	code, err := doJSON(req, &out)
	if err != nil {
		return nil, err
	}
	if code != 200 || out.KeyPair.PrivateKey == "" {
		return nil, errors.New("Mojang hat kein Spieler-Zertifikat ausgestellt (HTTP " + strconv.Itoa(code) + ")")
	}
	privBlock, _ := pem.Decode([]byte(out.KeyPair.PrivateKey))
	pubBlock, _ := pem.Decode([]byte(out.KeyPair.PublicKey))
	if privBlock == nil || pubBlock == nil {
		return nil, errors.New("Zertifikat unlesbar")
	}
	var key *rsa.PrivateKey
	if k, err := x509.ParsePKCS8PrivateKey(privBlock.Bytes); err == nil {
		key, _ = k.(*rsa.PrivateKey)
	} else if k, err := x509.ParsePKCS1PrivateKey(privBlock.Bytes); err == nil {
		key = k
	}
	if key == nil {
		return nil, errors.New("Schluessel unlesbar")
	}
	exp, err := time.Parse(time.RFC3339Nano, out.ExpiresAt)
	if err != nil {
		exp = time.Now().Add(24 * time.Hour)
	}
	c = &playerCert{key: key, pubDER: pubBlock.Bytes, sigV2: out.PublicKeySignatureV2, expires: exp, uuid: sess.UUID}
	certCache.Lock()
	certCache.c = c
	certCache.Unlock()
	return c, nil
}

// signedTextures holt die von Mojang signierten Profil-Daten (Name + UUID).
func signedTextures(c *playerCert) error {
	if c.texVal != "" && time.Since(c.texAt) < 6*time.Hour {
		return nil
	}
	req, _ := http.NewRequest(http.MethodGet, sessionProfURL+c.uuid+"?unsigned=false", nil)
	req.Header.Set("User-Agent", userAgent)
	var prof struct {
		Properties []struct {
			Name      string `json:"name"`
			Value     string `json:"value"`
			Signature string `json:"signature"`
		} `json:"properties"`
	}
	code, err := doJSON(req, &prof)
	if err != nil {
		return err
	}
	if code != 200 {
		return errors.New("Profil von Mojang nicht erhalten (HTTP " + strconv.Itoa(code) + ")")
	}
	for _, p := range prof.Properties {
		if p.Name == "textures" && p.Signature != "" {
			c.texVal, c.texSig, c.texAt = p.Value, p.Signature, time.Now()
			return nil
		}
	}
	return errors.New("Profil ohne Signatur")
}

// friendsAuth beantwortet die Challenge des Freunde-Servers: {challenge} -> Felder der AUTH_KEY-Nachricht.
func (s *server) friendsAuth(w http.ResponseWriter, r *http.Request) {
	var b struct {
		Challenge string `json:"challenge"`
	}
	if err := decode(r, &b); err != nil || b.Challenge == "" || len(b.Challenge) > 64 {
		fail(w, 400, errors.New("Challenge fehlt"))
		return
	}
	fields, code, err := authFields(b.Challenge)
	if err != nil {
		fail(w, code, err)
		return
	}
	writeJSON(w, 200, map[string]any{"fields": fields})
}

// authFields signiert eine Challenge mit dem Spieler-Schluessel des aktiven Kontos (Felder der AUTH_KEY-Nachricht).
// Auch der Cloud-Sync meldet sich so an (cloud.go). code: HTTP-Status fuer Fehler.
func authFields(challenge string) ([]string, int, error) {
	sess, err := auth.session()
	if err != nil {
		return nil, 401, err
	}
	c, err := fetchCert(sess)
	if err != nil {
		return nil, 502, err
	}
	if err := signedTextures(c); err != nil {
		return nil, 502, err
	}
	sum := sha256.Sum256([]byte("JenoXx-Friends:" + challenge))
	sig, err := rsa.SignPKCS1v15(rand.Reader, c.key, crypto.SHA256, sum[:])
	if err != nil {
		return nil, 500, err
	}
	enc := base64.StdEncoding
	return []string{"AUTH_KEY", sess.UUID, enc.EncodeToString(c.pubDER),
		strconv.FormatInt(c.expires.UnixMilli(), 10), c.sigV2, enc.EncodeToString(sig), c.texVal, c.texSig}, 0, nil
}
