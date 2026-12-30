package main

import (
	"bufio"
	"compress/gzip"
	"encoding/json"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"sync"
	"time"
)

// Statistik (Seite "Stats"): Spielzeit pro Tag, Stunde und Server, Serien, Sitzungen und die Zahlen aus den eigenen Welten.
// Alles bleibt in stats.json auf diesem PC. Nur die gesamte Spielzeit (eine Zahl) geht an das JenoXx-Team, wenn der Spieler Ja gesagt hat.

type playSession struct {
	Profile string `json:"profile"`
	Name    string `json:"name"`
	MC      string `json:"mc"`
	Player  string `json:"player"`
	Start   string `json:"start"`
	Secs    int64  `json:"secs"`
	Server  string `json:"server,omitempty"`
	Crash   bool   `json:"crash,omitempty"`
}

type statsFile struct {
	Since     string           `json:"since"`   // ab wann genau mitgezaehlt wird
	Before    int64            `json:"before"`  // Spielzeit davor (aus den Profilen)
	Tracked   int64            `json:"tracked"` // seitdem gezaehlte Sekunden
	Days      map[string]int64 `json:"days"`
	Hours     [24]int64        `json:"hours"`
	Servers   map[string]int64 `json:"servers"`
	Starts    int              `json:"starts"`
	Crashes   int              `json:"crashes"`
	Longest   int64            `json:"longest"`
	LongestAt string           `json:"longestAt,omitempty"`
	Sessions  []playSession    `json:"sessions"` // die letzten, neueste zuerst
}

const (
	maxSessions = 120
	statsTick   = 30 * time.Second
	soloServer  = "solo" // eigene Welt
)

var statsMu sync.Mutex

func statsPath() string {
	wd, err := workDir()
	if err != nil {
		return ""
	}
	return filepath.Join(wd, "stats.json")
}

func readStats() (*statsFile, bool) {
	st := &statsFile{}
	b, err := os.ReadFile(statsPath())
	ok := err == nil && json.Unmarshal(b, st) == nil
	if !ok {
		st = &statsFile{Since: time.Now().Format(time.RFC3339)}
	}
	if st.Days == nil {
		st.Days = map[string]int64{}
	}
	if st.Servers == nil {
		st.Servers = map[string]int64{}
	}
	return st, ok
}

func editStats(fn func(*statsFile)) {
	statsMu.Lock()
	defer statsMu.Unlock()
	st, _ := readStats()
	fn(st)
	b, err := json.Marshal(st)
	if err != nil {
		return
	}
	p := statsPath()
	if os.WriteFile(p+".part", b, 0o644) == nil {
		_ = os.Rename(p+".part", p)
	}
}

// firstStats legt die Datei beim ersten Mal an und fuellt die Tage davor aus den Protokollen der Profile.
func firstStats() {
	statsMu.Lock()
	_, ok := readStats()
	statsMu.Unlock()
	if ok {
		return
	}
	mcDir, _ := minecraftDir()
	var before int64
	days, hours, starts := map[string]int64{}, [24]int64{}, 0
	for _, p := range profiles.all() {
		before += p.PlaySeconds
		dir := filepath.Join(profileGameDir(mcDir, p), "logs")
		entries, _ := os.ReadDir(dir)
		for _, e := range entries {
			m := reLogName.FindStringSubmatch(e.Name())
			if m == nil {
				continue
			}
			from, to, ok := logSpan(filepath.Join(dir, e.Name()))
			if !ok {
				continue
			}
			starts++
			addSpan(days, &hours, m[1], from, to)
		}
	}
	editStats(func(s *statsFile) {
		s.Before += before
		s.Starts += starts
		for d, n := range days {
			s.Days[d] += n
		}
		for i, n := range hours {
			s.Hours[i] += n
		}
	})
}

var (
	reLogName = regexp.MustCompile(`^(\d{4}-\d{2}-\d{2})-\d+\.log\.gz$`)
	reLogTime = regexp.MustCompile(`^\[(?:\S+ )?(\d{2}):(\d{2}):(\d{2})(?:\.\d+)?\]`)
)

// logSpan: erste und letzte Uhrzeit eines Protokolls in Sekunden seit Mitternacht.
func logSpan(path string) (from, to int, ok bool) {
	f, err := os.Open(path)
	if err != nil {
		return 0, 0, false
	}
	defer f.Close()
	gz, err := gzip.NewReader(f)
	if err != nil {
		return 0, 0, false
	}
	r := bufio.NewReaderSize(io.LimitReader(gz, 64<<20), 64<<10)
	for {
		line, err := r.ReadSlice('\n')
		if m := reLogTime.FindSubmatch(line); m != nil {
			n := func(b []byte) int { return int(b[0]-'0')*10 + int(b[1]-'0') }
			to = n(m[1])*3600 + n(m[2])*60 + n(m[3])
			if !ok {
				from, ok = to, true
			}
		}
		if err != nil && err != bufio.ErrBufferFull {
			return from, to, ok
		}
	}
}

// addSpan verteilt eine Sitzung auf ihren Tag und die Stunden (ueber Mitternacht laeuft ein Protokoll nur kurz weiter).
func addSpan(days map[string]int64, hours *[24]int64, day string, from, to int) {
	if to < from {
		to = 24*3600 - 1
	}
	days[day] = min(days[day]+int64(to-from), 24*3600)
	for h := from / 3600; h <= to/3600 && h < 24; h++ {
		hours[h] += int64(min(to, (h+1)*3600) - max(from, h*3600))
	}
}

// statsLoop zaehlt waehrend des Spielens mit (alle 30 Sekunden, damit bei einem Absturz nichts verloren geht).
func statsLoop() {
	firstStats()
	last := time.Now()
	for range time.Tick(statsTick) {
		now := time.Now()
		d := now.Sub(last)
		last = now
		if d > 2*statsTick { // PC war im Ruhezustand
			d = statsTick
		}
		countPlay(now, int64(d.Round(time.Second).Seconds()))
	}
}

func countPlay(now time.Time, secs int64) {
	games.Lock()
	servers := map[string]bool{}
	n := len(games.m)
	for _, g := range games.m {
		if g.server != "" {
			servers[g.server] = true
		}
	}
	games.Unlock()
	if n == 0 || secs <= 0 {
		return
	}
	editStats(func(s *statsFile) {
		s.Tracked += secs
		s.Days[now.Format("2006-01-02")] += secs
		s.Hours[now.Hour()] += secs
		for a := range servers {
			s.Servers[a] += secs
		}
	})
}

// noteWorld merkt sich, wo gerade gespielt wird (Zeit pro Server).
func (g *runningGame) noteLine(line string) {
	where := ""
	if strings.Contains(line, "Starting integrated minecraft server") {
		where = soloServer
	} else if a := serverInLine(line); a != "" {
		where = a
	}
	if where != "" {
		games.Lock()
		g.server = where
		if g.first == "" {
			g.first = where
		}
		games.Unlock()
	}
}

func endSession(p Profile, g *runningGame, crashed bool) {
	secs := int64(time.Since(g.started).Seconds())
	games.Lock()
	srv := g.server
	if g.first != "" && g.first != soloServer {
		srv = g.first
	}
	games.Unlock()
	editStats(func(s *statsFile) {
		s.Starts++
		if crashed {
			s.Crashes++
		}
		if secs > s.Longest {
			s.Longest, s.LongestAt = secs, g.started.Format(time.RFC3339)
		}
		s.Sessions = append([]playSession{{Profile: p.ID, Name: p.Name, MC: p.MC, Player: g.name, Start: g.started.Format(time.RFC3339), Secs: secs, Server: srv, Crash: crashed}}, s.Sessions...)
		if len(s.Sessions) > maxSessions {
			s.Sessions = s.Sessions[:maxSessions]
		}
	})
}

// ---------- Serien ----------

// streaks: aktuelle Serie (heute oder gestern gespielt) und die laengste. Ein Tag zaehlt ab einer Minute.
func streaks(days map[string]int64, today time.Time) (now, best int, activeToday bool) {
	on := func(t time.Time) bool { return days[t.Format("2006-01-02")] >= 60 }
	noon := time.Date(today.Year(), today.Month(), today.Day(), 12, 0, 0, 0, today.Location()) // mittags: sicher bei Zeitumstellung
	activeToday = on(noon)
	d := noon
	if !activeToday {
		d = d.AddDate(0, 0, -1)
	}
	for on(d) {
		now++
		d = d.AddDate(0, 0, -1)
	}
	for k := range days {
		t, err := time.ParseInLocation("2006-01-02", k, today.Location())
		if err != nil || days[k] < 60 {
			continue
		}
		t = t.Add(12 * time.Hour)
		if on(t.AddDate(0, 0, -1)) {
			continue // nicht der Anfang einer Serie
		}
		n := 0
		for on(t) {
			n++
			t = t.AddDate(0, 0, 1)
		}
		best = max(best, n)
	}
	return now, best, activeToday
}

// ---------- Zahlen aus den eigenen Welten ----------

type worldStats struct {
	Worlds   int      `json:"worlds"`
	Ticks    int64    `json:"ticks"`
	Mined    int64    `json:"mined"`
	Placed   int64    `json:"placed"`
	Crafted  int64    `json:"crafted"`
	Mobs     int64    `json:"mobs"`
	Players  int64    `json:"players"`
	Deaths   int64    `json:"deaths"`
	Jumps    int64    `json:"jumps"`
	Meters   int64    `json:"meters"`
	Flown    int64    `json:"flown"`
	Damage   int64    `json:"damage"`
	Fish     int64    `json:"fish"`
	Sleeps   int64    `json:"sleeps"`
	TopMined []topOne `json:"topMined"`
	TopKills []topOne `json:"topKills"`
}

type topOne struct {
	ID string `json:"id"`
	N  int64  `json:"n"`
}

func topOf(m map[string]int64, n int) []topOne {
	out := make([]topOne, 0, len(m))
	for k, v := range m {
		out = append(out, topOne{strings.TrimPrefix(k, "minecraft:"), v})
	}
	sort.Slice(out, func(i, j int) bool { return out[i].N > out[j].N || out[i].N == out[j].N && out[i].ID < out[j].ID })
	if len(out) > n {
		out = out[:n]
	}
	return out
}

// readWorldStats zaehlt die stats-Dateien aller Welten zusammen; mine = nur diese Spieler (leer = alle).
func readWorldStats(gameDirs []string, mine map[string]bool) worldStats {
	var w worldStats
	mined, kills := map[string]int64{}, map[string]int64{}
	for _, dir := range gameDirs {
		worlds, _ := os.ReadDir(filepath.Join(dir, "saves"))
		for _, e := range worlds {
			world := filepath.Join(dir, "saves", e.Name())
			if !e.IsDir() || !exists(filepath.Join(world, "level.dat")) {
				continue
			}
			w.Worlds++
			for _, sub := range []string{"stats", filepath.Join("players", "stats")} {
				files, _ := os.ReadDir(filepath.Join(world, sub))
				for _, f := range files {
					id, isJSON := strings.CutSuffix(f.Name(), ".json")
					if !isJSON || len(mine) > 0 && !mine[strings.ReplaceAll(strings.ToLower(id), "-", "")] {
						continue
					}
					b, err := os.ReadFile(filepath.Join(world, sub, f.Name()))
					var j struct {
						Stats map[string]map[string]int64 `json:"stats"`
					}
					if err != nil || json.Unmarshal(b, &j) != nil {
						continue
					}
					w.add(j.Stats, mined, kills)
				}
			}
		}
	}
	w.TopMined, w.TopKills = topOf(mined, 5), topOf(kills, 5)
	return w
}

func (w *worldStats) add(s map[string]map[string]int64, mined, kills map[string]int64) {
	for k, n := range s["minecraft:mined"] {
		w.Mined += n
		mined[k] += n
	}
	for k, n := range s["minecraft:killed"] {
		kills[k] += n
	}
	for _, n := range s["minecraft:crafted"] {
		w.Crafted += n
	}
	for k, n := range s["minecraft:used"] {
		if !strings.Contains(k, "sword") && !strings.Contains(k, "pickaxe") && !strings.Contains(k, "_axe") && !strings.Contains(k, "shovel") && !strings.Contains(k, "bow") && !strings.Contains(k, "_hoe") {
			w.Placed += n
		}
	}
	for k, n := range s["minecraft:custom"] {
		switch k = strings.TrimPrefix(k, "minecraft:"); k {
		case "play_time", "play_one_minute":
			w.Ticks += n
		case "mob_kills":
			w.Mobs += n
		case "player_kills":
			w.Players += n
		case "deaths":
			w.Deaths += n
		case "jump":
			w.Jumps += n
		case "damage_dealt":
			w.Damage += n / 20 // Zehntel halber Herzen -> Herzen
		case "fish_caught":
			w.Fish += n
		case "sleep_in_bed":
			w.Sleeps += n
		case "fall_one_cm":
		case "aviate_one_cm", "fly_one_cm":
			w.Flown += n / 100
			w.Meters += n / 100
		default:
			if strings.HasSuffix(k, "_one_cm") {
				w.Meters += n / 100
			}
		}
	}
}

type statsProfile struct {
	ID    string `json:"id"`
	Name  string `json:"name"`
	MC    string `json:"mc"`
	Icon  string `json:"icon"`
	Kind  string `json:"kind"`
	Secs  int64  `json:"secs"`
	Last  string `json:"last"`
	Shots int    `json:"shots"`
	Clips int    `json:"clips"`
}

func countFiles(dir string, ext ...string) (n int) {
	entries, _ := os.ReadDir(dir)
	for _, e := range entries {
		for _, x := range ext {
			if !e.IsDir() && strings.HasSuffix(strings.ToLower(e.Name()), x) {
				n++
				break
			}
		}
	}
	return n
}

// statsTime: gesamte Spielzeit fuer das angemeldete Konto (die Oberflaeche schickt sie als TIME an den Freunde-Server).
func (s *server) statsTime(w http.ResponseWriter, r *http.Request) {
	statsMu.Lock()
	st, _ := readStats()
	statsMu.Unlock()
	me := auth.info()
	var names []string
	for _, a := range me.Accounts {
		names = append(names, a.Name)
	}
	writeJSON(w, 200, map[string]any{"secs": st.timeOf(me.Name, names)})
}

// timeOf: Die Zeit gilt fuer den ganzen Launcher. Bei mehreren Konten bekommt sie nur das, mit dem am meisten gespielt wurde.
func (st *statsFile) timeOf(name string, accounts []string) int64 {
	by := map[string]int64{}
	for _, x := range st.Sessions {
		by[strings.ToLower(x.Player)] += x.Secs
	}
	me := by[strings.ToLower(name)]
	for _, a := range accounts {
		if by[strings.ToLower(a)] > me {
			return 0
		}
	}
	return st.Before + st.Tracked
}

func (s *server) statsGet(w http.ResponseWriter, r *http.Request) {
	statsMu.Lock()
	st, _ := readStats()
	statsMu.Unlock()
	now := time.Now()
	mcDir, _ := minecraftDir()
	var dirs []string
	list := []statsProfile{}
	shots, clips, running := 0, 0, int64(0)
	games.Lock()
	for _, g := range games.m {
		running = max(running, int64(now.Sub(g.started).Seconds()))
	}
	games.Unlock()
	for _, p := range profiles.all() {
		if p.isSub() {
			continue
		}
		dir := profileGameDir(mcDir, p)
		dirs = append(dirs, dir)
		q := statsProfile{ID: p.ID, Name: p.Name, MC: p.MC, Icon: p.Icon, Kind: p.Kind, Secs: p.PlaySeconds, Last: p.LastPlayed,
			Shots: countFiles(filepath.Join(dir, "screenshots"), ".png"), Clips: countFiles(filepath.Join(dir, "clips"), ".avi")}
		shots, clips = shots+q.Shots, clips+q.Clips
		list = append(list, q)
	}
	sort.SliceStable(list, func(i, j int) bool { return list[i].Secs > list[j].Secs })
	mine := map[string]bool{}
	for _, a := range auth.info().Accounts {
		mine[strings.ReplaceAll(strings.ToLower(a.UUID), "-", "")] = true
	}
	streak, best, today := streaks(st.Days, now)
	writeJSON(w, 200, map[string]any{
		"total": st.Before + st.Tracked, "since": st.Since, "days": st.Days, "hours": st.Hours, "servers": st.Servers, "starts": st.Starts, "crashes": st.Crashes,
		"longest": st.Longest, "longestAt": st.LongestAt, "sessions": st.Sessions, "streak": streak, "bestStreak": best, "playedToday": today,
		"running": running, "profiles": list, "shots": shots, "clips": clips, "world": readWorldStats(dirs, mine), "today": now.Format("2006-01-02"),
	})
}
