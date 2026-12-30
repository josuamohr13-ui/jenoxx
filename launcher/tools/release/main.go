// Release-Werkzeug fuer den JenoXx Launcher. Wird von GitHub Actions aufgerufen
// (.github/workflows/release.yml) - von Hand braucht man es normalerweise nicht.
//
//	go run ./tools/release prepare <seiten-url>
//	    schreibt update_url.txt und update_pubkey.txt (vor dem Bauen der EXE)
//	go run ./tools/release publish <ausgabe> <seiten-url> <version> <notizen> <launcher.exe> <jar-ordner>
//	    legt <ausgabe>/<kanal>/ mit update.json, EXE und allen Mod-Jars an
//	go run ./tools/release keygen
//	    erzeugt (optional) einen Signatur-Schluessel fuer das GitHub-Secret JENOXX_UPDATE_KEY
//
// News, Hinweis und Server stehen in ../release-config.json.
// Mit gesetztem JENOXX_UPDATE_KEY (Base64-Seed) wird die update.json zusaetzlich signiert.
package main

import (
	"crypto/ed25519"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"time"
)

type newsItem struct {
	Title string `json:"title"`
	Date  string `json:"date,omitempty"`
	Tag   string `json:"tag,omitempty"`
	Text  string `json:"text"`
	Link  string `json:"link,omitempty"`
	TitleEN string `json:"titleEn,omitempty"` // fuer alle anderen Sprachen als Deutsch
	TextEN string `json:"textEn,omitempty"`
	Image string `json:"image,omitempty"` // Dateiname in launcher/ui/news
}

type serverItem struct {
	Name    string `json:"name"`
	Address string `json:"address"`
	Text    string `json:"text,omitempty"`
	MC      string `json:"mc,omitempty"`
}

type config struct {
	Channel       string       `json:"channel"` // beta | stable
	Message       string       `json:"message"`
	LauncherNotes string       `json:"launcherNotes"` // nur falls die Commit-Nachricht leer ist
	News          []newsItem   `json:"news"`
	Servers       []serverItem `json:"servers"`
}

type modRelease struct {
	Version string `json:"version"`
	URL     string `json:"url"`
	SHA256  string `json:"sha256"`
	Size    int64  `json:"size,omitempty"`
}

// systemFile: Launcher fuer Linux oder Mac ("linux-amd64", "darwin-arm64", "darwin-amd64").
type systemFile struct {
	URL     string `json:"url"`
	SHA256  string `json:"sha256"`
	Size    int64  `json:"size,omitempty"`
	Version string `json:"version,omitempty"` // nur bei older
}

type manifest struct {
	Format   int    `json:"format"`
	Channel  string `json:"channel"`
	Message  string `json:"message,omitempty"`
	Launcher struct {
		Version string `json:"version"`
		URL     string `json:"url"`
		SHA256  string `json:"sha256"`
		Size    int64  `json:"size,omitempty"`
		Notes   string `json:"notes,omitempty"`
		Systems map[string]systemFile `json:"systems,omitempty"`
		// Letzte Datei eines Systems, das dieses Mal nicht gebaut wurde (ci/older-systems.js); nur zum Herunterladen
		Older map[string]systemFile `json:"older,omitempty"`
	} `json:"launcher"`
	Mods    map[string]modRelease `json:"mods"`
	News    []newsItem            `json:"news"`
	Servers []serverItem          `json:"servers"`
	Built   string                `json:"built"`
}

// Ordner: launcher/ (hier laeuft go run), daneben release-config.json
var (
	launcherDir = "."
	rootDir     = ".."
)

func main() {
	var err error
	args := os.Args[1:]
	switch {
	case len(args) == 2 && args[0] == "prepare":
		err = prepare(args[1])
	case len(args) == 7 && args[0] == "publish":
		err = publish(args[1], args[2], args[3], args[4], args[5], args[6])
	case len(args) == 1 && args[0] == "keygen":
		err = keygen()
	default:
		fmt.Println("Benutzung: prepare <url> | publish <ausgabe> <url> <version> <notizen> <exe> <jar-ordner> | keygen")
		os.Exit(2)
	}
	if err != nil {
		fmt.Fprintln(os.Stderr, "FEHLER:", err)
		os.Exit(1)
	}
}

func loadConfig() (config, error) {
	var c config
	b, err := os.ReadFile(filepath.Join(rootDir, "release-config.json"))
	if err != nil && !errors.Is(err, os.ErrNotExist) {
		return c, err
	}
	if err == nil {
		if err := json.Unmarshal(b, &c); err != nil {
			return c, fmt.Errorf("release-config.json ist kein gueltiges JSON: %w", err)
		}
	}
	if c.Channel != "stable" {
		c.Channel = "beta"
	}
	if c.News == nil {
		c.News = []newsItem{}
	}
	if c.Servers == nil {
		c.Servers = []serverItem{}
	}
	return c, nil
}

// signingKey liest den optionalen Schluessel aus JENOXX_UPDATE_KEY (nil = nicht signieren).
func signingKey() (ed25519.PrivateKey, error) {
	s := strings.TrimSpace(os.Getenv("JENOXX_UPDATE_KEY"))
	if s == "" {
		return nil, nil
	}
	seed, err := base64.StdEncoding.DecodeString(s)
	if err != nil || len(seed) != ed25519.SeedSize {
		return nil, errors.New("JENOXX_UPDATE_KEY ist kein gueltiger Schluessel (mit 'keygen' erzeugen)")
	}
	return ed25519.NewKeyFromSeed(seed), nil
}

func siteBase(site string) (string, error) {
	site = strings.TrimRight(strings.TrimSpace(site), "/")
	if !strings.HasPrefix(site, "https://") {
		return "", errors.New("Seiten-Adresse muss mit https:// beginnen: " + site)
	}
	return site + "/", nil
}

func prepare(site string) error {
	base, err := siteBase(site)
	if err != nil {
		return err
	}
	key, err := signingKey()
	if err != nil {
		return err
	}
	pub := ""
	if key != nil {
		pub = base64.StdEncoding.EncodeToString(key.Public().(ed25519.PublicKey))
	}
	if err := os.WriteFile(filepath.Join(launcherDir, "update_pubkey.txt"), []byte(pub+"\n"), 0o644); err != nil {
		return err
	}
	fmt.Println("Update-Adresse:", base+"{channel}/update.json", map[bool]string{true: "(signiert)", false: "(ohne Signatur)"}[key != nil])
	return os.WriteFile(filepath.Join(launcherDir, "update_url.txt"), []byte(base+"{channel}/update.json\n"), 0o644)
}

var reSystem = regexp.MustCompile(`^(linux-amd64|darwin-arm64|darwin-amd64)\.(tar\.gz|zip|AppImage|dmg)$`)

// systemKey: AppImage und DMG sind zum Herunterladen, tar.gz und zip nimmt auch das Selbst-Update.
func systemKey(system, ext string) string {
	if ext == "AppImage" || ext == "dmg" {
		return system + "-" + strings.ToLower(ext)
	}
	return system
}

var reOlder = regexp.MustCompile(`^JenoXxClient-(.+)-(linux-amd64|darwin-arm64|darwin-amd64)\.(tar\.gz|zip|AppImage|dmg)$`)

var reJar = regexp.MustCompile(`^jenoxx-client-(\d+\.\d+(?:\.\d+)?)\.jar$`)

func publish(outDir, site, version, notes, exe, jarDir string) error {
	base, err := siteBase(site)
	if err != nil {
		return err
	}
	c, err := loadConfig()
	if err != nil {
		return err
	}
	key, err := signingKey()
	if err != nil {
		return err
	}
	out := filepath.Join(outDir, c.Channel)
	if err := os.MkdirAll(out, 0o755); err != nil {
		return err
	}
	chBase := base + c.Channel + "/"

	var m manifest
	m.Format, m.Channel, m.Message, m.News, m.Servers = 1, c.Channel, c.Message, c.News, c.Servers
	m.Built = time.Now().UTC().Format(time.RFC3339)
	m.Mods = map[string]modRelease{}

	// Launcher: versionierte Datei fuer das Update + feste Datei fuer Download-Links
	exeName := "JenoXxClient-" + version + ".exe"
	for _, n := range []string{exeName, "JenoXxClient.exe"} {
		if err := copyFile(exe, filepath.Join(out, n)); err != nil {
			return fmt.Errorf("EXE kopieren: %w", err)
		}
	}
	sum, size, err := fileInfo(exe)
	if err != nil {
		return err
	}
	notes = strings.TrimSpace(notes)
	if notes == "" {
		notes = c.LauncherNotes
	}
	m.Launcher.Version, m.Launcher.URL, m.Launcher.SHA256, m.Launcher.Size, m.Launcher.Notes = version, chBase+exeName, sum, size, notes

	// Linux und Mac liegen neben der EXE in systems/
	systems, _ := os.ReadDir(filepath.Join(filepath.Dir(exe), "systems"))
	for _, e := range systems {
		g := reSystem.FindStringSubmatch(e.Name())
		if g == nil {
			continue
		}
		path := filepath.Join(filepath.Dir(exe), "systems", e.Name())
		s, sz, err := fileInfo(path)
		if err != nil {
			return err
		}
		if sz > 25<<20 {
			return fmt.Errorf("%s ist zu gross fuer Cloudflare (hoechstens 25 MiB)", e.Name())
		}
		name := "JenoXxClient-" + version + "-" + e.Name()
		for _, n := range []string{name, "JenoXxClient-" + e.Name()} {
			if err := copyFile(path, filepath.Join(out, n)); err != nil {
				return err
			}
		}
		if m.Launcher.Systems == nil {
			m.Launcher.Systems = map[string]systemFile{}
		}
		m.Launcher.Systems[systemKey(g[1], g[2])] = systemFile{URL: chBase + name, SHA256: s, Size: sz}
	}
	older, _ := os.ReadDir(filepath.Join(filepath.Dir(exe), "older"))
	for _, e := range older {
		g := reOlder.FindStringSubmatch(e.Name())
		if g == nil || m.Launcher.Systems[systemKey(g[2], g[3])].URL != "" {
			continue
		}
		path := filepath.Join(filepath.Dir(exe), "older", e.Name())
		s, sz, err := fileInfo(path)
		if err != nil {
			return err
		}
		if err := copyFile(path, filepath.Join(out, e.Name())); err != nil {
			return err
		}
		if m.Launcher.Older == nil {
			m.Launcher.Older = map[string]systemFile{}
		}
		m.Launcher.Older[systemKey(g[2], g[3])] = systemFile{URL: chBase + e.Name(), SHA256: s, Size: sz, Version: g[1]}
	}

	entries, err := os.ReadDir(jarDir)
	if err != nil {
		return err
	}
	var vers []string
	for _, e := range entries {
		g := reJar.FindStringSubmatch(e.Name())
		if g == nil {
			continue
		}
		mc, path := g[1], filepath.Join(jarDir, e.Name())
		name := "jenoxx-client-" + version + "+" + mc + ".jar"
		if err := copyFile(path, filepath.Join(out, name)); err != nil {
			return fmt.Errorf("Jar kopieren (%s): %w", mc, err)
		}
		s, sz, err := fileInfo(path)
		if err != nil {
			return err
		}
		m.Mods[mc] = modRelease{Version: version, URL: chBase + strings.ReplaceAll(name, "+", "%2B"), SHA256: s, Size: sz}
		vers = append(vers, mc)
	}
	if len(vers) == 0 {
		return errors.New("keine Mod-Jars (jenoxx-client-<mc>.jar) in " + jarDir)
	}
	sort.Strings(vers)

	raw, _ := json.MarshalIndent(m, "", "  ")
	if err := os.WriteFile(filepath.Join(out, "update.json"), raw, 0o644); err != nil {
		return err
	}
	if key != nil {
		sig := base64.StdEncoding.EncodeToString(ed25519.Sign(key, raw))
		if err := os.WriteFile(filepath.Join(out, "update.json.sig"), []byte(sig+"\n"), 0o644); err != nil {
			return err
		}
	}
	fmt.Printf("Version %s (%s): Launcher + Mod fuer %s\n", version, c.Channel, strings.Join(vers, ", "))
	return nil
}

func keygen() error {
	pub, priv, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		return err
	}
	fmt.Println("Optionaler Signatur-Schluessel. Bei GitHub als Secret JENOXX_UPDATE_KEY eintragen:")
	fmt.Println()
	fmt.Println(base64.StdEncoding.EncodeToString(priv.Seed()))
	fmt.Println()
	fmt.Println("(Oeffentlicher Teil, wird automatisch eingebaut: " + base64.StdEncoding.EncodeToString(pub) + ")")
	return nil
}

func fileInfo(path string) (sum string, size int64, err error) {
	f, err := os.Open(path)
	if err != nil {
		return "", 0, err
	}
	defer f.Close()
	h := sha256.New()
	size, err = io.Copy(h, f)
	return hex.EncodeToString(h.Sum(nil)), size, err
}

func copyFile(src, dst string) error {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	out, err := os.Create(dst)
	if err != nil {
		return err
	}
	if _, err := io.Copy(out, in); err != nil {
		out.Close()
		return err
	}
	return out.Close()
}
