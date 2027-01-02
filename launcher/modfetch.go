package main

import (
	"crypto/sha1"
	"crypto/sha256"
	"crypto/tls"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Schnelle Mod-Downloads: grosse Dateien kommen in mehreren Teilen gleichzeitig, und jede Datei landet zuerst in einem
// Zwischenspeicher. Was schon einmal geholt wurde (anderes Profil, vorab geladenes Update), ist sofort da.

const (
	modChunk    = int64(256 << 10)
	modMaxSize  = 300 << 20
	modCacheMax = 700 << 20
)

// cdnClient: eigene Verbindungen statt einer gemeinsamen, sonst bringt das Aufteilen nichts.
var cdnClient = &http.Client{
	CheckRedirect: secureRedirect,
	Transport: &http.Transport{
		Proxy:                 http.ProxyFromEnvironment,
		ResponseHeaderTimeout: 30 * time.Second,
		TLSHandshakeTimeout:   15 * time.Second,
		MaxIdleConnsPerHost:   20,
		IdleConnTimeout:       90 * time.Second,
		TLSNextProto:          map[string]func(string, *tls.Conn) http.RoundTripper{},
	},
}

var (
	modLocks sync.Map                  // Adresse -> *sync.Mutex: dieselbe Datei nie zweimal gleichzeitig
	modSlots = make(chan struct{}, 20) // so viele Verbindungen hoechstens
)

func modrinthFile(raw string) bool {
	u, err := url.Parse(raw)
	return err == nil && u.Scheme == "https" && u.Hostname() == "cdn.modrinth.com"
}

func modCacheFile(raw string) (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	dir := filepath.Join(wd, "modfiles")
	s := sha256.Sum256([]byte(raw))
	return filepath.Join(dir, hex.EncodeToString(s[:16])), os.MkdirAll(dir, 0o755)
}

// cachedMod holt die Datei in den Zwischenspeicher, falls sie dort noch fehlt, und nennt ihren Platz.
func cachedMod(raw, sum string) (string, error) {
	l, _ := modLocks.LoadOrStore(raw, &sync.Mutex{})
	l.(*sync.Mutex).Lock()
	defer l.(*sync.Mutex).Unlock()
	file, err := modCacheFile(raw)
	if err != nil {
		return "", err
	}
	if checkMod(file, sum) == nil {
		now := time.Now()
		_ = os.Chtimes(file, now, now) // zuletzt benutzt
		return file, nil
	}
	tmp := file + ".part"
	defer os.Remove(tmp)
	for attempt := 1; ; attempt++ {
		if err = getParts(raw, tmp, attempt > 1); err == nil {
			err = checkMod(tmp, sum)
		}
		if err == nil {
			return file, os.Rename(tmp, file)
		}
		if attempt == 3 || strings.Contains(err.Error(), "HTTP 4") {
			return "", err
		}
		time.Sleep(time.Duration(attempt) * time.Second)
	}
}

func checkMod(file, sum string) error {
	f, err := os.Open(file)
	if err != nil {
		return err
	}
	defer f.Close()
	head := make([]byte, 2)
	if _, err := io.ReadFull(f, head); err != nil || string(head) != "PK" {
		return errors.New("Datei ist keine gueltige Mod")
	}
	if sum == "" {
		return nil
	}
	h := sha1.New()
	h.Write(head)
	if _, err := io.Copy(h, f); err != nil {
		return err
	}
	if !strings.EqualFold(hex.EncodeToString(h.Sum(nil)), sum) {
		return errors.New("Pruefsumme stimmt nicht")
	}
	return nil
}

// getParts laedt den Anfang und, wenn der Server die Groesse nennt, den Rest in Teilen gleichzeitig.
func getParts(raw, dest string, whole bool) error {
	f, err := os.Create(dest)
	if err != nil {
		return err
	}
	defer f.Close()
	to := modChunk - 1
	if whole { // zweiter Versuch: ganz normal am Stueck
		to = -1
	}
	total, err := getRange(raw, f, 0, to)
	if err != nil || total <= modChunk || whole {
		return err
	}
	step := max(modChunk, min(total/64, 4<<20))
	var (
		wg    sync.WaitGroup
		mu    sync.Mutex
		first error
	)
	for at := int64(modChunk); at < total; at += step {
		wg.Add(1)
		go func(at int64) {
			defer wg.Done()
			if _, err := partAgain(raw, f, at, min(at+step, total)-1); err != nil {
				mu.Lock()
				if first == nil {
					first = err
				}
				mu.Unlock()
			}
		}(at)
	}
	wg.Wait()
	return first
}

func partAgain(raw string, f *os.File, from, to int64) (n int64, err error) {
	for attempt := 1; attempt <= 3; attempt++ {
		if n, err = getRange(raw, f, from, to); err == nil {
			return n, nil
		}
		time.Sleep(time.Duration(attempt) * 500 * time.Millisecond)
	}
	return n, err
}

// getRange schreibt einen Teil an seine Stelle. Ergebnis: Groesse der ganzen Datei (0 = es kam schon alles).
func getRange(raw string, f *os.File, from, to int64) (int64, error) {
	modSlots <- struct{}{}
	defer func() { <-modSlots }()
	req, err := http.NewRequest(http.MethodGet, raw, nil)
	if err != nil {
		return 0, err
	}
	req.Header.Set("User-Agent", userAgent)
	if to >= 0 {
		req.Header.Set("Range", fmt.Sprintf("bytes=%d-%d", from, to))
	}
	resp, err := cdnClient.Do(req)
	if err != nil {
		return 0, err
	}
	defer resp.Body.Close()
	if resp.StatusCode == http.StatusOK && from == 0 { // Server kann keine Teile: alles auf einmal
		n, err := io.Copy(io.NewOffsetWriter(f, 0), io.LimitReader(resp.Body, modMaxSize+1))
		if err == nil && n > modMaxSize {
			err = errors.New("Datei ist zu gross")
		}
		return 0, err
	}
	if resp.StatusCode != http.StatusPartialContent {
		return 0, fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	cr := resp.Header.Get("Content-Range")
	total, err := strconv.ParseInt(cr[strings.LastIndex(cr, "/")+1:], 10, 64)
	if err != nil || total <= 0 || total > modMaxSize || !strings.HasPrefix(cr, fmt.Sprintf("bytes %d-", from)) {
		return 0, errors.New("unerwartete Antwort")
	}
	want := min(to, total-1) - from + 1
	n, err := io.Copy(io.NewOffsetWriter(f, from), io.LimitReader(resp.Body, want))
	if err == nil && n != want {
		err = io.ErrUnexpectedEOF
	}
	return total, err
}

// fetchMod legt eine Mod-Datei von Modrinth nach dest.
func fetchMod(raw, dest, sum string) error {
	src, err := cachedMod(raw, sum)
	if err != nil {
		return err
	}
	// Zwei Mods koennen dieselbe Abhaengigkeit gleichzeitig wollen: nacheinander schreiben
	l, _ := modLocks.LoadOrStore(dest, &sync.Mutex{})
	l.(*sync.Mutex).Lock()
	defer l.(*sync.Mutex).Unlock()
	if sum != "" && checkMod(dest, sum) == nil {
		return nil
	}
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	tmp := dest + ".part"
	out, err := os.Create(tmp)
	if err != nil {
		return err
	}
	_, err = io.Copy(out, in)
	if e := out.Close(); err == nil {
		err = e
	}
	if err == nil {
		err = os.Rename(tmp, dest)
	}
	if err != nil {
		os.Remove(tmp)
	}
	return err
}

type modWish struct {
	URL  string `json:"url"`
	SHA1 string `json:"sha1"`
}

// prefetchMods laedt Dateien im Hintergrund vor, damit ein Klick auf "Installieren" oder "Aktualisieren" sofort fertig ist.
func prefetchMods(list []modWish) {
	var wg sync.WaitGroup
	ch := make(chan struct{}, 4)
	for _, m := range list {
		if !modrinthFile(m.URL) {
			continue
		}
		wg.Add(1)
		ch <- struct{}{}
		go func() {
			defer func() { <-ch; wg.Done() }()
			_, _ = cachedMod(m.URL, m.SHA1)
		}()
	}
	wg.Wait()
	trimModCache()
}

// trimModCache loescht, was am laengsten nicht gebraucht wurde.
func trimModCache() {
	wd, err := workDir()
	if err != nil {
		return
	}
	dir := filepath.Join(wd, "modfiles")
	entries, _ := os.ReadDir(dir)
	var all []os.FileInfo
	var sum int64
	for _, e := range entries {
		if i, err := e.Info(); err == nil && !e.IsDir() && !strings.HasSuffix(e.Name(), ".part") {
			all = append(all, i)
			sum += i.Size()
		}
	}
	sort.Slice(all, func(a, b int) bool { return all[a].ModTime().Before(all[b].ModTime()) })
	for _, i := range all {
		if sum <= modCacheMax {
			return
		}
		if os.Remove(filepath.Join(dir, i.Name())) == nil {
			sum -= i.Size()
		}
	}
}

// latestMods fragt die neuesten Versionen vieler Mods gleichzeitig ab und merkt sich die Antworten.
type latestMods struct {
	mc   string
	mu   sync.Mutex
	have map[string]*latestAnswer
}

type latestAnswer struct {
	once sync.Once
	v    *bundledVersion
	err  error
}

func newLatestMods(mc string) *latestMods {
	return &latestMods{mc: mc, have: map[string]*latestAnswer{}}
}

func (l *latestMods) get(project string) (*bundledVersion, error) {
	l.mu.Lock()
	a := l.have[project]
	if a == nil {
		a = &latestAnswer{}
		l.have[project] = a
	}
	l.mu.Unlock()
	a.once.Do(func() { a.v, a.err = latestModrinthVersion(project, l.mc) })
	return a.v, a.err
}

// ahead holt Versionen und Dateien samt Abhaengigkeiten vorab. Fehler sind egal, die meldet spaeter der normale Weg.
func (l *latestMods) ahead(projects []string, there func(bundledFile) bool) {
	var wg sync.WaitGroup
	var mu sync.Mutex
	seen := map[string]bool{fabricAPIID: true}
	slots := make(chan struct{}, 8)
	var load func(string)
	load = func(project string) {
		mu.Lock()
		known := seen[project]
		seen[project] = true
		mu.Unlock()
		if known {
			return
		}
		wg.Add(1)
		go func() {
			defer wg.Done()
			slots <- struct{}{}
			defer func() { <-slots }()
			v, err := l.get(project)
			if err != nil || v == nil || len(v.Files) == 0 {
				return
			}
			for _, d := range v.Dependencies {
				if d.Type == "required" && d.ProjectID != "" {
					load(d.ProjectID)
				}
			}
			if f := v.main(); modrinthFile(f.URL) && !there(f) {
				_, _ = cachedMod(f.URL, f.Hashes["sha1"])
			}
		}()
	}
	for _, p := range projects {
		load(p)
	}
	wg.Wait()
}
