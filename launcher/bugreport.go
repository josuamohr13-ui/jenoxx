package main

// Fehlerbericht an das JenoXx-Team: Text, Log, Absturzbericht, Mod-Liste und Computer-Daten. Vorher kommt alles Private heraus
// (dieselben Regeln wie LogBundle.java in der Mod). Verschickt wird er vom Fenster ueber die Verbindung zum Freunde-Server.

import (
	"bytes"
	"compress/gzip"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"runtime"
	"sort"
	"strings"
)

const bugPart, bugParts = 7000, 12

var (
	reBugSkip  = regexp.MustCompile(`\[CHAT\]|Setting user:|Session ID|accessToken|--username|--uuid|UUID of player|logged in with entity|\bissued server command\b|<[A-Za-z0-9_]{2,16}> `)
	reBugHome  = regexp.MustCompile(`(?i)([a-z]:)?[\\/]+(users|home|benutzer)[\\/]+[^\\/\s:"']+`)
	reBugMail  = regexp.MustCompile(`[\w.+-]+@[\w-]+\.[\w.]{2,}`)
	reBugHost  = regexp.MustCompile(`(?i)(connecting to|connected to|verbinde mit|joining|server ip:?|address:?|host:?) *(?:[a-z0-9-]+\.)+[a-z]{2,}(?:[,:] ?\d+)?`)
	reBugKey   = regexp.MustCompile(`(?i)\b(access_?token|token|api_?key|key|password|passwort|secret|session|authorization|bearer|code)(["']?\s*[=:]\s*["']?)[^\s"',&}]{6,}`)
	reBugUUID  = regexp.MustCompile(`(?i)\b[0-9a-f]{8}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{12}\b`)
	reBugIP4   = regexp.MustCompile(`\b(?:\d{1,3}\.){3}\d{1,3}\b(?::\d+)?`)
	reBugIP6   = regexp.MustCompile(`(?i)\b(?:[0-9a-f]{1,4}:){4,7}[0-9a-f]{1,4}\b`)
	reBugToken = regexp.MustCompile(`[\w$./-]{48,}`)
	reBugPlain = regexp.MustCompile(`(?i)^(user|admin|administrator|root|public|home|minecraft|player)$`)
	reBugPort  = regexp.MustCompile(`:\d+$`)
)

type bugWord struct {
	re   *regexp.Regexp
	with string
}

func bugWords(words map[string]string) []bugWord {
	var keys []string
	for k := range words {
		keys = append(keys, k)
	}
	sort.Slice(keys, func(i, j int) bool { return len(keys[i]) > len(keys[j]) || len(keys[i]) == len(keys[j]) && keys[i] < keys[j] })
	var out []bugWord
	for _, k := range keys {
		out = append(out, bugWord{regexp.MustCompile(`(?i)` + regexp.QuoteMeta(k)), words[k]})
	}
	return out
}

// serverNames liest Namen und Adressen aus der servers.dat (NBT, nur die Texte "ip" und "name").
func serverNames(gameDir string) []string {
	b, _ := os.ReadFile(filepath.Join(gameDir, "servers.dat"))
	var out []string
	for _, tag := range []string{"\x08\x00\x02ip", "\x08\x00\x04name"} {
		for rest := b; ; {
			i := bytes.Index(rest, []byte(tag))
			if i < 0 || len(rest) < i+len(tag)+2 {
				break
			}
			rest = rest[i+len(tag):]
			n := int(binary.BigEndian.Uint16(rest))
			if len(rest) < 2+n {
				break
			}
			s := strings.TrimSpace(reBugPort.ReplaceAllString(string(rest[2:2+n]), ""))
			if len(s) >= 4 && !strings.EqualFold(s, "Minecraft Server") {
				out = append(out, s)
			}
			rest = rest[2+n:]
		}
	}
	return out
}

func cleanLog(text string, words []bugWord) string {
	var b strings.Builder
	for _, l := range strings.Split(strings.ReplaceAll(text, "\r\n", "\n"), "\n") {
		if reBugSkip.MatchString(l) {
			continue
		}
		l = reBugMail.ReplaceAllString(l, "<mail>")
		l = reBugHost.ReplaceAllString(l, "$1 <server>")
		for _, w := range words {
			l = w.re.ReplaceAllLiteralString(l, w.with)
		}
		l = reBugHome.ReplaceAllString(l, "~")
		l = reBugKey.ReplaceAllString(l, "${1}${2}<hidden>")
		l = reBugUUID.ReplaceAllString(l, "<id>")
		l = reBugIP4.ReplaceAllStringFunc(l, func(s string) string {
			if strings.HasPrefix(s, "127.0.0.1") {
				return s
			}
			return "<ip>"
		})
		l = reBugIP6.ReplaceAllString(l, "<ip>")
		l = reBugToken.ReplaceAllStringFunc(l, func(s string) string {
			if strings.ContainsAny(s, "$./") {
				return s // Pfade und Klassennamen
			}
			return "<hidden>"
		})
		if len(l) > 600 {
			l = strings.ToValidUTF8(l[:600], "")
		}
		b.WriteString(l)
		b.WriteByte('\n')
	}
	return b.String()
}

func cutLog(s string, head, tail int) string {
	if len(s) <= head+tail {
		return s
	}
	return strings.ToValidUTF8(s[:head]+"\n...\n"+s[len(s)-tail:], "")
}

// shortCrash: Beschreibung, Fehler und die ersten Stellen im Code (wie BugReport.shorten in der Mod).
func shortCrash(report string) string {
	var b strings.Builder
	in, at := false, 0
	for _, line := range strings.Split(report, "\n") {
		l := strings.TrimSpace(line)
		switch {
		case strings.HasPrefix(l, "Description:"):
			b.WriteString(strings.TrimSpace(l[12:]) + "\n")
			in = true
		case strings.HasPrefix(l, "A detailed walkthrough"):
			return b.String()
		case in && l != "":
			if strings.HasPrefix(l, "at ") {
				at++
			} else {
				at = 0
			}
			if at <= 14 || strings.Contains(l, "dev.jenoxx") {
				b.WriteString(l + "\n")
			}
		}
		if b.Len() > 4500 {
			break
		}
	}
	return b.String()
}

type bugData struct {
	Info  map[string]string `json:"info"`
	Mods  [][3]string       `json:"mods,omitempty"`
	Crash string            `json:"crash,omitempty"`
	Log   string            `json:"log,omitempty"`
}

func (d bugData) readable(text string) string {
	var b strings.Builder
	b.WriteString("Das ist alles, was an das JenoXx-Team geht.\n\n" + text + "\n\n")
	var keys []string
	for k := range d.Info {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	for _, k := range keys {
		fmt.Fprintf(&b, "%s: %s\n", k, d.Info[k])
	}
	if len(d.Mods) > 0 {
		b.WriteString("\n--- Mods ---\n")
		for _, m := range d.Mods {
			fmt.Fprintf(&b, "%s  %s\n", m[1], m[2])
		}
	}
	if d.Crash != "" {
		b.WriteString("\n--- Absturzbericht ---\n" + d.Crash)
	}
	if d.Log != "" {
		b.WriteString("\n--- Log ---\n" + d.Log)
	}
	return b.String()
}

// pack: gzip + Base64 in Stuecken; ein zu langes Log wird vorn gekuerzt.
func (d bugData) pack() ([]string, error) {
	zip := func() (string, error) {
		var b bytes.Buffer
		z := gzip.NewWriter(&b)
		if err := json.NewEncoder(z).Encode(d); err != nil {
			return "", err
		}
		if err := z.Close(); err != nil {
			return "", err
		}
		return base64.RawURLEncoding.EncodeToString(b.Bytes()), nil
	}
	s, err := zip()
	for i := 0; i < 8 && err == nil && len(s) > bugPart*bugParts && d.Log != ""; i++ {
		if len(d.Log) < 2000 {
			d.Log = ""
		} else {
			d.Log = strings.ToValidUTF8("...\n"+d.Log[len(d.Log)*2/5:], "")
		}
		s, err = zip()
	}
	if err != nil {
		return nil, err
	}
	var out []string
	for ; s != "" && len(out) < bugParts; s = s[min(len(s), bugPart):] {
		out = append(out, s[:min(len(s), bugPart)])
	}
	return out, nil
}

// bugID: derselbe Absturz bekommt im Spiel und im Launcher dieselbe Nummer und zaehlt so nur einmal.
func bugID(player, report string) string {
	if report == "" {
		var b [8]byte
		_, _ = rand.Read(b[:])
		return hex.EncodeToString(b[:])
	}
	h := sha256.Sum256([]byte(strings.ToLower(player) + "|" + report))
	return hex.EncodeToString(h[:8])
}

// bugOptions: nur diese Zeilen aus options.txt.
var bugOptions = regexp.MustCompile(`^(renderDistance|simulationDistance|maxFps|enableVsync|graphicsMode|graphicsPreset|fullscreen|guiScale|particles|renderClouds|ao|mipmapLevels|entityDistanceScaling|biomeBlendRadius|lang):`)

// extraInfo: was der Spieler im Client unter "Also send" freiwillig angeschaltet hat (ReportExtra.java). Ohne Haken nichts.
func extraInfo(gameDir string, info map[string]string) {
	b, err := os.ReadFile(filepath.Join(gameDir, "config", "jenoxxclient.properties"))
	if err != nil {
		return
	}
	on := map[string]bool{}
	for _, l := range strings.Split(string(b), "\n") {
		if k, v, ok := strings.Cut(strings.TrimSpace(l), "="); ok && strings.HasPrefix(k, "client.report_") {
			on[strings.TrimPrefix(k, "client.report_")] = v == "1" || v == "true"
		}
	}
	if on["pc"] {
		info["CPU"], info["GPU"] = cpuName(), gpuName()
		info["Windows"] = osName()
	}
	if on["game"] {
		var got []string
		opts, _ := os.ReadFile(filepath.Join(gameDir, "options.txt"))
		for _, l := range strings.Split(string(opts), "\n") {
			if l = strings.TrimSpace(l); bugOptions.MatchString(l) {
				got = append(got, strings.Replace(strings.ReplaceAll(l, "\"", ""), ":", " ", 1))
			}
		}
		info["Game settings"] = strings.Join(got, ", ")
	}
}

// buildBug sammelt alles fuer einen Bericht. crash: der letzte Absturz des Profils, sonst eine Meldung mit eigenem Text.
func buildBug(mcDir string, p Profile, player, text string, crash, withLog, withMods bool) (msg map[string]any, d bugData) {
	gameDir := profileGameDir(mcDir, p)
	words := map[string]string{}
	for _, s := range serverNames(gameDir) {
		words[s] = "<server>"
	}
	if home, err := os.UserHomeDir(); err == nil && len(home) > 4 { // auch Windows-Namen mit Leerzeichen
		words[home], words[filepath.ToSlash(home)], words[strings.ReplaceAll(home, "\\", "\\\\")] = "~", "~", "~"
		if n := filepath.Base(home); len(n) >= 4 && !reBugPlain.MatchString(n) {
			words[n] = "<user>"
		}
	}
	if len(player) >= 3 {
		words[player] = "<player>"
	}
	ws := bugWords(words)
	d.Info = map[string]string{"System": runtime.GOOS + " (" + runtime.GOARCH + ")", "Launcher": launcherVersion(), "Fabric": orDefault(p.Loader, "-"), "RAM": fmt.Sprintf("%d MB", p.RAM)}
	if t := totalRAMMB(); t > 0 {
		d.Info["RAM"] += fmt.Sprintf(" / %d MB", t)
	}
	extraInfo(gameDir, d.Info)
	mods := listMods(filepath.Join(gameDir, "mods"))
	fillModMeta(filepath.Join(gameDir, "mods"), mods)
	mod := "launcher " + launcherVersion()
	for _, m := range mods {
		if !m.Enabled {
			continue
		}
		if m.ID == "jenoxxclient" || strings.HasPrefix(m.File, "jenoxx-client-") {
			mod = orDefault(m.Version, mod)
		}
		if withMods {
			d.Mods = append(d.Mods, [3]string{orDefault(m.ID, m.Name), orDefault(m.Title, m.Name), m.Version})
		}
	}
	report := ""
	if c, ok := crashOf(p.ID); ok && crash {
		report = c.Report
		if report != "" {
			dir := "crash-reports"
			if strings.HasPrefix(report, "hs_err") {
				dir = ""
			}
			d.Crash = cutLog(cleanLog(readHead(filepath.Join(gameDir, dir, report), 1<<20), ws), 50000, 10000)
		}
		if text = shortCrash(d.Crash); text == "" { // kein Bericht von Minecraft: was der Launcher erkannt hat
			text = c.Title + "\n" + c.Detail + "\n" + strings.Join(c.Suspects, ", ")
		}
	}
	if withLog {
		s := readTail(filepath.Join(gameDir, "logs", "latest.log"), 24000, 400000)
		if l := lastGameLog(p.ID); len(l) > 0 && (s == "" || d.Crash == "" && crash) { // beim Start gescheitert: Ausgabe von Java
			s += "\n--- Ausgabe ---\n" + strings.Join(l, "\n")
		}
		d.Log = cutLog(cleanLog(s, ws), 24000, 200000)
	}
	text = strings.TrimSpace(cleanLog(text, ws))
	if len(text) > 5000 {
		text = strings.ToValidUTF8(text[:5000], "")
	}
	return map[string]any{"r": bugID(player, report), "t": text, "v": strings.SplitN(mod, "+", 2)[0], "mc": p.MC}, d
}

// readTail liest Anfang und Ende einer Datei.
func readTail(path string, head, tail int64) string {
	f, err := os.Open(path)
	if err != nil {
		return ""
	}
	defer f.Close()
	st, err := f.Stat()
	if err != nil {
		return ""
	}
	if st.Size() <= head+tail {
		return readHead(path, head+tail)
	}
	b := make([]byte, tail)
	n, _ := f.ReadAt(b, st.Size()-tail)
	return readHead(path, head) + "\n...\n" + string(b[:n])
}

// bugHandler baut den Bericht. view: nur zum Ansehen, sonst fertige Zeilen fuer den Server.
func (s *server) bugHandler(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID    string `json:"id"`
		Text  string `json:"text"`
		Crash bool   `json:"crash"`
		Log   bool   `json:"log"`
		Mods  bool   `json:"mods"`
		Auto  bool   `json:"auto"`
		View  bool   `json:"view"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	p, err := profileByID(b.ID)
	if err != nil {
		fail(w, 404, err)
		return
	}
	mcDir, _ := minecraftDir()
	msg, d := buildBug(mcDir, p, bugPlayer(), b.Text, b.Crash, b.Log, b.Mods)
	if b.View {
		writeJSON(w, 200, map[string]string{"text": d.readable(fmt.Sprint(msg["t"]))})
		return
	}
	if b.Auto {
		msg["q"] = 1
	}
	parts, err := d.pack()
	if err != nil {
		fail(w, 500, err)
		return
	}
	kind := "report"
	if b.Crash {
		kind = "crash"
	}
	raw, _ := json.Marshal(msg)
	lines := []string{"BUG\t" + kind + "\t" + base64.RawURLEncoding.EncodeToString(raw)}
	for i, x := range parts {
		lines = append(lines, fmt.Sprintf("BUGLOG\t%s\t%d\t%s", msg["r"], i, x))
	}
	writeJSON(w, 200, map[string]any{"lines": lines})
}

func bugPlayer() string {
	auth.mu.Lock()
	defer auth.mu.Unlock()
	return auth.name
}
