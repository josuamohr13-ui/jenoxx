package main

import (
	"encoding/binary"
	"errors"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Clips: Die JenoXx-Mod speichert auf Tastendruck die letzten Sekunden als AVI (Motion-JPEG + PCM-Ton) im
// Ordner "clips" des Profils. Die Seite "Clips" listet alle Clips aller Profile und spielt sie ab: Der
// Launcher liefert die einzelnen Bilder als JPEG und den Ton als WAV - der Player im Fenster setzt beides
// synchron zusammen (WebView2 kann Motion-JPEG-AVI nicht selbst abspielen).

type clipItem struct {
	Profile string  `json:"profile"`
	PName   string  `json:"pname"`
	File    string  `json:"file"`
	Size    int64   `json:"size"`
	Time    string  `json:"time"`
	Secs    float64 `json:"secs"`
	Frames  int     `json:"frames"`
	FPS     float64 `json:"fps"`
	W       int     `json:"w"`
	H       int     `json:"h"`
	Audio   bool    `json:"audio"`
	Me      bool    `json:"me"` // eigene Stimme / Stimmen anderer liegen als eigene Spur vor
	Others  bool    `json:"others"`
}

type aviChunk struct{ off, size int64 }

type aviIndex struct {
	mod    time.Time
	size   int64
	video  []aviChunk
	audio  []aviChunk
	usPerF uint32
	fps    float64
	w, h   int
	rate   int
	ch     int
	bits   int
	game   []aviChunk // Einzelspuren (Stereo, 44,1 kHz) - nur bei Clips mit Voice Chat
	others []aviChunk
	me     []aviChunk
}

func (ix *aviIndex) secs() float64 { return float64(len(ix.video)) / ix.fps }

var (
	clipIdxMu sync.Mutex
	clipIdx   = map[string]*aviIndex{}
)

func clipsDir(id string) (Profile, string, error) {
	p, err := profileByID(id)
	if err != nil {
		return p, "", err
	}
	mcDir, err := minecraftDir()
	if err != nil {
		return p, "", err
	}
	return p, filepath.Join(profileGameDir(mcDir, p), "clips"), nil
}

func clipPath(id, file string) (string, error) {
	_, dir, err := clipsDir(id)
	if err != nil {
		return "", err
	}
	name, err := safeChild(file)
	if err != nil || !strings.HasSuffix(strings.ToLower(name), ".avi") {
		return "", errors.New("ungueltiger Clip")
	}
	return filepath.Join(dir, name), nil
}

// readAVI liest Kopf und Index (idx1) einer AVI-Datei; Ergebnis wird pro Datei zwischengespeichert.
func readAVI(path string) (*aviIndex, error) {
	st, err := os.Stat(path)
	if err != nil {
		return nil, err
	}
	clipIdxMu.Lock()
	if c, ok := clipIdx[path]; ok && c.mod.Equal(st.ModTime()) && c.size == st.Size() {
		clipIdxMu.Unlock()
		return c, nil
	}
	clipIdxMu.Unlock()

	f, err := os.Open(path)
	if err != nil {
		return nil, err
	}
	defer f.Close()
	head := make([]byte, 12)
	if _, err := io.ReadFull(f, head); err != nil || string(head[0:4]) != "RIFF" || string(head[8:12]) != "AVI " {
		return nil, errors.New("keine AVI-Datei")
	}
	ix := &aviIndex{mod: st.ModTime(), size: st.Size()}
	var moviPos int64 = -1
	pos := int64(12)
	hdr := make([]byte, 12)
	streamType := ""
	for pos+8 <= st.Size() {
		if _, err := f.ReadAt(hdr[:8], pos); err != nil {
			break
		}
		id := string(hdr[0:4])
		size := int64(binary.LittleEndian.Uint32(hdr[4:8]))
		switch id {
		case "LIST":
			if _, err := f.ReadAt(hdr[8:12], pos+8); err != nil {
				return nil, err
			}
			kind := string(hdr[8:12])
			if kind == "movi" {
				moviPos = pos + 8
				pos += 8 + size + size&1
				continue
			}
			pos += 12 // in hdrl/strl hineinlaufen
			continue
		case "avih":
			b := make([]byte, 56)
			if _, err := f.ReadAt(b, pos+8); err == nil {
				ix.usPerF = binary.LittleEndian.Uint32(b[0:4])
				ix.w = int(binary.LittleEndian.Uint32(b[32:36]))
				ix.h = int(binary.LittleEndian.Uint32(b[36:40]))
			}
		case "strh":
			b := make([]byte, 28)
			if _, err := f.ReadAt(b, pos+8); err == nil {
				streamType = string(b[0:4])
				scale := binary.LittleEndian.Uint32(b[20:24])
				rate := binary.LittleEndian.Uint32(b[24:28])
				if streamType == "vids" && scale > 0 && rate > 0 {
					ix.fps = float64(rate) / float64(scale)
				}
			}
		case "strf":
			if streamType == "auds" {
				b := make([]byte, 16)
				if _, err := f.ReadAt(b, pos+8); err == nil && binary.LittleEndian.Uint16(b[0:2]) == 1 {
					ix.ch = int(binary.LittleEndian.Uint16(b[2:4]))
					ix.rate = int(binary.LittleEndian.Uint32(b[4:8]))
					ix.bits = int(binary.LittleEndian.Uint16(b[14:16]))
				}
			}
		case "idx1":
			if moviPos < 0 || size > 64<<20 {
				return nil, errors.New("Index fehlt")
			}
			b := make([]byte, size)
			if _, err := f.ReadAt(b, pos+8); err != nil {
				return nil, err
			}
			for i := 0; i+16 <= len(b); i += 16 {
				ck := string(b[i+2 : i+4])
				off := moviPos + int64(binary.LittleEndian.Uint32(b[i+8:i+12])) + 8
				sz := int64(binary.LittleEndian.Uint32(b[i+12 : i+16]))
				if off+sz > st.Size() {
					continue
				}
				switch ck {
				case "dc", "db":
					if b[i+1] == '0' && b[i] == '0' {
						ix.video = append(ix.video, aviChunk{off, sz})
					}
				case "wb":
					ix.audio = append(ix.audio, aviChunk{off, sz})
				}
			}
		case "jxgm":
			ix.game = append(ix.game, aviChunk{pos + 8, size})
		case "jxvo":
			ix.others = append(ix.others, aviChunk{pos + 8, size})
		case "jxvm":
			ix.me = append(ix.me, aviChunk{pos + 8, size})
		}
		pos += 8 + size + size&1
	}
	if len(ix.video) == 0 {
		return nil, errors.New("keine Bilder im Clip")
	}
	if ix.fps <= 0 {
		if ix.usPerF == 0 {
			ix.usPerF = 33333
		}
		ix.fps = 1e6 / float64(ix.usPerF)
	}
	clipIdxMu.Lock()
	if len(clipIdx) > 64 {
		clipIdx = map[string]*aviIndex{}
	}
	clipIdx[path] = ix
	clipIdxMu.Unlock()
	return ix, nil
}

func (s *server) clipsList(w http.ResponseWriter, r *http.Request) {
	items := []clipItem{}
	mcDir, err := minecraftDir()
	if err == nil {
		for _, p := range profiles.all() {
			dir := filepath.Join(profileGameDir(mcDir, p), "clips")
			entries, _ := os.ReadDir(dir)
			for _, e := range entries {
				if e.IsDir() || !strings.HasSuffix(strings.ToLower(e.Name()), ".avi") {
					continue
				}
				if _, err := safeChild(e.Name()); err != nil {
					continue
				}
				info, err := e.Info()
				if err != nil {
					continue
				}
				it := clipItem{Profile: p.ID, PName: p.Name, File: e.Name(), Size: info.Size(), Time: info.ModTime().Format(time.RFC3339)}
				if ix, err := readAVI(filepath.Join(dir, e.Name())); err == nil {
					it.Frames = len(ix.video)
					it.FPS = ix.fps
					it.Secs = ix.secs()
					it.W, it.H = ix.w, ix.h
					it.Me, it.Others = len(ix.me) > 0, len(ix.others) > 0
					it.Audio = ix.sound() || it.Me || it.Others
				} else {
					continue // noch in Arbeit (.part) oder kaputt
				}
				items = append(items, it)
			}
		}
	}
	sort.Slice(items, func(i, j int) bool { return items[i].Time > items[j].Time })
	writeJSON(w, 200, map[string]any{"items": items})
}

func (s *server) clipFrame(w http.ResponseWriter, r *http.Request) {
	q := r.URL.Query()
	path, err := clipPath(q.Get("id"), q.Get("f"))
	if err != nil {
		http.NotFound(w, r)
		return
	}
	ix, err := readAVI(path)
	if err != nil {
		http.NotFound(w, r)
		return
	}
	n, _ := strconv.Atoi(q.Get("n"))
	if q.Get("n") == "mid" {
		n = len(ix.video) / 3
	}
	if n < 0 {
		n = 0
	}
	if n >= len(ix.video) {
		n = len(ix.video) - 1
	}
	c := ix.video[n]
	f, err := os.Open(path)
	if err != nil {
		http.NotFound(w, r)
		return
	}
	defer f.Close()
	buf := make([]byte, c.size)
	if _, err := f.ReadAt(buf, c.off); err != nil {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", "image/jpeg")
	w.Header().Set("Cache-Control", "max-age=3600")
	_, _ = w.Write(buf)
}

// clipAudio liefert den Ton des ganzen Clips als WAV (einmal in den Cache geschrieben, damit Spulen per Range
// geht); voice: "" = alle Stimmen, me, others oder none.
func (s *server) clipAudio(w http.ResponseWriter, r *http.Request) {
	q := r.URL.Query()
	path, err := clipPath(q.Get("id"), q.Get("f"))
	if err != nil {
		http.NotFound(w, r)
		return
	}
	snd := editSound{Game: 1, Others: 1, Me: 1}
	switch q.Get("voice") {
	case "me":
		snd.Others = 0
	case "others":
		snd.Me = 0
	case "none":
		snd.Me, snd.Others = 0, 0
	}
	key, err := clipWAV(r.Context(), path, nil, snd)
	if err != nil {
		fail(w, 500, err)
		return
	}
	dir, err := clipCache()
	if err != nil {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", "audio/wav")
	http.ServeFile(w, r, filepath.Join(dir, key+".wav"))
}

func pruneClipCache(dir string, keep int) {
	entries, _ := os.ReadDir(dir)
	type fi struct {
		name string
		mod  time.Time
	}
	var list []fi
	for _, e := range entries {
		if info, err := e.Info(); err == nil && strings.HasSuffix(e.Name(), ".wav") {
			list = append(list, fi{e.Name(), info.ModTime()})
		}
	}
	sort.Slice(list, func(i, j int) bool { return list[i].mod.After(list[j].mod) })
	for i := keep; i < len(list); i++ {
		_ = os.Remove(filepath.Join(dir, list[i].name))
	}
}

func (s *server) clipDelete(w http.ResponseWriter, r *http.Request) {
	var b struct{ ID, File string }
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	path, err := clipPath(b.ID, b.File)
	if err != nil {
		fail(w, 400, err)
		return
	}
	if err := os.Remove(path); err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func (s *server) clipRename(w http.ResponseWriter, r *http.Request) {
	var b struct{ ID, File, Name string }
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	path, err := clipPath(b.ID, b.File)
	if err != nil {
		fail(w, 400, err)
		return
	}
	name := strings.TrimSpace(b.Name)
	name = strings.TrimSuffix(strings.TrimSuffix(name, ".avi"), ".AVI")
	if name == "" {
		fail(w, 400, errors.New("Name fehlt"))
		return
	}
	newName, err := safeChild(name + ".avi")
	if err != nil {
		fail(w, 400, errors.New("Der Name darf nur Buchstaben, Zahlen, Leerzeichen und - _ . ( ) enthalten"))
		return
	}
	dst := filepath.Join(filepath.Dir(path), newName)
	if strings.EqualFold(dst, path) && dst == path {
		writeJSON(w, 200, map[string]string{"file": newName})
		return
	}
	if exists(dst) && !strings.EqualFold(dst, path) {
		fail(w, 409, errors.New("Es gibt schon einen Clip mit diesem Namen"))
		return
	}
	if err := os.Rename(path, dst); err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]string{"file": newName})
}

// clipShow oeffnet den Explorer mit dem Clip markiert (oder den Clip-Ordner eines Profils).
func (s *server) clipShow(w http.ResponseWriter, r *http.Request) {
	var b struct{ ID, File string }
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	if runtime.GOOS != "windows" {
		writeJSON(w, 200, map[string]bool{"ok": true})
		return
	}
	if b.File != "" {
		path, err := clipPath(b.ID, b.File)
		if err != nil {
			fail(w, 400, err)
			return
		}
		_ = exec.Command("explorer.exe", "/select,", path).Start()
	} else {
		_, dir, err := clipsDir(b.ID)
		if err != nil {
			fail(w, 404, err)
			return
		}
		_ = os.MkdirAll(dir, 0o755)
		_ = exec.Command("explorer.exe", dir).Start()
	}
	writeJSON(w, 200, map[string]bool{"ok": true})
}
