package main

import (
	"bufio"
	"bytes"
	"encoding/base64"
	"encoding/binary"
	"encoding/json"
	"errors"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Zuletzt gespielte Server fuer die Startseite: erkannt an der Spielausgabe ("Connecting to host, port"),
// Name und Bild aus der Serverliste des Spiels (servers.dat), Beschreibung und Spielerzahl per Server-Ping.

const maxRecentServers = 10

type recentServer struct {
	Address string `json:"address"`
	Profile string `json:"profile"`
	At      string `json:"at"`
}

type serverView struct {
	Address string `json:"address"`
	Name    string `json:"name"`
	Motd    string `json:"motd"`
	Icon    string `json:"icon,omitempty"` // data:image/png;base64,...
	Online  int    `json:"online"`
	Max     int    `json:"max"`
	Ping    int    `json:"ping"`
	Up      bool   `json:"up"`
	Version string `json:"version,omitempty"`
	Profile string `json:"profile,omitempty"`
	At      string `json:"at,omitempty"`
	Saved   bool   `json:"saved"` // nur aus der Serverliste (noch nicht gespielt)
}

var recentMu sync.Mutex

var connectRe = regexp.MustCompile(`Connecting to ([A-Za-z0-9._-]+), ?(\d{1,5})`)

// noteServerLine merkt sich einen Server, wenn das Spiel sich verbindet.
func noteServerLine(line, profile string) {
	if addr := serverInLine(line); addr != "" {
		addRecentServer(addr, profile)
	}
}

// serverInLine: Adresse aus "Connecting to ..." ("" = keine oder Welt-Hosting auf diesem PC).
func serverInLine(line string) string {
	m := connectRe.FindStringSubmatch(line)
	if m == nil {
		return ""
	}
	addr := strings.ToLower(m[1])
	if m[2] != "25565" {
		addr += ":" + m[2]
	}
	if addr == "localhost" || strings.HasPrefix(addr, "127.") || strings.HasPrefix(addr, "localhost:") || strings.HasPrefix(addr, "127.0.0.1:") {
		return "" // Welt-Hosting / Relay, kein richtiger Server
	}
	return addr
}

func recentPath() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(wd, "recent-servers.json"), nil
}

func loadRecentServers() []recentServer {
	p, err := recentPath()
	if err != nil {
		return nil
	}
	b, err := os.ReadFile(p)
	if err != nil {
		return nil
	}
	var list []recentServer
	_ = json.Unmarshal(b, &list)
	return list
}

func addRecentServer(addr, profile string) {
	recentMu.Lock()
	defer recentMu.Unlock()
	list := loadRecentServers()
	out := []recentServer{{Address: addr, Profile: profile, At: time.Now().Format(time.RFC3339)}}
	for _, r := range list {
		if r.Address != addr && len(out) < maxRecentServers {
			out = append(out, r)
		}
	}
	if p, err := recentPath(); err == nil {
		b, _ := json.MarshalIndent(out, "", "  ")
		_ = os.WriteFile(p, b, 0o644)
	}
	ui.emit(event{Type: "servers"})
}

// ---------- servers.dat (NBT, unkomprimiert) ----------

type savedServer struct{ Name, IP, Icon string }

// readServersDat liest Name, Adresse und Bild aus der Serverliste eines Spielordners.
func readServersDat(path string) []savedServer {
	b, err := os.ReadFile(path)
	if err != nil || len(b) < 3 || b[0] != 10 {
		return nil
	}
	r := &nbtReader{b: b}
	r.pos = 1
	r.str() // Name des Wurzel-Compounds
	var out []savedServer
	r.compound(func(tag byte, name string) bool {
		if tag == 9 && name == "servers" {
			elem, n := r.u8(), r.i32()
			for i := 0; i < int(n) && r.err == nil; i++ {
				if elem != 10 {
					r.skip(elem)
					continue
				}
				var s savedServer
				r.compound(func(t byte, k string) bool {
					if t == 8 {
						v := r.str()
						switch k {
						case "name":
							s.Name = v
						case "ip":
							s.IP = v
						case "icon":
							s.Icon = v
						}
						return true
					}
					return false
				})
				out = append(out, s)
			}
			return true
		}
		return false
	})
	return out
}

type nbtReader struct {
	b   []byte
	pos int
	err error
}

func (r *nbtReader) need(n int) bool {
	if r.err != nil || r.pos+n > len(r.b) {
		r.err = io.ErrUnexpectedEOF
		return false
	}
	return true
}
func (r *nbtReader) u8() byte {
	if !r.need(1) {
		return 0
	}
	r.pos++
	return r.b[r.pos-1]
}
func (r *nbtReader) i32() int32 {
	if !r.need(4) {
		return 0
	}
	v := int32(binary.BigEndian.Uint32(r.b[r.pos:]))
	r.pos += 4
	return v
}
func (r *nbtReader) str() string {
	if !r.need(2) {
		return ""
	}
	n := int(binary.BigEndian.Uint16(r.b[r.pos:]))
	r.pos += 2
	if !r.need(n) {
		return ""
	}
	s := string(r.b[r.pos : r.pos+n])
	r.pos += n
	return s
}

// compound liest Eintraege bis TAG_End; handle bekommt (Typ, Name) und liefert true, wenn es den Wert gelesen hat.
func (r *nbtReader) compound(handle func(tag byte, name string) bool) {
	for r.err == nil {
		t := r.u8()
		if t == 0 || r.err != nil {
			return
		}
		name := r.str()
		if !handle(t, name) {
			r.skip(t)
		}
	}
}

func (r *nbtReader) skip(t byte) {
	switch t {
	case 1:
		r.pos++
	case 2:
		r.pos += 2
	case 3, 5:
		r.pos += 4
	case 4, 6:
		r.pos += 8
	case 7:
		r.pos += int(r.i32())
	case 8:
		r.str()
	case 9:
		et, n := r.u8(), r.i32()
		for i := 0; i < int(n) && r.err == nil; i++ {
			r.skip(et)
		}
	case 10:
		r.compound(func(byte, string) bool { return false })
	case 11:
		r.pos += 4 * int(r.i32())
	case 12:
		r.pos += 8 * int(r.i32())
	default:
		r.err = errors.New("unbekannter NBT-Typ")
	}
	if r.pos > len(r.b) {
		r.err = io.ErrUnexpectedEOF
	}
}

// ---------- Server-Ping (Server List Ping) ----------

type pingResult struct {
	Motd    string
	Icon    string
	Online  int
	Max     int
	Ping    int
	Version string
	at      time.Time
	ok      bool
}

var pingCache = struct {
	sync.Mutex
	m map[string]pingResult
}{m: map[string]pingResult{}}

func writeVarInt(w *bytes.Buffer, v int) {
	u := uint32(v)
	for {
		if u&^0x7F == 0 {
			w.WriteByte(byte(u))
			return
		}
		w.WriteByte(byte(u&0x7F | 0x80))
		u >>= 7
	}
}

func readVarInt(r *bufio.Reader) (int, error) {
	var v uint32
	for i := 0; i < 5; i++ {
		b, err := r.ReadByte()
		if err != nil {
			return 0, err
		}
		v |= uint32(b&0x7F) << (7 * i)
		if b&0x80 == 0 {
			return int(int32(v)), nil
		}
	}
	return 0, errors.New("VarInt zu lang")
}

// pingServer fragt Beschreibung, Bild und Spielerzahl ab (wie die Serverliste im Spiel).
func pingServer(addr string) pingResult {
	pingCache.Lock()
	if c, ok := pingCache.m[addr]; ok && time.Since(c.at) < 2*time.Minute {
		pingCache.Unlock()
		return c
	}
	pingCache.Unlock()
	res := doPing(addr)
	res.at = time.Now()
	pingCache.Lock()
	pingCache.m[addr] = res
	pingCache.Unlock()
	return res
}

func doPing(addr string) pingResult {
	host, port := addr, 25565
	if h, p, err := net.SplitHostPort(addr); err == nil {
		host = h
		if n, err := strconv.Atoi(p); err == nil {
			port = n
		}
	} else if _, srvs, err := net.LookupSRV("minecraft", "tcp", addr); err == nil && len(srvs) > 0 {
		host, port = strings.TrimSuffix(srvs[0].Target, "."), int(srvs[0].Port)
	}
	start := time.Now()
	conn, err := net.DialTimeout("tcp", net.JoinHostPort(host, strconv.Itoa(port)), 3*time.Second)
	if err != nil {
		return pingResult{}
	}
	defer conn.Close()
	_ = conn.SetDeadline(time.Now().Add(4 * time.Second))
	var hs bytes.Buffer
	writeVarInt(&hs, 0x00)
	writeVarInt(&hs, 767) // Protokoll egal fuer den Status
	writeVarInt(&hs, len(host))
	hs.WriteString(host)
	_ = binary.Write(&hs, binary.BigEndian, uint16(port))
	writeVarInt(&hs, 1)
	var pkt bytes.Buffer
	writeVarInt(&pkt, hs.Len())
	pkt.Write(hs.Bytes())
	pkt.Write([]byte{1, 0}) // Status-Anfrage
	if _, err := conn.Write(pkt.Bytes()); err != nil {
		return pingResult{}
	}
	br := bufio.NewReader(conn)
	if _, err := readVarInt(br); err != nil {
		return pingResult{}
	}
	id, err := readVarInt(br)
	if err != nil || id != 0 {
		return pingResult{}
	}
	n, err := readVarInt(br)
	if err != nil || n <= 0 || n > 1<<21 {
		return pingResult{}
	}
	data := make([]byte, n)
	if _, err := io.ReadFull(br, data); err != nil {
		return pingResult{}
	}
	ms := int(time.Since(start).Milliseconds())
	var st struct {
		Version struct {
			Name string `json:"name"`
		} `json:"version"`
		Players struct {
			Online int `json:"online"`
			Max    int `json:"max"`
		} `json:"players"`
		Description json.RawMessage `json:"description"`
		Favicon     string          `json:"favicon"`
	}
	if json.Unmarshal(data, &st) != nil {
		return pingResult{}
	}
	icon := ""
	if strings.HasPrefix(st.Favicon, "data:image/png;base64,") && len(st.Favicon) < 200_000 {
		icon = st.Favicon
	}
	return pingResult{Motd: chatText(st.Description), Icon: icon, Online: st.Players.Online, Max: st.Players.Max, Ping: ms,
		Version: stripFormatting(st.Version.Name), ok: true}
}

var formatRe = regexp.MustCompile(`\x{00A7}.`)

func stripFormatting(s string) string { return formatRe.ReplaceAllString(s, "") }

// chatText macht aus einer Chat-Komponente (Text oder JSON) einfachen Text.
func chatText(raw json.RawMessage) string {
	var s string
	if json.Unmarshal(raw, &s) == nil {
		return strings.TrimSpace(stripFormatting(s))
	}
	var c struct {
		Text  string            `json:"text"`
		Extra []json.RawMessage `json:"extra"`
	}
	if json.Unmarshal(raw, &c) != nil {
		var arr []json.RawMessage
		if json.Unmarshal(raw, &arr) == nil {
			var b strings.Builder
			for _, a := range arr {
				b.WriteString(chatText(a))
			}
			return b.String()
		}
		return ""
	}
	var b strings.Builder
	b.WriteString(stripFormatting(c.Text))
	for _, e := range c.Extra {
		b.WriteString(chatText(e))
	}
	return strings.TrimSpace(b.String())
}

// ---------- API ----------

// serversRecent: zuletzt gespielte Server (max. 10), sonst die Serverliste des gewaehlten Profils.
func (s *server) serversRecent(w http.ResponseWriter, r *http.Request) {
	mcDir, _ := minecraftDir()
	saved := map[string]savedServer{}
	addSaved := func(p Profile) []savedServer {
		list := readServersDat(filepath.Join(profileGameDir(mcDir, p), "servers.dat"))
		for _, sv := range list {
			k := strings.ToLower(strings.TrimSuffix(sv.IP, ":25565"))
			if _, ok := saved[k]; !ok {
				saved[k] = sv
			}
		}
		return list
	}
	for _, p := range profiles.all() {
		addSaved(p)
	}
	recentMu.Lock()
	recent := loadRecentServers()
	recentMu.Unlock()
	var views []serverView
	for _, rs := range recent {
		v := serverView{Address: rs.Address, Name: rs.Address, Profile: rs.Profile, At: rs.At}
		if sv, ok := saved[rs.Address]; ok {
			if sv.Name != "" {
				v.Name = sv.Name
			}
			if sv.Icon != "" {
				v.Icon = "data:image/png;base64," + sv.Icon
			}
		}
		views = append(views, v)
	}
	if len(views) == 0 {
		// noch nichts gespielt: Server aus der Liste des Spiels vorschlagen
		keys := make([]string, 0, len(saved))
		for k := range saved {
			keys = append(keys, k)
		}
		sort.Strings(keys)
		for _, k := range keys {
			if len(views) >= maxRecentServers {
				break
			}
			sv := saved[k]
			v := serverView{Address: k, Name: sv.Name, Saved: true}
			if v.Name == "" {
				v.Name = k
			}
			if sv.Icon != "" {
				v.Icon = "data:image/png;base64," + sv.Icon
			}
			views = append(views, v)
		}
	}
	// alle gleichzeitig anpingen
	var wg sync.WaitGroup
	for i := range views {
		wg.Add(1)
		go func(v *serverView) {
			defer wg.Done()
			pr := pingServer(v.Address)
			v.Up, v.Motd, v.Online, v.Max, v.Ping, v.Version = pr.ok, pr.Motd, pr.Online, pr.Max, pr.Ping, pr.Version
			if pr.Icon != "" {
				v.Icon = pr.Icon
			}
		}(&views[i])
	}
	wg.Wait()
	if views == nil {
		views = []serverView{}
	}
	writeJSON(w, 200, views)
}

// iconBytes nur fuer Tests: dekodiert ein data:-Bild.
func iconBytes(dataURL string) []byte {
	b, _ := base64.StdEncoding.DecodeString(strings.TrimPrefix(dataURL, "data:image/png;base64,"))
	return b
}
